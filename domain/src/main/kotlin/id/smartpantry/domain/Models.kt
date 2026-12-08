package id.smartpantry.domain

object Ingredients {
    val names = listOf("Ayam", "Bawang Merah", "Bawang Putih", "Cabai", "Tomat", "Telur",
        "Tahu", "Tempe", "Ikan", "Jagung", "Wortel", "Bayam", "Daun Bawang",
        "Kacang Panjang", "Kangkung", "Kol", "Terong", "Kentang")

    /** Synonym dictionary (Lampiran C), same terms as tools/ingredient_aliases.json. Whole-word match only. */
    private val aliases = listOf("ayam", "bawang merah|bamer", "bawang putih|baput", "cabai|cabe|cabay|lombok",
        "tomat", "telur|telor", "tahu", "tempe",
        "ikan|guram[eiy]|lele|nila|mujair|patin|tongkol|tenggiri|kembung|bandeng|kakap|salmon|tuna",
        "jagung", "wortel", "bayam", "daun bawang|bawang daun|daun prei", "kacang panjang",
        "kangkung", "kol|kubis", "terong|terung", "kentang")
        .map { Regex("(?<![a-z])($it)(?![a-z])") }

    /** Class ids named in one free-text recipe line, e.g. "3 siung bawang putih" -> {2}. */
    fun idsInLine(line: String): Set<Int> {
        val text = line.lowercase()
        return aliases.indices.filter { aliases[it].containsMatchIn(text) }.toSet()
    }
}

/** Status of one ingredient line in the recipe detail (KF-06). */
enum class LineStatus { AVAILABLE, MISSING, CHECK_YOURSELF }

fun lineStatus(line: String, unchecked: Collection<String>, owned: Set<Int>): LineStatus {
    if (line in unchecked) return LineStatus.CHECK_YOURSELF
    val ids = Ingredients.idsInLine(line)
    return when {
        ids.isEmpty() -> LineStatus.CHECK_YOURSELF
        ids.any { it in owned } -> LineStatus.AVAILABLE
        else -> LineStatus.MISSING
    }
}
data class Box(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    fun iou(other: Box): Float {
        val intersection = (minOf(right, other.right) - maxOf(left, other.left)).coerceAtLeast(0f) *
            (minOf(bottom, other.bottom) - maxOf(top, other.top)).coerceAtLeast(0f)
        val union = (right-left).coerceAtLeast(0f)*(bottom-top).coerceAtLeast(0f) +
            (other.right-other.left).coerceAtLeast(0f)*(other.bottom-other.top).coerceAtLeast(0f) - intersection
        return if (union > 0) intersection/union else 0f
    }
}
data class Detection(val classId: Int, val confidence: Float, val box: Box)
data class RgbImage(val width: Int, val height: Int, val pixels: IntArray) {
    init { require(width > 0 && height > 0 && pixels.size == width * height) }
}
data class DetectionResult(val detections: List<Detection>, val inferenceMs: Long)
interface IngredientDetector : AutoCloseable {
    suspend fun detect(image: RgbImage): DetectionResult
    /**
     * Pindai detail: foto utuh ditambah potongan-potongan foto dari [TileGrid], digabung dengan [mergePasses].
     * Lebih lambat (5–7 kali inferensi), tetapi bahan kecil di foto yang ramai lebih mudah ditemukan.
     */
    suspend fun detectDetailed(image: RgbImage): DetectionResult = detect(image)
    /** Loads the model ahead of time; throws [ModelLoadException] when the bundled file is unusable. */
    suspend fun warmUp() {}
}
/** The bundled model file cannot be opened or does not match android_config.json (Tabel 2.3 no. 5). */
class ModelLoadException(cause: Throwable) : Exception("Model tidak dapat dimuat", cause)
/** The chosen gallery file is not JPEG or PNG (Tabel 2.3 no. 3). */
class UnsupportedPhotoFormatException : Exception("Format foto belum didukung")
data class Recipe(val id: Long, val title: String, val ingredientLines: List<String>,
    val steps: List<String>, val category: String, val loves: Int, val sourceUrl: String,
    val ingredientIds: Set<Int>, val uncheckedLines: List<String>)
interface RecipeRepository {
    /** Ringkasan resep (judul, kategori, love, id bahan) yang memuat minimal satu bahan; isi lengkap lewat [getRecipe]. */
    suspend fun findCandidates(ingredientIds: Set<Int>): List<Recipe>
    suspend fun getRecipe(id: Long): Recipe?
    /** Ringkasan semua resep untuk mode jelajah koleksi (tanpa teks bahan dan langkah). */
    suspend fun browse(): List<Recipe> = emptyList()
    suspend fun count(): Int
}
data class RecipeMatch(val recipe: Recipe, val matchedIds: Set<Int>, val missingIds: Set<Int>) {
    val coverage: Float get() = if(recipe.ingredientIds.isEmpty()) 0f else matchedIds.size.toFloat() / recipe.ingredientIds.size
}
/**
 * Modul M6 (pseudocode subbab 4.2): kandidat = resep yang punya minimal satu bahan di B,
 * skor = |B ∩ R| / |R|, urut skor menurun, lalu cocok menurun, lalu love menurun. Tidak ada ambang minimum.
 */
class RecommendRecipes(private val repository: RecipeRepository) {
    suspend operator fun invoke(ingredients: Set<Int>): List<RecipeMatch> {
        if (ingredients.isEmpty()) return emptyList()
        return repository.findCandidates(ingredients).filter { it.ingredientIds.isNotEmpty() }
            .map { RecipeMatch(it, it.ingredientIds intersect ingredients, it.ingredientIds - ingredients) }
            .filter { it.matchedIds.isNotEmpty() }
            .sortedWith(compareByDescending<RecipeMatch> { it.coverage }
                .thenByDescending { it.matchedIds.size }.thenByDescending { it.recipe.loves }
                .thenBy { it.recipe.id })
    }
}
