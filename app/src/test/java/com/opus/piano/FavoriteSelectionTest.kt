package com.opus.piano

import com.opus.piano.data.FavoritePeriods
import com.opus.piano.data.FavoriteWorks
import org.junit.Assert.*
import org.junit.Test

class FavoriteSelectionTest {
    private val ids = listOf(
        "00000000-0000-0000-0000-000000000001",
        "00000000-0000-0000-0000-000000000002",
        "00000000-0000-0000-0000-000000000003",
    )

    @Test fun favouriteWorksRoundTripStoresCatalogueIdsAndPreventsDuplicates() {
        val encoded = FavoriteWorks.encode(ids + ids.first())
        assertEquals(ids, FavoriteWorks.decode(encoded))
        assertEquals(encoded, FavoriteWorks.encode(FavoriteWorks.decode(encoded)))
        assertTrue(encoded.startsWith(FavoriteWorks.PREFIX))
        assertNull(FavoriteWorks.legacyText(encoded))
    }

    @Test fun legacyFreeTextFavouriteIsPreservedUntilTheUserChangesIt() {
        val legacy = "Moonlight Sonata"
        assertEquals(emptyList<String>(), FavoriteWorks.decode(legacy))
        assertEquals(legacy, FavoriteWorks.legacyText(legacy))
        val encoded = FavoriteWorks.add(legacy, ids.first())
        assertEquals(listOf(ids.first()), FavoriteWorks.decode(encoded))
        assertNull(FavoriteWorks.legacyText(encoded))
    }

    @Test fun removingWorksKeepsRemainingOrderAndEmptySelectionClearsTheField() {
        val encoded = FavoriteWorks.encode(ids)
        assertEquals(listOf(ids[0], ids[2]), FavoriteWorks.decode(FavoriteWorks.remove(encoded, ids[1])))
        assertEquals("", FavoriteWorks.remove(FavoriteWorks.encode(ids.take(1)), ids.first()))
    }

    @Test fun selectionFitsTheExistingProfileAndBackupFieldLimit() {
        val six = (1..6).map { "00000000-0000-0000-0000-00000000000$it" }
        assertTrue(FavoriteWorks.fits(six))
        assertTrue(FavoriteWorks.encode(six).length <= FavoriteWorks.FIELD_LIMIT)
        assertTrue(FavoriteWorks.FIELD_LIMIT <= 240)
        assertEquals(FavoriteWorks.MAX_WORKS, FavoriteWorks.decode(FavoriteWorks.encode(six + "extra")).size)
    }

    @Test fun periodOptionsUseCatalogueTaxonomyAndKeepChronologicalOrder() {
        val available = listOf("Romantic", "Baroque", "Classical", "Modernism and 20th Century")
        assertEquals(
            listOf("Baroque", "Classical", "Romantic", "Modernism and 20th Century"),
            FavoritePeriods.options(available),
        )
        assertEquals(FavoritePeriods.defaults.size, FavoritePeriods.options(emptyList()).size)
        assertFalse(FavoritePeriods.defaults.any { it.isBlank() })
        assertTrue(FavoritePeriods.isKnown("Baroque", available))
        assertFalse(FavoritePeriods.isKnown("Invented era", available))
    }
}
