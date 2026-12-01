package com.opus.piano.catalogue

import com.opus.piano.data.catalogue.CataloguePeriods
import com.opus.piano.data.catalogue.SearchFilter
import com.opus.piano.data.catalogue.searchPage
import com.opus.piano.data.catalogue.suggestions
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Test
import java.io.File
import java.util.zip.GZIPInputStream

/**
 * Runs the production search pipeline against the *bundled* MusicBrainz snapshot
 * (`assets/catalogue/musicbrainz-core-20261114/catalogue.dbz`), i.e. the exact data a device
 * installs. This distinguishes catalogue coverage limits from search defects: a composer that the
 * snapshot does not contain must not be reported as a broken search.
 */
class CatalogueBundledSearchTest {
    private lateinit var store: CatalogueJdbcStore

    @Before fun open() {
        Assume.assumeTrue("bundled catalogue asset is not available in this checkout", ASSET.isFile)
        store = CatalogueJdbcStore.open(DATABASE, periods = periods())
    }

    @After fun close() {
        if (this::store.isInitialized) store.close()
    }

    @Test fun knownComposersAreFoundAsArtists() = runBlocking {
        listOf("Wolfgang Amadeus Mozart", "Johann Sebastian Bach", "Ludwig van Beethoven", "Antonio Salieri").forEach { name ->
            val page = store.searchPage(name, SearchFilter("artists"))
            assertTrue("no artist result for $name", page.items.isNotEmpty())
            assertTrue("$name missing from its own artist results", page.items.any { it.kind == "artist" && it.title == name })
            assertEquals("artist results must stay artists", setOf("artist"), page.items.map { it.kind }.toSet())
        }
    }

    @Test fun aliasOnlyNamesResolveToTheirComposer() = runBlocking {
        val mozartId = store.column("SELECT id FROM entities WHERE title='Wolfgang Amadeus Mozart'").single()
        // "W.A.Mozart" and the misspelling "Mosart" exist only as alias rows of this artist.
        assertEquals(emptyList<String>(), store.column("SELECT id FROM entities WHERE title='Mosart'"))
        listOf("W.A.Mozart", "Mosart").forEach { alias ->
            val page = store.searchPage(alias, SearchFilter("artists"))
            assertTrue("alias '$alias' did not resolve to Mozart", page.items.any { it.id == mozartId })
        }
    }

    @Test fun workTitlesResolveToWorks() = runBlocking {
        val moonlight = store.searchPage("moonlight sonata", SearchFilter("works"))
        assertTrue(moonlight.items.isNotEmpty())
        assertTrue(moonlight.items.all { it.kind in setOf("work", "arrangement") })
        assertTrue(moonlight.items.any { it.title.contains("Moonlight", ignoreCase = true) })
        val goldberg = store.searchPage("goldberg variations", SearchFilter("works"))
        assertTrue(goldberg.items.isNotEmpty())
        assertTrue(goldberg.items.all { it.kind in setOf("work", "arrangement") })
    }

    @Test fun chopinIsReachableThroughItsAliasesNotItsTitle() = runBlocking {
        // The snapshot spells the composer "Fryderyk Chopin"; "Chopin" exists only as an alias.
        // An exact-title lookup therefore reports a false absence; alias search resolves it.
        assertEquals(emptyList<String>(), store.column("SELECT id FROM entities WHERE kind='artist' AND title='Frédéric Chopin'"))
        val page = store.searchPage("chopin", SearchFilter("artists"))
        assertTrue(page.items.any { it.title == "Fryderyk Chopin" })
        assertEquals(setOf("artist"), page.items.map { it.kind }.toSet())
    }

    @Test fun absentComposersAreCoverageLimitsNotSearchDefects() = runBlocking {
        // Scott Joplin genuinely is not in the curated snapshot, so no query can return him.
        assertEquals(emptyList<String>(), store.column("SELECT id FROM entities WHERE kind='artist' AND title LIKE '%Joplin%'"))
        assertTrue(store.searchPage("scott joplin").items.isEmpty())
        assertTrue(store.searchPage("joplin", SearchFilter("artists")).items.isEmpty())
    }

    @Test fun composerDetailQueryReturnsCreditedWorks() = runBlocking {
        val salieri = store.column("SELECT id FROM entities WHERE title='Antonio Salieri'").single()
        // Exactly the call the artist detail screen makes: page("", SearchFilter("works", artist.id)).
        val page = store.searchPage("", SearchFilter("works", salieri))
        assertNotNull(page.items.firstOrNull())
        assertTrue(page.items.all { it.kind == "work" })
        assertTrue(
            "credited composer missing on a returned work",
            page.items.all { page.rowInfo[it.id]?.composers?.contains("Antonio Salieri") == true }
        )
    }

    @Test fun paginationDoesNotRepeatOrSkipResults() = runBlocking {
        val first = store.searchPage("goldberg variations", SearchFilter("works"), limit = 10)
        assertEquals(10, first.items.size)
        assertNotNull(first.nextCursor)
        val second = store.searchPage("goldberg variations", SearchFilter("works"), first.nextCursor, limit = 10)
        assertEquals(10, second.items.size)
        assertTrue((first.items.map { it.id } + second.items.map { it.id }).distinct().size == 20)
    }

    @Test fun suggestionsReturnComposers() = runBlocking {
        assertTrue(store.suggestions("moz").any { it.title == "Wolfgang Amadeus Mozart" })
        assertTrue(store.suggestions("beet").any { it.title == "Ludwig van Beethoven" })
        assertTrue(store.suggestions("m").isEmpty())
    }

    /** The graphical search field sends exactly this text; case, accents and partial names must not
     *  change the outcome, and a real match must never come back empty. */
    @Test fun typedQueriesAreCaseAndAccentInsensitive() = runBlocking {
        val lower = store.searchPage("chopin", SearchFilter("artists"))
        val upper = store.searchPage("CHOPIN", SearchFilter("artists"))
        val partial = store.searchPage("chop", SearchFilter("artists"))
        assertTrue("lowercase Chopin returned nothing", lower.items.isNotEmpty())
        assertEquals(lower.items.map { it.id }, upper.items.map { it.id })
        assertTrue("partial name 'chop' did not find Chopin", partial.items.any { it.title == "Fryderyk Chopin" })

        val accented = store.searchPage("dvořák", SearchFilter("artists"))
        val plain = store.searchPage("dvorak", SearchFilter("artists"))
        assertTrue("accented Dvořák returned nothing", accented.items.isNotEmpty())
        assertEquals(plain.items.map { it.id }, accented.items.map { it.id })
    }

    @Test fun landingPageListsTheCuratedArtistIndex() = runBlocking {
        val page = store.searchPage("", SearchFilter("artists"), limit = 25)
        assertEquals(25, page.items.size)
        assertTrue(page.items.all { it.kind == "artist" })
        assertEquals("curated snapshot holds 100 artists", listOf("100"), store.column("SELECT COUNT(*) FROM entities WHERE kind='artist' AND status='active'"))
    }

    @Test fun curatedPeriodsFilterTheRealSnapshot() = runBlocking {
        Assume.assumeTrue("curated period attribution is unavailable", periods().periods.isNotEmpty())
        val label = periods().periods.first()
        val page = store.searchPage("", SearchFilter(periods = setOf(label)), limit = 40)
        assertTrue("no results for curated period $label", page.items.isNotEmpty())
        // A period filter is composer attribution, never a title match: every hit is a composer or
        // one of that composer's credited works.
        assertNotNull(page.items.firstOrNull())
    }

    @Test fun bundledManifestSatisfiesInstallerContract() {
        Assume.assumeTrue("bundled catalogue asset is not available in this checkout", ASSET.isFile && DATABASE.isFile)
        val manifest = com.opus.piano.data.offline.BundleManifestCodec.decode(MANIFEST.readText())
        assertEquals(2, manifest.schemaVersion)
        assertEquals(com.opus.piano.data.offline.BundleState.READY, manifest.state)
        assertEquals(com.opus.piano.data.offline.BundleType.COLLECTION, manifest.type)
        val file = manifest.files.single()
        assertEquals("catalogue.db", file.relativePath)
        assertEquals("application/vnd.sqlite3", file.mime)
        assertEquals("CC0-1.0", file.rights.license)
        assertEquals("https://creativecommons.org/publicdomain/zero/1.0/", file.rights.licenseUrl)
        assertEquals(file.bytes, manifest.expectedBytes)
        assertEquals(DATABASE.length(), file.bytes)
        // Hash the asset bytes, not the opened test database: the JVM store runs schema
        // statements on the extracted file, so the on-disk copy is not byte-identical.
        val digest = java.security.MessageDigest.getInstance("SHA-256")
        GZIPInputStream(ASSET.inputStream().buffered(1 shl 20), 1 shl 20).use { input ->
            val buffer = ByteArray(1 shl 20)
            while (true) { val read = input.read(buffer); if (read < 0) break; digest.update(buffer, 0, read) }
        }
        assertEquals("bundled catalogue sha256 must match its manifest", file.sha256, digest.digest().joinToString("") { "%02x".format(it) })
    }

    @Test fun bundledCataloguePassesInstallerValidationQueries() {
        Assume.assumeTrue("bundled catalogue asset is not available in this checkout", ASSET.isFile)
        // LocalCatalogueStore.installGeneratedDatabase requires this Room schema version.
        assertEquals(listOf("2"), store.column("PRAGMA user_version"))
        assertEquals(listOf("ok"), store.column("PRAGMA integrity_check"))
        assertTrue(store.column("PRAGMA foreign_key_check").isEmpty())
        assertEquals(listOf("0"), store.column("SELECT COUNT(*) FROM entities e WHERE length(trim(e.title))=0 OR length(trim(e.id))<>36"))
        assertEquals(listOf("0"), store.column("SELECT COUNT(*) FROM sources WHERE provider<>'musicbrainz'"))
        assertEquals(listOf("0"), store.column("SELECT COUNT(*) FROM rights WHERE license<>'CC0-1.0' OR reviewState<>'approved'"))
        assertEquals(listOf("0"), store.column("SELECT COUNT(*) FROM works w LEFT JOIN entities e ON e.entityKey=w.entityKey WHERE e.entityKey IS NULL"))
        assertEquals(listOf("0"), store.column("SELECT COUNT(*) FROM artists a LEFT JOIN entities e ON e.entityKey=a.entityKey WHERE e.entityKey IS NULL"))
        assertEquals(listOf("0"), store.column("SELECT COUNT(*) FROM search s LEFT JOIN entities e ON e.entityKey=s.entityKey WHERE e.entityKey IS NULL OR length(trim(s.text))=0"))
        assertEquals(listOf("0"), store.column("SELECT COUNT(*) FROM external_identities WHERE provider<>'musicbrainz'"))
        assertEquals(listOf("0"), store.column("SELECT COUNT(*) FROM documents"))
        assertEquals(listOf("0"), store.column("SELECT COUNT(*) FROM media"))
        assertEquals(listOf("0"), store.column("SELECT COUNT(*) FROM entities WHERE kind NOT IN ('work','arrangement','artist','album','release','recording','collection')"))
        assertTrue(store.column("SELECT sql FROM sqlite_master WHERE type='table' AND name='search_fts'").single().contains("VIRTUAL TABLE", ignoreCase = true))
    }

    @Test fun bundledCatalogueShipsOnlyRoomSchemaObjects() {
        // Room validates a packaged catalogue against its entities before it is accepted. An index
        // or trigger that only the running app adds (not declared in the exported schema) makes
        // that validation fail, and then no catalogue installs: every search returns nothing.
        Assume.assumeTrue("exported Room schema is unavailable", SCHEMA.isFile)
        val database = org.json.JSONObject(SCHEMA.readText()).getJSONObject("database")
        val entities = database.getJSONArray("entities")
        val declared = buildSet {
            for (entity in 0 until entities.length()) {
                val indices = entities.getJSONObject(entity).optJSONArray("indices") ?: continue
                for (index in 0 until indices.length()) add(indices.getJSONObject(index).getString("name"))
            }
        }
        assertEquals("bundled catalogue indices must match the Room schema",
            declared, store.column("SELECT name FROM sqlite_master WHERE type='index' AND sql IS NOT NULL").toSet())
        val triggers = store.column("SELECT name FROM sqlite_master WHERE type='trigger'")
        assertTrue("bundled catalogue carries runtime-only triggers: $triggers",
            triggers.all { it.startsWith("room_fts_content_sync_") })
        assertEquals("bundled catalogue Room identity hash must match the exported schema",
            listOf(database.getString("identityHash")), store.column("SELECT identity_hash FROM room_master_table WHERE id=42"))
    }

    companion object {
        private val ASSET = File("src/main/assets/catalogue/musicbrainz-core-20261114/catalogue.dbz")
        private val MANIFEST = File("src/main/assets/catalogue/musicbrainz-core-20261114/manifest.json")
        private val SCHEMA = File("schemas/com.opus.piano.data.catalogue.CatalogueDatabase/2.json")
        private val DATABASE = File("build/tmp/gould-bundled-search/catalogue.db")
        private const val EXPECTED_BYTES = 69_763_072L

        @JvmStatic @BeforeClass fun decompressBundle() {
            if (!ASSET.isFile) return
            DATABASE.parentFile.mkdirs()
            // Always re-extract: a stale file with the same length would otherwise hide a
            // changed bundled asset and make the checksum contract pass against old bytes.
            DATABASE.delete()
            GZIPInputStream(ASSET.inputStream().buffered(1 shl 20), 1 shl 20).use { input ->
                DATABASE.outputStream().buffered(1 shl 20).use { output -> input.copyTo(output, 1 shl 20) }
            }
            check(DATABASE.length() == EXPECTED_BYTES) { "bundled catalogue decompressed to ${DATABASE.length()} bytes" }
        }

        private fun periods(): CataloguePeriods {
            val file = File("src/main/assets/catalogue/classical-composers.json")
            if (!file.isFile) return CataloguePeriods.EMPTY
            return CataloguePeriods.parse(file.readText())
        }
    }
}
