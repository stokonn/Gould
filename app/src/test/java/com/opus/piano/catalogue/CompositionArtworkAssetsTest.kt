package com.opus.piano.catalogue

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.BeforeClass
import org.junit.Test
import java.io.File
import java.security.MessageDigest
import java.sql.DriverManager
import java.util.zip.GZIPInputStream

/**
 * Guards the bundled composition-artwork contract: every manifest entry must describe a real
 * composition in the bundled catalogue, point at a bundled file whose bytes still match the
 * recorded SHA-256, and carry verifiable provenance (license, source page, credit).
 *
 * The manifest is optional by design — with no artwork every composition keeps its neutral
 * placeholder — so the whole class is skipped when the asset directory is absent.
 */
class CompositionArtworkAssetsTest {

    @Test fun everyManifestEntryMapsToARealWorkAndBundledVerifiedFile() {
        val manifest = JSONObject(MANIFEST.readText())
        assertEquals(1, manifest.getInt("assetVersion"))
        val works = manifest.getJSONObject("works")
        assertTrue("manifest must not be empty", works.length() > 0)
        val ids = works.keys().asSequence().toList()
        assertEquals("duplicate work ids in manifest", ids.size, ids.toSet().size)
        // One scan may legitimately describe several duplicate catalogue entities of the same
        // composition, so assets are verified per entry rather than required to be unique.
        for (id in ids) {
            val entry = works.getJSONObject(id)
            assertTrue("work id $id must be a catalogue UUID", UUID_PATTERN.matches(id))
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

    @Test fun everyArtworkWorkIdExistsInTheBundledCatalogue() {
        assumeTrue("bundled catalogue bundle is unavailable", DATABASE.isFile)
        val manifest = JSONObject(MANIFEST.readText()).getJSONObject("works")
        DriverManager.getConnection("jdbc:sqlite:${DATABASE.absolutePath}").use { connection ->
            for (id in manifest.keys()) {
                connection.prepareStatement(
                    "SELECT e.title, e.disambiguation, w.workType FROM works w JOIN entities e ON e.entityKey = w.entityKey WHERE e.id = ?"
                ).use { statement ->
                    statement.setString(1, id)
                    statement.executeQuery().use { rows ->
                        assertTrue("artwork id $id is not a bundled composition", rows.next())
                        assertTrue("work $id has no title", rows.getString(1).isNotBlank())
                        assertEquals("work $id is not a composition", "composition", rows.getString(3))
                        // A scan of the original work must never be attached to an arrangement:
                        // its first edition does not depict, for example, the Tárrega guitar
                        // transcription. MusicBrainz records that only in the disambiguation.
                        val disambiguation = rows.getString(2).orEmpty()
                        val marker = ARRANGEMENT_MARKERS.firstOrNull { disambiguation.contains(it, ignoreCase = true) }
                        assertTrue("work $id maps artwork onto an arrangement ($disambiguation)", marker == null)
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

    companion object {
        private val ASSETS = File("src/main/assets/catalogue")
        private val MANIFEST = File(ASSETS, "artwork/manifest.json")
        private val BUNDLE = File(ASSETS, "musicbrainz-core-20261114/catalogue.dbz")
        private val DATABASE = File("build/tmp/gould-artwork/catalogue.db")
        private val UUID_PATTERN =
            Regex("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")
        /** Curated, case-insensitive markers MusicBrainz uses for a derivative version. */
        private val ARRANGEMENT_MARKERS = listOf(
            "arrangement", "arr.", "orch.", "orchestr", "transcription", "transcribed",
            "for guitar", "for cello", "for violin", "for viola", "for flute", "for organ",
            "for harp", "for saxophone", "rework", "re-imagin", "catch-all", "version",
        )

        @JvmStatic @BeforeClass fun extractCatalogue() {
            if (!BUNDLE.isFile) return
            DATABASE.parentFile?.mkdirs()
            DATABASE.delete()
            GZIPInputStream(BUNDLE.inputStream().buffered(1 shl 20), 1 shl 20).use { input ->
                DATABASE.outputStream().buffered(1 shl 20).use { output -> input.copyTo(output, 1 shl 20) }
            }
        }
    }
}
