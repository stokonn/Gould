package com.opus.piano

import android.content.SharedPreferences
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.opus.piano.activity.domain.HeatmapDayState
import com.opus.piano.activity.domain.Intensity
import com.opus.piano.data.backup.PortablePreferences
import com.opus.piano.preferences.Appearance
import com.opus.piano.preferences.AppearanceRules
import com.opus.piano.ui.AccentPalette
import com.opus.piano.ui.ThemeCatalog
import com.opus.piano.ui.ThemePalette
import com.opus.piano.ui.heatmapCellFill
import com.opus.piano.ui.intensityFill
import com.opus.piano.ui.journalColors
import com.opus.piano.ui.journalSemantics
import com.opus.piano.ui.themePalette
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The four complete theme definitions are data: every light/dark palette is complete, contrast
 * checked, distinct across theme families and safe for legacy stored identifiers and backups.
 */
class ThemePaletteTest {
    private val themeIds = AppearanceRules.accents

    private fun accentColors(accent: AccentPalette): List<Color> =
        listOf(accent.primary, accent.onPrimary, accent.container, accent.onContainer)

    private fun paletteColors(palette: ThemePalette): List<Color> = listOf(
        palette.background, palette.onBackground, palette.surface, palette.onSurface,
        palette.surfaceVariant, palette.onSurfaceVariant, palette.elevatedSurface, palette.cardSurface,
        palette.outline, palette.outlineVariant, palette.divider,
        palette.control, palette.onControl, palette.controlTrack,
        palette.selectedContainer, palette.onSelectedContainer,
        palette.disabledContent, palette.disabledContainer,
        palette.dialogSurface, palette.navigationSurface,
        palette.surfaceDim, palette.surfaceBright, palette.surfaceContainerLowest,
        palette.surfaceContainerLow, palette.surfaceContainer, palette.surfaceContainerHigh,
        palette.surfaceContainerHighest,
        palette.inverseSurface, palette.inverseOnSurface, palette.inversePrimary,
        palette.scrim, palette.scrimSoft, palette.scrimStrong, palette.onScrim,
        palette.error, palette.onError, palette.errorContainer, palette.onErrorContainer,
    ) + accentColors(palette.primary) + accentColors(palette.secondary) + accentColors(palette.tertiary)

    private fun contrast(a: Color, b: Color): Double {
        val la = a.luminance().toDouble()
        val lb = b.luminance().toDouble()
        val hi = maxOf(la, lb)
        val lo = minOf(la, lb)
        return (hi + 0.05) / (lo + 0.05)
    }

    private fun assertContrast(theme: String, mode: String, label: String, fg: Color, bg: Color, minimum: Double) {
        val ratio = contrast(fg, bg)
        assertTrue("$theme/$mode $label contrast $ratio < $minimum", ratio >= minimum)
    }

    @Test fun fourThemesHaveDistinctIdentitiesAndAliases() {
        assertEquals(listOf("Gold", "Olive", "Slate", "Rose"), ThemeCatalog.themes.map { it.id })
        val expected = mapOf(
            "Gold" to "Nocturne Ivory", "NocturneIvory" to "Nocturne Ivory", "Nocturne Ivory" to "Nocturne Ivory",
            "Olive" to "Forest Practice", "ForestPractice" to "Forest Practice", "Forest Practice" to "Forest Practice",
            "Slate" to "Midnight Conservatoire", "MidnightConservatoire" to "Midnight Conservatoire",
            "Midnight Conservatoire" to "Midnight Conservatoire",
            "Rose" to "Burgundy Salon", "BurgundySalon" to "Burgundy Salon", "Burgundy Salon" to "Burgundy Salon",
        )
        expected.forEach { (raw, canonical) ->
            assertEquals("legacy mapping for $raw", canonical, ThemeCatalog.definition(raw).nameRes.let {
                when (ThemeCatalog.definition(raw).id) {
                    "Gold" -> "Nocturne Ivory"
                    "Olive" -> "Forest Practice"
                    "Slate" -> "Midnight Conservatoire"
                    else -> "Burgundy Salon"
                }
            })
        }
        assertEquals("Gold", AppearanceRules.canonicalAccent("Nocturne Ivory"))
        assertEquals("Olive", AppearanceRules.canonicalAccent("ForestPractice"))
        assertEquals("Slate", AppearanceRules.canonicalAccent("midnight_conservatoire"))
        assertEquals("Rose", AppearanceRules.canonicalAccent("Burgundy Salon"))
        assertEquals(null, AppearanceRules.canonicalAccent("Platinum"))
        assertEquals("Gold", ThemeCatalog.definition("Platinum").id)
    }

    @Test fun allRolesArePopulatedInBothModesForEveryTheme() {
        themeIds.forEach { id ->
            listOf(true, false).forEach { dark ->
                val palette = themePalette(dark, id)
                paletteColors(palette).forEach { color ->
                    assertNotEquals("$id dark=$dark has an unspecified role", Color.Unspecified, color)
                    assertNotEquals("$id dark=$dark has a transparent role", Color.Transparent, color)
                    assertTrue("$id dark=$dark has a zero-alpha role", color.alpha > 0f)
                }
            }
        }
    }

    @Test fun lightAndDarkModesAreDeliberatelyDifferentForEveryTheme() {
        themeIds.forEach { id ->
            val dark = themePalette(true, id)
            val light = themePalette(false, id)
            assertNotEquals("$id background", dark.background, light.background)
            assertNotEquals("$id surface", dark.surface, light.surface)
            assertNotEquals("$id primary text", dark.onSurface, light.onSurface)
            assertNotEquals("$id secondary text", dark.onSurfaceVariant, light.onSurfaceVariant)
            assertNotEquals("$id primary accent", dark.primary.primary, light.primary.primary)
            assertNotEquals("$id dialog surface", dark.dialogSurface, light.dialogSurface)
            assertNotEquals("$id navigation surface", dark.navigationSurface, light.navigationSurface)
        }
    }

    @Test fun eachThemeOwnsDistinctBackgroundCardAndAccentFamilies() {
        listOf(true, false).forEach { dark ->
            val palettes = themeIds.map { themePalette(dark, it) }
            assertEquals("backgrounds must all differ in dark=$dark", 4, palettes.map { it.background }.distinct().size)
            assertEquals("cards/surfaces must all differ in dark=$dark", 4, palettes.map { it.surface }.distinct().size)
            assertEquals("surface variants must all differ in dark=$dark", 4, palettes.map { it.surfaceVariant }.distinct().size)
            assertEquals("dialog surfaces must all differ in dark=$dark", 4, palettes.map { it.dialogSurface }.distinct().size)
            assertEquals("navigation surfaces must all differ in dark=$dark", 4, palettes.map { it.navigationSurface }.distinct().size)
            assertEquals("primary accents must all differ in dark=$dark", 4, palettes.map { it.primary.primary }.distinct().size)
            assertEquals("secondary accents must all differ in dark=$dark", 4, palettes.map { it.secondary.primary }.distinct().size)
            // Every theme has three genuinely exposed accent roles.
            palettes.forEach { p ->
                assertNotEquals(p.primary.primary, p.secondary.primary)
                assertNotEquals(p.primary.primary, p.tertiary.primary)
                assertEquals(p.primary.container, p.selectedContainer)
                assertEquals(p.primary.onContainer, p.onSelectedContainer)
                assertEquals(p.primary.primary, p.control)
                assertEquals(p.primary.onPrimary, p.onControl)
                assertNotEquals(p.cardSurface, p.elevatedSurface)
            }
        }
    }

    @Test fun allTextAndControlPairsMeetWcagContrastThresholds() {
        themeIds.forEach { id ->
            listOf(true, false).forEach { dark ->
                val mode = if (dark) "dark" else "light"
                val p = themePalette(dark, id)
                // Normal text: >= 4.5:1.
                val normalText = listOf(
                    "onBackground/background" to (p.onBackground to p.background),
                    "onSurface/surface" to (p.onSurface to p.surface),
                    "onSurface/surfaceContainer" to (p.onSurface to p.surfaceContainer),
                    "onSurface/highest" to (p.onSurface to p.surfaceContainerHighest),
                    "onSurface/dialog" to (p.onSurface to p.dialogSurface),
                    "onSurface/navigation" to (p.onSurface to p.navigationSurface),
                    "onSurfaceVariant/surface" to (p.onSurfaceVariant to p.surface),
                    "onSurfaceVariant/background" to (p.onSurfaceVariant to p.background),
                    "onSurfaceVariant/highest" to (p.onSurfaceVariant to p.surfaceContainerHighest),
                    "primary/background" to (p.primary.primary to p.background),
                    "primary/surface" to (p.primary.primary to p.surface),
                    "onPrimary/primary" to (p.primary.onPrimary to p.primary.primary),
                    "onPrimaryContainer/primaryContainer" to (p.primary.onContainer to p.primary.container),
                    "secondary/background" to (p.secondary.primary to p.background),
                    "secondary/surface" to (p.secondary.primary to p.surface),
                    "onSecondary/secondary" to (p.secondary.onPrimary to p.secondary.primary),
                    "onSecondaryContainer/secondaryContainer" to (p.secondary.onContainer to p.secondary.container),
                    "tertiary/background" to (p.tertiary.primary to p.background),
                    "tertiary/surface" to (p.tertiary.primary to p.surface),
                    "onTertiary/tertiary" to (p.tertiary.onPrimary to p.tertiary.primary),
                    "onTertiaryContainer/tertiaryContainer" to (p.tertiary.onContainer to p.tertiary.container),
                    "onSelectedContainer/selectedContainer" to (p.onSelectedContainer to p.selectedContainer),
                    "inverseOnSurface/inverseSurface" to (p.inverseOnSurface to p.inverseSurface),
                    "inversePrimary/inverseSurface" to (p.inversePrimary to p.inverseSurface),
                    "onError/error" to (p.onError to p.error),
                    "onErrorContainer/errorContainer" to (p.onErrorContainer to p.errorContainer),
                )
                normalText.forEach { (label, pair) -> assertContrast(id, mode, label, pair.first, pair.second, 4.5) }

                // Large text, controls and meaningful graphical boundaries: >= 3:1.
                val uiPairs = listOf(
                    "outline/background" to (p.outline to p.background),
                    "outline/surface" to (p.outline to p.surface),
                    "outlineVariant/background" to (p.outlineVariant to p.background),
                    "outlineVariant/surface" to (p.outlineVariant to p.surface),
                    "divider/surface" to (p.divider to p.surface),
                    "controlTrack/surface" to (p.controlTrack to p.surface),
                    "disabledContent/surface" to (p.disabledContent to p.surface),
                    "disabledContent/background" to (p.disabledContent to p.background),
                    "disabledContent/disabledContainer" to (p.disabledContent to p.disabledContainer),
                    "onScrim/scrim" to (p.onScrim to p.scrim),
                )
                uiPairs.forEach { (label, pair) -> assertContrast(id, mode, label, pair.first, pair.second, 3.0) }

                // Learning-state semantics remain legible on every theme in both modes.
                val semantics = journalSemantics(dark, Appearance(accent = id))
                val learning = listOf(
                    "learningPlanned" to semantics.learningPlanned,
                    "learningLearning" to semantics.learningLearning,
                    "learningPolishing" to semantics.learningPolishing,
                    "learningReady" to semantics.learningReady,
                )
                learning.forEach { (label, color) ->
                    assertContrast(id, mode, "$label/surface", color, p.surface, 4.5)
                    assertContrast(id, mode, "$label/background", color, p.background, 4.5)
                }
            }
        }
    }

    @Test fun themePreviewsResolveToActualThemeDefinitions() {
        listOf(true, false).forEach { dark ->
            themeIds.forEach { id ->
                val palette = themePalette(dark, id)
                val direct = journalColors(dark, Appearance(accent = id))
                assertEquals(palette.background, direct.background)
                assertEquals(palette.surface, direct.surface)
                assertEquals(palette.primary.primary, direct.primary)
                assertEquals(palette.secondary.primary, direct.secondary)
                assertEquals(palette.tertiary.primary, direct.tertiary)
                assertEquals(palette.dialogSurface, direct.surfaceContainerHigh)
                assertEquals(palette.navigationSurface, direct.surfaceContainerLow)
                // The gallery passes descriptive aliases in the appearance; the nested preview
                // still resolves to the exact same real palette.
                val definition = ThemeCatalog.definition(id)
                assertEquals(definition.id, ThemeCatalog.definition(when (id) {
                    "Gold" -> "Nocturne Ivory"
                    "Olive" -> "Forest Practice"
                    "Slate" -> "Midnight Conservatoire"
                    else -> "Burgundy Salon"
                }).id)
                val alias = when (id) {
                    "Gold" -> "NocturneIvory"
                    "Olive" -> "ForestPractice"
                    "Slate" -> "MidnightConservatoire"
                    else -> "BurgundySalon"
                }
                val viaAlias = journalColors(dark, Appearance(accent = alias))
                assertEquals(palette, themePalette(dark, alias))
                assertEquals(direct.primary, viaAlias.primary)
                assertEquals(direct.secondary, viaAlias.secondary)
                assertEquals(direct.tertiary, viaAlias.tertiary)
                assertEquals(direct.background, viaAlias.background)
                assertEquals(direct.surface, viaAlias.surface)
                assertEquals(direct.surfaceContainerHigh, viaAlias.surfaceContainerHigh)
                assertEquals(direct.surfaceContainerLow, viaAlias.surfaceContainerLow)
            }
        }
    }

    @Test fun semanticHeatmapAndGraphColorsStayMeaningfulAcrossThemes() {
        listOf(true, false).forEach { dark ->
            val gold = journalSemantics(dark, Appearance(accent = "Gold"))
            themeIds.forEach { id ->
                val p = themePalette(dark, id)
                val scheme = journalColors(dark, Appearance(accent = id))
                val semantics = journalSemantics(dark, Appearance(accent = id))
                assertEquals(gold.success, semantics.success)
                assertEquals(gold.streak, semantics.streak)
                assertEquals(gold.miss, semantics.miss)
                val rest = heatmapCellFill(HeatmapDayState.REST, null, scheme.primary, p.background, p.surfaceVariant, semantics.streakContainer, semantics.miss)
                val missed = heatmapCellFill(HeatmapDayState.MISSED, null, scheme.primary, p.background, p.surfaceVariant, semantics.streakContainer, semantics.miss)
                val low = heatmapCellFill(HeatmapDayState.PRACTICED, Intensity.LOW, scheme.primary, p.background, p.surfaceVariant, semantics.streakContainer, semantics.miss)
                val medium = heatmapCellFill(HeatmapDayState.PRACTICED, Intensity.MEDIUM, scheme.primary, p.background, p.surfaceVariant, semantics.streakContainer, semantics.miss)
                val high = heatmapCellFill(HeatmapDayState.PRACTICED, Intensity.HIGH, scheme.primary, p.background, p.surfaceVariant, semantics.streakContainer, semantics.miss)
                assertEquals("rest day stays semantic in $id", semantics.streakContainer, rest)
                assertEquals("missed day stays semantic in $id", semantics.miss, missed)
                assertEquals(3, listOf(low, medium, high).distinct().size)
                assertNotEquals(rest, low)
                assertNotEquals(missed, low)
                assertNotEquals(semantics.action, semantics.miss)
                assertNotEquals(semantics.action, semantics.success)
                assertNotEquals(semantics.action, semantics.streak)
                assertEquals(intensityFill(Intensity.HIGH, scheme.primary, p.background), high)
            }
        }
    }

    @Test fun storedThemeSelectionSurvivesStoreRecreation() {
        val prefs = InMemorySharedPreferences()
        val mutable = Appearance(accent = "Gold", unlockedThemes = setOf("Gold"))
        themeIds.forEach { id ->
            val next = AppearanceRules.normalize(mutable.copy(accent = id, unlockedThemes = setOf("Gold", id)))
            AppearanceRules.write(prefs, next)
            val reopened = AppearanceRules.read(prefs)
            assertEquals("theme selection persists after restart for $id", id, reopened.accent)
            assertEquals(setOf("Gold", id), reopened.unlockedThemes)
        }
    }

    @Test fun legacyAndAliasStoredPreferencesResolveSafely() {
        val legacy = InMemorySharedPreferences().apply { edit().putString("accent", "Rose").commit() }
        val legacyRead = AppearanceRules.read(legacy)
        assertEquals("Rose", legacyRead.accent)
        assertEquals(setOf("Gold", "Rose"), legacyRead.unlockedThemes)

        val alias = InMemorySharedPreferences().apply { edit().putString("accent", "ForestPractice").commit() }
        val aliasRead = AppearanceRules.read(alias)
        assertEquals("Olive", aliasRead.accent)
        assertEquals(setOf("Gold", "Olive"), aliasRead.unlockedThemes)

        val unknown = InMemorySharedPreferences().apply {
            edit().putString("accent", "Platinum").putString("unlockedThemes", "Platinum,Slate").commit()
        }
        val unknownRead = AppearanceRules.read(unknown)
        assertEquals("Gold", unknownRead.accent)
        assertEquals(setOf("Gold", "Slate"), unknownRead.unlockedThemes)

        val normalized = AppearanceRules.normalize(
            Appearance(accent = "Burgundy Salon", unlockedThemes = setOf("Nocturne Ivory", "Burgundy Salon")),
        )
        assertEquals("Rose", normalized.accent)
        assertEquals(setOf("Gold", "Rose"), normalized.unlockedThemes)
    }

    @Test fun backupsAcceptLegacyAndAliasThemeIdentifiersAndWriteCanonicalIds() {
        val legacy = JSONObject()
            .put("accent", "Slate")
            .put("cards", "Soft")
            .put("homeSections", JSONArray(listOf("recent", "statistics")))
            .put("hiddenHome", JSONArray(emptyList<String>()))
            .put("metrics", JSONArray(listOf("today", "streak")))
            .put("profileSections", JSONArray(listOf("statistics", "activity", "badges", "frequent", "history")))
            .put("hiddenProfile", JSONArray(emptyList<String>()))
            .put("density", "Comfortable")
            .put("sort", "Recently practiced")
            .put("unlockedThemes", JSONArray(listOf("Gold", "Slate")))
        val restoredLegacy = PortablePreferences.validate(
            JSONObject().put("appearance", legacy).put("locale", "").put("previousMeteredConsent", false),
        )
        assertEquals("Slate", restoredLegacy.accent)
        assertEquals(setOf("Gold", "Slate"), restoredLegacy.unlockedThemes)

        val aliased = JSONObject(legacy.toString())
            .put("accent", "MidnightConservatoire")
            .put("unlockedThemes", JSONArray(listOf("NocturneIvory", "MidnightConservatoire")))
        val restoredAlias = PortablePreferences.validate(
            JSONObject().put("appearance", aliased).put("locale", "").put("previousMeteredConsent", false),
        )
        assertEquals("Slate", restoredAlias.accent)
        assertEquals(setOf("Gold", "Slate"), restoredAlias.unlockedThemes)
        val encoded = PortablePreferences.encode(restoredAlias)
        assertEquals("Slate", encoded.getString("accent"))
        assertEquals(listOf("Gold", "Slate"), (0 until encoded.getJSONArray("unlockedThemes").length())
            .map { encoded.getJSONArray("unlockedThemes").getString(it) })
    }

    private class InMemorySharedPreferences : SharedPreferences {
        private val values = mutableMapOf<String, Any?>()
        override fun getAll(): MutableMap<String, *> = values.toMutableMap()
        override fun getString(key: String?, defValue: String?): String? = values[key] as? String ?: defValue
        @Suppress("UNCHECKED_CAST")
        override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? =
            (values[key] as? Set<String>)?.toMutableSet() ?: defValues
        override fun getInt(key: String?, defValue: Int): Int = values[key] as? Int ?: defValue
        override fun getLong(key: String?, defValue: Long): Long = values[key] as? Long ?: defValue
        override fun getFloat(key: String?, defValue: Float): Float = values[key] as? Float ?: defValue
        override fun getBoolean(key: String?, defValue: Boolean): Boolean = values[key] as? Boolean ?: defValue
        override fun contains(key: String?): Boolean = values.containsKey(key)
        override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
            private val pending = linkedMapOf<String, Any?>()
            private val removals = mutableSetOf<String>()
            private var clear = false
            override fun putString(key: String?, value: String?) = apply { pending[key.orEmpty()] = value }
            override fun putStringSet(key: String?, values: MutableSet<String>?) = apply { pending[key.orEmpty()] = values?.toSet() }
            override fun putInt(key: String?, value: Int) = apply { pending[key.orEmpty()] = value }
            override fun putLong(key: String?, value: Long) = apply { pending[key.orEmpty()] = value }
            override fun putFloat(key: String?, value: Float) = apply { pending[key.orEmpty()] = value }
            override fun putBoolean(key: String?, value: Boolean) = apply { pending[key.orEmpty()] = value }
            override fun remove(key: String?) = apply { removals += key.orEmpty() }
            override fun clear() = apply { clear = true }
            override fun commit(): Boolean {
                if (clear) values.clear()
                removals.forEach { values.remove(it) }
                pending.forEach { (k, v) -> if (v == null) values.remove(k) else values[k] = v }
                return true
            }
            override fun apply() { commit() }
        }
        override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}
        override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}
    }
}
