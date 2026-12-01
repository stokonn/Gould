package com.opus.piano.catalogue

import com.opus.piano.data.catalogue.ARTIST_FILTER_SQL
import com.opus.piano.data.catalogue.CataloguePeriods
import com.opus.piano.data.catalogue.SearchFilter
import com.opus.piano.data.catalogue.groupArtistFilterRows
import com.opus.piano.data.catalogue.searchPage
import com.opus.piano.data.catalogue.suggestions
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.UUID

/**
 * Exercises the production Kotlin search pipeline (`CatalogueSearch.kt`) against an isolated
 * SQLite database built from the shipped Room schema. No SQL is re-implemented here: every
 * assertion runs `CatalogueSearchStore.searchPage`/`suggestions`, the artist-detail work query and
 * the composer-picker SQL.
 */
class CatalogueSearchPipelineTest {
    private lateinit var store: CatalogueJdbcStore
    private val mozart = UUID.randomUUID().toString()
    private val bach = UUID.randomUUID().toString()
    private val beethoven = UUID.randomUUID().toString()
    private val chopin = UUID.randomUUID().toString()
    private val salieri = UUID.randomUUID().toString()
    private val salieriLegacy = UUID.randomUUID().toString()
    private val bruckner = UUID.randomUUID().toString()
    private val joplin = UUID.randomUUID().toString()
    private val quarantined = UUID.randomUUID().toString()
    private val redirected = UUID.randomUUID().toString()

    private val kleineNachtmusik = UUID.randomUUID().toString()
    private val goldberg = UUID.randomUUID().toString()
    private val goldbergAria = UUID.randomUUID().toString()
    private val moonlight = UUID.randomUUID().toString()
    private val noGameWinner = UUID.randomUUID().toString()
    private val falstaff = UUID.randomUUID().toString()
    private val tarare = UUID.randomUUID().toString()
    private val legacyWork = UUID.randomUUID().toString()
    private val brucknerSymphony = UUID.randomUUID().toString()
    private val quarantinedWork = UUID.randomUUID().toString()
    private val redirectedWork = UUID.randomUUID().toString()

    @Before fun setUp() {
        store = CatalogueJdbcStore.open(
            periods = CataloguePeriods(mapOf(bach to "Baroque", chopin to "Romantic"), listOf("Baroque", "Romantic"))
        )
        store.artist(mozart, "Wolfgang Amadeus Mozart")
        store.alias(mozart, "Mozart")
        store.alias(mozart, "Wolfi")
        store.work(kleineNachtmusik, "Eine kleine Nachtmusik")
        store.credit(kleineNachtmusik, mozart)

        store.artist(bach, "Johann Sebastian Bach")
        store.alias(bach, "Bach")
        store.work(goldberg, "Goldberg Variations")
        store.credit(goldberg, bach)
        store.work(goldbergAria, "Goldberg Variations — Aria", workType = "movement")
        store.credit(goldbergAria, bach)

        store.artist(beethoven, "Ludwig van Beethoven")
        store.alias(beethoven, "Beethoven")
        store.work(moonlight, "Moonlight Sonata")
        store.credit(moonlight, beethoven)

        store.artist(chopin, "Frédéric Chopin")
        store.work(noGameWinner, "Nocturne in E-flat major")
        store.credit(noGameWinner, chopin)

        // The picker duplication: the bundled-style artist plus a retained legacy copy of the same
        // composer name, each with its own credit edges. Nothing is merged or deleted.
        store.artist(salieri, "Antonio Salieri")
        store.work(falstaff, "Falstaff")
        store.credit(falstaff, salieri)
        store.work(tarare, "Tarare")
        store.credit(tarare, salieri)
        store.artist(salieriLegacy, "Antonio Salieri")
        store.identity("openopus", "composer", "152", salieriLegacy)
        store.work(legacyWork, "Legacy Salieri Work")
        store.credit(legacyWork, salieriLegacy)

        store.artist(bruckner, "Anton Bruckner")
        store.work(brucknerSymphony, "Symphony no. 7")
        store.credit(brucknerSymphony, bruckner)

        // An artist whose works were never imported (the device "no works" detail page case).
        store.artist(joplin, "Scott Joplin")

        store.artist(quarantined, "Unverified Person", status = "quarantined")
        store.work(quarantinedWork, "Unverified Work", status = "quarantined")
        store.credit(quarantinedWork, quarantined)

        store.artist(redirected, "Redirected Composer")
        store.work(redirectedWork, "Redirected Work")
        store.credit(redirectedWork, redirected)
        store.redirect(redirected, bruckner, "artist")
        store.redirect(redirectedWork, brucknerSymphony, "work")
    }

    @After fun tearDown() = store.close()

    @Test fun fullNameSearchReturnsTheComposer() = runBlocking {
        val page = store.searchPage("mozart", SearchFilter("artists"))
        assertTrue(page.items.isNotEmpty())
        assertEquals(mozart, page.items.first().id)
        assertEquals("artist", page.items.first().kind)
        assertEquals("Wolfgang Amadeus Mozart", page.items.first().title)
    }

    @Test fun aliasOnlyValuesAreSearchable() = runBlocking {
        // "Wolfi" exists only as an alias row, never as an entity title.
        val page = store.searchPage("wolfi")
        assertEquals(mozart, page.items.first().id)
    }

    @Test fun workTitlesAreSearchableAsWorks() = runBlocking {
        val page = store.searchPage("moonlight sonata")
        assertEquals(moonlight, page.items.single().id)
        assertEquals("work", page.items.single().kind)
        assertEquals("composition", page.workTypes[moonlight])
    }

    @Test fun categoryFilterRestrictsKinds() = runBlocking {
        assertTrue(store.searchPage("bach", SearchFilter("artists")).items.all { it.kind == "artist" })
        val works = store.searchPage("goldberg", SearchFilter("works")).items
        assertTrue(works.isNotEmpty())
        assertTrue(works.all { it.kind in setOf("work", "arrangement") })
    }

    @Test fun artistDetailQueryReturnsCreditedWorksOnly() = runBlocking {
        // The artist detail screen runs exactly this call: page("", SearchFilter("works", artist.id)).
        val page = store.searchPage("", SearchFilter("works", beethoven))
        assertEquals(listOf(moonlight), page.items.map { it.id })
        assertNull(page.nextCursor)
        assertEquals("composition", page.workTypes[moonlight])
    }

    @Test fun artistWithoutCreditedWorksHasAnEmptyDetailPage() = runBlocking {
        val page = store.searchPage("", SearchFilter("works", joplin))
        assertTrue(page.items.isEmpty())
        assertNull(page.nextCursor)
        // The entity itself still resolves; only its works are absent.
        assertNotNull(store.searchPage("joplin", SearchFilter("artists")).items.firstOrNull())
    }

    @Test fun workTypeFilterAppliesToTheMovement() = runBlocking {
        val page = store.searchPage("goldberg", SearchFilter("works", workTypes = setOf("movement")))
        assertEquals(listOf(goldbergAria), page.items.map { it.id })
        assertEquals("movement", page.workTypes[goldbergAria])
    }

    @Test fun periodFilterUsesCuratedComposerAttribution() = runBlocking {
        val baroque = store.searchPage("", SearchFilter(periods = setOf("Baroque")))
        val ids = baroque.items.map { it.id }
        assertTrue("Baroque composer included", bach in ids)
        assertTrue("Baroque credited work included", goldberg in ids)
        assertFalse("Romantic composer excluded", chopin in ids)
        assertFalse("Romantic work excluded", noGameWinner in ids)
    }

    @Test fun multiSelectComposerFilterKeepsEverySelection() = runBlocking {
        val page = store.searchPage("", SearchFilter("works", artistIds = setOf(beethoven, bach)))
        assertEquals(setOf(moonlight, goldberg, goldbergAria), page.items.map { it.id }.toSet())
    }

    @Test fun paginationDoesNotRepeatOrSkipResults() = runBlocking {
        val all = store.searchPage("", SearchFilter(category = "all"), limit = 40).items.map { it.id }
        val paged = mutableListOf<String>()
        var cursor: String? = null
        var pages = 0
        do {
            val page = store.searchPage("", SearchFilter(category = "all"), cursor, limit = 3)
            paged += page.items.map { it.id }
            cursor = page.nextCursor
            pages++
        } while (cursor != null && pages < 40)
        assertEquals(pages.toString() + " pages did not cover the catalogue", all, paged)
        assertEquals(paged.size, paged.distinct().size)
    }

    @Test fun cursorIsBoundToQueryAndFilter(): Unit = runBlocking {
        val first = store.searchPage("goldberg", limit = 1)
        val cursor = first.nextCursor
        // Only produced when a further row exists; the fixture has two Goldberg rows.
        assertNotNull(cursor)
        val second = store.searchPage("goldberg", cursor = cursor, limit = 1)
        assertEquals(setOf(goldberg, goldbergAria), setOf(first.items.single().id, second.items.single().id))
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { store.searchPage("moonlight", cursor = cursor) }
        }
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { store.searchPage("goldberg", SearchFilter("works"), cursor = cursor) }
        }
    }

    @Test fun excludedIdsAreSkipped() = runBlocking {
        val page = store.searchPage("goldberg", excluded = setOf(goldberg))
        assertEquals(listOf(goldbergAria), page.items.map { it.id })
    }

    @Test fun quarantinedAndRedirectedEntitiesStayHidden() = runBlocking {
        assertTrue(store.searchPage("unverified").items.isEmpty())
        // A redirect marks the source entity as non-public on every search surface.
        assertTrue(store.searchPage("redirected").items.isEmpty())
        assertTrue(store.searchPage("redirected work").items.isEmpty())
        assertTrue(store.searchPage("", SearchFilter("works", redirected)).items.isEmpty())
    }

    @Test fun emptyQueryLandingListsActiveArtistsByDisplayTitle() = runBlocking {
        val page = store.searchPage("", SearchFilter("artists"), limit = 25)
        val titles = page.items.map { it.title }
        assertEquals(titles.sortedBy { it.lowercase() }, titles)
        assertTrue(page.items.all { it.kind == "artist" })
        assertTrue(joplin in page.items.map { it.id })
        assertFalse(quarantined in page.items.map { it.id })
        assertFalse(redirected in page.items.map { it.id })
    }

    @Test fun suggestionsReturnPrefixMatches() = runBlocking {
        val items = store.suggestions("moza")
        assertTrue(items.any { it.id == mozart })
        assertTrue(store.suggestions("m").isEmpty())
    }

    @Test fun composerPickerShowsIdenticalNamesOnceAndKeepsBothIdentities() = runBlocking {
        val rows = store.queryEntities(androidx.sqlite.db.SimpleSQLiteQuery(ARTIST_FILTER_SQL))
        val (artists, groups) = groupArtistFilterRows(rows)
        assertEquals(1, artists.count { it.title == "Antonio Salieri" })
        assertEquals(artists.size, artists.map { it.id }.distinct().size)
        // The richest copy (two credited works) represents the label, both IDs stay selectable.
        assertEquals(salieri, artists.single { it.title == "Antonio Salieri" }.id)
        assertEquals(setOf(salieri, salieriLegacy), groups[salieri]?.toSet())
        // Legitimate distinct composers are untouched and remain individually selectable.
        assertTrue(artists.any { it.id == bruckner })
        assertTrue(groups[bruckner] == null)
        // Quarantined and redirected artists never reach the picker.
        assertFalse(artists.any { it.id == quarantined })
        assertFalse(artists.any { it.id == redirected })
        assertFalse(artists.any { it.id == joplin }) // no credited works yet
    }

    @Test fun identicalNamesComeFromTwoDistinctStoredEntities() = runBlocking {
        // Root cause evidence: the catalogue stores both rows; the picker, not the data, is grouped.
        assertEquals("2", store.column("SELECT COUNT(*) FROM entities WHERE kind='artist' AND title='Antonio Salieri'").single())
        assertEquals(
            listOf("openopus:152"),
            store.column("SELECT provider||':'||externalId FROM external_identities WHERE entityKey=(SELECT entityKey FROM entities WHERE id=?)", listOf(salieriLegacy))
        )
    }
}
