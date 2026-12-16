package com.opus.piano

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.opus.piano.preferences.Appearance
import com.opus.piano.preferences.AppearanceRules
import com.opus.piano.ui.ThemeCatalog
import com.opus.piano.ui.adminColors
import com.opus.piano.ui.journalColors
import com.opus.piano.ui.themePalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Material 3 menus, dialogs, dropdowns and bottom sheets paint `surfaceContainer` /
 * `surfaceContainerHigh`, not `surface`. Every selectable theme now owns its own full container
 * hierarchy, so dialogs follow the selected room instead of the old shared neutral ramp or the
 * Material 3 baseline violet.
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
        assertEquals(baselineDarkContainer, darkColorScheme().surfaceContainer)
        assertEquals(baselineDarkHigh, darkColorScheme().surfaceContainerHigh)
    }

    @Test fun darkThemesProvideTheFullContainerHierarchy() {
        listOf(true).forEach { dark ->
            AppearanceRules.accents.forEach { accent ->
                val scheme = journalColors(dark = dark, appearance = Appearance(accent = accent))
                val palette = themePalette(dark, accent)
                assertEquals(palette.surfaceDim, scheme.surfaceDim)
                assertEquals(palette.surfaceBright, scheme.surfaceBright)
                assertEquals(palette.surfaceContainerLowest, scheme.surfaceContainerLowest)
                assertEquals(palette.surfaceContainerLow, scheme.surfaceContainerLow)
                assertEquals(palette.surfaceContainer, scheme.surfaceContainer)
                assertEquals(palette.surfaceContainerHigh, scheme.surfaceContainerHigh)
                assertEquals(palette.surfaceContainerHighest, scheme.surfaceContainerHighest)
                assertNotEquals(baselineDarkContainer, scheme.surfaceContainer)
                assertNotEquals(baselineDarkHigh, scheme.surfaceContainerHigh)
                assertEquals("$accent dark containers stay distinct", 7, scheme.containers().distinct().size)
                val order = listOf(
                    scheme.surfaceDim, scheme.surfaceContainerLowest, scheme.surfaceContainerLow,
                    scheme.surfaceContainer, scheme.surfaceContainerHigh, scheme.surfaceContainerHighest, scheme.surfaceBright
                )
                assertEquals("$accent dark elevation order", order.sortedBy { it.luminance() }, order)
                assertTrue(order.zipWithNext().all { (a, b) -> a != b })
            }
        }
    }

    @Test fun lightThemesProvideTheFullContainerHierarchy() {
        listOf(false).forEach { dark ->
            AppearanceRules.accents.forEach { accent ->
                val scheme = journalColors(dark = dark, appearance = Appearance(accent = accent))
                val palette = themePalette(dark, accent)
                assertEquals(palette.surfaceDim, scheme.surfaceDim)
                assertEquals(palette.surfaceBright, scheme.surfaceBright)
                assertEquals(palette.surfaceContainerLowest, scheme.surfaceContainerLowest)
                assertEquals(palette.surfaceContainerLow, scheme.surfaceContainerLow)
                assertEquals(palette.surfaceContainer, scheme.surfaceContainer)
                assertEquals(palette.surfaceContainerHigh, scheme.surfaceContainerHigh)
                assertEquals(palette.surfaceContainerHighest, scheme.surfaceContainerHighest)
                assertNotEquals(baselineLightContainer, scheme.surfaceContainer)
                assertNotEquals(baselineLightHigh, scheme.surfaceContainerHigh)
                assertEquals("$accent light containers stay distinct", 7, scheme.containers().distinct().size)
                assertTrue(scheme.surfaceDim.luminance() < scheme.surfaceContainerHighest.luminance())
                assertTrue(scheme.surfaceContainerHighest.luminance() < scheme.surfaceContainerHigh.luminance())
                assertTrue(scheme.surfaceContainerHigh.luminance() < scheme.surfaceContainer.luminance())
                assertTrue(scheme.surfaceContainer.luminance() < scheme.surfaceContainerLow.luminance())
                assertTrue(scheme.surfaceContainerLow.luminance() < scheme.surfaceContainerLowest.luminance())
                assertTrue(scheme.surfaceContainerHighest.luminance() < scheme.surfaceBright.luminance())
                assertTrue(scheme.surfaceContainerLow.luminance() > scheme.surfaceDim.luminance())
            }
        }
    }

    @Test fun everyContainerRoleIsPopulatedInEveryTheme() {
        listOf(true, false).forEach { dark ->
            AppearanceRules.accents.forEach { accent ->
                val scheme = journalColors(dark, Appearance(accent = accent))
                scheme.containers().forEach { role ->
                    assertNotEquals("unset role in $accent dark=$dark", Color.Unspecified, role)
                    assertNotEquals(Color.Transparent, role)
                }
                assertEquals("$accent dark=$dark", 7, scheme.containers().distinct().size)
            }
        }
    }

    @Test fun containersAndBackgroundsFollowTheSelectedTheme() {
        val darkBackgrounds = AppearanceRules.accents.map { journalColors(true, Appearance(accent = it)).background }
        val lightBackgrounds = AppearanceRules.accents.map { journalColors(false, Appearance(accent = it)).background }
        assertEquals(AppearanceRules.accents.size, darkBackgrounds.distinct().size)
        assertEquals(AppearanceRules.accents.size, lightBackgrounds.distinct().size)
        val darkContainers = AppearanceRules.accents.map { journalColors(true, Appearance(accent = it)).surfaceContainer }
        val lightContainers = AppearanceRules.accents.map { journalColors(false, Appearance(accent = it)).surfaceContainer }
        assertEquals(AppearanceRules.accents.size, darkContainers.distinct().size)
        assertEquals(AppearanceRules.accents.size, lightContainers.distinct().size)
        // The forest theme is green-tinted, the midnight theme blue-tinted.
        val forest = journalColors(true, Appearance(accent = "Olive")).background
        val midnight = journalColors(true, Appearance(accent = "Slate")).background
        assertTrue("Forest background has a green cast", forest.green > forest.red && forest.green > forest.blue)
        assertTrue("Midnight background has a blue cast", midnight.blue > midnight.green && midnight.blue > midnight.red)
    }

    @Test fun cardStyleNeverRewritesGlobalSurfaceRoles() {
        listOf(true, false).forEach { dark ->
            AppearanceRules.accents.forEach { accent ->
                val base = journalColors(dark, Appearance(accent = accent))
                AppearanceRules.cardStyles.forEach { cards ->
                    val styled = journalColors(dark, Appearance(accent = accent, cards = cards))
                    assertEquals("$accent/$cards background", base.background, styled.background)
                    assertEquals("$accent/$cards surface", base.surface, styled.surface)
                    assertEquals("$accent/$cards surfaceContainer", base.surfaceContainer, styled.surfaceContainer)
                    assertEquals("$accent/$cards surfaceContainerLow", base.surfaceContainerLow, styled.surfaceContainerLow)
                    assertEquals("$accent/$cards surfaceContainerHigh", base.surfaceContainerHigh, styled.surfaceContainerHigh)
                    assertEquals("$accent/$cards outline", base.outline, styled.outline)
                }
            }
        }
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

    @Test fun registryProvidesExactlyTheFourThemes() {
        assertEquals(listOf("Gold", "Olive", "Slate", "Rose"), ThemeCatalog.themes.map { it.id })
        assertEquals(4, ThemeCatalog.themes.map { it.nameRes }.distinct().size)
        assertEquals(4, ThemeCatalog.themes.map { it.descriptionRes }.distinct().size)
    }
}
