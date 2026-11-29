package com.opus.piano

import com.opus.piano.data.CatalogComposer
import com.opus.piano.data.CatalogWork
import com.opus.piano.data.canonicalCatalogueComposers
import com.opus.piano.data.catalogue.CataloguePeriods
import com.opus.piano.data.catalogue.SearchFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Gould1SearchFilterTest {
    private val bachId = "24f1766e-9635-4d58-a4d4-9413f9f98a4c"
    private val vivaldiId = "ad79836d-9849-44df-8789-180bbc823f3c"

    @Test fun curatedPeriodsAreReadWithoutInventingValues() {
        val periods = CataloguePeriods.parse(
            """[{"mbid":"$bachId","period":"Baroque"},{"mbid":"$vivaldiId","period":"Baroque"},{"mbid":"aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa","period":"Romantic"}]"""
        )
        assertEquals(listOf("Baroque", "Romantic"), periods.periods)
        assertEquals(listOf(bachId, vivaldiId), periods.composerIds(setOf("Baroque")))
        assertTrue(periods.composerIds(setOf("Modern")).isEmpty())
    }

    @Test fun malformedPeriodRowsAreIgnored() {
        val periods = CataloguePeriods.parse("""[{"mbid":"","period":"Baroque"},{"mbid":"$bachId"}]""")
        assertTrue(periods.byComposer.isEmpty())
        assertTrue(periods.periods.isEmpty())
    }

    @Test fun multiSelectFiltersChangeTheCursorBinding() {
        val base = SearchFilter(category = "works")
        val period = SearchFilter(category = "works", periods = setOf("Baroque"))
        val type = SearchFilter(category = "works", workTypes = setOf("movement"))
        val composer = SearchFilter(category = "works", artistIds = setOf(bachId))
        assertEquals(base, base.copy(artistIds = emptySet()))
        assertNotEquals(base.bindingKey(), period.bindingKey())
        assertNotEquals(period.bindingKey(), type.bindingKey())
        assertNotEquals(type.bindingKey(), composer.bindingKey())
        // Order of a multi-selection must not produce a different page binding.
        assertEquals(
            SearchFilter(periods = setOf("Baroque", "Romantic")).bindingKey(),
            SearchFilter(periods = setOf("Romantic", "Baroque")).bindingKey()
        )
    }

    @Test fun legacyAndMultiSelectArtistFiltersResolveTogether() {
        val filter = SearchFilter(artistId = bachId, artistIds = setOf(vivaldiId))
        assertEquals(setOf(bachId, vivaldiId), filter.effectiveArtists)
        assertEquals(setOf("Baroque", "Modern"), SearchFilter(period = "Baroque", periods = setOf("Modern")).effectivePeriods)
    }

    @Test(expected = IllegalArgumentException::class)
    fun unknownWorkTypeIsRejected() {
        SearchFilter(workTypes = setOf("invented"))
    }

    @Test fun duplicateLegacyComposersWithIdenticalEvidenceCollapse() {
        val first = CatalogComposer("152", "Antonio Salieri", "1750-08-18", "1825-05-07", "Classical")
        val second = CatalogComposer("999", "Antonio Salieri", "1750-08-18", "1825-05-07", "Classical")
        val works = listOf(
            CatalogWork("w1", first.id, "Falstaff"),
            CatalogWork("w2", first.id, "Tarare")
        )
        val (canonical, aliases) = canonicalCatalogueComposers(listOf(second, first), works)
        assertEquals(listOf(first), canonical)
        assertEquals(mapOf(second.id to first.id), aliases)
    }

    @Test fun sharedNameAloneIsNeverMerged() {
        val withoutEvidence = listOf(
            CatalogComposer("a", "Anonymous"),
            CatalogComposer("b", "Anonymous")
        )
        val (canonical, aliases) = canonicalCatalogueComposers(withoutEvidence, emptyList())
        assertEquals(2, canonical.size)
        assertTrue(aliases.isEmpty())

        val differentLives = listOf(
            CatalogComposer("c", "Antonio Salieri", "1750", "1825", "Classical"),
            CatalogComposer("d", "Antonio Salieri", "1749", "1825", "Classical")
        )
        val (kept, none) = canonicalCatalogueComposers(differentLives, emptyList())
        assertEquals(2, kept.size)
        assertTrue(none.isEmpty())
    }

    @Test fun canonicalComposerPrefersTheRowWithWorks() {
        val empty = CatalogComposer("111", "Antonio Vivaldi", "1678", "1741", "Baroque")
        val used = CatalogComposer("222", "Antonio Vivaldi", "1678", "1741", "Baroque")
        val (canonical, aliases) = canonicalCatalogueComposers(
            listOf(empty, used),
            listOf(CatalogWork("w", used.id, "The Four Seasons"))
        )
        assertEquals(listOf(used), canonical)
        assertEquals(mapOf(empty.id to used.id), aliases)
    }
}
