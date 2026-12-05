package com.opus.piano

import com.opus.piano.data.catalogue.CatalogueEntity
import com.opus.piano.data.catalogue.catalogueArtistSuggestions
import com.opus.piano.data.catalogue.resolveCatalogueArtist
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The Favorite Artist card stores a display name; the portrait must come from the canonical
 * catalogue identity of that name and never from a partial or unrelated match.
 */
class CatalogueArtistTest {
    private fun artist(id: String, title: String) = CatalogueEntity(id = id, kind = "artist", title = title)

    private val artists = listOf(
        artist("bach-js", "Johann Sebastian Bach"),
        artist("bach-jc", "Johann Christian Bach"),
        artist("chopin", "Frédéric Chopin"),
        artist("chopin-bis", "Frédéric Chopin"),
        artist("work", "Not an artist"),
    ).map { if (it.id == "work") it.copy(kind = "work") else it }

    @Test fun resolvesTheExactCanonicalArtistByNormalizedName() {
        assertEquals("bach-js", resolveCatalogueArtist("Johann Sebastian Bach", artists)?.id)
        // Diacritics and punctuation do not change identity.
        assertEquals("chopin", resolveCatalogueArtist("Frederic Chopin", artists)?.id)
        assertEquals("chopin", resolveCatalogueArtist("  FRÉDÉRIC   CHOPIN ", artists)?.id)
    }

    @Test fun neverMatchesADifferentComposerWithASharedOrPartialName() {
        assertEquals("bach-jc", resolveCatalogueArtist("Johann Christian Bach", artists)?.id)
        assertNull(resolveCatalogueArtist("Bach", artists))
        assertNull(resolveCatalogueArtist("Chopin Frédéric", artists))
        assertNull(resolveCatalogueArtist("Chopin Nocturne", artists))
        assertNull(resolveCatalogueArtist("", artists))
        assertNull(resolveCatalogueArtist("   ", artists))
    }

    @Test fun ambiguousDuplicateDisplayNamesResolveDeterministically() {
        // Two catalogue rows really share the display name; the catalogue's order decides, so
        // the same name always maps to the same portrait instead of flickering between artists.
        repeat(5) { assertEquals("chopin", resolveCatalogueArtist("Frédéric Chopin", artists)?.id) }
    }

    @Test fun aWorkRowIsNeverUsedAsTheFavouriteArtistIdentity() {
        assertNull(resolveCatalogueArtist("Not an artist", artists))
    }

    @Test fun suggestionsAreLocalCatalogueArtistsOnly() {
        val matches = catalogueArtistSuggestions(artists, "bach")
        assertEquals(listOf("bach-jc", "bach-js"), matches.map { it.id })
        assertTrue(catalogueArtistSuggestions(artists, "artist").isEmpty())
        assertTrue(catalogueArtistSuggestions(artists, "").isEmpty())
        assertEquals(1, catalogueArtistSuggestions(artists, "chopin", limit = 1).size)
    }
}
