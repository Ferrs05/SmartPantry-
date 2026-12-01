package id.smartpantry.app

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import android.graphics.Bitmap
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.Assert.assertTrue

class UiFlowTest {
    val compose=createAndroidComposeRule<MainActivity>()
    @get:Rule val rules: org.junit.rules.RuleChain=org.junit.rules.RuleChain.outerRule(DefaultSettingsRule()).around(compose)
    private fun screenshot(name: String) {
        compose.waitForIdle()
        val instrument=InstrumentationRegistry.getInstrumentation()
        instrument.waitForIdleSync()
        Thread.sleep(1500) // Allow emulator compositor to present the frame before taking evidence.
        val bitmap=instrument.uiAutomation.takeScreenshot()
        File(instrument.targetContext.getExternalFilesDir(null),"$name.png").outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG,100,it)
        }
        bitmap.recycle()
    }
    @Test fun manualIngredientsEnableRecipeSearch() {
        compose.waitForHome()
        screenshot("real-photo-home")
        compose.onNodeWithTag("manualButton").performScrollTo().performClick()
        compose.onNodeWithTag("searchRecipes").assertIsNotEnabled()
        compose.onNodeWithTag("addIngredients").performScrollTo().performClick()
        compose.onNodeWithTag("ingredient-0").performClick()
        compose.onNodeWithText("Selesai").performClick()
        compose.onNodeWithTag("searchRecipes").assertIsEnabled().performClick()
        compose.waitUntil(30000) {
            compose.onAllNodes(hasText("bahan tersedia",substring=true)).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Pilihan resep").assertIsDisplayed()
        screenshot("real-photo-recipes")
        compose.onNodeWithTag("category-Ikan").performClick()
        compose.onNodeWithTag("recipeFilters").performClick()
        compose.onNodeWithTag("completeFilter").performClick()
        screenshot("real-photo-filter")
        compose.onNodeWithText("Tampilkan resep").performClick()
        compose.onNode(hasSetTextAction()).performTextInput("zzzz-no-recipe")
        compose.onNodeWithText(id.smartpantry.app.presentation.UiStrings(id.smartpantry.app.presentation.AppLanguage.ID).noRecipe).performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("recipeFilters").performScrollTo().performClick()
        compose.onNodeWithText("Hapus filter").performClick()
        compose.onAllNodes(hasText("bahan tersedia",substring=true)).onFirst().performClick()
        compose.waitUntil(10000) { compose.onAllNodes(hasTestTag("detailReady")).fetchSemanticsNodes().isNotEmpty() }
        screenshot("real-photo-detail")
        // KF-06: bahan dipilih (Ayam) bertanda tersedia; bumbu di luar 18 kelas bertanda "cek sendiri".
        assertTrue(compose.onAllNodes(hasTestTag("status-available"),useUnmergedTree=true).fetchSemanticsNodes().isNotEmpty())
        compose.onNodeWithTag("detailList").performScrollToNode(hasTestTag("checkYourself"))
        compose.onNodeWithTag("detailList").performScrollToIndex(3)
        compose.onNodeWithText("Bahan lengkap").performScrollTo().assertIsDisplayed()
    }
}
