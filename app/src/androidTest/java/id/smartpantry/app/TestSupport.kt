package id.smartpantry.app

import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.rules.ExternalResource

/** Mengembalikan pengaturan ke bawaan (Bahasa Indonesia, tema sistem) sebelum Activity diluncurkan. */
class DefaultSettingsRule : ExternalResource() {
    override fun before() {
        InstrumentationRegistry.getInstrumentation().targetContext
            .getSharedPreferences("smartpantry_settings", 0).edit().clear().commit()
    }
}

/** Menunggu layar pembuka selesai dan beranda tampil. */
fun AndroidComposeTestRule<*, *>.waitForHome() {
    waitUntil(30000) { onAllNodes(hasTestTag("cameraButton")).fetchSemanticsNodes().isNotEmpty() }
}
