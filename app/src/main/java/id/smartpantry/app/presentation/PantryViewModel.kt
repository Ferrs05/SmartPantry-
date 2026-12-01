package id.smartpantry.app.presentation

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import id.smartpantry.domain.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Asal foto, dipakai tombol "Foto ulang" untuk kembali ke sumber yang sama. */
enum class PhotoSource { CAMERA, GALLERY }

/**
 * State mode "cari resep dari bahan" (foto atau pilih manual). Hanya ada di memori ViewModel:
 * tidak ditulis ke penyimpanan, hilang saat proses aplikasi berakhir, dan diganti setiap kali foto baru diproses.
 */
data class PantryState(val photo: Bitmap? = null, val detections: List<Detection> = emptyList(),
    val selected: Set<Int> = emptySet(), val busy: Boolean = false, val error: UiError? = null,
    val inferenceMs: Long? = null, val totalMs: Long? = null, val source: PhotoSource? = null,
    val matches: List<RecipeMatch> = emptyList(), val detail: Recipe? = null) {
    /** Tabel 2.3 no. 1: foto sudah diproses tetapi model tidak menemukan bahan. */
    val noDetection: Boolean get() = photo!=null && !busy && error==null && detections.isEmpty()
}

/** State mode jelajah (koleksi resep). Terpisah dari [PantryState] agar menjelajah tidak mengubah bahan pilihan. */
data class BrowseState(val recipes: List<Recipe>? = null, val detail: Recipe? = null,
    val busy: Boolean = false, val error: UiError? = null)

fun errorFor(e: Throwable): UiError = when(e) {
    is UnsupportedPhotoFormatException -> UiError.FORMAT
    is ModelLoadException -> UiError.MODEL
    is PhotoReadException -> e.error
    else -> UiError.PHOTO_FAILED
}

/**
 * @param featuredPool pasangan (id resep, kunci foto) untuk resep yang punya foto; dipakai "Coba masak ini".
 */
class PantryViewModel(private val detector: IngredientDetector, private val repository: RecipeRepository,
    private val featuredPool: () -> List<Pair<Long,String>> = { emptyList() }, private val random: kotlin.random.Random = kotlin.random.Random.Default): ViewModel() {
    private val mutable=MutableStateFlow(PantryState())
    val state=mutable.asStateFlow()
    private val homeRecipes=MutableStateFlow<List<Recipe>>(emptyList())
    val featured=homeRecipes.asStateFlow()
    private val browseMutable=MutableStateFlow(BrowseState())
    val browse=browseMutable.asStateFlow()
    /** Tetap tampil di beranda walau state direset, karena masalah model tidak hilang sendiri. */
    private val modelProblem=MutableStateFlow(false)
    val modelError=modelProblem.asStateFlow()
    private val readyFlow=MutableStateFlow(false)
    /** true setelah basis data, resep pilihan, dan model selesai disiapkan (dipakai layar pembuka). */
    val ready: StateFlow<Boolean> = readyFlow.asStateFlow()

    init {
        viewModelScope.launch {
            val warm=async { try { detector.warmUp() } catch(e: CancellationException) { throw e } catch(e: Exception) { modelProblem.value=true } }
            val featuredJob=async { loadFeatured() }
            val all=async { try { browseMutable.update { it.copy(recipes=repository.browse()) } }
                catch(e: CancellationException) { throw e } catch(e: Exception) { browseMutable.update { it.copy(recipes=emptyList(),error=UiError.RECIPE_FAILED) } } }
            featuredJob.await(); all.await(); warm.await()
            readyFlow.value=true
        }
    }

    /** "Coba masak ini": dua resep acak yang punya foto, dengan foto hidangan yang berbeda. */
    private suspend fun loadFeatured() {
        try {
            val picks=withContext(Dispatchers.Default) {
                featuredPool().groupBy { it.second }.values.map { it.random(random).first }.shuffled(random)
            }
            val chosen=ArrayList<Recipe>()
            for(id in picks) { repository.getRecipe(id)?.let { chosen+=it }; if(chosen.size==2) break }
            homeRecipes.value=chosen
        } catch(e: CancellationException) { throw e } catch(e: Exception) { homeRecipes.value=emptyList() }
    }

    private var currentJob: Job?=null
    private var generation=0

    /** Foto baru selalu memulai daftar bahan dari nol: bahan dari foto sebelumnya tidak dibawa. */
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
                if(e is ModelLoadException) modelProblem.value=true
                if(request==generation) mutable.update { it.copy(busy=false,error=errorFor(e)) }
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
            catch(e: Exception) { if(request==generation) mutable.update { it.copy(busy=false,error=UiError.RECIPE_FAILED) } }
        }
    }
    /** Detail resep dalam mode cari dari bahan (menampilkan ketersediaan bahan). */
    fun openRecipe(id: Long) {
        val request=++generation
        mutable.update { it.copy(detail=null,busy=true,error=null) }
        currentJob?.cancel()
        currentJob=viewModelScope.launch {
            try { val recipe=repository.getRecipe(id); if(request==generation) mutable.update { it.copy(detail=recipe,busy=false,
                error=if(recipe==null) UiError.RECIPE_NOT_FOUND else null) } }
            catch(e: CancellationException) { throw e }
            catch(e: Exception) { if(request==generation) mutable.update { it.copy(busy=false,error=UiError.RECIPE_FAILED) } }
        }
    }
    private var browseJob: Job?=null
    /** Detail resep dalam mode jelajah: tidak membaca atau mengubah bahan pilihan. */
    fun openBrowseRecipe(id: Long) {
        browseJob?.cancel()
        browseMutable.update { it.copy(detail=null,busy=true,error=null) }
        browseJob=viewModelScope.launch {
            try { val recipe=repository.getRecipe(id)
                browseMutable.update { it.copy(detail=recipe,busy=false,error=if(recipe==null) UiError.RECIPE_NOT_FOUND else null) } }
            catch(e: CancellationException) { throw e }
            catch(e: Exception) { browseMutable.update { it.copy(busy=false,error=UiError.RECIPE_FAILED) } }
        }
    }
    fun error(error: UiError) { mutable.update { it.copy(error=error) } }
    fun clearError() { mutable.update { it.copy(error=null) } }
    /** Mengosongkan foto, bahan pilihan, dan hasil rekomendasi. */
    fun reset() { generation++; currentJob?.cancel(); mutable.value=PantryState() }
}
