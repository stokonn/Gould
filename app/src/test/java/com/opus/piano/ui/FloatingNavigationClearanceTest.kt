package com.opus.piano.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class FloatingNavigationClearanceTest {
    private fun source(path: String): String {
        val file = listOf(File(path), File("app/$path")).first { it.isFile }
        return file.readText()
    }

    @Test fun studioScrollableContentAvoidsDoubleFloatingNavigationClearance() {
        val practice = source("src/main/java/com/opus/piano/ui/PracticeScreen.kt")
        val column = practice.substringAfter("verticalScroll(rememberScrollState())").substringBefore("{")
        assertTrue(
            "Studio content must keep its end padding",
            column.contains(".padding(20.dp)"),
        )
        assertFalse(
            "Studio content must not reserve clearance twice now the action bar clears the panel",
            column.contains("padding(bottom = clearance)"),
        )
        assertTrue(
            "Studio must read the shared LocalFloatingNavigationClearance",
            practice.contains("val clearance = LocalFloatingNavigationClearance.current"),
        )
    }

    @Test fun studioActionButtonsReserveClearanceAndKeepTheirActions() {
        val practice = source("src/main/java/com/opus/piano/ui/PracticeScreen.kt")
        val bottomBar = practice.substringAfter("Scaffold(bottomBar={").substringBefore("}) { padding ->")
        assertTrue(
            "Studio action buttons must reserve the floating-navigation clearance",
            bottomBar.contains(".padding(bottom = clearance)"),
        )
        for (key in listOf("msg_start_practice_ae1b", "msg_record_audio", "msg_finish_review_04ae")) {
            assertTrue("Studio action button $key must remain in the action bar", bottomBar.contains(key))
        }
        assertTrue("Continue/Start action must keep pausing and starting", bottomBar.contains("model.practice.command { pause() }"))
        assertTrue("Record action must still open recording consent", bottomBar.contains("recordConsent = true"))
        assertTrue("Evaluate/Finish action must still finish the session", bottomBar.contains("model.finish()"))
        val bar = source("src/main/java/com/opus/piano/ui/FloatingNavigationBar.kt")
        assertTrue("Clearance must follow label visibility", bar.contains("val labelHeight = if (labelsVisible)"))
        assertTrue("Clearance must include the system navigation-bar inset", bar.contains("WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()"))
    }

    @Test fun clearanceIsSharedWithExistingTabsAndZeroForLegacyBar() {
        val bar = source("src/main/java/com/opus/piano/ui/FloatingNavigationBar.kt")
        assertTrue(bar.contains("internal val LocalFloatingNavigationClearance = staticCompositionLocalOf { 0.dp }"))
        val app = source("src/main/java/com/opus/piano/ui/OpusApp.kt")
        assertTrue(app.contains("val navigationClearance = if (navigationPreferences.floatingEnabled) floatingNavigationClearance(navigationPreferences.labelsVisible) else 0.dp"))
        assertTrue(app.contains("LocalFloatingNavigationClearance provides navigationClearance"))
        listOf(
            "RepertoireScreen.kt" to "bottom=16.dp+clearance",
            "BadgesScreens.kt" to "bottom = 20.dp + clearance",
            "SettingsScreen.kt" to "bottom = 20.dp + clearance",
            "AppearanceScreen.kt" to "padding(bottom = clearance)",
            "ActivityCosmetics.kt" to "padding(bottom = clearance)",
        ).forEach { (name, expected) ->
            val text = source("src/main/java/com/opus/piano/ui/$name")
            assertTrue("$name should keep its existing clearance usage", text.contains(expected))
        }
    }
}
