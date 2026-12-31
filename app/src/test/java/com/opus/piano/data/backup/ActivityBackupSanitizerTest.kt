package com.opus.piano.data.backup

import com.opus.piano.activity.domain.ActivityCosmetics
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Legacy backups that still contain an Avatar symbol import cleanly, without that symbol. */
class ActivityBackupSanitizerTest {
    private val legacyIds = listOf("avatar_ivory_note", "avatar_nocturne_bloom", "avatar_golden_treble")

    @Test fun legacyAvatarOwnershipLoadoutAndGrantAreSanitized() {
        val legacy = JSONObject("""
            {
              "activity_settings": [],
              "activity_weekly_goals": [],
              "activity_weeks": [],
              "manual_activity_entries": [],
              "cosmetic_ownership": [
                {"cosmeticId":"avatar_ivory_note","earnedAt":10,"sourceWeekMonday":"2026-11-09"},
                {"cosmeticId":"frame_meadow","earnedAt":20,"sourceWeekMonday":"2026-11-16"}
              ],
              "activity_reward_grants": [
                {"weekMonday":"2026-11-09","cosmeticId":"avatar_ivory_note","result":"COSMETIC","grantedAt":10,"acknowledgedAt":11},
                {"weekMonday":"2026-11-16","cosmeticId":"frame_meadow","result":"COSMETIC","grantedAt":20,"acknowledgedAt":21}
              ],
              "cosmetic_loadout": [
                {"category":"AVATAR","cosmeticId":"avatar_ivory_note"},
                {"category":"FRAME","cosmeticId":"frame_meadow"}
              ]
            }
        """.trimIndent())
        val sanitized = ActivityBackupSanitizer.sanitize(legacy)

        val owned = sanitized.getJSONArray("cosmetic_ownership")
        assertEquals(1, owned.length())
        assertEquals("frame_meadow", owned.getJSONObject(0).getString("cosmeticId"))

        val loadout = sanitized.getJSONArray("cosmetic_loadout")
        assertEquals(1, loadout.length())
        assertEquals("FRAME", loadout.getJSONObject(0).getString("category"))
        assertEquals("frame_meadow", loadout.getJSONObject(0).getString("cosmeticId"))

        val grants = sanitized.getJSONArray("activity_reward_grants")
        assertEquals(2, grants.length())
        val retired = grants.getJSONObject(0)
        assertEquals("COLLECTION_COMPLETE", retired.getString("result"))
        assertTrue(retired.isNull("cosmeticId"))
        assertEquals(11L, retired.getLong("acknowledgedAt"))
        assertEquals("frame_meadow", grants.getJSONObject(1).getString("cosmeticId"))
        assertEquals("COSMETIC", grants.getJSONObject(1).getString("result"))

        // The original verified payload is not mutated.
        assertEquals("avatar_ivory_note", legacy.getJSONArray("cosmetic_ownership").getJSONObject(0).getString("cosmeticId"))
    }

    @Test fun noRemovedAvatarIdentifierSurvivesAnySanitizedRow() {
        val known = ActivityCosmetics.all.map { it.id }.toSet()
        val legacy = JSONObject().apply {
            put("cosmetic_ownership", JSONArray(legacyIds.map { JSONObject().put("cosmeticId", it).put("earnedAt", 1).put("sourceWeekMonday", JSONObject.NULL) }))
            put("activity_reward_grants", JSONArray(legacyIds.map { JSONObject().put("weekMonday", "2026-11-09").put("cosmeticId", it).put("result", "COSMETIC").put("grantedAt", 1).put("acknowledgedAt", 0) }))
            put("cosmetic_loadout", JSONArray(legacyIds.map { JSONObject().put("category", "AVATAR").put("cosmeticId", it) }))
        }
        val sanitized = ActivityBackupSanitizer.sanitize(legacy)
        assertEquals(0, sanitized.getJSONArray("cosmetic_ownership").length())
        assertEquals(0, sanitized.getJSONArray("cosmetic_loadout").length())
        sanitized.getJSONArray("activity_reward_grants").let { grants ->
            for (index in 0 until grants.length()) {
                val grant = grants.getJSONObject(index)
                assertEquals("COLLECTION_COMPLETE", grant.getString("result"))
                assertTrue(grant.getLong("acknowledgedAt") > 0L)
            }
        }
        val text = sanitized.toString()
        legacyIds.forEach { id -> assertFalse(id, text.contains(id)) }
        assertTrue(known.none { it.startsWith("avatar_") })
    }
}
