package com.opus.piano.data.catalogue

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Publishing a catalogue generation used to leave its predecessor on disk forever, so every
 *  upgrade, rebuild and restore permanently retained another ~273 MB copy. These cases pin the
 *  cleanup boundary: superseded generations go, everything else stays. */
class CatalogueGenerationsTest {
    private val base = "goldberg-catalogue.db"
    private val published = "$base.11111111-1111-4111-8111-111111111111"
    private val superseded = "$base.22222222-2222-4222-8222-222222222222"

    @Test fun supersededGenerationAndItsSidecarsAreCollected() {
        val names = listOf(published, "$published-wal", superseded, "$superseded-wal", "$superseded-shm", "$base.current")
        assertEquals(
            listOf(superseded, "$superseded-wal", "$superseded-shm"),
            CatalogueGenerations.obsolete(names, published, base),
        )
    }

    @Test fun publishedGenerationAndPointerAreNeverCollected() {
        val names = listOf(published, "$published-wal", "$published-shm", "$published-journal", "$base.current", "$base.current.bak")
        assertTrue(CatalogueGenerations.obsolete(names, published, base).isEmpty())
    }

    @Test fun journalBackupsMediaBundlesAndTheBareDatabaseAreNeverCandidates() {
        val names = listOf(
            published, "$base.current", base, "$base-wal", "$base-shm",
            "opus.db", "opus.db-wal", "opus.db-shm", "opus.db-journal",
            "backup-1.json", "export-33333333-3333-4333-8333-333333333333.json",
            "$superseded.malformed", "$base.evil", "unrelated.db.$superseded",
        )
        assertTrue(CatalogueGenerations.obsolete(names, published, base).isEmpty())
        // Also never collected while it is the published generation.
        assertFalse(base in CatalogueGenerations.obsolete(names, base, base))
    }

    @Test fun cleanupIsIdempotent() {
        val names = listOf(published, superseded, "$base.current")
        val first = CatalogueGenerations.obsolete(names, published, base)
        val remaining = names.filterNot { it in first }
        assertEquals(listOf(superseded), first)
        assertTrue(CatalogueGenerations.obsolete(remaining, published, base).isEmpty())
    }
}
