package com.opus.piano

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import com.opus.piano.preferences.Appearance
import com.opus.piano.preferences.AppearanceRules
import com.opus.piano.ui.ThemeCatalog
import com.opus.piano.ui.accentPalette
import com.opus.piano.ui.journalColors
import com.opus.piano.ui.journalSemantics
import com.opus.piano.ui.secondaryAccentPalette
import com.opus.piano.ui.tertiaryAccentPalette
import com.opus.piano.ui.themePalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Every selectable theme must own its complete accent family and surface palette, including the
 * roles Material 3 otherwise leaves at its baseline. The baseline `tertiary` is pink (#EFB8C8
 * dark / #7D5260 light); no theme may inherit those roles or a baseline container.
 */
class ThemeAccentTest {
    private val themes = AppearanceRules.accents
    private val baselineDark = darkColorScheme()
    private val baselineLight = lightColorScheme()

    private fun isGenericPink(color: Color): Boolean {
        fun channel(value: Float) = (value * 255f).toInt()
        val r = channel(color.red)
        val g = channel(color.green)
        val b = channel(color.blue)
        return r > g + 20 && b > g + 20
    }

    private fun accentRoles(dark: Boolean, accent: String): List<Pair<String, Color>> {
        val scheme = journalColors(dark, Appearance(accent = accent))
        return listOf(
            "primary" to scheme.primary, "onPrimary" to scheme.onPrimary,
            "primaryContainer" to scheme.primaryContainer, "onPrimaryContainer" to scheme.onPrimaryContainer,
            "secondary" to scheme.secondary, "onSecondary" to scheme.onSecondary,
            "secondaryContainer" to scheme.secondaryContainer,
            "tertiary" to scheme.tertiary, "onTertiary" to scheme.onTertiary,
            "tertiaryContainer" to scheme.tertiaryContainer,
            "inversePrimary" to scheme.inversePrimary,
        )
    }

    @Test fun everyThemeExposesItsOwnPrimarySecondaryAndTertiaryPalette() {
        listOf(true, false).forEach { dark ->
            val primaries = themes.map { journalColors(dark, Appearance(accent = it)).primary }
            val secondaries = themes.map { journalColors(dark, Appearance(accent = it)).secondary }
            assertEquals("each theme must have a distinct primary in dark=$dark", themes.size, primaries.distinct().size)
            assertEquals("each theme must have a distinct secondary in dark=$dark", themes.size, secondaries.distinct().size)
            themes.forEach { accent ->
                val scheme = journalColors(dark, Appearance(accent = accent))
                val primary = accentPalette(dark, accent)
                val secondary = secondaryAccentPalette(dark, accent)
                val tertiary = tertiaryAccentPalette(dark, accent)
                val palette = themePalette(dark, accent)
                assertEquals(primary, palette.primary)
                assertEquals(secondary, palette.secondary)
                assertEquals(tertiary, palette.tertiary)
                assertEquals(primary.primary, scheme.primary)
                assertEquals(primary.onPrimary, scheme.onPrimary)
                assertEquals(primary.container, scheme.primaryContainer)
                assertEquals(primary.onContainer, scheme.onPrimaryContainer)
                assertEquals(secondary.primary, scheme.secondary)
                assertEquals(secondary.onPrimary, scheme.onSecondary)
                assertEquals(secondary.container, scheme.secondaryContainer)
                assertEquals(secondary.onContainer, scheme.onSecondaryContainer)
                assertEquals(tertiary.primary, scheme.tertiary)
                assertEquals(tertiary.onPrimary, scheme.onTertiary)
                assertEquals(tertiary.container, scheme.tertiaryContainer)
                assertEquals(tertiary.onContainer, scheme.onTertiaryContainer)
                assertEquals(primary.container, scheme.inversePrimary)
                assertNotEquals("secondary is a real second accent", primary.primary, secondary.primary)
                assertNotEquals("tertiary is a real third accent", primary.primary, tertiary.primary)
                assertNotEquals("secondary and tertiary differ", secondary.primary, tertiary.primary)
            }
        }
    }

    @Test fun nocturneIvoryKeepsTheEditorialBrassAccent() {
        val dark = journalColors(dark = true, appearance = Appearance(accent = "Gold"))
        val light = journalColors(dark = false, appearance = Appearance(accent = "Gold"))
        assertEquals(Color(0xFFE9C58A), dark.primary)
        assertEquals(Color(0xFF393024), dark.primaryContainer)
        assertEquals(Color(0xFF825E2C), light.primary)
        assertEquals(Color(0xFFEFE1CC), light.primaryContainer)
        assertEquals(R.string.theme_nocturne_ivory, ThemeCatalog.definition("Gold").nameRes)
    }

    @Test fun burgundySalonUsesRestrainedWineRatherThanGenericPink() {
        val dark = journalColors(dark = true, appearance = Appearance(accent = "Rose"))
        val light = journalColors(dark = false, appearance = Appearance(accent = "Rose"))
        assertEquals(Color(0xFFD9A6AE), dark.primary)
        assertEquals(Color(0xFF6E2C3A), light.primary)
        assertFalse("Burgundy's primary is a restrained wine rose, not generic pink", isGenericPink(dark.primary))
        assertFalse("Burgundy's light primary is wine, not pink", isGenericPink(light.primary))
        // The surface family itself is wine-tinted, not the shared ivory ramp.
        assertNotEquals(journalColors(true, Appearance(accent = "Gold")).background, dark.background)
        assertNotEquals(journalColors(false, Appearance(accent = "Gold")).background, light.background)
    }

    @Test fun allThemesCarryNoInheritedMaterial3PinkOrVioletRoles() {
        listOf(true, false).forEach { dark ->
            val baseline = if (dark) baselineDark else baselineLight
            themes.forEach { accent ->
                accentRoles(dark, accent).forEach { (role, color) ->
                    assertNotEquals("$accent/$role inherited baseline tertiary", baseline.tertiary, color)
                    assertNotEquals("$accent/$role inherited baseline tertiaryContainer", baseline.tertiaryContainer, color)
                    assertNotEquals("$accent/$role inherited baseline primaryContainer", baseline.primaryContainer, color)
                    assertFalse("$accent/$role is a generic pink", isGenericPink(color))
                }
                val scheme = journalColors(dark, Appearance(accent = accent))
                assertNotEquals(baseline.surfaceContainer, scheme.surfaceContainer)
                assertNotEquals(baseline.surfaceContainerHigh, scheme.surfaceContainerHigh)
            }
        }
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
                assertEquals("$accent cool accent", scheme.tertiary, semantic.accentCool)
                assertEquals("$accent muted accent", scheme.secondary, semantic.accentMuted)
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
                val scheme = journalColors(dark, Appearance(accent = accent))
                assertNotEquals("theme accent must not look like a missed day", miss, scheme.primary)
                assertNotEquals("theme secondary must not look like a missed day", miss, scheme.secondary)
            }
        }
    }

    @Test fun dialogsAndMenusUseTheSelectedThemesOwnSurfaces() {
        listOf(true, false).forEach { dark ->
            val schemes = themes.associateWith { journalColors(dark, Appearance(accent = it)) }
            assertEquals("each theme owns a distinct dialog/container surface", themes.size,
                schemes.values.map { it.surfaceContainerHigh }.distinct().size)
            assertEquals("each theme owns a distinct page background", themes.size,
                schemes.values.map { it.background }.distinct().size)
            themes.forEach { accent ->
                val scheme = schemes.getValue(accent)
                val palette = themePalette(dark, accent)
                assertEquals(palette.dialogSurface, scheme.surfaceContainerHigh)
                assertEquals(palette.navigationSurface, scheme.surfaceContainerLow)
                assertEquals(palette.elevatedSurface, scheme.surfaceContainerHigh)
                assertEquals(palette.divider, scheme.outlineVariant)
                assertNotEquals(Color(0xFF211F26), scheme.surfaceContainer)
                assertNotEquals(Color(0xFFF3EDF7), scheme.surfaceContainer)
            }
        }
    }

    @Test fun unknownAndAliasAccentsResolveSafely() {
        listOf(true, false).forEach { dark ->
            assertEquals(themePalette(dark, "Gold"), themePalette(dark, "Unknown"))
            assertEquals(themePalette(dark, "Gold"), themePalette(dark, "NocturneIvory"))
            assertEquals(themePalette(dark, "Olive"), themePalette(dark, "ForestPractice"))
            assertEquals(themePalette(dark, "Slate"), themePalette(dark, "MidnightConservatoire"))
            assertEquals(themePalette(dark, "Rose"), themePalette(dark, "BurgundySalon"))
            val nocturne = journalColors(dark, Appearance(accent = "Gold"))
            val unknown = journalColors(dark, Appearance(accent = "Unknown"))
            assertEquals(nocturne.primary, unknown.primary)
            assertEquals(nocturne.background, unknown.background)
            assertEquals(nocturne.surfaceContainerHigh, unknown.surfaceContainerHigh)
        }
    }
}
