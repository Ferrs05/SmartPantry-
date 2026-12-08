package id.smartpantry.app

import android.graphics.Bitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import id.smartpantry.app.presentation.UiError
import id.smartpantry.app.presentation.UiStrings
import id.smartpantry.app.presentation.AppLanguage
import id.smartpantry.app.presentation.PantryViewModel
import id.smartpantry.app.presentation.PhotoSource
import id.smartpantry.domain.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Tabel 2.3: setiap kondisi gagal memunculkan pesan yang sesuai tanpa aplikasi tertutup paksa. */
@RunWith(AndroidJUnit4::class)
class FailureMessagesTest {
    private val noRecipes=object: RecipeRepository {
        override suspend fun findCandidates(ingredientIds: Set<Int>)=emptyList<Recipe>()
        override suspend fun getRecipe(id: Long): Recipe?=null
        override suspend fun count()=0
    }
    private fun detector(result: () -> DetectionResult)=object: IngredientDetector {
        override suspend fun detect(image: RgbImage)=result()
        override fun close() {}
    }
    private fun photo()=Bitmap.createBitmap(64,48,Bitmap.Config.ARGB_8888)

    private fun settle(vm: PantryViewModel)=runBlocking { withTimeout(10000) { vm.state.first { !it.busy } } }
    private fun <T> onMain(block: () -> T): T=runBlocking { withContext(Dispatchers.Main) { block() } }

    @Test fun noIngredientFoundOffersRetakeOrManual() {
        val vm=onMain { PantryViewModel(detector { DetectionResult(emptyList(),1) },noRecipes) }
        onMain { vm.processPhoto(PhotoSource.CAMERA) { photo() } }
        val state=settle(vm)
        assertTrue(state.noDetection)
        assertNull(state.error)
        assertEquals(PhotoSource.CAMERA,state.source)
    }
    @Test fun modelLoadFailureShowsReinstallMessage() {
        val vm=onMain { PantryViewModel(detector { throw ModelLoadException(IllegalStateException("rusak")) },noRecipes) }
        onMain { vm.processPhoto(PhotoSource.GALLERY) { photo() } }
        assertEquals(UiError.MODEL,settle(vm).error)
        assertTrue(vm.modelError.value)
    }
    @Test fun unsupportedFormatShowsJpegPngMessage() {
        val vm=onMain { PantryViewModel(detector { DetectionResult(emptyList(),1) },noRecipes) }
        onMain { vm.processPhoto(PhotoSource.GALLERY) { throw UnsupportedPhotoFormatException() } }
        val error=settle(vm).error
        assertEquals(UiError.FORMAT,error)
        assertEquals("Format foto belum didukung, gunakan JPEG atau PNG",UiStrings(AppLanguage.ID).message(error!!))
    }
    @Test fun noMatchingRecipeLeavesEmptyList() {
        val vm=onMain { PantryViewModel(detector { DetectionResult(emptyList(),1) },noRecipes) }
        onMain { vm.toggleIngredient(7); vm.findRecipes() }
        val state=settle(vm)
        assertTrue(state.matches.isEmpty())
        assertNull(state.error)
    }
    /** Skenario poin 9: scan ayam lalu scan telur, daftar bahan hanya berisi telur. */
    @Test fun newScanReplacesPreviousIngredients() {
        var detected=0
        val vm=onMain { PantryViewModel(detector { DetectionResult(listOf(Detection(detected,.9f,Box(1f,1f,20f,20f))),1) },noRecipes) }
        detected=0; onMain { vm.processPhoto(PhotoSource.CAMERA) { photo() } }
        assertEquals(setOf(0),settle(vm).selected)
        onMain { vm.findRecipes() }; settle(vm)
        detected=5; onMain { vm.processPhoto(PhotoSource.CAMERA) { photo() } }
        assertEquals(setOf(5),settle(vm).selected)
    }
    /** "Tambah dari foto lain": bahan dari foto sebelumnya tetap ada, bahan foto baru ditambahkan. */
    @Test fun appendedPhotoKeepsPreviousIngredients() {
        var detected=0
        val vm=onMain { PantryViewModel(detector { DetectionResult(listOf(Detection(detected,.9f,Box(1f,1f,20f,20f))),1) },noRecipes) }
        onMain { vm.processPhoto(PhotoSource.CAMERA) { photo() } }
        assertEquals(setOf(0),settle(vm).selected)
        detected=5; onMain { vm.processPhoto(PhotoSource.GALLERY,append=true) { photo() } }
        assertEquals(setOf(0,5),settle(vm).selected)
    }
    /** Pindai detail menambah bahan baru tanpa menghapus bahan yang sudah dipilih, dan hanya sekali per foto. */
    @Test fun detailScanAddsIngredientsWithoutDroppingChoices() {
        val tomato=Detection(4,.9f,Box(1f,1f,20f,20f))
        val vm=onMain { PantryViewModel(object: IngredientDetector {
            override suspend fun detect(image: RgbImage)=DetectionResult(listOf(tomato),1)
            override suspend fun detectDetailed(image: RgbImage)=DetectionResult(listOf(tomato,Detection(2,.4f,Box(30f,30f,40f,40f))),5)
            override fun close() {}
        },noRecipes) }
        onMain { vm.processPhoto(PhotoSource.GALLERY) { photo() } }
        assertEquals(setOf(4),settle(vm).selected)
        onMain { vm.toggleIngredient(7) }
        onMain { vm.scanDetail() }
        val state=settle(vm)
        assertEquals(setOf(2,4,7),state.selected)
        assertEquals(2,state.detections.size)
        assertTrue(state.detailScanned)
    }
    /** Menjelajah koleksi tidak boleh mengubah bahan pilihan. */
    @Test fun browsingDoesNotTouchSelectedIngredients() {
        val vm=onMain { PantryViewModel(detector { DetectionResult(emptyList(),1) },noRecipes) }
        onMain { vm.openBrowseRecipe(1L) }
        runBlocking { withTimeout(10000) { vm.browse.first { !it.busy } } }
        assertTrue(vm.state.value.selected.isEmpty())
    }
}
