package com.opus.piano.ui

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class FloatingNavigationClearanceTest {
    private fun source(path: String): String {
        val file = listOf(File(path), File("app/$path")).first { it.isFile }
        return file.readText()
    }

    @Test fun studioScrollableContentReservesFloatingNavigationClearance() {
        val practice = source("src/main/java/com/opus/piano/ui/PracticeScreen.kt")
        val column = practice.substringAfter("verticalScroll(rememberScrollState())").substringBefore("{")
        assertTrue(
            "Studio content must reserve the shared floating-navigation clearance below its 20dp padding",
            column.contains(".padding(20.dp).padding(bottom = clearance)"),
        )
        assertTrue(
            "Studio must read the shared LocalFloatingNavigationClearance",
            practice.contains("val clearance = LocalFloatingNavigationClearance.current"),
        )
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
