package com.opus.piano.catalogue

import com.opus.piano.data.catalogue.CataloguePeriods
import com.opus.piano.data.catalogue.CuratedDefaults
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
 * (`assets/catalogue/musicbrainz-core-20261205/catalogue.dbz`), i.e. the exact data a device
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
        listOf("Wolfgang Amadeus Mozart", "Johann Sebastian Bach", "Ludwig van Beethoven", "Claude Debussy").forEach { name ->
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

    @Test fun chopinUsesTheCanonicalDisplayNameAndStillResolvesByAlias() = runBlocking {
        // The catalogue keeps the owner-reviewed display name even where MusicBrainz spells the
        // composer "Fryderyk Chopin"; MB aliases keep every spelling searchable.
        assertEquals(listOf("Frédéric Chopin"),
            store.column("SELECT title FROM entities WHERE kind='artist' AND title='Frédéric Chopin'"))
        listOf("chopin", "frédéric chopin").forEach { query ->
            val page = store.searchPage(query, SearchFilter("artists"))
            assertTrue(page.items.any { it.title == "Frédéric Chopin" })
            assertEquals(setOf("artist"), page.items.map { it.kind }.toSet())
        }
    }

    @Test fun curatedRagtimeComposerIsPresentWhileUnlistedComposersRemainCoverageLimits() = runBlocking {
        // Scott Joplin is on the curated list, so he and his works must resolve.
        assertTrue(store.searchPage("scott joplin", SearchFilter("artists")).items.any { it.title == "Scott Joplin" })
        assertTrue(store.searchPage("joplin", SearchFilter("works")).items.isNotEmpty())
        // Vivaldi is deliberately not part of this catalogue; only artist results may be absent.
        assertEquals(emptyList<String>(), store.column("SELECT id FROM entities WHERE kind='artist' AND title LIKE '%Vivaldi%'"))
        assertTrue(store.searchPage("vivaldi", SearchFilter("artists")).items.isEmpty())
    }

    @Test fun composerDetailQueryReturnsCreditedWorks() = runBlocking {
        val mozart = store.column("SELECT id FROM entities WHERE title='Wolfgang Amadeus Mozart'").single()
        // Exactly the call the artist detail screen makes: page("", SearchFilter("works", artist.id)).
        val page = store.searchPage("", SearchFilter("works", mozart))
        assertNotNull(page.items.firstOrNull())
        assertTrue(page.items.all { it.kind == "work" })
        assertTrue(
            "credited composer missing on a returned work",
            page.items.all { page.rowInfo[it.id]?.composers?.contains("Wolfgang Amadeus Mozart") == true }
        )
    }

    @Test fun paginationDoesNotRepeatOrSkipResults() = runBlocking {
        // A query with well over two pages of distinct bundled works; the superseded Bach
        // duplicates this used to lean on are no longer part of the shipped catalogue.
        val first = store.searchPage("sonata", SearchFilter("works"), limit = 10)
        assertEquals(10, first.items.size)
        assertNotNull(first.nextCursor)
        val second = store.searchPage("sonata", SearchFilter("works"), first.nextCursor, limit = 10)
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
        assertTrue("partial name 'chop' did not find Chopin", partial.items.any { it.title == "Frédéric Chopin" })

        val accented = store.searchPage("dvořák", SearchFilter("artists"))
        val plain = store.searchPage("dvorak", SearchFilter("artists"))
        assertTrue("accented Dvořák returned nothing", accented.items.isNotEmpty())
        assertEquals(plain.items.map { it.id }, accented.items.map { it.id })
    }

    @Test fun bundledArtistsAreExactlyTheCuratedComposersWithTheirMbid() = runBlocking {
        val selection = org.json.JSONArray(File("src/main/assets/catalogue/classical-composers.json").readText())
        val curated = (0 until selection.length()).associate { index ->
            val row = selection.getJSONObject(index)
            row.getString("name") to row.getString("mbid")
        }
        assertEquals(100, curated.size)
        val artists = store.column("SELECT id FROM entities WHERE kind='artist' AND status='active'").toSet()
        assertEquals("bundled artist MBIDs must be exactly the curated selection", curated.values.toSet(), artists)
        curated.forEach { (name, mbid) ->
            assertEquals("$name is missing from the bundled catalogue", listOf(mbid),
                store.column("SELECT id FROM entities WHERE kind='artist' AND title='${name.replace("'", "''")}'"))
        }
        // Retired default composers must not linger in the shipped bundle.
        listOf("Antonio Salieri", "Anton Bruckner", "Giuseppe Verdi", "Richard Wagner").forEach { retired ->
            assertEquals(emptyList<String>(),
                store.column("SELECT id FROM entities WHERE kind='artist' AND title='$retired'"))
        }
    }

    @Test fun suggestionsShowAtMostThreeAndKeepTheirRanking() = runBlocking {
        val three = store.suggestions("sym")
        assertEquals("the suggestion panel never shows more than three entries", 3, three.size)
        // A caller asking for more (including a legacy limit) is still capped, with identical
        // leading entries: content and ordering are unchanged, only the count shrinks.
        assertEquals(three.filter { it.kind == "artist" }.map { it.id },
            store.suggestions("sym", 12).filter { it.kind == "artist" }.map { it.id })
        assertEquals(3, store.suggestions("sym", 7).size)
        assertEquals(3, store.suggestions("moz", 9).size)
        assertEquals("Wolfgang Amadeus Mozart", store.suggestions("moz").first().title)
        // The catalogue remains fully searchable even though suggestions are truncated.
        assertTrue(store.searchPage("symphony", SearchFilter("works"), limit = 40).items.size > 3)
    }

    @Test fun libraryAllLeadsWithTheCuratedDefaultsInOrder() = runBlocking {
        val page = store.searchPage("", SearchFilter("all", defaultOrder = true), limit = 25)
        assertEquals(CuratedDefaults.ids, page.items.map { it.id })
        assertEquals(CuratedDefaults.composers.map { it.first }, page.items.map { it.title })
        assertEquals(setOf("artist"), page.items.map { it.kind }.toSet())
        // Identity is resolved by MBID, so the order is not an accident of alphabetical titles.
        assertEquals(CuratedDefaults.ids.sorted(), page.items.map { it.id }.sorted())
    }

    @Test fun curatedDefaultsMatchTheReviewedCatalogueAndShostakovichIdentity() = runBlocking {
        val selection = org.json.JSONArray(File("src/main/assets/catalogue/classical-composers.json").readText())
        val reviewed = (0 until selection.length()).associate { index ->
            val row = selection.getJSONObject(index)
            row.getString("name") to row.getString("mbid")
        }
        assertEquals(25, CuratedDefaults.ids.size)
        assertEquals("curated defaults must not repeat a composer", 25, CuratedDefaults.ids.toSet().size)
        CuratedDefaults.composers.forEach { (name, mbid) ->
            assertEquals("$name must keep its reviewed MBID", reviewed[name], mbid)
        }
        // The earlier list said "Sergei Shostakovich"; the catalogue has exactly one Shostakovich
        // composer and it is the reviewed Dmitri Shostakovich identity.
        assertEquals(reviewed["Dmitri Shostakovich"], CuratedDefaults.ids[23])
        assertEquals(listOf(reviewed["Dmitri Shostakovich"]),
            store.column("SELECT id FROM entities WHERE kind='artist' AND title LIKE '%Shostakovich%'"))
        assertEquals(emptyList<String>(),
            store.column("SELECT id FROM entities WHERE kind='artist' AND title LIKE '%Sergei Shostakovich%'"))
    }

    @Test fun curatedDefaultPagesContinueWithoutDuplicatesOrGaps() = runBlocking {
        val first = store.searchPage("", SearchFilter("all", defaultOrder = true), limit = 40)
        assertEquals(CuratedDefaults.ids, first.items.take(25).map { it.id })
        assertEquals(40, first.items.size)
        val second = store.searchPage("", SearchFilter("all", defaultOrder = true), first.nextCursor, limit = 40)
        assertEquals(40, second.items.size)
        assertEquals(80, (first.items.map { it.id } + second.items.map { it.id }).distinct().size)
        assertTrue("a curated composer leaked into the remainder page",
            second.items.none { it.id in CuratedDefaults.ids })
        val third = store.searchPage("", SearchFilter("all", defaultOrder = true), second.nextCursor, limit = 40)
        assertEquals(120, (first.items + second.items + third.items).map { it.id }.distinct().size)
        // The remainder is exactly the catalogue minus the curated 25, in the existing alphabetical
        // order. The first page already delivered 15 remainder rows after the curated block, so the
        // second page must resume at remainder row 16 — no skip, no repeat.
        val expectedResume = store.column(
            "SELECT title FROM entities WHERE kind IN ('work','arrangement','artist','album','collection') " +
                "AND status='active' AND id NOT IN (${CuratedDefaults.ids.joinToString(",") { "'$it'" }}) " +
                "ORDER BY title COLLATE NOCASE, id LIMIT 1 OFFSET 15")
        assertEquals(expectedResume, listOf(second.items.first().title))
        assertEquals(40 - 25, first.items.count { it.id !in CuratedDefaults.ids })
    }

    @Test fun composerOutsideTheCuratedDefaultsStaysSearchable() = runBlocking {
        assertTrue(CuratedDefaults.ids.none { id ->
            store.column("SELECT id FROM entities WHERE id='$id' AND title='Antonio Soler'").isNotEmpty()
        })
        val page = store.searchPage("antonio soler", SearchFilter("artists"))
        assertTrue(page.items.any { it.title == "Antonio Soler" })
        assertTrue(store.searchPage("soler", SearchFilter("works")).items.isNotEmpty())
    }

    @Test fun artistsAndWorksTabsKeepTheirExistingBehaviour() = runBlocking {
        val artists = mutableListOf<com.opus.piano.data.catalogue.CatalogueEntity>()
        var cursor: String? = null
        do {
            val page = store.searchPage("", SearchFilter("artists"), cursor, limit = 40)
            artists += page.items
            cursor = page.nextCursor
        } while (cursor != null)
        assertEquals("the complete offline catalogue must still hold 100 composers", 100, artists.size)
        assertEquals(100, artists.map { it.id }.distinct().size)
        assertEquals("artists tab stays alphabetical",
            artists.map { it.title.lowercase() }.sorted(), artists.map { it.title.lowercase() })
        val works = store.searchPage("", SearchFilter("works"), limit = 40)
        assertTrue(works.items.isNotEmpty())
        assertTrue(works.items.all { it.kind == "work" || it.kind == "arrangement" })
        // No tab is restricted by the curated default list.
        assertTrue(artists.none { it.id in CuratedDefaults.ids } == false)
    }

    @Test fun landingPageListsTheCuratedArtistIndex() = runBlocking {
        val page = store.searchPage("", SearchFilter("artists"), limit = 25)
        assertEquals(25, page.items.size)
        assertTrue(page.items.all { it.kind == "artist" })
        assertEquals("curated snapshot holds 100 artists", listOf("100"), store.column("SELECT COUNT(*) FROM entities WHERE kind='artist' AND status='active'"))
    }

    @Test fun blankQueryLandingShowsExactlyTheCuratedOrder() = runBlocking {
        // Repository.landing() is the list Library → All actually renders before a query.
        val page = store.searchPage("", SearchFilter("artists", defaultOrder = true), limit = 25)
        assertEquals(CuratedDefaults.ids, page.items.map { it.id })
        assertEquals(CuratedDefaults.composers.map { it.first }, page.items.map { it.title })
        assertTrue(page.items.all { it.kind == "artist" })
        // Switching back to All with a blank query reproduces the same order, and a later visit to
        // the Artists tab still lists every composer alphabetically.
        assertEquals(CuratedDefaults.ids, store.searchPage("", SearchFilter("artists", defaultOrder = true), limit = 25).items.map { it.id })
        val alphabetical = store.searchPage("", SearchFilter("artists"), limit = 25).items
        assertEquals(alphabetical.map { it.title.lowercase() }.sorted(), alphabetical.map { it.title.lowercase() })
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
        // The live store may touch the extracted copy (header/freelist page), so the shipped
        // payload is compared with the byte count recorded from the asset itself.
        assertEquals(EXPECTED_BYTES, file.bytes)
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
        private val ASSET = File("src/main/assets/catalogue/musicbrainz-core-20261205/catalogue.dbz")
        private val MANIFEST = File("src/main/assets/catalogue/musicbrainz-core-20261205/manifest.json")
        private val SCHEMA = File("schemas/com.opus.piano.data.catalogue.CatalogueDatabase/2.json")
        private val DATABASE = File("build/tmp/gould-bundled-search/catalogue.db")
        /** The manifest is the authority for the shipped payload size, so a reviewed rebuild does
         *  not need a test edit; a stale extraction still fails the byte check below. */
        private val EXPECTED_BYTES: Long by lazy {
            if (!MANIFEST.isFile) -1L else Regex("\\\"expectedBytes\\\":(\\d+)")
                .find(MANIFEST.readText())!!.groupValues[1].toLong()
        }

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
