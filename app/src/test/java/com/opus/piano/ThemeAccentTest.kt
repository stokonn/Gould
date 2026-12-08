package com.opus.piano

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import com.opus.piano.preferences.Appearance
import com.opus.piano.preferences.AppearanceRules
import com.opus.piano.ui.accentPalette
import com.opus.piano.ui.journalColors
import com.opus.piano.ui.journalSemantics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Every selectable theme must own the complete accent family, including the roles Material 3
 * otherwise leaves at its baseline. The baseline `tertiary` is pink (#EFB8C8 dark / #7D5260
 * light), which is why parts of the UI stayed pink under Gold, Olive and Slate. Only Rose may be
 * pink; every other theme must be free of inherited pink/rose roles.
 */
class ThemeAccentTest {
    private val themes = AppearanceRules.accents
    private val baselineDark = darkColorScheme()
    private val baselineLight = lightColorScheme()

    /** A colour is pink when red and blue both sit clearly above green. */
    private fun isPink(color: Color): Boolean {
        fun channel(value: Float) = (value * 255f).toInt()
        val r = channel(color.red)
        val g = channel(color.green)
        val b = channel(color.blue)
        return r > g + 20 && b > g + 8
    }

    private fun accentRoles(dark: Boolean, accent: String): List<Pair<String, Color>> {
        val scheme = journalColors(dark, Appearance(accent = accent))
        return listOf(
            "primary" to scheme.primary, "onPrimary" to scheme.onPrimary,
            "primaryContainer" to scheme.primaryContainer, "onPrimaryContainer" to scheme.onPrimaryContainer,
            "secondary" to scheme.secondary, "secondaryContainer" to scheme.secondaryContainer,
            "tertiary" to scheme.tertiary, "tertiaryContainer" to scheme.tertiaryContainer,
            "inversePrimary" to scheme.inversePrimary,
        )
    }

    @Test fun everyThemeExposesItsOwnPrimaryPalette() {
        listOf(true, false).forEach { dark ->
            val primaries = themes.map { journalColors(dark, Appearance(accent = it)).primary }
            assertEquals("each accent must be distinct in dark=$dark", themes.size, primaries.distinct().size)
            themes.forEach { accent ->
                val scheme = journalColors(dark, Appearance(accent = accent))
                val expected = accentPalette(dark, accent)
                assertEquals(expected.primary, scheme.primary)
                assertEquals(expected.container, scheme.primaryContainer)
                assertEquals(expected.primary, scheme.secondary)
                assertEquals(expected.primary, scheme.tertiary)
                assertEquals(expected.container, scheme.tertiaryContainer)
                assertEquals(expected.primary, scheme.inversePrimary)
            }
        }
    }

    @Test fun goldKeepsTheEditorialBrassFamily() {
        val dark = journalColors(dark = true, appearance = Appearance(accent = "Gold"))
        val light = journalColors(dark = false, appearance = Appearance(accent = "Gold"))
        assertEquals(Color(0xFFE9C58A), dark.primary)
        assertEquals(Color(0xFF393024), dark.primaryContainer)
        assertEquals(Color(0xFF825E2C), light.primary)
        assertEquals(Color(0xFFEFE1CC), light.primaryContainer)
    }

    @Test fun roseStaysRose() {
        val dark = journalColors(dark = true, appearance = Appearance(accent = "Rose"))
        val light = journalColors(dark = false, appearance = Appearance(accent = "Rose"))
        assertEquals(Color(0xFFD6A3AE), dark.primary)
        assertEquals(Color(0xFF8C4D5B), light.primary)
        assertTrue("Rose is the one theme that may be pink", isPink(dark.primary))
    }

    @Test fun oliveAndSlateCarryNoPinkAccentRoles() {
        listOf(true, false).forEach { dark ->
            listOf("Olive", "Slate").forEach { accent ->
                accentRoles(dark, accent).forEach { (role, color) ->
                    assertFalse("$accent/$role must not be pink (dark=$dark): $color", isPink(color))
                }
            }
        }
    }

    @Test fun nonRoseThemesHaveNoInheritedMaterial3PinkOrVioletRoles() {
        val baselineRoles = listOf(baselineDark.tertiary, baselineDark.tertiaryContainer, baselineDark.primaryContainer)
        listOf(true, false).forEach { dark ->
            val baseline = if (dark) baselineDark else baselineLight
            themes.filter { it != "Rose" }.forEach { accent ->
                val scheme = journalColors(dark, Appearance(accent = accent))
                listOf(scheme.tertiary, scheme.tertiaryContainer, scheme.primaryContainer,
                    scheme.secondaryContainer, scheme.inversePrimary).forEach { role ->
                    assertNotEquals("$accent inherited an unset M3 role", baseline.tertiary, role)
                    assertNotEquals("$accent inherited an unset M3 container", baseline.tertiaryContainer, role)
                    assertNotEquals("$accent inherited an unset M3 container", baseline.primaryContainer, role)
                    assertFalse("$accent has a pink role $role", isPink(role) && role != scheme.primary)
                }
            }
        }
        // sanity: the evidence constants are the baseline roles that used to leak through
        assertTrue(baselineRoles.isNotEmpty())
    }

    @Test fun primaryActionsFollowTheSelectedTheme() {
        listOf(true, false).forEach { dark ->
            themes.forEach { accent ->
                val appearance = Appearance(accent = accent)
                val semantic = journalSemantics(dark, appearance)
                val scheme = journalColors(dark, appearance)
                assertEquals("$accent action", scheme.primary, semantic.action)
                assertEquals("$accent onAction", scheme.onPrimary, semantic.onAction)
                assertEquals("$accent actionContainer", scheme.primaryContainer, semantic.actionContainer)
                assertEquals("$accent onActionContainer", scheme.onPrimaryContainer, semantic.onActionContainer)
                if (accent != "Rose") assertFalse("$accent action must not be pink", isPink(semantic.action))
            }
        }
    }

    @Test fun semanticSuccessAndStreakStayRecognisableAcrossThemes() {
        listOf(true, false).forEach { dark ->
            val expected = journalSemantics(dark, Appearance(accent = "Gold"))
            themes.forEach { accent ->
                val semantic = journalSemantics(dark, Appearance(accent = accent))
                assertEquals("success must mean the same thing in every theme", expected.success, semantic.success)
                assertEquals(expected.successContainer, semantic.successContainer)
                assertEquals("streak/amber must mean the same thing in every theme", expected.streak, semantic.streak)
                assertEquals(expected.streakContainer, semantic.streakContainer)
            }
        }
    }

    @Test fun missedDaysUseTheSemanticRedInEveryTheme() {
        listOf(true, false).forEach { dark ->
            themes.forEach { accent ->
                val miss = journalSemantics(dark, Appearance(accent = accent)).miss
                assertTrue("missed days must stay red in $accent", miss.red > miss.green && miss.red > miss.blue)
                assertNotEquals("missed days must not use M3's pale error container",
                    if (dark) baselineDark.errorContainer else baselineLight.errorContainer, miss)
            }
        }
    }

    @Test fun dialogsAndMenusUseTheThemeSurfacesInEveryAccent() {
        val gold = journalColors(dark = true, appearance = Appearance(accent = "Gold"))
        themes.forEach { accent ->
            val scheme = journalColors(dark = true, appearance = Appearance(accent = accent))
            // AlertDialog/DropdownMenu/bottom sheets paint these containers, never `primary`.
            assertEquals(gold.surfaceContainer, scheme.surfaceContainer)
            assertEquals(gold.surfaceContainerHigh, scheme.surfaceContainerHigh)
            assertEquals(gold.surfaceContainerHighest, scheme.surfaceContainerHighest)
            assertEquals(gold.onSurface, scheme.onSurface)
            assertNotEquals(Color(0xFF211F26), scheme.surfaceContainer)
        }
    }

    @Test fun unknownAccentFallsBackToGold() {
        val fallback = journalColors(dark = true, appearance = Appearance(accent = "Unknown"))
        val gold = journalColors(dark = true, appearance = Appearance(accent = "Gold"))
        assertEquals(gold.primary, fallback.primary)
    }
}
