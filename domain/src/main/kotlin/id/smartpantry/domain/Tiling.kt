package id.smartpantry.domain

import kotlin.math.roundToInt

/** Satu potongan foto untuk pindai detail, dalam piksel foto asli. */
data class Tile(val left: Int, val top: Int, val width: Int, val height: Int)

/**
 * Pindai detail (tiling ala SAHI). Foto utuh diperkecil ke sisi input model, sehingga bahan yang kecil di foto
 * ramai ikut mengecil dan skornya jatuh di bawah ambang. Dengan memotong foto menjadi beberapa bagian yang saling
 * bertumpuk, setiap bahan tampak 1,8–2,6 kali lebih besar di input model.
 *
 * Foto lebar (sisi panjang ≥ 1,6 × sisi pendek) dipotong 3 kolom × 2 baris, foto tinggi 2 × 3, selebihnya 2 × 2,
 * agar setiap potongan tetap mendekati persegi. Potongan yang bersebelahan bertumpuk [OVERLAP] dari lebarnya,
 * jadi bahan yang lebih kecil dari daerah tumpukan selalu utuh di salah satu potongan.
 */
object TileGrid {
    const val OVERLAP = .2f
    private const val ELONGATED = 1.6f

    fun plan(width: Int, height: Int): List<Tile> {
        require(width > 0 && height > 0)
        val columns = if (width >= ELONGATED*height) 3 else 2
        val rows = if (height >= ELONGATED*width) 3 else 2
        val xs = spans(width, columns)
        val ys = spans(height, rows)
        return ys.flatMap { (top, h) -> xs.map { (left, w) -> Tile(left, top, w, h) } }
    }

    /** Posisi awal dan panjang [count] potongan yang menutup [length] dengan tumpukan [OVERLAP]. */
    private fun spans(length: Int, count: Int): List<Pair<Int, Int>> {
        val size = (length/(count - (count - 1)*OVERLAP)).roundToInt().coerceIn(1, length)
        return List(count) { i -> ((length - size).toFloat()*i/(count - 1)).roundToInt() to size }
    }
}

/** Luas irisan dibagi luas kotak yang lebih kecil: 1 bila kotak kecil seluruhnya berada di dalam kotak lain. */
fun Box.intersectionOverSmaller(other: Box): Float {
    val intersection = (minOf(right, other.right) - maxOf(left, other.left)).coerceAtLeast(0f) *
        (minOf(bottom, other.bottom) - maxOf(top, other.top)).coerceAtLeast(0f)
    val smaller = minOf((right - left).coerceAtLeast(0f)*(bottom - top).coerceAtLeast(0f),
        (other.right - other.left).coerceAtLeast(0f)*(other.bottom - other.top).coerceAtLeast(0f))
    return if (smaller > 0) intersection/smaller else 0f
}

/**
 * Menggabungkan hasil beberapa pindaian (foto utuh dan setiap potongan) menjadi satu daftar.
 *
 * Kotak sekelas dianggap benda yang sama bila IoU-nya > [iou], seperti NMS biasa. Untuk kotak dari pindaian yang
 * berbeda, kotak juga dianggap sama bila sebagian besar kotak kecil berada di dalam kotak lain (> [ios]); ini
 * menangani bahan yang terpotong di tepi potongan sehingga kotaknya hanya sebagian. Kotak dengan keyakinan
 * tertinggi yang disimpan. Kotak dari pindaian yang sama tidak diuji dengan [ios], karena sudah melewati NMS
 * di [YoloDecoder] dan bisa saja memang dua benda yang bertumpuk.
 */
fun mergePasses(passes: List<List<Detection>>, iou: Float = .7f, ios: Float = .6f,
    maxDetections: Int = 300): List<Detection> {
    val ranked = passes.flatMapIndexed { pass, detections -> detections.map { pass to it } }
        .sortedByDescending { it.second.confidence }
    val kept = ArrayList<Pair<Int, Detection>>()
    for ((pass, d) in ranked) {
        val duplicate = kept.any { (keptPass, k) ->
            k.classId == d.classId && (k.box.iou(d.box) > iou || (keptPass != pass && k.box.intersectionOverSmaller(d.box) > ios))
        }
        if (!duplicate) kept += pass to d
        if (kept.size >= maxDetections) break
    }
    return kept.map { it.second }
}
