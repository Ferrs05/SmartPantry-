package id.smartpantry.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import id.smartpantry.domain.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.tensorflow.lite.DataType
import org.tensorflow.lite.Interpreter
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel

class LiteRtIngredientDetector(private val context: Context) : IngredientDetector {
    private val mutex = Mutex()
    private var interpreter: Interpreter? = null
    private var closed = false
    private val config by lazy { JSONObject(context.assets.open("android_config.json").bufferedReader().use { it.readText() }) }
    private val post by lazy { config.getJSONObject("postprocessing") }
    // Ukuran input, tata letak, dan jumlah anchor dibaca dari android_config.json, jadi ganti
    // best.tflite dan android_config.json bersama-sama saat memasang model versi baru.
    private val inputConfig by lazy { config.getJSONObject("input") }
    private val inputSize by lazy { inputConfig.getInt("width").also { require(it==inputConfig.getInt("height")) { "Input model harus persegi" } } }
    private val layout by lazy { inputConfig.getString("layout") }
    private val inputShape by lazy { if(layout=="NHWC") intArrayOf(1,inputSize,inputSize,3) else intArrayOf(1,3,inputSize,inputSize) }
    private val anchors by lazy { config.getJSONArray("outputs").getJSONObject(0).getJSONArray("shape").getInt(2) }
    private val decoder by lazy { YoloDecoder(post.getDouble("confidence_threshold").toFloat(),
        post.getDouble("iou_threshold").toFloat(),post.getInt("max_detections"),
        if(post.getString("coordinate_units")=="normalized") inputSize.toFloat() else 1f) }

    private fun runtime(): Interpreter {
        check(!closed) { "Detector sudah ditutup" }
        interpreter?.let { return it }
        return try {
            context.assets.openFd("best.tflite").use { fd ->
                FileInputStream(fd.fileDescriptor).channel.use { channel ->
                    val mapped=channel.map(FileChannel.MapMode.READ_ONLY,fd.startOffset,fd.declaredLength)
                    // Tabel 4.2 M3: interpreter LiteRT dengan 4 thread CPU.
                    Interpreter(mapped, Interpreter.Options().setNumThreads(4)).also { candidate -> try { candidate.let {
                        require(it.getInputTensor(0).shape().contentEquals(inputShape)) { "Input model harus $layout ${inputShape.contentToString()}" }
                        require(it.getInputTensor(0).dataType()==DataType.FLOAT32)
                        require(it.getOutputTensor(0).shape().contentEquals(intArrayOf(1,4+Ingredients.names.size,anchors)))
                        require(it.getOutputTensor(0).dataType()==DataType.FLOAT32)
                        val names=config.getJSONArray("class_names")
                        require(List(names.length()) { n -> names.getString(n) } == Ingredients.names)
                        interpreter=it
                    } } catch(e: Exception) { candidate.close(); throw e } }
                }
            }
        } catch(e: Exception) { throw ModelLoadException(e) }
    }
    /** Memuat model lebih awal agar kegagalan diketahui sebelum pengguna memotret. */
    override suspend fun warmUp() = withContext(Dispatchers.Default) { mutex.withLock { synchronized(this@LiteRtIngredientDetector) { runtime(); Unit } } }
    override suspend fun detect(image: RgbImage): DetectionResult = scan(image,detailed=false)
    override suspend fun detectDetailed(image: RgbImage): DetectionResult = scan(image,detailed=true)

    /** Foto utuh selalu dipindai; pindai detail menambah potongan dari [TileGrid] lalu menggabungkannya. */
    private suspend fun scan(image: RgbImage, detailed: Boolean): DetectionResult = withContext(Dispatchers.Default) {
        mutex.withLock {
            synchronized(this@LiteRtIngredientDetector) {
                val runtime=runtime()
                val source=Bitmap.createBitmap(image.pixels,image.width,image.height,Bitmap.Config.ARGB_8888)
                try {
                    val regions=listOf(Tile(0,0,image.width,image.height)) +
                        if(detailed) TileGrid.plan(image.width,image.height) else emptyList()
                    var inferenceMs=0L
                    val passes=regions.map { tile ->
                        ensureActive()
                        val (detections,ms)=pass(runtime,source,tile)
                        inferenceMs+=ms
                        detections
                    }
                    val detections=if(detailed) mergePasses(passes,post.getDouble("iou_threshold").toFloat(),
                        maxDetections=post.getInt("max_detections")) else passes.single()
                    DetectionResult(detections,inferenceMs)
                } finally { source.recycle() }
            }
        }
    }

    /** Satu kali inferensi pada [tile] dari [source]; kotak dikembalikan dalam koordinat foto utuh. */
    private fun pass(runtime: Interpreter, source: Bitmap, tile: Tile): Pair<List<Detection>,Long> {
        val transform=Letterbox(tile.width,tile.height,inputSize)
        val target=Bitmap.createBitmap(inputSize,inputSize,Bitmap.Config.ARGB_8888)
        val pixels=IntArray(inputSize*inputSize)
        try {
            val canvas=Canvas(target)
            canvas.drawColor(Color.rgb(114,114,114))
            canvas.drawBitmap(source,Rect(tile.left,tile.top,tile.left+tile.width,tile.top+tile.height),
                Rect(transform.padLeft,transform.padTop,transform.padLeft+transform.resizedWidth,transform.padTop+transform.resizedHeight),
                Paint(Paint.FILTER_BITMAP_FLAG))
            target.getPixels(pixels,0,inputSize,0,0,inputSize,inputSize)
        } finally { target.recycle() }
        val input=ByteBuffer.allocateDirect(pixels.size*3*4).order(ByteOrder.nativeOrder())
        if(layout=="NHWC") for (pixel in pixels) { input.putFloat(((pixel shr 16) and 255)/255f)
            input.putFloat(((pixel shr 8) and 255)/255f); input.putFloat((pixel and 255)/255f) }
        else for (shift in intArrayOf(16,8,0)) for (pixel in pixels) input.putFloat(((pixel shr shift) and 255)/255f)
        input.rewind()
        val output=ByteBuffer.allocateDirect((4+Ingredients.names.size)*anchors*4).order(ByteOrder.nativeOrder())
        val start=System.nanoTime()
        runtime.run(input,output)
        val inferenceMs=(System.nanoTime()-start)/1_000_000
        output.rewind()
        val values=FloatArray((4+Ingredients.names.size)*anchors)
        output.asFloatBuffer().get(values)
        require(values.all { it.isFinite() }) { "Output model tidak valid" }
        val detections=decoder.decode(values,anchors,transform)
        val dx=tile.left.toFloat(); val dy=tile.top.toFloat()
        return (if(dx==0f && dy==0f) detections else detections.map { d ->
            d.copy(box=Box(d.box.left+dx,d.box.top+dy,d.box.right+dx,d.box.bottom+dy)) }) to inferenceMs
    }
    override fun close() { synchronized(this) { closed=true; interpreter?.close(); interpreter=null } }
}
