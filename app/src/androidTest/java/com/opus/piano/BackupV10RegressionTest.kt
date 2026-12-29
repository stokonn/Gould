package com.opus.piano

import android.content.Context
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.opus.piano.data.BackupRepository
import com.opus.piano.data.OpusDatabase
import com.opus.piano.data.PersonalCatalogueBridge
import com.opus.piano.data.BackupState
import com.opus.piano.data.backup.BackupFiles
import com.opus.piano.data.backup.BackupJson
import com.opus.piano.data.backup.PortablePreferences
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID

/**
 * Regression checks for backup format v10 / journal schema 15 plus movements, and for
 * format v9 / schema 14 compatibility. The v10 fixtures are produced by the production
 * exporter and then adjusted only in the documented way a schema-15 backup differs.
 */
@RunWith(AndroidJUnit4::class)
class BackupV10RegressionTest {
    private val inst = InstrumentationRegistry.getInstrumentation()
    private val context: Context = inst.targetContext

    private class Env(private val context: Context) {
        val id = UUID.randomUUID().toString()
        val name = "backup-v10-$id.db"
        val directory = File(context.cacheDir, "backup-v10-$id")
        val preferences = PortablePreferences(context, "backup-v10-$id-")
        var db: OpusDatabase = open()
        fun open(): OpusDatabase =
            Room.databaseBuilder(context, OpusDatabase::class.java, name)
                .addMigrations(*OpusDatabase.ALL_MIGRATIONS)
                .addCallback(PersonalCatalogueBridge.callback)
                .addCallback(BackupState.callback)
                .build()
        fun repo(files: BackupFiles = BackupFiles()): BackupRepository =
            BackupRepository(context, db, preferences, files, directory)
        fun close() {
            db.close()
            context.deleteDatabase(name)
            directory.deleteRecursively()
        }
    }

    private fun fixture(name: String = "full-v5.json") =
        inst.context.assets.open("stage3b/$name").bufferedReader().use { it.readText() }

    private fun realV10Fixture(): File {
        org.junit.Assume.assumeTrue("Owner backup fixture is local-only and was not checked in",
            inst.context.assets.list("importnew")?.contains("Gould-backup (6).json") == true)
        return File(context.cacheDir, "Gould-backup (6).json").also { file ->
        inst.context.assets.open("importnew/Gould-backup (6).json").use { input -> file.outputStream().use { input.copyTo(it) } }
        val hash = java.security.MessageDigest.getInstance("SHA-256").digest(file.readBytes()).joinToString("") { "%02x".format(it) }
        assertEquals("8048b2e6f500616a84ec816c8a50d5119ac7bae06068438016cd4e469335f3c4", hash)
        }
    }

    private fun sections(o: JSONObject, key: String): JSONObject =
        o.getJSONObject("sections").getJSONObject(key).getJSONObject("data")

    private fun signed(o: JSONObject): String {
        o.remove("sha256")
        val sections = o.getJSONObject("sections")
        sections.keys().forEach { key ->
            val section = sections.getJSONObject(key)
            section.put("sha256", BackupJson.hash(section.getJSONObject("data")))
        }
        o.put("sha256", BackupJson.hash(o))
        return o.toString()
    }

    private suspend fun rejected(block: suspend () -> Unit) {
        assertTrue("Expected rejection", runCatching { block() }.isFailure)
    }

    @Test fun checkedInRealV10BackupImportsThroughProductionPipeline() = runBlocking {
        val source = realV10Fixture()
        val destination = Env(context)
        try {
            // Exercise the file parser and restore path used after the SAF copy, without changing
            // the fixture. The assertion above proves this is the exact repository file.
            destination.repo().validate(source)
            destination.repo().restore(source)
            assertEquals(61, destination.db.dao().allSessions().size)
            assertEquals(11, destination.db.dao().allPieces().size)
            assertEquals(4, destination.db.movementDao().allProgress().size)
            assertEquals(3, destination.db.movementDao().links().size)
            assertEquals(3, destination.db.journalEditsDao().allFavorites().size)
            assertEquals(144, destination.db.openHelper.readableDatabase.query("SELECT COUNT(*) FROM personal_catalogue_identities").use { it.moveToFirst(); it.getInt(0) })
            assertEquals(201, destination.db.openHelper.readableDatabase.query("SELECT COUNT(*) FROM personal_catalogue_anchors").use { it.moveToFirst(); it.getInt(0) })
            val firstExport = JSONObject(destination.repo().export())
            val roundTrip = Env(context)
            try {
                roundTrip.repo().restore(firstExport.toString())
                val secondExport = JSONObject(roundTrip.repo().export())
                for (section in listOf("journal", "identities", "preferences", "recovery", "studio", "activity", "movements")) {
                    assertEquals(section, BackupJson.hash(sections(firstExport, section)), BackupJson.hash(sections(secondExport, section)))
                }
                assertEquals(61, roundTrip.db.dao().allSessions().size)
                assertEquals(3, roundTrip.db.movementDao().links().size)
                assertTrue(roundTrip.db.movementDao().links().all { link -> roundTrip.db.dao().allSessions().any { it.id == link.sessionId } })
            } finally {
                roundTrip.close()
            }
        } finally {
            destination.close()
            source.delete()
        }
    }

    /** Source database with legacy/unknown identifiers and two movement links on one session. */
    private fun seedSource(env: Env) = runBlocking {
        env.repo().restore(fixture())
        env.db.openHelper.writableDatabase.apply {
            execSQL("INSERT INTO movement_progress(movementId,workId,status,updatedAt) VALUES(?,?,?,?)",
                arrayOf<Any?>("unknown-movement-id", "100", "LEARNING", 1234L))
            execSQL("INSERT INTO movement_progress(movementId,workId,status,updatedAt) VALUES(?,?,?,?)",
                arrayOf<Any?>("legacy-movement-2", "100", "READY", 2345L))
            execSQL("INSERT INTO movement_session_links(sessionId,movementId,workId,durationMillis) VALUES(?,?,?,?)",
                arrayOf<Any?>(3L, "unknown-movement-id", "100", 1200L))
            execSQL("INSERT INTO movement_session_links(sessionId,movementId,workId,durationMillis) VALUES(?,?,?,?)",
                arrayOf<Any?>(3L, "legacy-movement-2", "100", 1800L))
        }
    }

    private suspend fun exportedCurrent(): String {
        val env = Env(context)
        try {
            seedSource(env)
            val exported = env.repo().export()
            val root = JSONObject(exported)
            assertEquals(11, root.getInt("version"))
            assertEquals(15, root.getInt("journalSchema"))
            assertEquals(7, root.getJSONObject("sections").length())
            assertTrue(root.getJSONObject("sections").has("movements"))
            val links = sections(root, "movements").getJSONArray("movement_session_links")
            assertEquals(2, links.length())
            for (i in 0 until links.length()) {
                assertTrue("schema-16 export stores each link duration", links.getJSONObject(i).has("durationMillis"))
            }
            return exported
        } finally {
            env.close()
        }
    }

    @Test fun v10BackupImportsIntoCleanDatabaseAndPreservesAllRecords() = runBlocking {
        val exported = exportedCurrent()
        val destination = Env(context)
        try {
            destination.repo().validate(exported)
            destination.repo().restore(exported)
            val db = destination.db
            // Journal, repertoire, favourites, recordings and saved links.
            val pieces = db.dao().allPieces()
            assertEquals(4, pieces.size)
            assertEquals(setOf("Fixture source work", "Fixture piano arrangement", "Fixture selectable movement", "Fixture two-source medley"), pieces.map { it.title }.toSet())
            assertEquals("100", pieces.first { it.title == "Fixture source work" }.catalogWorkId)
            assertEquals(listOf(3L, 4L), db.dao().allSessions().map { it.id }.sorted())
            assertEquals(8000L, db.dao().allSessions().sumOf { it.durationMillis })
            assertEquals("87", db.journalEditsDao().allFavorites().single().composerId)
            db.openHelper.readableDatabase.query("SELECT workKey,title FROM saved_recordings").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("catalog:100", c.getString(0))
                assertEquals("Fixture reference", c.getString(1))
                assertFalse(c.moveToNext())
            }
            // Movement progress and both links for the same session.
            val progress = db.movementDao().allProgress().associateBy { it.movementId }
            assertEquals(setOf("unknown-movement-id", "legacy-movement-2"), progress.keys)
            assertEquals("100", progress.getValue("unknown-movement-id").workId)
            assertEquals("LEARNING", progress.getValue("unknown-movement-id").status.name)
            assertEquals(1234L, progress.getValue("unknown-movement-id").updatedAt)
            assertEquals("READY", progress.getValue("legacy-movement-2").status.name)
            val links = db.movementDao().links().associateBy { it.movementId }
            assertEquals(setOf("unknown-movement-id", "legacy-movement-2"), links.keys)
            assertEquals(3L, links.getValue("unknown-movement-id").sessionId)
            assertEquals(1200L, links.getValue("unknown-movement-id").durationMillis)
            assertEquals(1800L, links.getValue("legacy-movement-2").durationMillis)
            assertEquals("100", links.getValue("legacy-movement-2").workId)
            // Personal catalogue identities and anchors survive unchanged.
            assertEquals(6, db.personalCatalogueDao().identities("", 100).size)
            db.openHelper.readableDatabase.query("SELECT COUNT(*) FROM personal_catalogue_anchors").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(16, c.getInt(0))
            }
            // Preferences applied.
            assertEquals("cs", destination.preferences.snapshot().getString("locale"))
            assertEquals("applied", db.backupStateDao().state()?.status)
        } finally {
            destination.close()
        }
    }

    @Test fun schema15ShapedV10BackupWithoutLinkDurationStillImports() = runBlocking<Unit> {
        val root = JSONObject(exportedCurrent())
        // A schema-15 backup has one session-level link per session and no durationMillis column.
        val links = sections(root, "movements").getJSONArray("movement_session_links")
        links.remove(1)
        links.getJSONObject(0).remove("durationMillis")
        val legacyShape = signed(root)
        val destination = Env(context)
        try {
            destination.repo().validate(legacyShape)
            destination.repo().restore(legacyShape)
            val linksByMovement = destination.db.movementDao().links().associateBy { it.movementId }
            assertEquals(setOf("unknown-movement-id"), linksByMovement.keys)
            // Older links credited the whole session duration; import backfills it.
            assertEquals(3000L, linksByMovement.getValue("unknown-movement-id").durationMillis)
            assertEquals("100", linksByMovement.getValue("unknown-movement-id").workId)
            assertEquals(8000L, destination.db.dao().allSessions().sumOf { it.durationMillis })
            // The verified original payload still validates against its unchanged root checksum.
            destination.repo().validate(legacyShape)
        } finally {
            destination.close()
        }
    }

    @Test fun v11RequiresBothLayoutsAndV10WithoutLayoutsStillImports() = runBlocking<Unit> {
        val exported = exportedCurrent()
        val current = JSONObject(exported)
        assertEquals(11, current.getInt("version"))
        val appearance = sections(current, "preferences").getJSONObject("appearance")
        assertTrue(appearance.has("homeLayout") && appearance.has("profileLayout"))
        val destination = Env(context)
        try {
            val missingProfile = JSONObject(exported)
            sections(missingProfile, "preferences").getJSONObject("appearance").remove("profileLayout")
            rejected { destination.repo().validate(signed(missingProfile)) }
            val missingHome = JSONObject(exported)
            sections(missingHome, "preferences").getJSONObject("appearance").remove("homeLayout")
            rejected { destination.repo().validate(signed(missingHome)) }
            // A real v10 / schema 15 backup has no layout arrays and still imports with defaults.
            val legacy = JSONObject(exported)
            legacy.put("version", 10)
            legacy.put("journalSchema", 15)
            sections(legacy, "preferences").getJSONObject("appearance").remove("homeLayout")
            sections(legacy, "preferences").getJSONObject("appearance").remove("profileLayout")
            destination.repo().validate(signed(legacy))
            destination.repo().restore(signed(legacy))
            assertEquals(4, destination.db.dao().allPieces().size)
        } finally {
            destination.close()
        }
    }

    @Test fun v9BackupWithoutMovementsImportsAndRoundTripsPersonalData() = runBlocking<Unit> {
        val root = JSONObject(exportedCurrent())
        root.put("version", 9)
        root.put("journalSchema", 14)
        root.getJSONObject("sections").remove("movements")
        val v9 = signed(root)
        val destination = Env(context)
        try {
            destination.repo().validate(v9)
            destination.repo().restore(v9)
            assertEquals(4, destination.db.dao().allPieces().size)
            assertEquals(8000L, destination.db.dao().allSessions().sumOf { it.durationMillis })
            destination.db.openHelper.readableDatabase.query("SELECT workKey FROM saved_recordings").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("catalog:100", c.getString(0))
            }
            assertEquals("87", destination.db.journalEditsDao().allFavorites().single().composerId)
            assertTrue(destination.db.movementDao().allProgress().isEmpty())
            assertTrue(destination.db.movementDao().links().isEmpty())
            // A v9 backup has no movements section by contract.
            assertFalse(root.getJSONObject("sections").has("movements"))
        } finally {
            destination.close()
        }
    }

    @Test fun exportClearImportExportPreservesMeaningfulDataAndRelationships() = runBlocking<Unit> {
        val exported = exportedCurrent()
        val destination = Env(context)
        try {
            destination.repo().restore(exported)
            val reExported = JSONObject(destination.repo().export())
            val original = JSONObject(exported)
            // Stable personal sections are byte-hash identical after a clean round trip.
            assertEquals(BackupJson.hash(sections(original, "journal")), BackupJson.hash(sections(reExported, "journal")))
            assertEquals(BackupJson.hash(sections(original, "identities")), BackupJson.hash(sections(reExported, "identities")))
            assertEquals(BackupJson.hash(sections(original, "movements")), BackupJson.hash(sections(reExported, "movements")))
            assertEquals(BackupJson.hash(sections(original, "studio")), BackupJson.hash(sections(reExported, "studio")))
            assertEquals(BackupJson.hash(sections(original, "activity")), BackupJson.hash(sections(reExported, "activity")))
            assertEquals(BackupJson.hash(sections(original, "recovery").getJSONArray("completions")),
                BackupJson.hash(sections(reExported, "recovery").getJSONArray("completions")))
            val before = sections(original, "preferences")
            val after = sections(reExported, "preferences")
            for (key in listOf("appearance", "locale", "previousMeteredConsent", "local")) {
                assertEquals("preference $key", before.get(key).toString(), after.get(key).toString())
            }
            assertTrue(reExported.getInt("version") == 11 && reExported.getInt("journalSchema") == 15)
        } finally {
            destination.close()
        }
    }

    @Test fun invalidChecksumsUnsupportedVersionsAndRequiredSectionsAreRejected() = runBlocking<Unit> {
        val exported = exportedCurrent()
        val destination = Env(context)
        try {
            destination.repo().restore(fixture())
            val before = destination.repo().export()
            // Changed movement data without a valid section/root checksum.
            val tampered = JSONObject(exported)
            sections(tampered, "movements").getJSONArray("movement_progress").getJSONObject(0).put("status", "READY")
            rejected { destination.repo().restore(tampered.toString()) }
            // Unsupported version or journal schema.
            for (change in listOf(99L to 15L, 10L to 16L, 10L to 14L)) {
                val root = JSONObject(exported)
                root.put("version", change.first)
                root.put("journalSchema", change.second)
                rejected { destination.repo().validate(signed(root)) }
            }
            // v10 requires both movement arrays; missing section/array is rejected, not guessed.
            val missingSection = JSONObject(exported)
            missingSection.getJSONObject("sections").remove("movements")
            rejected { destination.repo().validate(signed(missingSection)) }
            val missingArray = JSONObject(exported)
            sections(missingArray, "movements").remove("movement_session_links")
            rejected { destination.repo().validate(signed(missingArray)) }
            // Destination data is untouched after every rejection.
            assertEquals(BackupJson.hash(sections(JSONObject(before), "journal")),
                BackupJson.hash(sections(JSONObject(destination.repo().export()), "journal")))
            assertNotNull(destination.db.backupStateDao().state())
            assertEquals(2, destination.db.dao().allSessions().size)
        } finally {
            destination.close()
        }
    }
}
