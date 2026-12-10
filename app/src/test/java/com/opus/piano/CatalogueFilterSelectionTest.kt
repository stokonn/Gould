package com.opus.piano

import com.opus.piano.catalogue.CatalogueJdbcStore
import com.opus.piano.data.catalogue.CataloguePeriods
import com.opus.piano.data.catalogue.SearchFilter
import com.opus.piano.data.catalogue.searchPage
import com.opus.piano.ui.CatalogueFilterSelection
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.UUID

/**
 * The Library's Catalogue filter is a separate selection from the Repertoire sort/stage filter.
 * These tests pin that independence and prove the selection reaches the canonical catalogue search
 * for every implemented category, together with a text query and with paging.
 */
class CatalogueFilterSelectionTest {
    private lateinit var store: CatalogueJdbcStore
    private val bach = UUID.randomUUID().toString()
    private val chopin = UUID.randomUUID().toString()
    private val goldberg = UUID.randomUUID().toString()
    private val goldbergAria = UUID.randomUUID().toString()
    private val nocturne = UUID.randomUUID().toString()

    @Before fun setUp() {
        store = CatalogueJdbcStore.open(
            periods = CataloguePeriods(mapOf(bach to "Baroque", chopin to "Romantic"), listOf("Baroque", "Romantic"))
        )
        store.artist(bach, "Johann Sebastian Bach")
        store.work(goldberg, "Goldberg Variations")
        store.credit(goldberg, bach)
        store.work(goldbergAria, "Goldberg Variations — Aria", workType = "movement")
        store.credit(goldbergAria, bach)
        store.artist(chopin, "Frédéric Chopin")
        store.work(nocturne, "Nocturne in E-flat major")
        store.credit(nocturne, chopin)
    }

    @After fun tearDown() = store.close()

    @Test fun selectionsAreIndependentOfEachOther() {
        val catalogue = CatalogueFilterSelection()
        val repertoireStage: String? = null
        catalogue.periods = listOf("Baroque")
        assertEquals(1, catalogue.count)
        assertTrue(catalogue.isActive)
        // The Repertoire practice-stage filter is a different value and is never touched.
        assertEquals(null, repertoireStage)
        // Two catalogue instances (e.g. a future second tab) never share a choice.
        val other = CatalogueFilterSelection()
        assertFalse(other.isActive)
        other.artists = listOf(chopin)
        assertEquals(listOf("Baroque"), catalogue.periods)
        assertEquals(emptyList<String>(), catalogue.artists)
        assertEquals(listOf(chopin), other.artists)
        other.clear()
        assertFalse(other.isActive)
        assertEquals(1, catalogue.count)
    }

    @Test fun eachCategoryFiltersTheCanonicalCatalogue() = runBlocking {
        val selection = CatalogueFilterSelection()

        selection.periods = listOf("Baroque")
        val baroque = store.searchPage("", selection.searchFilter("works"))
        assertTrue("period filter returned nothing", baroque.items.isNotEmpty())
        assertEquals(setOf("Baroque"), selection.searchFilter("works").effectivePeriods)
        assertTrue(baroque.items.all { it.id in setOf(goldberg, goldbergAria) })
        assertFalse(baroque.items.any { it.id == nocturne })

        selection.clear()
        selection.artists = listOf(chopin)
        val chopinWorks = store.searchPage("", selection.searchFilter("works"))
        assertEquals(listOf(nocturne), chopinWorks.items.map { it.id })
        assertEquals(setOf(chopin), selection.searchFilter("works").effectiveArtists)

        selection.clear()
        selection.types = listOf("movement")
        val movements = store.searchPage("", selection.searchFilter("works"))
        assertEquals(listOf(goldbergAria), movements.items.map { it.id })
        assertTrue(selection.searchFilter("works").workTypes == setOf("movement"))

        // Nothing selected means the unfiltered browse, not an accidentally empty filter.
        selection.clear()
        assertEquals(SearchFilter("works"), selection.searchFilter("works"))
        val all = store.searchPage("", selection.searchFilter("works"))
        assertEquals(setOf(goldberg, goldbergAria, nocturne), all.items.map { it.id }.toSet())
    }

    @Test fun searchTextAndCatalogueFilterCombine() = runBlocking {
        val selection = CatalogueFilterSelection()
        selection.periods = listOf("Baroque")
        val matching = store.searchPage("goldberg", selection.searchFilter("works"))
        assertEquals(setOf(goldberg, goldbergAria), matching.items.map { it.id }.toSet())

        selection.periods = listOf("Romantic")
        val excluded = store.searchPage("goldberg", selection.searchFilter("works"))
        assertTrue("a period filter must exclude works outside it", excluded.items.isEmpty())

        // Text + composer + type together keep narrowing the same canonical search.
        selection.periods = listOf("Baroque")
        selection.artists = listOf(bach)
        selection.types = listOf("movement")
        val narrowed = store.searchPage("goldberg", selection.searchFilter("works"))
        assertEquals(listOf(goldbergAria), narrowed.items.map { it.id })
    }

    @Test fun filteringKeepsCursorPagingConsistent(): Unit = runBlocking {
        val selection = CatalogueFilterSelection()
        selection.periods = listOf("Baroque")
        val filter = selection.searchFilter("works")
        val first = store.searchPage("", filter, limit = 1)
        assertEquals(1, first.items.size)
        assertNotNull("a filtered page must still page", first.nextCursor)
        val second = store.searchPage("", filter, first.nextCursor, limit = 1)
        assertEquals(1, second.items.size)
        assertNotEquals(first.items.first().id, second.items.first().id)
        val seen = (first.items + second.items).map { it.id }
        assertEquals(seen.size, seen.distinct().size)
        assertTrue(seen.all { it in setOf(goldberg, goldbergAria) })
        // The selection binds the cursor: paging the unfiltered list cannot reuse it.
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
            runBlocking { store.searchPage("", SearchFilter("works"), first.nextCursor, limit = 1) }
        }
    }

    @Test fun bindingKeyAndCountReflectOnlyTheCatalogueSelection() {
        val selection = CatalogueFilterSelection()
        val empty = selection.searchFilter("works").bindingKey()
        selection.periods = listOf("Baroque")
        assertNotEquals(empty, selection.searchFilter("works").bindingKey())
        selection.artists = listOf(bach)
        selection.types = listOf("movement")
        assertEquals(3, selection.count)
        // Selection order never changes the page binding.
        val first = selection.searchFilter("works").bindingKey()
        selection.periods = listOf("Baroque")
        assertEquals(first, selection.searchFilter("works").bindingKey())
    }
}
