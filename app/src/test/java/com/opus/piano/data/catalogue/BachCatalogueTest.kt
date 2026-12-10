package com.opus.piano.data.catalogue

import com.opus.piano.data.LearningStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** JVM checks for the reviewed catalogue asset, its hierarchy and the work progress projection. */
class BachCatalogueTest {
    private fun asset(): File = listOf(
        "src/main/assets/bach/bach-catalogue.json",
        "app/src/main/assets/bach/bach-catalogue.json",
        "../app/src/main/assets/bach/bach-catalogue.json",
    ).map(::File).firstOrNull { it.isFile } ?: error("catalogue asset not found")

    private fun catalogue(): BachCatalogue = BachCatalogue.parse(asset().readText())

    @Test fun catalogueShipsTwoHundredUniqueWorks() {
        val catalogue = catalogue()
        assertEquals(200, catalogue.works.size)
        assertEquals(200, catalogue.works.map { it.bwv }.toSet().size)
        assertEquals(200, catalogue.works.map { it.id }.toSet().size)
        assertEquals("Johann Sebastian Bach", catalogue.composer.name)
    }

    @Test fun everyWorkBelongsToAPopulatedSet() {
        val catalogue = catalogue()
        val sets = catalogue.sets.map { it.id }.toSet()
        assertTrue(catalogue.works.all { it.set in sets })
        assertEquals(catalogue.works.size, catalogue.populatedSets.sumOf { catalogue.worksIn(it.id).size })
    }

    @Test fun goldbergIsOneWorkWithAriaAndThirtyVariations() {
        val goldberg = catalogue().work("bach-bwv-988") ?: error("missing Goldberg")
        assertEquals(31, goldberg.movements.size)
        assertEquals("Aria", goldberg.movements.first().title)
        assertEquals("Variatio 30", goldberg.movements.last().title)
    }

    @Test fun worksWithoutMovementsAreSupported() {
        val catalogue = catalogue()
        val single = catalogue.works.filter { it.movements.isEmpty() }
        assertTrue(single.isNotEmpty())
        assertTrue(single.any { it.bwv == "BWV 772" })
        assertEquals(0, catalogue.movementCount - catalogue.works.sumOf { it.movements.size })
    }

    @Test fun singleMovementWorksAreOnePracticeUnitWithAStableId() {
        val catalogue = catalogue()
        val single = catalogue.work("bach-bwv-772") ?: error("missing BWV 772")
        assertTrue(single.movements.isEmpty())
        val units = single.practiceMovements
        assertEquals(1, units.size)
        assertEquals("bach-bwv-772-m1", units.single().id)
        assertEquals(single.title, units.single().title)
        // A work with an explicit movement list keeps exactly those movements.
        val goldberg = catalogue.work("bach-bwv-988") ?: error("missing Goldberg")
        assertEquals(31, goldberg.practiceMovements.size)
        assertEquals(goldberg.movements.map { it.id }, goldberg.practiceMovements.map { it.id })
    }

    @Test fun overallWorkStateIsDerivedFromMovementStates() {
        assertEquals(LearningStatus.PLANNED, overallWorkState(3, emptyList()))
        assertEquals(LearningStatus.PLANNED, overallWorkState(3, listOf(LearningStatus.PLANNED)))
        assertEquals(LearningStatus.LEARNING,
            overallWorkState(3, listOf(LearningStatus.LEARNING, LearningStatus.READY)))
        assertEquals(LearningStatus.POLISHING,
            overallWorkState(3, listOf(LearningStatus.POLISHING, LearningStatus.PLANNED)))
        // Ready only when every movement is Ready; a partly ready work is still polishing.
        assertEquals(LearningStatus.POLISHING,
            overallWorkState(2, listOf(LearningStatus.READY)))
        assertEquals(LearningStatus.READY,
            overallWorkState(2, listOf(LearningStatus.READY, LearningStatus.READY)))
        assertEquals(LearningStatus.PLANNED, overallWorkState(0, emptyList()))
    }

    @Test fun arrangementsAndDoubtfulAttributionsStayLabelled() {
        val catalogue = catalogue()
        val arrangements = catalogue.works.filter { it.arrangement }
        assertEquals(16, arrangements.size)
        assertTrue(arrangements.all { it.note.isNotBlank() })
        assertTrue(catalogue.works.any { it.isDoubtful })
        assertTrue(catalogue.works.filter { it.doubtful }.all { it.confidence == "doubtful" })
    }

    @Test fun notebooksAreCollectionsWithTheirOwnAttributions() {
        val catalogue = catalogue()
        assertEquals(listOf("amb-1722", "amb-1725"), catalogue.collections.map { it.id })
        val workIds = catalogue.works.map { it.id }.toSet()
        catalogue.collections.forEach { collection ->
            assertTrue(collection.entries.isNotEmpty())
            collection.entries.mapNotNull { it.workId }.forEach { assertTrue(it in workIds) }
        }
        val composers = catalogue.collections[1].entries.map { it.composer }.toSet()
        assertTrue(composers.any { it != "Johann Sebastian Bach" })
        assertTrue(composers.contains("Unknown"))
    }

    @Test fun collectionArtworkIsBundledAndAttributed() {
        catalogue().collections.forEach { collection ->
            val image = collection.image ?: error("missing collection image for ${collection.id}")
            assertTrue(File("src/main/assets/${image.asset}").isFile ||
                File("app/src/main/assets/${image.asset}").isFile)
            assertTrue(image.license.isNotBlank() && image.attribution.isNotBlank())
            assertTrue(image.sourceUrl.startsWith("https://commons.wikimedia.org/"))
        }
    }

    @Test fun progressSummaryAggregatesMovementStates() {
        val statuses = listOf(LearningStatus.READY, LearningStatus.READY, LearningStatus.POLISHING,
            LearningStatus.LEARNING)
        val summary = WorkProgressSummary.of(10, statuses)
        assertEquals(10, summary.total)
        assertEquals(2, summary.ready)
        assertEquals(1, summary.polishing)
        assertEquals(1, summary.learning)
        assertEquals(6, summary.planned)
        assertEquals(4, summary.started)
    }

    @Test fun progressSummaryTreatsMissingRowsAsToLearn() {
        val summary = WorkProgressSummary.of(24, emptyList())
        assertEquals(24, summary.planned)
        assertEquals(0, summary.started)
    }

    @Test fun unknownIdsNeverResolve() {
        val catalogue = catalogue()
        assertEquals(null, catalogue.work("bach-bwv-0000"))
        assertEquals(null, catalogue.movement("bach-bwv-988", "missing"))
        assertFalse(catalogue.works.isEmpty())
    }
}
