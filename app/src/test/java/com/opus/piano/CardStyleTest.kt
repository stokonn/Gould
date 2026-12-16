package com.opus.piano

import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import com.opus.piano.data.backup.PortablePreferences
import com.opus.piano.preferences.Appearance
import com.opus.piano.preferences.AppearanceRules
import com.opus.piano.ui.CardStyleKind
import com.opus.piano.ui.ThemeCatalog
import com.opus.piano.ui.cardStyleTokens
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CardStyleTest {
    private fun contrast(a: Color, b: Color): Double {
        val la = a.luminance().toDouble()
        val lb = b.luminance().toDouble()
        return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }

    private fun BorderStroke.color(): Color = (brush as SolidColor).value

    @Test fun aliasesResolveToPermanentStoredIdsAndUnknownsFallBackToElevated() {
        assertEquals("Soft", AppearanceRules.canonicalCardStyle("Soft"))
        assertEquals("Soft", AppearanceRules.canonicalCardStyle("Elevated"))
        assertEquals("Soft", AppearanceRules.canonicalCardStyle(" elevated "))
        assertEquals("Soft", AppearanceRules.canonicalCardStyle("Vystouplé"))
        assertEquals("Outline", AppearanceRules.canonicalCardStyle("Outline"))
        assertEquals("Outline", AppearanceRules.canonicalCardStyle("Outlined"))
        assertEquals("Outline", AppearanceRules.canonicalCardStyle("Obrysové"))
        assertEquals("Open", AppearanceRules.canonicalCardStyle("Open"))
        assertEquals("Open", AppearanceRules.canonicalCardStyle("Flat"))
        assertEquals("Open", AppearanceRules.canonicalCardStyle("Ploché"))
        assertNull(AppearanceRules.canonicalCardStyle("Rounded"))

        assertEquals("Soft", AppearanceRules.normalize(Appearance(cards = "Elevated")).cards)
        assertEquals("Open", AppearanceRules.normalize(Appearance(cards = "Flat")).cards)
        assertEquals("Outline", AppearanceRules.normalize(Appearance(cards = "Outlined")).cards)
        assertEquals("Soft", AppearanceRules.normalize(Appearance(cards = "Unknown")).cards)
    }

    @Test fun eachThemeAndModeHasDistinctCardTokenRecipes() {
        listOf(true, false).forEach { dark ->
            AppearanceRules.accents.forEach { accent ->
                val palette = ThemeCatalog.palette(dark, accent)
                val elevated = cardStyleTokens("Soft", dark, palette)
                val flat = cardStyleTokens("Open", dark, palette)
                val outlined = cardStyleTokens("Outline", dark, palette)

                assertEquals(CardStyleKind.ELEVATED, elevated.kind)
                assertEquals(if (dark) palette.elevatedSurface else palette.cardSurface, elevated.fill)
                assertEquals(1.dp, elevated.border?.width)
                assertEquals(palette.divider, elevated.border?.color())
                assertEquals(2.dp, elevated.shadowElevation)
                assertEquals(10.dp, elevated.verticalSpacing)
                assertTrue("$accent/$dark elevated divider must stay >= 3:1", contrast(palette.divider, elevated.fill) >= 3.0)

                assertEquals(CardStyleKind.FLAT, flat.kind)
                assertEquals(palette.cardSurface, flat.fill)
                assertNull(flat.border)
                assertEquals(0.dp, flat.shadowElevation)
                assertEquals(12.dp, flat.verticalSpacing)

                assertEquals(CardStyleKind.OUTLINED, outlined.kind)
                assertEquals(palette.background, outlined.fill)
                assertEquals(1.5.dp, outlined.border?.width)
                assertEquals(palette.outline, outlined.border?.color())
                assertEquals(0.dp, outlined.shadowElevation)
                assertEquals(10.dp, outlined.verticalSpacing)
                assertNotNull(outlined.subtleBorder)
                assertTrue("$accent/$dark outline must stay >= 3:1", contrast(palette.outline, outlined.fill) >= 3.0)

                // The three recipes are genuinely distinguishable and share the dedicated 14 dp card radius.
                assertEquals(3, listOf(elevated.fill to elevated.border?.color(), flat.fill to flat.border?.color(), outlined.fill to outlined.border?.color()).distinct().size)
                assertEquals(elevated.shape, flat.shape)
                assertEquals(flat.shape, outlined.shape)
            }
        }
    }

    @Test fun backupsAcceptAliasesAndAlwaysWritePermanentStoredIds() {
        fun payload(cards: String): JSONObject = JSONObject()
            .put("appearance", JSONObject()
                .put("accent", "Gold")
                .put("cards", cards)
                .put("homeSections", JSONArray(listOf("recent", "statistics")))
                .put("hiddenHome", JSONArray(emptyList<String>()))
                .put("metrics", JSONArray(listOf("today", "streak")))
                .put("profileSections", JSONArray(listOf("statistics", "activity", "badges", "frequent", "history")))
                .put("hiddenProfile", JSONArray(emptyList<String>()))
                .put("density", "Comfortable")
                .put("sort", "Recently practiced"))
            .put("locale", "en")
            .put("previousMeteredConsent", false)

        mapOf("Elevated" to "Soft", "Flat" to "Open", "Outlined" to "Outline", "Open" to "Open").forEach { (input, stored) ->
            val restored = PortablePreferences.validate(payload(input))
            assertEquals(stored, restored.cards)
            assertEquals(stored, PortablePreferences.encode(restored).getString("cards"))
        }
        val legacyRestored = PortablePreferences.validate(payload("Outline"))
        assertEquals("Outline", PortablePreferences.encode(legacyRestored).getString("cards"))
    }
}
