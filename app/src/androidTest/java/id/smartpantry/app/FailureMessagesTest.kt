package id.smartpantry.app

import android.graphics.Bitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import id.smartpantry.app.presentation.Messages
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
        assertEquals(Messages.MODEL,settle(vm).error)
        assertEquals(Messages.MODEL,vm.modelError.value)
    }
    @Test fun unsupportedFormatShowsJpegPngMessage() {
        val vm=onMain { PantryViewModel(detector { DetectionResult(emptyList(),1) },noRecipes) }
        onMain { vm.processPhoto(PhotoSource.GALLERY) { throw UnsupportedPhotoFormatException() } }
        assertEquals("Format foto belum didukung, gunakan JPEG atau PNG",settle(vm).error)
    }
    @Test fun noMatchingRecipeLeavesEmptyList() {
        val vm=onMain { PantryViewModel(detector { DetectionResult(emptyList(),1) },noRecipes) }
        onMain { vm.toggleIngredient(7); vm.findRecipes() }
        val state=settle(vm)
        assertTrue(state.matches.isEmpty())
        assertNull(state.error)
    }
}
