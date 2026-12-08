package id.smartpantry.app

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test
import java.io.FileInputStream

class CameraFlowTest {
    val compose=createAndroidComposeRule<MainActivity>()
    @get:Rule val rules: org.junit.rules.RuleChain=org.junit.rules.RuleChain.outerRule(DefaultSettingsRule()).around(compose)
    private fun grantCamera() {
        val instrumentation=InstrumentationRegistry.getInstrumentation()
        instrumentation.uiAutomation.executeShellCommand("pm grant ${instrumentation.targetContext.packageName} android.permission.CAMERA")
            .use { fd -> FileInputStream(fd.fileDescriptor).use { it.readBytes() } }
    }
    private fun capture() {
        compose.waitUntil(30000) {
            compose.onAllNodes(hasText("Ambil foto")).fetchSemanticsNodes().any {
                it.config.getOrNull(SemanticsProperties.Disabled)==null
            }
        }
        compose.onNodeWithText("Ambil foto").performClick()
        waitForResult()
    }
    private fun waitForResult(timeout: Long=60000) {
        compose.waitUntil(timeout) {
            compose.onAllNodes(hasTestTag("scanComplete")).fetchSemanticsNodes().isNotEmpty()
        }
    }
    @Test fun emulatorCameraCaptureReachesDetectionResults() {
        grantCamera()
        compose.waitForHome()
        compose.onNodeWithTag("cameraButton").performClick()
        capture()
        compose.onNodeWithText("Bahan kamu").assertIsDisplayed()
        compose.onAllNodes(hasTestTag("errorMessage")).assertCountEquals(0)
    }
    /** Pindai detail dan "Tambah dari foto lain" berjalan dengan model dan kamera emulator yang sebenarnya. */
    @Test fun detailScanAndAddFromAnotherPhotoKeepIngredients() {
        grantCamera()
        compose.waitForHome()
        compose.onNodeWithTag("cameraButton").performClick()
        capture()
        compose.onNodeWithTag("scanDetail").performScrollTo().performClick()
        compose.waitUntil(120000) {
            compose.onAllNodes(hasTestTag("scanDetail")).fetchSemanticsNodes().isEmpty() &&
                compose.onAllNodes(hasTestTag("scanComplete")).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onAllNodes(hasTestTag("errorMessage")).assertCountEquals(0)
        // Pilih Ayam secara manual (lewat lembar bahan), lalu tambah foto kedua dari kamera.
        val addButton=if(compose.onAllNodes(hasTestTag("addManual")).fetchSemanticsNodes().isNotEmpty()) "addManual" else "addIngredients"
        compose.onNodeWithTag(addButton).performScrollTo().performClick()
        compose.onNodeWithTag("ingredient-0").performClick()
        compose.onNodeWithText("Selesai").performClick()
        compose.onNodeWithTag("addFromPhoto").performScrollTo().performClick()
        compose.onNodeWithTag("addFromCamera").performClick()
        capture()
        // Bahan dari foto sebelumnya tetap ada, dan layar pindai detail muncul lagi untuk foto baru.
        compose.onAllNodes(hasText("Ayam")).onFirst().assertExists()
        compose.onNodeWithTag("scanDetail").assertExists()
        compose.onAllNodes(hasTestTag("errorMessage")).assertCountEquals(0)
    }
}
