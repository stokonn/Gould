package com.opus.piano

import com.opus.piano.data.backup.PortablePreferences
import com.opus.piano.preferences.Appearance
import com.opus.piano.preferences.AppearanceRules
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Theme ownership is durable presentation state: it is normalized with the appearance, exported
 * with the portable preferences and restored without ever revoking an earned theme.
 */
class ThemeUnlockPersistenceTest {
    @Test fun goldIsOwnedByDefaultAndLockedAccentsFallBackToGold() {
        assertEquals(setOf("Gold"), Appearance().unlockedThemes)
        assertEquals("Gold", AppearanceRules.normalize(Appearance(accent = "Rose")).accent)
        val owned = AppearanceRules.normalize(Appearance(accent = "Rose", unlockedThemes = setOf("Gold", "Rose")))
        assertEquals("Rose", owned.accent)
        assertEquals(setOf("Gold", "Rose"), owned.unlockedThemes)
    }

    @Test fun newlyEarnedThemesAreAddedWithoutDroppingExistingOnes() {
        val a = AppearanceRules.normalize(Appearance(accent = "Slate", unlockedThemes = setOf("Gold", "Slate", "Olive")))
        assertEquals("Slate", a.accent)
        assertTrue(a.unlockedThemes.containsAll(listOf("Gold", "Slate", "Olive")))
        assertFalse("Rose is still locked at a 30-day streak", a.unlockedThemes.contains("Rose"))
    }

    @Test fun portablePreferencesRoundTripThemeOwnership() {
        val appearance = Appearance(accent = "Olive", unlockedThemes = setOf("Gold", "Slate", "Olive"))
        val encoded = PortablePreferences.encode(appearance)
        assertEquals(listOf("Gold", "Olive", "Slate"), encoded.getJSONArray("unlockedThemes").let(::list))
        val document = JSONObject().put("appearance", encoded).put("locale", "").put("previousMeteredConsent", false)
        val restored = PortablePreferences.validate(document)
        assertEquals(setOf("Gold", "Slate", "Olive"), restored.unlockedThemes)
        assertEquals("Olive", restored.accent)
    }

    @Test fun backupPredatingThemeUnlocksStaysImportableAndKeepsTheSelectedAccent() {
        val appearance = PortablePreferences.encode(Appearance(accent = "Slate"))
        appearance.remove("unlockedThemes")
        val document = JSONObject().put("appearance", appearance).put("locale", "cs").put("previousMeteredConsent", false)
        val restored = PortablePreferences.validate(document)
        // A missing set means "no ownership was recorded"; the stored accent is grandfathered so
        // restoring an older backup never takes a working theme away.
        assertEquals(setOf("Gold", "Slate"), restored.unlockedThemes)
        assertEquals("Slate", restored.accent)
    }

    @Test(expected = IllegalArgumentException::class)
    fun unsupportedThemeInBackupIsRejected() {
        val appearance = PortablePreferences.encode(Appearance())
        appearance.put("unlockedThemes", JSONArray(listOf("Gold", "Platinum")))
        PortablePreferences.validate(
            JSONObject().put("appearance", appearance).put("locale", "").put("previousMeteredConsent", false),
        )
    }

    private fun list(array: JSONArray): List<String> = (0 until array.length()).map { array.getString(it) }
}
