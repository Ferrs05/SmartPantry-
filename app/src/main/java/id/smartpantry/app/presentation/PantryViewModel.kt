package id.smartpantry.app.presentation

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import id.smartpantry.domain.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Asal foto, dipakai tombol "Foto ulang" untuk kembali ke sumber yang sama. */
enum class PhotoSource { CAMERA, GALLERY }

data class PantryState(val photo: Bitmap? = null, val detections: List<Detection> = emptyList(),
    val selected: Set<Int> = emptySet(), val busy: Boolean = false, val error: String? = null,
    val inferenceMs: Long? = null, val totalMs: Long? = null, val source: PhotoSource? = null,
    val matches: List<RecipeMatch> = emptyList(), val detail: Recipe? = null) {
    /** Tabel 2.3 no. 1: foto sudah diproses tetapi model tidak menemukan bahan. */
    val noDetection: Boolean get() = photo!=null && !busy && error==null && detections.isEmpty()
}

/** Teks pesan kegagalan sesuai Tabel 2.3 laporan. */
object Messages {
    const val NOT_RECOGNIZED="Bahan tidak dikenali"
    const val NOT_RECOGNIZED_HINT="Foto ulang dengan cahaya yang cukup, atau tambahkan bahan secara manual."
    const val CAMERA_DENIED="SmartPantry memerlukan izin kamera untuk memotret bahan. Kamu tetap bisa memakai foto dari galeri, atau mengizinkan kamera melalui pengaturan."
    const val FORMAT="Format foto belum didukung, gunakan JPEG atau PNG"
    const val NO_RECIPE="Belum ada resep yang cocok. Coba tambah bahan atau ubah filter."
    const val MODEL="Model pengenal bahan tidak dapat dimuat. Pasang ulang aplikasi SmartPantry, atau pilih bahan secara manual."
    const val PHOTO_FAILED="Foto belum bisa diproses. Coba foto lain."
    const val RECIPE_FAILED="Resep belum bisa dibuka. Coba lagi."
    const val CAMERA_FAILED="Kamera tidak bisa dibuka. Pilih foto dari galeri."

    fun forPhoto(e: Throwable): String = when(e) {
        is UnsupportedPhotoFormatException -> FORMAT
        is ModelLoadException -> MODEL
        is PhotoReadException -> e.message ?: PHOTO_FAILED
        else -> PHOTO_FAILED
    }
}

class PantryViewModel(private val detector: IngredientDetector, private val repository: RecipeRepository): ViewModel() {
    private val mutable=MutableStateFlow(PantryState())
    val state=mutable.asStateFlow()
    private val homeRecipes=MutableStateFlow<List<Recipe>>(emptyList())
    val featured=homeRecipes.asStateFlow()
    /** Tetap tampil di beranda walau state direset, karena masalah model tidak hilang sendiri. */
    private val modelProblem=MutableStateFlow<String?>(null)
    val modelError=modelProblem.asStateFlow()
    init {
        viewModelScope.launch {
            try { homeRecipes.value=listOf(272L,8396L).mapNotNull { repository.getRecipe(it) } }
            catch(e: CancellationException) { throw e }
            catch(e: Exception) { mutable.update { it.copy(error=Messages.RECIPE_FAILED) } }
        }
        viewModelScope.launch {
            try { detector.warmUp() }
            catch(e: CancellationException) { throw e }
            catch(e: Exception) { modelProblem.value=Messages.MODEL }
        }
    }
    private var currentJob: Job?=null
    private var generation=0

    fun processPhoto(source: PhotoSource, load: suspend () -> Bitmap) {
        currentJob?.cancel()
        val request=++generation
        mutable.value=PantryState(busy=true,source=source)
        currentJob=viewModelScope.launch {
            try {
                val start=System.nanoTime()
                val bitmap=withContext(Dispatchers.IO) { load() }
                if (request != generation) return@launch
                mutable.update { it.copy(photo=bitmap) }
                val pixels=withContext(Dispatchers.Default) {
                    IntArray(bitmap.width*bitmap.height).also { bitmap.getPixels(it,0,bitmap.width,0,0,bitmap.width,bitmap.height) }
                }
                val result=detector.detect(RgbImage(bitmap.width,bitmap.height,pixels))
                if (request == generation) mutable.update { it.copy(busy=false,detections=result.detections,
                    selected=result.detections.map { d -> d.classId }.toSet(),inferenceMs=result.inferenceMs,
                    totalMs=(System.nanoTime()-start)/1_000_000) }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                if(e is ModelLoadException) modelProblem.value=Messages.MODEL
                if(request==generation) mutable.update { it.copy(busy=false,error=Messages.forPhoto(e)) }
            }
        }
    }
    fun toggleIngredient(id: Int) {
        require(id in Ingredients.names.indices)
        generation++
        currentJob?.cancel()
        mutable.update { it.copy(selected=if(id in it.selected) it.selected-id else it.selected+id,matches=emptyList(),busy=false) }
    }
    fun findRecipes() {
        currentJob?.cancel()
        val request=++generation
        val selected=mutable.value.selected
        mutable.update { it.copy(busy=true,error=null) }
        currentJob=viewModelScope.launch {
            try { val matches=RecommendRecipes(repository)(selected); if(request==generation) mutable.update { it.copy(busy=false,matches=matches) } }
            catch(e: CancellationException) { throw e }
            catch(e: Exception) { if(request==generation) mutable.update { it.copy(busy=false,error=Messages.RECIPE_FAILED) } }
        }
    }
    fun openRecipe(id: Long) {
        val request=++generation
        mutable.update { it.copy(detail=null,busy=true,error=null) }
        currentJob?.cancel()
        currentJob=viewModelScope.launch {
            try { val recipe=repository.getRecipe(id); if(request==generation) mutable.update { it.copy(detail=recipe,busy=false,
                error=if(recipe==null) "Resep tidak ditemukan." else null) } }
            catch(e: CancellationException) { throw e }
            catch(e: Exception) { if(request==generation) mutable.update { it.copy(busy=false,error=Messages.RECIPE_FAILED) } }
        }
    }
    fun error(message: String) { mutable.update { it.copy(error=message) } }
    fun clearError() { mutable.update { it.copy(error=null) } }
    fun reset() { generation++; currentJob?.cancel(); mutable.value=PantryState() }
}
