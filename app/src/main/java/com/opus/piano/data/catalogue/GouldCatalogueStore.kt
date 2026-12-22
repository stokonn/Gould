package com.opus.piano.data.catalogue

import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.text.Normalizer
import java.util.Locale

/**
 * Production read-only Gould Catalogue 2.0 store.
 *
 * The bundled [app/src/main/assets/catalogue/gould-catalogue-v3] package is the single source of
 * truth for composers, works, movements, collections, editorial content, artwork references and
 * legacy identity resolution on Android. Installation is staged, validated (hash, schema,
 * integrity, foreign keys, counts, CID grammar, alias consistency and FTS availability) and
 * published atomically. A failed install leaves the previous generation active.
 *
 * Personal data (`opus.db`) is never read or written here. Stored legacy IDs resolve through the
 * v3 `legacy_identity` table at repository boundaries; unknown IDs stay unresolved and are
 * preserved by callers.
 */
class GouldCatalogueStore(private val context: Context) {
    companion object {
        const val ASSET_DIR = "catalogue/gould-catalogue-v3"
        const val DATABASE_NAME = "catalogue.db"
        const val MANIFEST_NAME = "manifest.json"
        const val SUPPORTED_SCHEMA = 3
        val EXPECTED_COUNTS = mapOf("composer" to 100, "work" to 324, "movement" to 602, "collection" to 6)
        private val CID = Regex("^gould:(composer|work|collection|movement):[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$")
        val KINDS = setOf("composer", "work", "collection", "movement")
        /** Serialises install/replace across every store instance in this process. */
        private val installGate = Any()
        fun isCid(value: String, kind: String? = null): Boolean {
            val match = CID.matchEntire(value) ?: return false
            return kind == null || match.groupValues[1] == kind
        }
    }

    private val directory = File(context.filesDir, "catalogue-v3")
    private val databaseFile = File(directory, DATABASE_NAME)
    private val stagedFile = File(directory, "$DATABASE_NAME.staged")
    private val previousFile = File(directory, "$DATABASE_NAME.previous")

    @Volatile private var handle: SQLiteDatabase? = null
    @Volatile private var snapshotCache: GouldCatalogueSnapshot? = null
    private val gate = Any()

    // MARK: Installation

    /** Validate and install the bundled package when its hash differs from the installed file. */
    fun ensureInstalledBlocking(): Boolean = synchronized(installGate) {
        val manifest = readManifest()
        val expected = manifest.getString("sha256")
        if (databaseFile.isFile && sha256(databaseFile) == expected) return true
        directory.mkdirs()
        stagedFile.delete()
        try {
            context.assets.open("$ASSET_DIR/$DATABASE_NAME").use { input ->
                stagedFile.outputStream().use { output -> input.copyTo(output) }
            }
            check(sha256(stagedFile) == expected) { "Bundled Gould catalogue hash mismatch" }
            validateDatabase(stagedFile, manifest)
            val hadPrevious = databaseFile.isFile
            if (hadPrevious) {
                previousFile.delete()
                check(databaseFile.renameTo(previousFile)) { "Could not retain previous catalogue generation" }
            }
            if (!stagedFile.renameTo(databaseFile)) {
                if (previousFile.isFile) previousFile.renameTo(databaseFile)
                error("Could not publish validated catalogue generation")
            }
            // The new generation is valid and published; the retained copy is no longer needed.
            previousFile.delete()
            closeHandle()
            true
        } catch (e: Exception) {
            stagedFile.delete()
            if (!databaseFile.isFile && previousFile.isFile) previousFile.renameTo(databaseFile)
            closeHandle()
            false
        }
    }

    suspend fun ensureInstalled(): Boolean = withContext(Dispatchers.IO) { ensureInstalledBlocking() }

    private fun readManifest(): JSONObject {
        val manifest = context.assets.open("$ASSET_DIR/$MANIFEST_NAME").bufferedReader().use { JSONObject(it.readText()) }
        check(manifest.getInt("formatVersion") == 1) { "Unsupported Gould catalogue format" }
        check(manifest.getInt("schemaVersion") == SUPPORTED_SCHEMA) { "Unsupported Gould catalogue schema" }
        check(manifest.getInt("contentVersion") >= 1) { "Unsupported Gould catalogue content version" }
        check(manifest.getString("database") == DATABASE_NAME) { "Unexpected Gould catalogue database name" }
        val counts = manifest.getJSONObject("counts")
        check(counts.getInt("composers") == 100 && counts.getInt("works") == 324 &&
            counts.getInt("movements") == 602 && counts.getInt("collections") == 6) { "Unexpected bundled catalogue counts" }
        check(manifest.getString("sha256").length == 64) { "Invalid Gould catalogue digest" }
        return manifest
    }

    private fun validateDatabase(file: File, manifest: JSONObject) {
        // The staged copy is validated before publication. Android's FTS4 integrity check
        // needs a writable handle; read-only validation fails with "attempt to write a
        // readonly database" even when the bundled catalogue is valid.
        SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            db.rawQuery("PRAGMA integrity_check", null).use { check(it.moveToFirst() && it.getString(0) == "ok") { "Gould catalogue integrity check failed" } }
            db.rawQuery("PRAGMA foreign_key_check", null).use { check(!it.moveToFirst()) { "Gould catalogue foreign key check failed" } }
            db.rawQuery("SELECT key,value FROM catalogue_meta", null).use { cursor ->
                val meta = HashMap<String, String>()
                while (cursor.moveToNext()) meta[cursor.getString(0)] = cursor.getString(1)
                check(meta["schema_version"] == SUPPORTED_SCHEMA.toString()) { "Gould catalogue schema version mismatch" }
                check(meta["content_version"] != null) { "Gould catalogue content version missing" }
                check(meta["content_version"] == manifest.getInt("contentVersion").toString()) { "Gould catalogue content version differs from manifest" }
            }
            val counts = HashMap<String, Int>()
            db.rawQuery("SELECT kind, COUNT(*) FROM catalogue_entity GROUP BY kind", null).use { cursor ->
                while (cursor.moveToNext()) counts[cursor.getString(0)] = cursor.getInt(1)
            }
            check(counts.keys == EXPECTED_COUNTS.keys) { "Gould catalogue has unexpected entity kinds" }
            EXPECTED_COUNTS.forEach { (kind, count) -> check(counts[kind] == count) { "Gould catalogue $kind count mismatch" } }
            db.rawQuery("SELECT cid,kind FROM catalogue_entity", null).use { cursor ->
                while (cursor.moveToNext()) {
                    val cid = cursor.getString(0)
                    val kind = cursor.getString(1)
                    check(isCid(cid, kind)) { "Invalid Gould CID: $cid" }
                }
            }
            db.rawQuery("SELECT resolution_status, entity_cid, entity_kind FROM legacy_identity", null).use { cursor ->
                while (cursor.moveToNext()) {
                    val status = cursor.getString(0)
                    val cid = if (cursor.isNull(1)) null else cursor.getString(1)
                    val kind = cursor.getString(2)
                    if (status == "verified") {
                        check(cid != null && isCid(cid, kind)) { "Verified legacy identity has invalid target" }
                    } else {
                        check(cid == null) { "Unresolved legacy identity must not have a target" }
                    }
                }
            }
            val entities = counts.values.sum()
            db.rawQuery("SELECT sql FROM sqlite_master WHERE type='table' AND name='catalogue_fts'", null).use { cursor ->
                check(cursor.moveToFirst() && cursor.getString(0).contains("VIRTUAL TABLE", ignoreCase = true)) { "Gould catalogue FTS index missing" }
            }
            db.rawQuery("SELECT COUNT(*) FROM catalogue_fts", null).use { cursor ->
                check(cursor.moveToFirst() && cursor.getInt(0) == entities) { "Gould catalogue FTS row count mismatch" }
            }
            // Every FTS document must reference a real entity and subtype rows must cover all entities.
            db.rawQuery("SELECT COUNT(*) FROM catalogue_fts f LEFT JOIN catalogue_entity e ON e.cid=f.cid WHERE e.cid IS NULL", null).use { cursor ->
                check(cursor.moveToFirst() && cursor.getInt(0) == 0) { "Gould catalogue FTS references an unknown entity" }
            }
            db.rawQuery(
                "SELECT COUNT(*) FROM catalogue_entity e LEFT JOIN (" +
                    "SELECT cid FROM composer UNION ALL SELECT cid FROM work UNION ALL SELECT cid FROM collection UNION ALL SELECT cid FROM movement) x ON e.cid=x.cid WHERE x.cid IS NULL",
                null,
            ).use { cursor -> check(cursor.moveToFirst() && cursor.getInt(0) == 0) { "Gould catalogue entity subtype missing" } }
        }
    }

    @Synchronized private fun closeHandle() {
        handle?.close()
        handle = null
        snapshotCache = null
    }

    @Synchronized private fun db(): SQLiteDatabase {
        handle?.let { if (it.isOpen) return it }
        check(databaseFile.isFile) { "Gould catalogue is not installed" }
        val opened = SQLiteDatabase.openDatabase(databaseFile.path, null, SQLiteDatabase.OPEN_READONLY)
        handle = opened
        return opened
    }

    // MARK: Legacy and CID resolution

    /** Resolve a canonical CID or any exact legacy identifier of the requested kind. */
    fun resolve(value: String?, kind: String): String? {
        if (value.isNullOrBlank()) return null
        if (isCid(value, kind)) {
            return db().rawQuery("SELECT 1 FROM catalogue_entity WHERE cid=? AND kind=? AND status='active'", arrayOf(value, kind)).use {
                if (it.moveToFirst()) value else null
            }
        }
        return db().rawQuery(
            "SELECT entity_cid FROM legacy_identity WHERE entity_kind=? AND legacy_id=? AND resolution_status='verified' LIMIT 2",
            arrayOf(kind, value),
        ).use { cursor -> if (cursor.moveToNext()) cursor.getString(0).also { check(!cursor.moveToNext()) } else null }
    }

    /** Resolve with an explicit legacy namespace (for example `curated-bach` or `musicbrainz`). */
    fun resolveLegacy(namespace: String, kind: String, legacyId: String): String? =
        db().rawQuery(
            "SELECT entity_cid FROM legacy_identity WHERE namespace=? AND entity_kind=? AND legacy_id=? AND resolution_status='verified'",
            arrayOf(namespace, kind, legacyId),
        ).use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }

    fun resolveAny(value: String?, kind: String): String? = resolve(value, kind)

    /**
     * Every stored identifier for the entity that [value] resolves to: the canonical CID plus all
     * verified legacy identifiers of the same kind. Unknown values return a singleton so callers
     * can preserve unresolved personal references unchanged.
     */
    fun aliasesOf(value: String, kind: String): Set<String> {
        val cid = resolve(value, kind) ?: return setOf(value)
        val result = linkedSetOf(cid, value)
        db().rawQuery("SELECT namespace, legacy_id FROM legacy_identity WHERE entity_cid=? AND entity_kind=? AND resolution_status='verified'", arrayOf(cid, kind)).use { cursor ->
            while (cursor.moveToNext()) result += cursor.getString(1)
        }
        return result
    }

    /** All legacy IDs (excluding CIDs) that map to an entity, used to resolve old personal rows. */
    fun legacyIdsFor(cid: String, kind: String): List<String> {
        val result = mutableListOf<String>()
        db().rawQuery("SELECT legacy_id FROM legacy_identity WHERE entity_cid=? AND entity_kind=? AND resolution_status='verified'", arrayOf(cid, kind)).use { cursor ->
            while (cursor.moveToNext()) result += cursor.getString(0)
        }
        return result
    }

    // MARK: Full snapshot (curated UI and legacy lookups)

    /** Thread-safe immutable snapshot of the complete catalogue, built once per installed generation. */
    fun snapshot(): GouldCatalogueSnapshot {
        snapshotCache?.let { return it }
        synchronized(gate) {
            snapshotCache?.let { return it }
            val built = GouldCatalogueSnapshot.load(db())
            snapshotCache = built
            return built
        }
    }

    // MARK: Search (SQLite FTS4 over the v3 database)

    fun searchRaw(query: String, limit: Int = 200): List<GouldSearchHit> {
        val tokens = normalizeTokens(query)
        if (tokens.isEmpty()) return emptyList()
        // FTS4 implicit-AND between quoted prefix tokens (explicit AND with quoted prefixes fails).
        val expression = tokens.take(8).joinToString(" ") { "\"${it.replace("\"", "")}\"*" }
        val hits = LinkedHashMap<String, GouldSearchHit>()
        db().rawQuery(
            """
            SELECT f.cid, f.kind FROM catalogue_fts f
            JOIN catalogue_entity e ON e.cid=f.cid
            WHERE catalogue_fts MATCH ? AND e.status='active'
            ORDER BY CASE f.kind WHEN 'composer' THEN 0 WHEN 'work' THEN 1 WHEN 'collection' THEN 2 ELSE 3 END, f.cid
            LIMIT ?
            """.trimIndent(),
            arrayOf(expression, (limit * 2).toString()),
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val cid = cursor.getString(0)
                hits[cid] = GouldSearchHit(cid, cursor.getString(1))
            }
        }
        // Searching a composer also exposes their works, using the ordered composer→work edges.
        val composerCids = hits.values.filter { it.kind == "composer" }.map { it.cid }
        if (composerCids.isNotEmpty()) {
            val placeholders = composerCids.joinToString(",") { "?" }
            db().rawQuery(
                "SELECT cid, composer_cid FROM work WHERE composer_cid IN ($placeholders) ORDER BY rowid",
                composerCids.toTypedArray(),
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    val cid = cursor.getString(0)
                    if (cid !in hits) hits[cid] = GouldSearchHit(cid, "work", cursor.getString(1))
                }
            }
        }
        return hits.values.take(limit)
    }

    /** Accent-folded tokenization shared with the SQLite FTS4 unicode61 tokenizer. */
    private fun normalizeTokens(value: String): List<String> {
        val folded = Normalizer.normalize(value.trim(), Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "").lowercase(Locale.ROOT)
            .replace("ß", "ss").replace("ø", "o").replace("ł", "l").replace("æ", "ae").replace("œ", "oe")
            .replace(Regex("([a-z])([0-9])"), "$1 $2").replace(Regex("([0-9])([a-z])"), "$1 $2")
        return folded.split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotBlank() }
    }

    // MARK: Profile helpers (synchronous, call from IO)

    fun entity(cid: String): GouldSearchHit? {
        if (!isCid(cid)) return null
        return db().rawQuery("SELECT cid,kind FROM catalogue_entity WHERE cid=? AND status='active'", arrayOf(cid)).use {
            if (it.moveToFirst()) GouldSearchHit(it.getString(0), it.getString(1)) else null
        }
    }

    fun artworkEntry(workId: String): JSONObject? = assetEntry("artwork-manifest.json", "works", workId)
    fun portraitEntry(composerId: String): JSONObject? = assetEntry("portrait-manifest.json", "composers", composerId)

    private fun assetEntry(file: String, group: String, id: String): JSONObject? = runCatching {
        val json = context.assets.open("$ASSET_DIR/$file").bufferedReader().use { JSONObject(it.readText()) }
        val entries = json.getJSONObject(group)
        // The v3 manifests are CID keyed; a legacy key still resolves through the alias table.
        val key = when {
            entries.has(id) -> id
            else -> snapshot().resolve(id, if (group == "works") "work" else "composer")?.takeIf { entries.has(it) }
        } ?: return null
        entries.getJSONObject(key)
    }.getOrNull()

    suspend fun ensureInstalledOrThrow() {
        check(ensureInstalled()) { "Gould catalogue could not be installed" }
    }

    /** Resolve personal stored IDs on a background dispatcher. */
    suspend fun resolveAliases(value: String, kind: String): Set<String> = withContext(Dispatchers.IO) {
        ensureInstalledBlocking()
        runCatching { aliasesOf(value, kind) }.getOrDefault(setOf(value))
    }

    private fun sha256(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) { val count = input.read(buffer); if (count < 0) break; md.update(buffer, 0, count) }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }
}

data class GouldSearchHit(val cid: String, val kind: String, val composerCid: String? = null)

/** In-memory projection of the immutable v3 catalogue. */
class GouldCatalogueSnapshot internal constructor(
    val composers: List<GouldComposer>,
    val works: List<GouldWork>,
    val movements: List<GouldMovement>,
    val collections: List<GouldCollection>,
    val sets: List<GouldWorkSet>,
    val aliases: Map<AliasKey, String>,
    val legacyByCid: Map<String, List<String>>,
    val editorial: Map<String, List<GouldEditorialText>>,
    val sources: Map<String, List<GouldSourceRef>>,
) {
    data class AliasKey(val namespace: String, val kind: String, val legacyId: String)

    private val composerByCid = composers.associateBy { it.cid }
    private val workByCid = works.associateBy { it.cid }
    private val movementByCid = movements.associateBy { it.cid }
    private val collectionByCid = collections.associateBy { it.cid }

    fun composer(cid: String): GouldComposer? = composerByCid[cid] ?: resolve(cid, "composer")?.let { composerByCid[it] }
    fun work(cid: String): GouldWork? = workByCid[cid] ?: resolve(cid, "work")?.let { workByCid[it] }
    fun movement(cid: String): GouldMovement? = movementByCid[cid] ?: resolve(cid, "movement")?.let { movementByCid[it] }
    fun collection(cid: String): GouldCollection? = collectionByCid[cid] ?: resolve(cid, "collection")?.let { collectionByCid[it] }

    fun worksOf(composerCid: String): List<GouldWork> = works.filter { it.composerCid == composerCid }
    fun movementsOf(workCid: String): List<GouldMovement> = movements.filter { it.workCid == workCid }.sortedBy { it.position }
    fun collectionsOf(composerCid: String): List<GouldCollection> = collections.filter { it.composerCid == composerCid }
    fun setsOf(composerCid: String): List<GouldWorkSet> = sets.filter { it.composerCid == composerCid }

    /** Resolve a CID or any exact legacy identifier of [kind]. */
    fun resolve(value: String?, kind: String): String? {
        if (value.isNullOrBlank()) return null
        if (GouldCatalogueStore.isCid(value, kind)) {
            val exists = when (kind) {
                "composer" -> composerByCid.containsKey(value)
                "work" -> workByCid.containsKey(value)
                "movement" -> movementByCid.containsKey(value)
                "collection" -> collectionByCid.containsKey(value)
                else -> false
            }
            return if (exists) value else null
        }
        val matches = aliases.entries.filter { it.key.kind == kind && it.key.legacyId == value }.map { it.value }.distinct()
        return matches.singleOrNull()
    }

    fun resolveLegacy(namespace: String, kind: String, legacyId: String): String? = aliases[AliasKey(namespace, kind, legacyId)]

    /** CID plus every verified legacy identifier of this entity; unknown input stays singleton. */
    fun aliasesOf(value: String, kind: String): Set<String> {
        val cid = resolve(value, kind) ?: return setOf(value)
        return legacyByCid[cid].orEmpty().toSet() + cid + value
    }

    /** Reverse lookup for CI list ordering: the reviewed default composer order in CID form. */
    fun curatedComposerOrder(): List<String> = CuratedDefaults.ids.mapNotNull { resolve(it, "composer") }

    companion object {
        internal fun load(db: SQLiteDatabase): GouldCatalogueSnapshot {
            val composers = mutableListOf<GouldComposer>()
            val composerNames = mutableMapOf<String, MutableList<String>>()
            db.rawQuery("SELECT cid, name, name_type FROM composer_name ORDER BY cid, CASE name_type WHEN 'primary' THEN 0 ELSE 1 END, name", null).use { c ->
                while (c.moveToNext()) composerNames.getOrPut(c.getString(0)) { mutableListOf() } += c.getString(1)
            }
            val facts = mutableMapOf<String, MutableList<GouldFact>>()
            db.rawQuery("SELECT composer_cid, label, value FROM composer_fact ORDER BY composer_cid, position", null).use { c ->
                while (c.moveToNext()) facts.getOrPut(c.getString(0)) { mutableListOf() } += GouldFact(c.getString(1), c.getString(2))
            }
            val editorial = mutableMapOf<String, MutableList<GouldEditorialText>>()
            db.rawQuery("SELECT entity_cid, field, language, text, editorial_status FROM editorial_text ORDER BY id", null).use { c ->
                while (c.moveToNext()) editorial.getOrPut(c.getString(0)) { mutableListOf() } += GouldEditorialText(c.getString(1), c.getString(2), c.getString(3), c.getString(4))
            }
            val sources = mutableMapOf<String, MutableList<GouldSourceRef>>()
            db.rawQuery(
                "SELECT es.entity_cid, s.source_id, s.title, s.url, s.citation, es.field FROM entity_source es JOIN source s ON s.source_id=es.source_id ORDER BY es.entity_cid, es.position",
                null,
            ).use { c ->
                while (c.moveToNext()) sources.getOrPut(c.getString(0)) { mutableListOf() } += GouldSourceRef(c.getString(1), c.getString(2), c.getString(3), c.getString(4), c.getString(5))
            }
            val meta = HashMap<String, String>()
            db.rawQuery("SELECT key, value FROM catalogue_meta", null).use { c -> while (c.moveToNext()) meta[c.getString(0)] = c.getString(1) }
            val aliases = LinkedHashMap<AliasKey, String>()
            val legacyByCid = mutableMapOf<String, MutableList<String>>()
            db.rawQuery("SELECT namespace, entity_kind, legacy_id, entity_cid, resolution_status FROM legacy_identity", null).use { c ->
                while (c.moveToNext()) {
                    val namespace = c.getString(0)
                    val kind = c.getString(1)
                    val legacyId = c.getString(2)
                    val cid = if (c.isNull(3)) null else c.getString(3)
                    if (c.getString(4) == "verified" && cid != null) {
                        aliases[AliasKey(namespace, kind, legacyId)] = cid
                        legacyByCid.getOrPut(cid) { mutableListOf() } += legacyId
                    }
                }
            }
            db.rawQuery(
                "SELECT c.cid, c.period, c.birth, c.death, c.sort_name FROM composer c ORDER BY c.rowid",
                null,
            ).use { c ->
                while (c.moveToNext()) {
                    val cid = c.getString(0)
                    val names = composerNames[cid].orEmpty()
                    val primary = names.firstOrNull() ?: c.getString(4).ifBlank { cid }
                    val bio = editorial[cid]?.firstOrNull { it.field == "biography" }
                    composers += GouldComposer(
                        cid = cid,
                        name = primary,
                        alternateNames = names.drop(1),
                        sortName = c.getString(4),
                        period = c.getString(1),
                        birth = c.getString(2).orEmpty(),
                        death = c.getString(3).orEmpty(),
                        biography = bio?.text.orEmpty(),
                        biographyLanguage = bio?.language ?: "en",
                        essentials = facts[cid].orEmpty(),
                        assetDir = meta["asset_dir:$cid"].orEmpty(),
                        collectionsSubtitle = meta["collections_subtitle:$cid"].orEmpty(),
                    )
                }
            }
            val workTitles = mutableMapOf<String, MutableList<Pair<String, String>>>()
            db.rawQuery("SELECT cid, title, title_type FROM work_title ORDER BY cid, CASE title_type WHEN 'primary' THEN 0 ELSE 1 END", null).use { c ->
                while (c.moveToNext()) workTitles.getOrPut(c.getString(0)) { mutableListOf() } += c.getString(1) to c.getString(2)
            }
            val numbers = mutableMapOf<String, MutableList<String>>()
            db.rawQuery("SELECT work_cid, number FROM catalogue_number ORDER BY work_cid, id", null).use { c ->
                while (c.moveToNext()) numbers.getOrPut(c.getString(0)) { mutableListOf() } += c.getString(1)
            }
            val instruments = mutableMapOf<String, String>()
            db.rawQuery("SELECT work_cid, instrument FROM work_instrument ORDER BY work_cid, position", null).use { c ->
                while (c.moveToNext()) if (!instruments.containsKey(c.getString(0))) instruments[c.getString(0)] = c.getString(1)
            }
            val movementRows = mutableListOf<GouldMovement>()
            db.rawQuery("SELECT cid, work_cid, primary_title, position, musical_key FROM movement ORDER BY work_cid, position, cid", null).use { c ->
                while (c.moveToNext()) movementRows += GouldMovement(c.getString(0), c.getString(1), c.getString(2), c.getInt(3), c.getString(4).orEmpty())
            }
            val movementsByWork = movementRows.groupBy { it.workCid }
            val setRows = mutableListOf<GouldWorkSet>()
            val setsByComposer = mutableMapOf<String, MutableList<GouldWorkSet>>()
            val setMembers = mutableMapOf<String, MutableList<Pair<String, Int>>>()
            db.rawQuery("SELECT set_id, composer_cid, title, subtitle FROM work_set ORDER BY rowid", null).use { c ->
                while (c.moveToNext()) {
                    val set = GouldWorkSet(c.getString(0), c.getString(1), c.getString(2), c.getString(3).orEmpty(), emptyList())
                    setRows += set
                    setsByComposer.getOrPut(set.composerCid) { mutableListOf() } += set
                }
            }
            db.rawQuery("SELECT set_id, work_cid, position FROM work_set_member ORDER BY set_id, position", null).use { c ->
                while (c.moveToNext()) setMembers.getOrPut(c.getString(0)) { mutableListOf() } += c.getString(1) to c.getInt(2)
            }
            val setByWork = mutableMapOf<String, String>()
            val sets = setRows.map { set ->
                val members = setMembers[set.setId].orEmpty().sortedBy { it.second }
                val workCids = members.map { it.first }
                workCids.forEach { setByWork[it] = set.setId }
                set.copy(workCids = workCids)
            }
            // Collection source namespace identifies asset directory (bach / chopin).
            val collectionNamespace = mutableMapOf<String, String>()
            db.rawQuery("SELECT entity_kind, entity_cid, namespace FROM legacy_identity WHERE resolution_status='verified'", null).use { c ->
                while (c.moveToNext()) if (c.getString(0) == "collection") collectionNamespace[c.getString(1)] = c.getString(2)
            }
            val entriesByCollection = mutableMapOf<String, MutableList<GouldCollectionEntry>>()
            db.rawQuery("SELECT collection_cid, position, number, work_cid, title, composer_name, catalogue_number, confidence FROM collection_entry ORDER BY collection_cid, position", null).use { c ->
                while (c.moveToNext()) entriesByCollection.getOrPut(c.getString(0)) { mutableListOf() } += GouldCollectionEntry(
                    position = c.getInt(1),
                    number = if (c.isNull(2)) null else c.getInt(2),
                    workCid = if (c.isNull(3)) null else c.getString(3),
                    title = c.getString(4),
                    composer = c.getString(5),
                    catalog = c.getString(6),
                    confidence = c.getString(7),
                )
            }
            val images = mutableMapOf<String, GouldCollectionImage>()
            db.rawQuery("SELECT collection_cid, asset, source_url, license, attribution FROM collection_image", null).use { c ->
                while (c.moveToNext()) images[c.getString(0)] = GouldCollectionImage(c.getString(1), c.getString(2), c.getString(3), c.getString(4))
            }
            val collectionRows = mutableListOf<GouldCollection>()
            db.rawQuery("SELECT cid, composer_cid, title, description, collection_type, short_title, year, manuscript, source_label FROM collection ORDER BY rowid", null).use { c ->
                while (c.moveToNext()) {
                    val cid = c.getString(0)
                    collectionRows += GouldCollection(
                        cid = cid,
                        composerCid = c.getString(1),
                        title = c.getString(2),
                        description = c.getString(3).orEmpty(),
                        collectionType = c.getString(4),
                        shortTitle = c.getString(5).orEmpty(),
                        year = if (c.isNull(6)) null else c.getInt(6),
                        manuscript = c.getString(7).orEmpty(),
                        sourceLabel = c.getString(8).orEmpty(),
                        image = images[cid],
                        entries = entriesByCollection[cid].orEmpty(),
                        assetDir = collectionNamespace[cid]?.substringAfter("curated-", "").orEmpty(),
                    )
                }
            }
            val works = mutableListOf<GouldWork>()
            db.rawQuery(
                "SELECT cid, composer_cid, primary_title, genre, form, composition_text, editorial_status, musical_key, publication_status, published_text, arrangement, doubtful, editorial_note FROM work ORDER BY rowid",
                null,
            ).use { c ->
                while (c.moveToNext()) {
                    val cid = c.getString(0)
                    val titles = workTitles[cid].orEmpty()
                    val primary = titles.firstOrNull { it.second == "primary" }?.first ?: c.getString(2)
                    val original = titles.firstOrNull { it.second == "original" }?.first.orEmpty()
                    val nums = numbers[cid].orEmpty()
                    works += GouldWork(
                        cid = cid,
                        composerCid = c.getString(1),
                        title = primary,
                        originalTitle = original,
                        catalog = nums.firstOrNull().orEmpty(),
                        identifiers = nums,
                        key = c.getString(7).orEmpty(),
                        workType = c.getString(3).orEmpty(),
                        genre = c.getString(3).orEmpty(),
                        form = c.getString(4).orEmpty(),
                        composed = c.getString(5).orEmpty(),
                        confidence = c.getString(6).orEmpty(),
                        publicationStatus = c.getString(8).orEmpty(),
                        published = c.getString(9).orEmpty(),
                        arrangement = c.getInt(10) != 0,
                        doubtful = c.getInt(11) != 0,
                        note = c.getString(12).orEmpty(),
                        instrumentation = instruments[cid].orEmpty(),
                        setId = setByWork[cid].orEmpty(),
                        movements = movementsByWork[cid].orEmpty(),
                    )
                }
            }
            return GouldCatalogueSnapshot(
                composers = composers,
                works = works,
                movements = movementRows,
                collections = collectionRows,
                sets = sets,
                aliases = aliases,
                legacyByCid = legacyByCid,
                editorial = editorial,
                sources = sources,
            )
        }
    }
}

data class GouldComposer(
    val cid: String,
    val name: String,
    val alternateNames: List<String>,
    val sortName: String,
    val period: String,
    val birth: String,
    val death: String,
    val biography: String,
    val biographyLanguage: String,
    val essentials: List<GouldFact>,
    val assetDir: String,
    val collectionsSubtitle: String,
)

data class GouldFact(val label: String, val value: String)
data class GouldEditorialText(val field: String, val language: String, val text: String, val status: String)
data class GouldSourceRef(val sourceId: String, val title: String, val url: String, val citation: String, val field: String)

data class GouldWork(
    val cid: String,
    val composerCid: String,
    val title: String,
    val originalTitle: String,
    val catalog: String,
    val identifiers: List<String>,
    val key: String,
    val workType: String,
    val genre: String,
    val form: String,
    val composed: String,
    val confidence: String,
    val publicationStatus: String,
    val published: String,
    val arrangement: Boolean,
    val doubtful: Boolean,
    val note: String,
    val instrumentation: String,
    val setId: String,
    val movements: List<GouldMovement>,
)

data class GouldMovement(
    val cid: String,
    val workCid: String,
    val title: String,
    val position: Int,
    val key: String,
)

data class GouldCollection(
    val cid: String,
    val composerCid: String,
    val title: String,
    val description: String,
    val collectionType: String,
    val shortTitle: String,
    val year: Int?,
    val manuscript: String,
    val sourceLabel: String,
    val image: GouldCollectionImage?,
    val entries: List<GouldCollectionEntry>,
    val assetDir: String,
) {
    val fullTitle: String get() = title
}

data class GouldCollectionEntry(
    val position: Int,
    val number: Int?,
    val workCid: String?,
    val title: String,
    val composer: String,
    val catalog: String,
    val confidence: String,
)

data class GouldCollectionImage(val asset: String, val sourceUrl: String, val license: String, val attribution: String)
data class GouldWorkSet(val setId: String, val composerCid: String, val title: String, val subtitle: String, val workCids: List<String>)
