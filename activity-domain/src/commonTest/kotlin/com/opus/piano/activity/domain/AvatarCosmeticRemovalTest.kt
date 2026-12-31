package com.opus.piano.activity.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The Avatar cosmetic category and its symbols were removed completely from the 0.20.0 development source. */
class AvatarCosmeticRemovalTest {
    private val removedIds = listOf("avatar_ivory_note", "avatar_nocturne_bloom", "avatar_golden_treble")

    @Test fun avatarCategoryAndCosmeticsAreAbsentFromTheCatalogue() {
        assertTrue(CosmeticCategory.entries.none { it.name == "AVATAR" })
        removedIds.forEach { id ->
            assertNull(ActivityCosmetics.byId[id], id)
            assertFalse(ActivityCosmetics.all.any { it.id == id }, id)
            assertFalse(ActivityCosmetics.all.any { it.nameEn == "Ivory Note" || it.nameEn == "Nocturne Bloom" || it.nameEn == "Golden Treble" }, id)
        }
        assertEquals(13, ActivityCosmetics.all.size)
        assertTrue(ActivityCosmetics.all.all { it.category.name != "AVATAR" })
    }

    @Test fun rewardSelectionCanNeverGrantARemovedAvatarSymbol() {
        val weeks = (0 until 40).map { "2026-${(it / 28 + 1)}-${(it % 28 + 1)}" }
        for (week in weeks) {
            val available = ActivityCosmetics.all
            val selected = ActivityRewards.select(week, available)
            assertNotNull(selected)
            assertFalse(selected.id in removedIds, week)
        }
        // Once every remaining cosmetic is reserved, the collection is complete and no old id appears.
        assertNull(ActivityRewards.select("2026-11-09", emptyList()))
    }
}
