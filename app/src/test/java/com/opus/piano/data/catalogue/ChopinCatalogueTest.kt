package com.opus.piano.data.catalogue

import com.opus.piano.data.LearningStatus
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * JVM checks for the curated Chopin asset, its hierarchy and the shared multi-composer registry.
 * The same pipeline also feeds the Bach catalogue, so these tests guard the reusable contract.
 */
class ChopinCatalogueTest {
    private fun asset(path: String): File = listOf(
        "src/main/assets/$path",
        "app/src/main/assets/$path",
        "../app/src/main/assets/$path",
    ).map(::File).firstOrNull { it.isFile } ?: error("asset not found: $path")

    private fun catalogue(): ComposerCatalogue = ComposerCatalogue.parse(asset("chopin/chopin-catalogue.json").readText())

    @Test fun catalogueIdentifiesChopinAndUsesItsOwnAssetDirectory() {
        val catalogue = catalogue()
        assertEquals(ComposerCatalogue.CHOPIN_COMPOSER_ID, catalogue.composer.id)
        assertEquals("Frédéric Chopin", catalogue.composer.name)
        assertEquals("chopin", catalogue.assetDir)
        assertTrue(catalogue.composer.biography.isNotBlank())
        assertTrue(catalogue.composer.essentials.size >= 4)
    }

    @Test fun catalogueIsLargeAndIdentifiersAreUnique() {
        val catalogue = catalogue()
        assertTrue(catalogue.works.size >= 100)
        assertEquals(catalogue.works.size, catalogue.works.map { it.id }.toSet().size)
        assertEquals(catalogue.works.size, catalogue.works.map { it.catalog }.toSet().size)
        assertTrue(catalogue.works.all { it.id.startsWith("chopin-") })
    }

    @Test fun everyWorkBelongsToAPopulatedSet() {
        val catalogue = catalogue()
        val sets = catalogue.sets.map { it.id }.toSet()
        assertTrue(catalogue.works.all { it.set in sets })
        assertEquals(catalogue.works.size, catalogue.populatedSets.sumOf { catalogue.worksIn(it.id).size })
    }

    @Test fun preludesRemainOneWorkWithTwentyFourMovements() {
        val preludes = catalogue().work("chopin-preludes-op-28") ?: error("missing Op. 28")
        assertEquals(24, preludes.movements.size)
        assertEquals("Prelude no. 1 in C major", preludes.movements.first().title)
        assertEquals("Prelude no. 24 in D minor", preludes.movements.last().title)
        assertEquals(24, preludes.practiceMovements.size)
    }

    @Test fun nocturneOp27StaysOneWorkWithTwoMovements() {
        val op27 = catalogue().work("chopin-nocturne-op-27") ?: error("missing Op. 27")
        assertEquals("Two Nocturnes, Op. 27", op27.title)
        assertEquals(2, op27.movements.size)
        assertEquals(2, op27.practiceMovements.size)
        assertEquals(listOf("chopin-nocturne-op-27-m1", "chopin-nocturne-op-27-m2"), op27.movements.map { it.id })
    }

    @Test fun nocturneNo20IsOneWorkWithOneStablePracticeUnit() {
        val nocturne = catalogue().work("chopin-nocturne-b-49") ?: error("missing Nocturne no. 20")
        assertEquals("Nocturne no. 20 in C-sharp minor", nocturne.title)
        assertEquals(0, nocturne.movements.size)
        assertEquals(1, nocturne.practiceMovements.size)
        assertEquals("${nocturne.id}-m1", nocturne.practiceMovements.single().id)
        assertEquals(nocturne.title, nocturne.practiceMovements.single().title)
    }

    @Test fun etudesAreTwoWorksOfTwelve() {
        val catalogue = catalogue()
        assertEquals(12, catalogue.work("chopin-etudes-op-10")!!.movements.size)
        assertEquals(12, catalogue.work("chopin-etudes-op-25")!!.movements.size)
    }

    @Test fun balladesAndSonatasKeepHistoricallySeparateWorks() {
        val catalogue = catalogue()
        val ballades = catalogue.worksIn("ballades")
        assertEquals(4, ballades.size)
        assertTrue(ballades.all { it.movements.isEmpty() })
        val sonatas = catalogue.worksIn("sonatas")
        assertEquals(3, sonatas.size)
        assertTrue(sonatas.all { it.movements.size == 4 })
    }

    @Test fun aWorkWithoutMovementsStillHasOneStablePracticeUnit() {
        val ballade = catalogue().work("chopin-ballade-1") ?: error("missing Ballade no. 1")
        assertEquals(listOf("chopin-ballade-1-m1"), ballade.practiceMovements.map { it.id })
        assertEquals(ballade.title, ballade.practiceMovements.single().title)
    }

    @Test fun posthumousAndDoubtfulWorksAreLabelledAndSeparate() {
        val catalogue = catalogue()
        val posthumous = catalogue.work("chopin-fantaisie-impromptu")!!
        assertEquals("posthumous", posthumous.publication)
        assertTrue(posthumous.catalog.contains("posth"))
        val doubtful = catalogue.work("chopin-mazurka-b-4")!!
        assertTrue(doubtful.isDoubtful)
        assertTrue(catalogue.works.filter { it.confidence == "secure" }.none { it.isDoubtful })
    }

    @Test fun ensembleAndOrchestralWorksArePresent() {
        val instrumentation = catalogue().works.map { it.instrumentation }.toSet()
        assertTrue("Piano and orchestra" in instrumentation)
        assertTrue("Cello and piano" in instrumentation)
        assertTrue("Violin, cello and piano" in instrumentation)
        assertTrue("Voice and piano" in instrumentation)
    }

    @Test fun collectionsResolveToExistingWorks() {
        val catalogue = catalogue()
        assertEquals(4, catalogue.collections.size)
        val workIds = catalogue.works.map { it.id }.toSet()
        catalogue.collections.forEach { collection ->
            assertTrue(collection.entries.isNotEmpty())
            collection.entries.forEach { entry ->
                assertTrue(entry.composer.isNotBlank())
                entry.workId?.let { assertTrue(it in workIds) }
            }
        }
    }

    @Test fun artworkReferencesAreBundled() {
        val catalogue = catalogue()
        val manifest = JSONObject(asset("catalogue/artwork/manifest.json").readText()).getJSONObject("works")
        val referenced = catalogue.works.mapNotNull { it.artworkWorkId }
        assertTrue(referenced.isNotEmpty())
        referenced.forEach { assertNotNull("artwork $it is not bundled", manifest.optJSONObject(it)) }
    }

    @Test fun movementStatesDeriveTheWorkStateWithoutStoringASecondCopy() {
        assertEquals(LearningStatus.PLANNED, overallWorkState(3, emptyList()))
        assertEquals(LearningStatus.PLANNED, overallWorkState(3, listOf(LearningStatus.PLANNED)))
        assertEquals(LearningStatus.LEARNING, overallWorkState(3, listOf(LearningStatus.LEARNING)))
        assertEquals(LearningStatus.POLISHING, overallWorkState(3, listOf(LearningStatus.READY, LearningStatus.PLANNED)))
        assertEquals(LearningStatus.POLISHING, overallWorkState(3, listOf(LearningStatus.POLISHING)))
        assertEquals(LearningStatus.READY, overallWorkState(3,
            listOf(LearningStatus.READY, LearningStatus.READY, LearningStatus.READY)))
        assertEquals(LearningStatus.LEARNING, overallWorkState(3,
            listOf(LearningStatus.READY, LearningStatus.READY, LearningStatus.LEARNING)))
        val summary = WorkProgressSummary.of(4, listOf(LearningStatus.READY, LearningStatus.POLISHING))
        assertEquals(4, summary.total)
        assertEquals(2, summary.planned)
        assertEquals(1, summary.polishing)
        assertEquals(1, summary.ready)
        assertEquals(2, summary.started)
    }

    @Test fun theSharedRegistryServesBachAndChopinWithoutComposerSpecificCode() {
        val bach = ComposerCatalogue.parse(asset("bach/bach-catalogue.json").readText())
        val chopin = catalogue()
        val registry = ComposerCatalogues(mapOf("bach" to bach, "chopin" to chopin))
        assertEquals(bach.composer.id, registry.forComposer(ComposerCatalogue.BACH_COMPOSER_ID)?.composer?.id)
        assertEquals(chopin.composer.id, registry.forComposer(ComposerCatalogue.CHOPIN_COMPOSER_ID)?.composer?.id)
        assertEquals("bach-bwv-988", registry.work("bach-bwv-988")?.id)
        assertEquals("chopin-preludes-op-28", registry.work("chopin-preludes-op-28")?.id)
        assertEquals("chopin", registry.catalogueOfWork("chopin-ballade-1")?.assetDir)
        assertEquals("bach", registry.catalogueOfWork("bach-bwv-988")?.assetDir)
        assertEquals("hexameron", registry.collection("hexameron")?.id)
        assertNull(registry.forComposer("not-a-composer"))
        assertNull(registry.work("not-a-work"))
    }
}
