package com.opus.piano

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.opus.piano.data.catalogue.GouldCatalogueStore
import com.opus.piano.data.catalogue.SearchText
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Instrumentation checks for the production v3 catalogue store (owner/device execution). */
@RunWith(AndroidJUnit4::class)
class GouldCatalogueStoreTest {
    private lateinit var store: GouldCatalogueStore
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Before fun install() {
        store = GouldCatalogueStore(context)
        assertTrue("bundled v3 catalogue must install", runBlocking { store.ensureInstalled() })
    }

    @Test fun snapshotHasCanonicalCountsAndCids() {
        val snapshot = store.snapshot()
        assertEquals(100, snapshot.composers.size)
        assertEquals(324, snapshot.works.size)
        assertEquals(602, snapshot.movements.size)
        assertEquals(6, snapshot.collections.size)
        assertTrue(snapshot.composers.all { it.cid.startsWith("gould:composer:") })
        assertTrue(snapshot.works.all { it.cid.startsWith("gould:work:") })
        assertTrue(snapshot.movements.all { it.cid.startsWith("gould:movement:") })
        assertTrue(snapshot.movements.all { it.workCid.startsWith("gould:work:") })
    }

    @Test fun legacyAliasesResolveAndUnknownIdsArePreserved() {
        val bach = "24f1766e-9635-4d58-a4d4-9413f9f98a4c"
        val cid = store.resolve(bach, "composer")
        assertNotNull(cid)
        assertTrue(cid!!.startsWith("gould:composer:"))
        val aliases = store.aliasesOf(bach, "composer")
        assertTrue(aliases.contains(cid))
        assertTrue(aliases.contains(bach))
        assertEquals(setOf("unknown-legacy-id"), store.aliasesOf("unknown-legacy-id", "work"))
        assertEquals(null, store.resolve("unknown-legacy-id", "work"))
        // Only exact verified identifiers resolve; display names are never fuzzy-matched.
        assertEquals(null, store.resolve("Johann Sebastian Bach", "composer"))
        assertEquals(null, store.resolve("Bach", "composer"))
    }

    @Test fun searchCoversComposersWorksAccentsAndCatalogueNumbers() {
        val bach = store.searchRaw("Bach")
        assertTrue(bach.any { it.kind == "composer" })
        assertTrue("searching a composer expands to works", bach.any { it.kind == "work" })
        assertTrue(store.searchRaw("Frederic Chopin").any { it.kind == "composer" })
        assertTrue(store.searchRaw("mazurka").any { it.kind == "work" })
        assertTrue(store.searchRaw("BWV 988").isNotEmpty())
        assertTrue(store.searchRaw("Étude").any { it.kind == "movement" })
        assertTrue(store.searchRaw("   ").isEmpty())
        assertEquals("bwv 988", SearchText.normalize("BWV988"))
    }

    @Test fun collectionsAndAssetManifestsResolveByCidOrLegacyId() {
        val snapshot = store.snapshot()
        assertTrue(snapshot.collections.all { it.entries.isNotEmpty() })
        val firstWork = snapshot.works.first()
        val portrait = snapshot.composers.first().let { store.portraitEntry(it.cid) }
        assertNotNull(portrait)
        val legacyWork = store.legacyIdsFor(firstWork.cid, "work").firstOrNull()
        if (legacyWork != null) {
            val byLegacy = store.artworkEntry(legacyWork)
            assertEquals(store.artworkEntry(firstWork.cid)?.optString("asset"), byLegacy?.optString("asset"))
        }
    }

    @Test fun reinstallIsIdempotentAndKeepsThePublishedGeneration() {
        assertTrue(runBlocking { store.ensureInstalled() })
        val again = GouldCatalogueStore(context)
        assertTrue(runBlocking { again.ensureInstalled() })
        assertFalse(again.snapshot().composers.isEmpty())
    }

    @Test fun corruptedInstalledDatabaseIsReplacedByTheValidatedBundledPackage() {
        val installed = java.io.File(context.filesDir, "catalogue-v3/catalogue.db")
        assertTrue("installed v3 database must exist", installed.isFile)
        installed.writeText("corrupted-installation")
        val recovery = GouldCatalogueStore(context)
        assertTrue("a mismatched installed database must be revalidated and replaced", runBlocking { recovery.ensureInstalled() })
        assertEquals(100, recovery.snapshot().composers.size)
        assertEquals(324, recovery.snapshot().works.size)
    }
}
