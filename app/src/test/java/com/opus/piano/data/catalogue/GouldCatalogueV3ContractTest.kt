package com.opus.piano.data.catalogue

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.security.MessageDigest
import java.sql.Connection
import java.sql.DriverManager

/**
 * JVM contract checks for the shipped Gould Catalogue 2.0 package. The production
 * [GouldCatalogueStore] uses Android SQLite; these checks open the same bundled file with the
 * host SQLite driver and run the same SQL shapes the store uses (counts, CID grammar, verified
 * legacy aliases, FTS accent search and composer→work expansion, movement ordering, collections).
 */
class GouldCatalogueV3ContractTest {
    private val dir = File("src/main/assets/catalogue/gould-catalogue-v3")
    private val cidRegex = Regex("^gould:(composer|work|collection|movement):[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$")
    private val bachMbid = "24f1766e-9635-4d58-a4d4-9413f9f98a4c"

    private fun <T> connect(block: (Connection) -> T): T =
        DriverManager.getConnection("jdbc:sqlite:${File(dir, "catalogue.db").absolutePath}").use { db ->
            try { block(db) } finally { db.close() }
        }

    private fun digest(file: File): String =
        MessageDigest.getInstance("SHA-256").digest(file.readBytes()).joinToString("") { "%02x".format(it) }

    @Test fun manifestDigestMatchesTheBundledDatabase() {
        val manifest = org.json.JSONObject(File(dir, "manifest.json").readText())
        assertEquals(1, manifest.getInt("formatVersion"))
        assertEquals(3, manifest.getInt("schemaVersion"))
        assertEquals("catalogue.db", manifest.getString("database"))
        assertEquals(digest(File(dir, "catalogue.db")), manifest.getString("sha256"))
        val counts = manifest.getJSONObject("counts")
        assertEquals(100, counts.getInt("composers"))
        assertEquals(324, counts.getInt("works"))
        assertEquals(602, counts.getInt("movements"))
        assertEquals(6, counts.getInt("collections"))
    }

    @Test fun entityCountsCidGrammarAndSubtypesHold() = connect { db ->
        db.createStatement().use { s ->
            val counts = HashMap<String, Int>()
            s.executeQuery("SELECT kind, COUNT(*) FROM catalogue_entity GROUP BY kind").use { rs ->
                while (rs.next()) counts[rs.getString(1)] = rs.getInt(2)
            }
            assertEquals(mapOf("composer" to 100, "work" to 324, "movement" to 602, "collection" to 6), counts)
            val invalid = s.executeQuery("SELECT cid, kind FROM catalogue_entity").use { rs ->
                val bad = mutableListOf<String>()
                while (rs.next()) {
                    val cid = rs.getString(1)
                    val match = cidRegex.matchEntire(cid)
                    if (match == null || match.groupValues[1] != rs.getString(2)) bad += cid
                }
                bad
            }
            assertTrue("invalid CIDs: $invalid", invalid.isEmpty())
            val missing = s.executeQuery(
                "SELECT COUNT(*) FROM catalogue_entity e LEFT JOIN (SELECT cid FROM composer UNION ALL SELECT cid FROM work UNION ALL SELECT cid FROM collection UNION ALL SELECT cid FROM movement) x ON e.cid=x.cid WHERE x.cid IS NULL"
            ).use { it.next(); it.getInt(1) }
            assertEquals(0, missing)
            val ftsRows = s.executeQuery("SELECT COUNT(*) FROM catalogue_fts").use { it.next(); it.getInt(1) }
            assertEquals(1032, ftsRows)
            assertEquals("ok", s.executeQuery("PRAGMA integrity_check").use { it.next(); it.getString(1) })
            assertFalse("foreign key violations", s.executeQuery("PRAGMA foreign_key_check").use { it.next() })
        }
    }

    @Test fun verifiedLegacyAliasesResolveAndUnknownIdsStayUnresolved() = connect { db ->
        val ns = db.prepareStatement("SELECT entity_cid FROM legacy_identity WHERE namespace=? AND entity_kind=? AND legacy_id=? AND resolution_status='verified'")
        ns.setString(1, "musicbrainz"); ns.setString(2, "composer"); ns.setString(3, bachMbid)
        val bachCid = ns.executeQuery().use { if (it.next()) it.getString(1) else null }
        assertNotNull("Bach legacy composer id must resolve", bachCid)
        assertTrue(bachCid!!.startsWith("gould:composer:"))
        assertTrue(cidRegex.matches(bachCid))

        val total = db.createStatement().executeQuery("SELECT COUNT(*) FROM legacy_identity").use { it.next(); it.getInt(1) }
        assertEquals(2024, total)
        val verified = db.createStatement().executeQuery("SELECT COUNT(*) FROM legacy_identity WHERE resolution_status='verified'").use { it.next(); it.getInt(1) }
        assertEquals(1970, verified)
        val unresolved = db.createStatement().executeQuery("SELECT COUNT(*) FROM legacy_identity WHERE resolution_status='unresolved' AND entity_cid IS NULL").use { it.next(); it.getInt(1) }
        assertEquals(54, unresolved)

        val unknown = db.prepareStatement("SELECT entity_cid FROM legacy_identity WHERE namespace=? AND entity_kind=? AND legacy_id=?")
        unknown.setString(1, "musicbrainz"); unknown.setString(2, "work"); unknown.setString(3, "definitely-unknown")
        unknown.executeQuery().use { assertFalse(it.next()) }

        // Every verified alias target must be an existing entity of the same kind.
        val dangling = db.createStatement().executeQuery(
            "SELECT COUNT(*) FROM legacy_identity l LEFT JOIN catalogue_entity e ON e.cid=l.entity_cid AND e.kind=l.entity_kind WHERE l.resolution_status='verified' AND e.cid IS NULL"
        ).use { it.next(); it.getInt(1) }
        assertEquals(0, dangling)
    }

    @Test fun ftsFindsAccentsCatalogueNumbersAndExpandsComposerToWorks() = connect { db ->
        fun search(query: String): List<Pair<String, String>> {
            val tokens = SearchText.normalize(query).split(' ').filter { it.isNotBlank() }.take(8)
            val expression = tokens.joinToString(" ") { "\"${it.replace("\"", "")}\"*" }
            val out = mutableListOf<Pair<String, String>>()
            val ps = db.prepareStatement(
                "SELECT f.cid, f.kind FROM catalogue_fts f JOIN catalogue_entity e ON e.cid=f.cid WHERE catalogue_fts MATCH ? AND e.status='active' ORDER BY CASE f.kind WHEN 'composer' THEN 0 WHEN 'work' THEN 1 WHEN 'collection' THEN 2 ELSE 3 END, f.cid"
            )
            ps.setString(1, expression)
            ps.executeQuery().use { rs -> while (rs.next()) out += rs.getString(1) to rs.getString(2) }
            return out
        }
        val bach = search("Bach")
        assertTrue("Bach must find the composer", bach.any { it.second == "composer" })
        val bachCid = bach.first { it.second == "composer" }.first

        // Composer→work expansion used by GouldCatalogueStore.searchRaw: searching a composer
        // exposes their works even when the work text itself does not name the composer.
        val expanded = db.prepareStatement("SELECT cid FROM work WHERE composer_cid=?").use { ps ->
            ps.setString(1, bachCid)
            val list = mutableListOf<String>()
            ps.executeQuery().use { rs -> while (rs.next()) list += rs.getString(1) }
            list
        }
        assertTrue("composer expansion returns works", expanded.isNotEmpty())
        assertTrue(expanded.all { it.startsWith("gould:work:") })

        assertTrue("accent-folded composer search", search("frederic chopin").any { it.second == "composer" })
        assertTrue("accented composer search", search("Frédéric Chopin").any { it.second == "composer" })
        assertTrue("work title search", search("mazurka").any { it.second == "work" })
        assertTrue("catalogue number search", search("BWV 988").any { it.second == "work" })
        assertTrue("catalogue number with punctuation", search("BWV988").any { it.second == "work" })
        assertTrue("accented work search", search("Étude").isNotEmpty())
        assertTrue("empty query returns nothing", search("   ").isEmpty())
        assertTrue("punctuation only returns nothing", search("*()\"").isEmpty())
    }

    @Test fun movementsCollectionsAndEditorialContentAreOrdered() = connect { db ->
        db.createStatement().use { s ->
            val collections = s.executeQuery("SELECT COUNT(*) FROM collection").use { it.next(); it.getInt(1) }
            assertEquals(6, collections)
            val duplicatePositions = s.executeQuery(
                "SELECT COUNT(*) FROM (SELECT work_cid, position FROM movement GROUP BY work_cid, position HAVING COUNT(*) > 1)"
            ).use { it.next(); it.getInt(1) }
            assertEquals(0, duplicatePositions)
            val movementTitles = s.executeQuery(
                "SELECT COUNT(*) FROM movement m JOIN catalogue_entity e ON e.cid=m.cid WHERE e.status='active'"
            ).use { it.next(); it.getInt(1) }
            assertEquals(602, movementTitles)
            val collectionEntries = s.executeQuery("SELECT COUNT(*) FROM collection_entry").use { it.next(); it.getInt(1) }
            assertTrue("collection entries are curated", collectionEntries > 0)
            val numberedEntries = s.executeQuery("SELECT COUNT(*) FROM collection_entry WHERE number IS NOT NULL").use { it.next(); it.getInt(1) }
            assertTrue("collection entries carry order numbers", numberedEntries > 0)
        }
    }

    @Test fun assetManifestsUseCidsAndKeepLegacyAliases() {
        val portrait = org.json.JSONObject(File(dir, "portrait-manifest.json").readText())
        val composers = portrait.getJSONObject("composers")
        assertTrue(composers.length() > 0)
        val aliases = portrait.getJSONObject("aliases")
        var mapped = 0
        for (key in composers.keys()) {
            assertTrue("portrait key $key must be a composer CID", cidRegex.matches(key) && key.startsWith("gould:composer:"))
            val entry = composers.getJSONObject(key)
            assertTrue(entry.getString("asset").isNotBlank())
            assertTrue(entry.getString("sha256").length == 64)
        }
        for (old in aliases.keys()) {
            val cid = aliases.getString(old)
            assertTrue("portrait alias target $cid must be a composer CID", cid.startsWith("gould:composer:"))
            assertTrue(composers.has(cid))
            mapped++
        }
        assertTrue("legacy portrait aliases are retained", mapped > 0)
        assertTrue("Bach legacy portrait resolves", aliases.has(bachMbid))

        val artwork = org.json.JSONObject(File(dir, "artwork-manifest.json").readText())
        assertTrue(artwork.getJSONObject("works").length() > 0)
        val unresolved = org.json.JSONObject(File(dir, "identity-manifest.json").readText()).getJSONArray("aliases")
        val unresolvedIds = (0 until unresolved.length()).map { unresolved.getJSONObject(it) }
            .filter { it.optString("kind") == "work" && it.isNull("entityKey") }
            .map { it.getString("legacyId") }.toSet()
        val workAliases = artwork.getJSONObject("aliases")
        for (key in artwork.getJSONObject("works").keys()) {
            assertTrue(
                "artwork key $key must be CID, mapped alias or documented unresolved legacy id",
                key.startsWith("gould:work:") || workAliases.has(key) || key in unresolvedIds
            )
        }
        assertNull("an unknown work has no artwork", artwork.getJSONObject("aliases").optString("unknown").ifBlank { null })
    }
}
