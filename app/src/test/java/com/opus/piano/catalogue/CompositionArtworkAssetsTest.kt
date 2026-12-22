package com.opus.piano.catalogue

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.security.MessageDigest
import java.sql.DriverManager

/**
 * Guards the bundled composition-artwork contract for the Gould Catalogue 2.0 package: every
 * manifest entry describes a real v3 composition (keyed by CID, or by a legacy MBID alias that
 * resolves to a CID), points at a bundled file whose bytes still match the recorded SHA-256, and
 * carries verifiable provenance (license, source page, credit).
 */
class CompositionArtworkAssetsTest {

    @Test fun everyManifestEntryMapsToABundledVerifiedFile() {
        val manifest = JSONObject(MANIFEST.readText())
        assertEquals(1, manifest.getInt("assetVersion"))
        val works = manifest.getJSONObject("works")
        assertTrue("manifest must not be empty", works.length() > 0)
        val ids = works.keys().asSequence().toList()
        assertEquals("duplicate work ids in manifest", ids.size, ids.toSet().size)
        val aliases = manifest.optJSONObject("aliases") ?: JSONObject()
        val unresolved = unresolvedLegacyWorkIds()
        for (id in ids) {
            val entry = works.getJSONObject(id)
            val cid = when {
                id.startsWith("gould:work:") -> id
                aliases.has(id) -> aliases.getString(id)
                id in unresolved -> null
                else -> error("artwork key $id has no CID, alias or unresolved legacy identity")
            }
            if (cid != null) assertTrue("resolved id $cid must be a work CID", WORK_CID.matches(cid))
            val asset = entry.getString("asset")
            assertTrue("asset $asset must live under artwork/", asset.startsWith("artwork/"))
            val file = File(ASSETS, asset)
            assertTrue("missing asset $asset", file.isFile)
            val bytes = file.readBytes()
            assertEquals("byte count for $asset", entry.getLong("bytes"), bytes.size.toLong())
            val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
                .joinToString("") { "%02x".format(it) }
            assertEquals("sha256 for $asset", entry.getString("sha256"), digest)
            assertTrue("$asset must record positive dimensions",
                entry.getInt("width") > 0 && entry.getInt("height") > 0)
            assertTrue("$asset must record a license", entry.getString("license").isNotBlank())
            assertTrue("$asset must record a source page",
                entry.getString("sourceUrl").startsWith("https://commons.wikimedia.org/wiki/File:"))
            assertTrue("$asset must record a credit", entry.getString("credit").isNotBlank())
        }
    }

    @Test fun everyArtworkWorkIdExistsInTheV3Catalogue() {
        val manifest = JSONObject(MANIFEST.readText())
        val works = manifest.getJSONObject("works")
        val aliases = manifest.optJSONObject("aliases") ?: JSONObject()
        val unresolved = unresolvedLegacyWorkIds()
        DriverManager.getConnection("jdbc:sqlite:${DATABASE.absolutePath}").use { connection ->
            for (id in works.keys()) {
                val cid = when {
                    id.startsWith("gould:work:") -> id
                    aliases.has(id) -> aliases.getString(id)
                    id in unresolved -> null
                    else -> error("artwork key $id has no verified mapping or unresolved record")
                }
                if (cid == null) {
                    // Retained licensed asset for a source work outside the curated scope; never shown.
                    connection.prepareStatement("SELECT 1 FROM legacy_identity WHERE legacy_id = ? AND entity_cid IS NULL").use { statement ->
                        statement.setString(1, id)
                        statement.executeQuery().use { rows -> assertTrue("legacy artwork id $id is not recorded as unresolved", rows.next()) }
                    }
                    continue
                }
                connection.prepareStatement(
                    "SELECT e.kind, w.primary_title, w.form FROM work w JOIN catalogue_entity e ON e.cid = w.cid WHERE e.cid = ?"
                ).use { statement ->
                    statement.setString(1, cid)
                    statement.executeQuery().use { rows ->
                        assertTrue("artwork id $id ($cid) is not a bundled composition", rows.next())
                        assertEquals("work $cid is not a composition entity", "work", rows.getString(1))
                        assertTrue("work $cid has no title", rows.getString(2).isNotBlank())
                        assertTrue("work $cid has no form", rows.getString(3).isNotBlank())
                    }
                }
            }
        }
    }

    /** Every shipped artwork file must be referenced, so no unused image bytes ride in the APK. */
    @Test fun everyBundledArtworkFileIsReferenced() {
        val manifest = JSONObject(MANIFEST.readText()).getJSONObject("works")
        val referenced = manifest.keys().asSequence()
            .map { manifest.getJSONObject(it).getString("asset") }.toSet()
        val shipped = File(ASSETS, "artwork").listFiles().orEmpty()
            .filter { it.isFile && it.extension != "json" }
            .map { "artwork/${it.name}" }.toSet()
        assertEquals("unreferenced artwork files", emptySet<String>(), shipped - referenced)
        assertEquals("manifest references a missing file", emptySet<String>(), referenced - shipped)
    }

    private fun unresolvedLegacyWorkIds(): Set<String> {
        val identities = JSONObject(File(ASSETS, "gould-catalogue-v3/identity-manifest.json").readText())
        val aliases = identities.getJSONArray("aliases")
        val out = mutableSetOf<String>()
        for (i in 0 until aliases.length()) {
            val row = aliases.getJSONObject(i)
            if (row.optString("kind") == "work" && row.isNull("entityKey")) out += row.getString("legacyId")
        }
        return out
    }

    companion object {
        private val ASSETS = File("src/main/assets/catalogue")
        private val MANIFEST = File(ASSETS, "gould-catalogue-v3/artwork-manifest.json")
        private val DATABASE = File(ASSETS, "gould-catalogue-v3/catalogue.db")
        private val WORK_CID =
            Regex("^gould:work:[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$")
    }
}
