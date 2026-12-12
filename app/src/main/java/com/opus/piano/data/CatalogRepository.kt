package com.opus.piano.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder

internal fun JSONArray.objects(): List<JSONObject> = (0 until length()).mapNotNull { optJSONObject(it) }
internal fun encoded(value: String): String = URLEncoder.encode(value, "UTF-8").replace("+", "%20")

/**
 * Read side of the legacy catalogue rows that older installations already store in
 * `catalog_composers` / `catalog_works`.
 *
 * Gould no longer downloads or browses the Open Opus catalogue at runtime. The persisted rows are
 * kept because [com.opus.piano.data.catalogue.LegacyCatalogueImport] replays them into the
 * canonical bundled catalogue, and because saved repertoire entries still resolve their catalogue
 * label and composer name through them. Only the disposable response cache is mutable here.
 */
class CatalogRepository(private val db: OpusDatabase, private val filesDir: File) {
    private val cacheGate = Mutex()
    private val dao = db.catalogDao()

    companion object {
        const val PORTRAIT_LIMIT = 32L * 1024 * 1024
        const val RESPONSE_LIMIT = 16L * 1024 * 1024
    }

    /** Legacy portrait files may still exist from older installs; they are disposable cache. */
    private val portraitDirectory get() = File(filesDir, "catalog-portraits")

    private fun responseBytes(): Long = db.openHelper.readableDatabase
        .query("SELECT COALESCE(SUM(length(CAST(payload AS BLOB))), 0) FROM catalog_cache")
        .use { it.moveToFirst(); it.getLong(0) }

    private fun trimResponses() {
        val sql = db.openHelper.writableDatabase
        var bytes = responseBytes()
        if (bytes <= RESPONSE_LIMIT) return
        val victims = mutableListOf<String>()
        sql.query("SELECT cacheKey, length(CAST(payload AS BLOB)) FROM catalog_cache ORDER BY fetchedAt, cacheKey").use { rows ->
            while (bytes > RESPONSE_LIMIT && rows.moveToNext()) {
                victims += rows.getString(0)
                bytes -= rows.getLong(1)
            }
        }
        victims.forEach { sql.execSQL("DELETE FROM catalog_cache WHERE cacheKey = ?", arrayOf(it)) }
    }

    suspend fun cacheBytes(): Long = withContext(Dispatchers.IO) { cacheGate.withLock {
        (portraitDirectory.listFiles()?.sumOf { it.length() } ?: 0L) + responseBytes()
    } }

    /** Only downloaded responses/images are disposable. Never delete normalized catalogue or personal tables. */
    suspend fun clearCache() = withContext(Dispatchers.IO) { cacheGate.withLock {
        db.openHelper.writableDatabase.execSQL("DELETE FROM catalog_cache")
        portraitDirectory.listFiles()?.filter { it.isFile }?.forEach {
            check(it.delete()) { "Could not clear a cached portrait" }
        }
        db.invalidationTracker.refreshAsync()
    } }

    /** Wait for current cache writes before replacing data; no old response can write across restore. */
    suspend fun restoreJournal(block: suspend () -> Unit) = withContext(Dispatchers.IO) { cacheGate.withLock {
        block()
        runCatching { trimResponses() }
    } }

    /** Persisted catalogue metadata, collapsed for display by [canonicalCatalogueComposers]. */
    val snapshot = combine(dao.composers(), dao.works()) { composers, works ->
        val (canonical, aliases) = canonicalCatalogueComposers(composers, works)
        CatalogSnapshot(composers, works, canonical, aliases)
    }
}
