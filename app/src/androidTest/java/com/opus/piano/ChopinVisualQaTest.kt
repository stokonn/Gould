package com.opus.piano

import android.graphics.Bitmap
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.opus.piano.preferences.Appearance
import com.opus.piano.ui.CatalogueWorkScreen
import com.opus.piano.ui.DiscoverDetailScreen
import com.opus.piano.ui.OpusTheme
import com.opus.piano.ui.ProfileViewModel
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Captures the real shared composer profile for Bach and Chopin across every accent/mode and a
 * phone/wide viewport. Files are written to the app's external files directory and pulled into
 * `build/reports/gould-0.18-qa/` after the run; this is evidence, not an acceptance substitute.
 */
@RunWith(AndroidJUnit4::class)
class ChopinVisualQaTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private val bach = "24f1766e-9635-4d58-a4d4-9413f9f98a4c"
    private val chopin = "09ff1fe8-d61c-4b98-bb82-18487c74d7b7"

    private fun output(name: String) {
        val directory = File(compose.activity.getExternalFilesDir(null), "gould-0.18-qa").apply { mkdirs() }
        compose.waitForIdle()
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        File(directory, name).outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun captureSharedProfileAcrossThemesAndWidths() {
        val profile = ProfileViewModel(compose.activity.application, SavedStateHandle())
        var composer by mutableStateOf(chopin)
        var theme by mutableStateOf("Light")
        var accent by mutableStateOf("Gold")
        var wide by mutableStateOf(false)
        var work by mutableStateOf<String?>(null)
        compose.activity.runOnUiThread {
            compose.activity.setContent {
                OpusTheme(theme = theme, appearance = Appearance(accent = accent)) {
                    if (work != null) {
                        Box(Modifier.fillMaxSize()) { CatalogueWorkScreen(work!!, back = {}) }
                    } else {
                        Box(if (wide) Modifier.width(840.dp).height(1200.dp) else Modifier.fillMaxSize()) {
                            DiscoverDetailScreen(composer, {}, {}, {}, profile = profile)
                        }
                    }
                }
            }
        }
        compose.waitUntil(timeoutMillis = 15_000) { compose.onAllNodesWithText("Frédéric Chopin").fetchSemanticsNodes().isNotEmpty() }

        for (mode in listOf("Light", "Dark")) {
            for (family in listOf("Gold", "Olive", "Rose", "Slate")) {
                compose.runOnUiThread { theme = mode; accent = family }
                compose.waitForIdle()
                output("chopin-$mode-$family-top.png")
                if (mode == "Dark" && family == "Gold") {
                    compose.onRoot().performTouchInput { swipeUp() }
                    output("chopin-$mode-$family-scrolled.png")
                    compose.onRoot().performTouchInput { swipeUp() }
                    output("chopin-$mode-$family-works.png")
                }
            }
        }

        compose.runOnUiThread { composer = bach; theme = "Light"; accent = "Gold" }
        compose.waitUntil(timeoutMillis = 15_000) { compose.onAllNodesWithText("Johann Sebastian Bach").fetchSemanticsNodes().isNotEmpty() }
        output("bach-Light-Gold-top.png")
        compose.onRoot().performTouchInput { swipeUp() }
        output("bach-Light-Gold-scrolled.png")
        compose.runOnUiThread { theme = "Dark" }
        compose.waitForIdle()
        output("bach-Dark-Gold-top.png")

        compose.runOnUiThread { composer = chopin; theme = "Light"; accent = "Gold"; wide = true }
        compose.waitUntil(timeoutMillis = 15_000) { compose.onAllNodesWithText("Frédéric Chopin").fetchSemanticsNodes().isNotEmpty() }
        output("chopin-Light-Gold-wide.png")
        compose.runOnUiThread { composer = bach }
        compose.waitUntil(timeoutMillis = 15_000) { compose.onAllNodesWithText("Johann Sebastian Bach").fetchSemanticsNodes().isNotEmpty() }
        output("bach-Light-Gold-wide.png")

        compose.runOnUiThread { wide = false; work = "chopin-etudes-op-10" }
        compose.waitUntil(timeoutMillis = 15_000) {
            compose.onAllNodesWithText("Études, Op. 10").fetchSemanticsNodes().isNotEmpty()
        }
        output("chopin-work-etudes-op-10.png")
        compose.runOnUiThread { work = "chopin-mazurka-b-4" }
        compose.waitUntil(timeoutMillis = 15_000) {
            compose.onAllNodesWithText("Mazurka in D major").fetchSemanticsNodes().isNotEmpty()
        }
        output("chopin-work-mazurka-b-4-placeholder.png")
        compose.runOnUiThread { work = "bach-bwv-988" }
        compose.waitUntil(timeoutMillis = 15_000) {
            compose.onAllNodesWithText("Goldberg Variations").fetchSemanticsNodes().isNotEmpty()
        }
        output("bach-work-goldberg.png")
    }
}
