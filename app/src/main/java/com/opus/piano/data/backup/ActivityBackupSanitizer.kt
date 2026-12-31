package com.opus.piano.data.backup

import com.opus.piano.activity.domain.ActivityCosmetics
import org.json.JSONArray
import org.json.JSONObject

/**
 * Sanitizes the activity section of an imported backup without changing unrelated data.
 * Retired cosmetic identifiers (including the removed Avatar symbols) are dropped from
 * ownership and loadout, and any grant that referenced one becomes a neutral
 * COLLECTION_COMPLETE record so the week stays historical and cannot grant it again.
 */
object ActivityBackupSanitizer {
    const val RESULT_COSMETIC = "COSMETIC"
    const val RESULT_COLLECTION_COMPLETE = "COLLECTION_COMPLETE"

    fun sanitize(activity: JSONObject): JSONObject {
        val copy = JSONObject(activity.toString())
        val valid = ActivityCosmetics.byId
        val categories = ActivityCosmetics.all.map { it.category.name }.toSet()

        copy.optJSONArray("cosmetic_ownership")?.let { rows ->
            val kept = JSONArray()
            rows.objects().forEach { row ->
                if (row.getString("cosmeticId") in valid) kept.put(row)
            }
            copy.put("cosmetic_ownership", kept)
        }
        val ownedIds = copy.optJSONArray("cosmetic_ownership")?.objects()
            ?.mapTo(mutableSetOf()) { it.getString("cosmeticId") }
            ?: mutableSetOf()
        copy.optJSONArray("cosmetic_loadout")?.let { rows ->
            val kept = JSONArray()
            rows.objects().forEach { row ->
                val category = row.getString("category")
                val cosmeticId = row.getString("cosmeticId")
                if (category in categories && valid[cosmeticId]?.category?.name == category && cosmeticId in ownedIds) {
                    kept.put(row)
                }
            }
            copy.put("cosmetic_loadout", kept)
        }
        copy.optJSONArray("activity_reward_grants")?.let { rows ->
            rows.objects().forEach { row ->
                if (row.optString("result") == RESULT_COSMETIC) {
                    val cosmeticId = if (row.isNull("cosmeticId")) null else row.optString("cosmeticId")
                    if (cosmeticId == null || cosmeticId !in valid) {
                        row.put("result", RESULT_COLLECTION_COMPLETE)
                        row.put("cosmeticId", JSONObject.NULL)
                        // Keep retired history valid for validators that require a positive acknowledgement.
                        if (row.optLong("acknowledgedAt", 0L) <= 0L) {
                            row.put("acknowledgedAt", row.optLong("grantedAt", 1L).coerceAtLeast(1L))
                        }
                    }
                }
            }
        }
        return copy
    }

    private fun JSONArray.objects(): List<JSONObject> = (0 until length()).map { getJSONObject(it) }
}
