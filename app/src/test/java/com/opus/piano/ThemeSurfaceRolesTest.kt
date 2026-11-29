package com.opus.piano

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.opus.piano.preferences.Appearance
import com.opus.piano.ui.adminColors
import com.opus.piano.ui.journalColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Material 3 menus, dialogs, dropdowns and bottom sheets paint `surfaceContainer` /
 * `surfaceContainerHigh`, not `surface`. An unset role falls back to the Material 3 baseline
 * violet containers (#211F26 / #2B2930 in dark, #F3EDF7 / #ECE6F0 in light), which produced the
 * purple dialogs and selectors. These tests pin every adaptive role to the app palette.
 */
class ThemeSurfaceRolesTest {
    private val baselineDarkContainer = Color(0xFF211F26)
    private val baselineDarkHigh = Color(0xFF2B2930)
    private val baselineLightContainer = Color(0xFFF3EDF7)
    private val baselineLightHigh = Color(0xFFECE6F0)

    private fun ColorScheme.containers() = listOf(
        surfaceDim, surfaceBright, surfaceContainerLowest, surfaceContainerLow,
        surfaceContainer, surfaceContainerHigh, surfaceContainerHighest
    )

    @Test fun material3BaselineLeavesTheseRolesPurple() {
        // Evidence for the root cause: the unset roles are exactly the colours in the screenshots.
        assertEquals(baselineDarkContainer, darkColorScheme().surfaceContainer)
        assertEquals(baselineDarkHigh, darkColorScheme().surfaceContainerHigh)
    }

    @Test fun darkThemeProvidesTheFullContainerHierarchy() {
        val scheme = journalColors(dark = true, appearance = Appearance())
        assertEquals(Color(0xFF171B1C), scheme.surfaceContainer)
        assertEquals(Color(0xFF1E2223), scheme.surfaceContainerHigh)
        assertEquals(Color(0xFF262A2B), scheme.surfaceContainerHighest)
        assertEquals(Color(0xFF111415), scheme.surfaceContainerLow)
        assertEquals(Color(0xFF0E1011), scheme.surfaceContainerLowest)
        assertEquals(Color(0xFF0B0D0E), scheme.surfaceDim)
        assertEquals(Color(0xFF2E3334), scheme.surfaceBright)
        assertNotEquals(baselineDarkContainer, scheme.surfaceContainer)
        assertNotEquals(baselineDarkHigh, scheme.surfaceContainerHigh)
    }

    @Test fun lightThemeProvidesTheFullContainerHierarchy() {
        val scheme = journalColors(dark = false, appearance = Appearance())
        assertEquals(Color(0xFFF6F1E9), scheme.surfaceContainer)
        assertEquals(Color(0xFFF0EAE0), scheme.surfaceContainerHigh)
        assertEquals(Color(0xFFEAE3D8), scheme.surfaceContainerHighest)
        assertEquals(Color(0xFFFBF7F2), scheme.surfaceContainerLow)
        assertEquals(Color(0xFFFFFFFF), scheme.surfaceContainerLowest)
        assertEquals(Color(0xFFE9E3D9), scheme.surfaceDim)
        assertEquals(Color(0xFFFFFDF9), scheme.surfaceBright)
        assertNotEquals(baselineLightContainer, scheme.surfaceContainer)
        assertNotEquals(baselineLightHigh, scheme.surfaceContainerHigh)
    }

    @Test fun everyContainerRoleIsPopulatedInBothThemes() {
        listOf(true, false).forEach { dark ->
            val scheme = journalColors(dark, Appearance())
            scheme.containers().forEach { role ->
                assertNotEquals("unset role in dark=$dark", Color.Unspecified, role)
                assertNotEquals(Color.Transparent, role)
            }
            assertEquals("roles must stay distinct in dark=$dark", 7, scheme.containers().distinct().size)
        }
    }

    @Test fun containerHierarchyKeepsItsIntendedOrder() {
        val dark = journalColors(dark = true, appearance = Appearance())
        val darkOrder = listOf(
            dark.surfaceDim, dark.surfaceContainerLowest, dark.surfaceContainerLow,
            dark.surfaceContainer, dark.surfaceContainerHigh, dark.surfaceContainerHighest, dark.surfaceBright
        )
        assertEquals(darkOrder.sortedBy { it.luminance() }, darkOrder)

        // Ivory: the dim surface is darkest and safety/elevation levels brighten towards white cards.
        val light = journalColors(dark = false, appearance = Appearance())
        assertTrue(light.surfaceDim.luminance() < light.surfaceContainerHighest.luminance())
        assertTrue(light.surfaceContainerHighest.luminance() < light.surfaceContainerHigh.luminance())
        assertTrue(light.surfaceContainerHigh.luminance() < light.surfaceContainer.luminance())
        assertTrue(light.surfaceContainer.luminance() < light.surfaceContainerLow.luminance())
        assertTrue(light.surfaceContainerLow.luminance() < light.surfaceContainerLowest.luminance())
        assertTrue(light.surfaceContainerHighest.luminance() < light.surfaceBright.luminance())
        // Elevation rises towards the card surface in light theme, not away from it.
        assertTrue(light.surfaceContainerLow.luminance() > light.surfaceDim.luminance())
    }

    @Test fun containersFollowTheSelectedAccent() {
        val gold = journalColors(dark = true, appearance = Appearance())
        val olive = journalColors(dark = true, appearance = Appearance(accent = "Olive"))
        assertNotEquals(gold.primary, olive.primary)
        // Accent changes the action colours only; containers keep the Nocturne surface family.
        assertEquals(gold.surfaceContainer, olive.surfaceContainer)
        assertEquals(gold.surfaceContainerHigh, olive.surfaceContainerHigh)
        assertNotEquals(gold.primary, olive.surfaceContainer)
    }

    @Test fun openCardsModeLiftsTheBaseSurfaceButNotTheContainers() {
        val soft = journalColors(dark = true, appearance = Appearance())
        val open = journalColors(dark = true, appearance = Appearance(cards = "Open"))
        assertEquals(open.background, open.surface)
        assertEquals(soft.surfaceContainer, open.surfaceContainer)
    }

    @Test fun adminThemeProvidesItsOwnNeutralContainers() {
        val scheme = adminColors()
        assertEquals(Color(0xFF1B1B1B), scheme.surfaceContainer)
        assertEquals(Color(0xFF242424), scheme.surfaceContainerHigh)
        assertEquals(Color(0xFF2E2E2E), scheme.surfaceContainerHighest)
        assertEquals(Color(0xFF111111), scheme.surfaceContainerLow)
        assertEquals(Color(0xFF0A0A0A), scheme.surfaceContainerLowest)
        assertEquals(Color(0xFF050505), scheme.surfaceDim)
        assertEquals(Color(0xFF383838), scheme.surfaceBright)
        assertNotEquals(baselineDarkContainer, scheme.surfaceContainer)
        assertNotEquals(baselineDarkHigh, scheme.surfaceContainerHigh)
        assertEquals(7, scheme.containers().distinct().size)
        assertEquals(
            scheme.containers().sortedBy { it.luminance() },
            listOf(
                scheme.surfaceDim, scheme.surfaceContainerLowest, scheme.surfaceContainerLow,
                scheme.surfaceContainer, scheme.surfaceContainerHigh, scheme.surfaceContainerHighest, scheme.surfaceBright
            )
        )
    }
}
