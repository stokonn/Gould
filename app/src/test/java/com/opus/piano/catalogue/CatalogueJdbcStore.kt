package com.opus.piano.catalogue

import androidx.sqlite.db.SupportSQLiteProgram
import androidx.sqlite.db.SupportSQLiteQuery
import com.opus.piano.data.catalogue.CatalogueEntity
import com.opus.piano.data.catalogue.CataloguePeriods
import com.opus.piano.data.catalogue.CatalogueRowInfo
import com.opus.piano.data.catalogue.CatalogueSearchStore
import com.opus.piano.data.catalogue.CatalogueValidation
import com.opus.piano.data.catalogue.CatalogueWorkTypeRow
import java.io.File
import java.sql.Connection
import java.sql.DriverManager
import java.sql.PreparedStatement
import java.sql.Types

internal object CatalogueTestSchema {
    private val tables = listOf(
        "CREATE TABLE IF NOT EXISTS `entities` (`entityKey` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `id` TEXT NOT NULL, `kind` TEXT NOT NULL, `title` TEXT NOT NULL, `revision` INTEGER NOT NULL, `status` TEXT NOT NULL, `disambiguation` TEXT, UNIQUE(`id`))",
        "CREATE TABLE IF NOT EXISTS `works` (`entityKey` INTEGER NOT NULL, `workType` TEXT NOT NULL, PRIMARY KEY(`entityKey`), FOREIGN KEY(`entityKey`) REFERENCES `entities`(`entityKey`))",
        "CREATE TABLE IF NOT EXISTS `artists` (`entityKey` INTEGER NOT NULL, `artistType` TEXT NOT NULL, `sortName` TEXT NOT NULL, `birth` TEXT, `birthPrecision` TEXT, `death` TEXT, `deathPrecision` TEXT, PRIMARY KEY(`entityKey`), FOREIGN KEY(`entityKey`) REFERENCES `entities`(`entityKey`))",
        "CREATE TABLE IF NOT EXISTS `relationships` (`id` TEXT NOT NULL, `type` TEXT NOT NULL, `fromKey` INTEGER NOT NULL, `toKey` INTEGER NOT NULL, `position` INTEGER NOT NULL, `medium` INTEGER NOT NULL, `role` TEXT NOT NULL, `creditedAs` TEXT NOT NULL, `sourceId` TEXT, PRIMARY KEY(`id`), FOREIGN KEY(`fromKey`) REFERENCES `entities`(`entityKey`), FOREIGN KEY(`toKey`) REFERENCES `entities`(`entityKey`))",
        "CREATE TABLE IF NOT EXISTS `external_identities` (`provider` TEXT NOT NULL, `providerKind` TEXT NOT NULL, `externalId` TEXT NOT NULL, `entityKey` INTEGER NOT NULL, `evidence` TEXT NOT NULL, `reviewState` TEXT NOT NULL, `revision` INTEGER NOT NULL, `sourceId` TEXT, PRIMARY KEY(`provider`,`providerKind`,`externalId`), FOREIGN KEY(`entityKey`) REFERENCES `entities`(`entityKey`))",
        "CREATE TABLE IF NOT EXISTS `redirect_revisions` (`sourceKey` INTEGER NOT NULL, `revision` INTEGER NOT NULL, `targetKey` INTEGER, `kind` TEXT NOT NULL, `reason` TEXT NOT NULL, `evidence` TEXT NOT NULL, `reviewer` TEXT NOT NULL, PRIMARY KEY(`sourceKey`,`revision`), FOREIGN KEY(`sourceKey`) REFERENCES `entities`(`entityKey`), FOREIGN KEY(`targetKey`) REFERENCES `entities`(`entityKey`))",
        "CREATE TABLE IF NOT EXISTS `aliases` (`rowid` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `entityKey` INTEGER NOT NULL, `language` TEXT NOT NULL, `value` TEXT NOT NULL, `aliasType` TEXT NOT NULL, FOREIGN KEY(`entityKey`) REFERENCES `entities`(`entityKey`))",
        "CREATE TABLE IF NOT EXISTS `search` (`entityKey` INTEGER NOT NULL, `text` TEXT NOT NULL, PRIMARY KEY(`entityKey`), FOREIGN KEY(`entityKey`) REFERENCES `entities`(`entityKey`))",
        "CREATE VIRTUAL TABLE IF NOT EXISTS `search_fts` USING FTS4(`text` TEXT NOT NULL, tokenize=unicode61, content=`search`)",
        "CREATE TABLE IF NOT EXISTS `tokens` (`token` TEXT NOT NULL, PRIMARY KEY(`token`))",
        "CREATE TABLE IF NOT EXISTS `sources` (`id` TEXT NOT NULL, `provider` TEXT NOT NULL, `recordId` TEXT NOT NULL, `revision` TEXT NOT NULL, `payloadSha256` TEXT NOT NULL, `retrievedAt` TEXT NOT NULL, `sourceUrl` TEXT NOT NULL, PRIMARY KEY(`id`))",
        "CREATE TABLE IF NOT EXISTS `assertions` (`id` TEXT NOT NULL, `entityKey` INTEGER NOT NULL, `field` TEXT NOT NULL, `valueJson` TEXT NOT NULL, `sourceId` TEXT NOT NULL, `rightsId` TEXT NOT NULL, `selected` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`entityKey`) REFERENCES `entities`(`entityKey`))",
        "CREATE TABLE IF NOT EXISTS `rights` (`id` TEXT NOT NULL, `license` TEXT NOT NULL, `licenseUrl` TEXT NOT NULL, `attribution` TEXT NOT NULL, `reviewState` TEXT NOT NULL, `adaptation` TEXT NOT NULL, PRIMARY KEY(`id`))",
        "CREATE INDEX IF NOT EXISTS `index_entities_kind_title` ON `entities` (`kind`,`title`)",
        "CREATE INDEX IF NOT EXISTS `index_relationships_type_fromKey_position` ON `relationships` (`type`,`fromKey`,`position`)",
        "CREATE INDEX IF NOT EXISTS `index_relationships_toKey` ON `relationships` (`toKey`)",
        "CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_search_BEFORE_UPDATE BEFORE UPDATE ON search BEGIN DELETE FROM search_fts WHERE docid=OLD.entityKey; END",
        "CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_search_BEFORE_DELETE BEFORE DELETE ON search BEGIN DELETE FROM search_fts WHERE docid=OLD.entityKey; END",
        "CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_search_AFTER_UPDATE AFTER UPDATE ON search BEGIN INSERT INTO search_fts(docid,text) VALUES(NEW.entityKey,NEW.text); END",
        "CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_search_AFTER_INSERT AFTER INSERT ON search BEGIN INSERT INTO search_fts(docid,text) VALUES(NEW.entityKey,NEW.text); END"
    )
    val statements: List<String> = tables
}

internal class CatalogueJdbcStore(
    private val connection: Connection,
    private val generation: String = "jvm-test-generation",
    private val periods: CataloguePeriods = CataloguePeriods.EMPTY
) : CatalogueSearchStore, AutoCloseable {

    private val keys = mutableMapOf<String, Long>()
    private var nextKey = 1L

    override suspend fun generation() = generation

    override suspend fun queryEntities(query: SupportSQLiteQuery): List<CatalogueEntity> {
        val args = bindings(query)
        return connection.prepareStatement(query.sql).use { statement ->
            bind(statement, args)
            statement.executeQuery().use { rows ->
                buildList {
                    while (rows.next()) add(
                        CatalogueEntity(
                            entityKey = rows.getLong("entityKey"),
                            id = rows.getString("id"),
                            kind = rows.getString("kind"),
                            title = rows.getString("title"),
                            revision = rows.getLong("revision"),
                            status = rows.getString("status")
                        )
                    )
                }
            }
        }
    }

    override fun postingCount(match: String): Long =
        connection.prepareStatement("SELECT COUNT(*) FROM search_fts WHERE search_fts MATCH ?").use { statement ->
            statement.setString(1, match)
            statement.executeQuery().use { rows -> rows.next(); rows.getLong(1) }
        }

    override suspend fun workTypes(ids: List<String>): List<CatalogueWorkTypeRow> {
        if (ids.isEmpty()) return emptyList()
        // resolve ids to keys via entities
        val keyList = ids.mapNotNull { keys[it] }
        if (keyList.isEmpty()) return emptyList()
        return connection.prepareStatement("SELECT e.id, w.workType FROM works w JOIN entities e ON e.entityKey=w.entityKey WHERE e.id IN (${placeholders(ids.size)})").use { statement ->
            bind(statement, ids)
            statement.executeQuery().use { rows ->
                buildList { while (rows.next()) add(CatalogueWorkTypeRow(rows.getString("id"), rows.getString("workType"))) }
            }
        }
    }

    override fun rowInfo(ids: List<String>): Map<String, CatalogueRowInfo> {
        if (ids.isEmpty()) return emptyMap()
        val types = mutableMapOf<String, String>()
        val providers = mutableMapOf<String, MutableSet<String>>()
        val composers = mutableMapOf<String, MutableSet<String>>()
        connection.prepareStatement("SELECT e.id, a.artistType FROM artists a JOIN entities e ON e.entityKey=a.entityKey WHERE e.id IN (${placeholders(ids.size)})").use { statement ->
            bind(statement, ids)
            statement.executeQuery().use { rows -> while (rows.next()) types[rows.getString(1)] = rows.getString(2) }
        }
        connection.prepareStatement("SELECT e.id, ei.provider, ei.providerKind FROM external_identities ei JOIN entities e ON e.entityKey=ei.entityKey WHERE ei.reviewState='reviewed' AND e.id IN (${placeholders(ids.size)}) ORDER BY ei.provider").use { statement ->
            bind(statement, ids)
            statement.executeQuery().use { rows ->
                while (rows.next()) {
                    val id = rows.getString(1); val provider = rows.getString(2)
                    providers.getOrPut(id) { linkedSetOf() }.add(provider)
                    if (provider == "openopus" && rows.getString(3) == "composer") types[id] = "composer"
                }
            }
        }
        connection.prepareStatement("SELECT ef.id, et.title FROM relationships r JOIN entities ef ON ef.entityKey=r.fromKey JOIN entities et ON et.entityKey=r.toKey WHERE r.type='credit' AND r.role='composer' AND ef.id IN (${placeholders(ids.size)}) ORDER BY r.position, et.id").use { statement ->
            bind(statement, ids)
            statement.executeQuery().use { rows -> while (rows.next()) composers.getOrPut(rows.getString(1)) { linkedSetOf() }.add(rows.getString(2)) }
        }
        return ids.associateWith { CatalogueRowInfo(types[it], composers[it]?.toList().orEmpty(), providers[it]?.toList().orEmpty()) }
    }

    override suspend fun aliasPrefix(prefix: String): List<String> =
        connection.prepareStatement("SELECT token FROM tokens WHERE token>=? AND token<? ORDER BY token LIMIT 200").use { statement ->
            statement.setString(1, prefix); statement.setString(2, prefix + "\uffff")
            statement.executeQuery().use { rows -> buildList { while (rows.next()) add(rows.getString(1)) } }
        }

    override fun composerIds(selected: Set<String>) = periods.composerIds(selected)

    fun exec(sql: String, args: List<Any?> = emptyList()) {
        connection.prepareStatement(sql).use { statement -> bind(statement, args); statement.execute() }
    }

    private fun key(id: String): Long = keys.getOrPut(id) { nextKey++ }

    fun entity(id: String, kind: String, title: String, status: String = "active") {
        val k = key(id)
        exec("INSERT INTO entities(entityKey,id,kind,title,revision,status) VALUES(?,?,?, ?,1,?)", listOf(k, id, kind, title, status))
        // search doc
        val text = CatalogueValidation.normalized(title)
        exec("INSERT INTO search(entityKey,text) VALUES(?,?)", listOf(k, text))
        val tok = text.split(' ').firstOrNull().orEmpty()
        if (tok.isNotBlank()) exec("INSERT OR IGNORE INTO tokens(token) VALUES(?)", listOf(tok))
    }

    fun artist(id: String, title: String, artistType: String = "person", status: String = "active") {
        entity(id, "artist", title, status)
        val k = keys[id]!!
        exec("INSERT INTO artists(entityKey,artistType,sortName) VALUES(?,?,?)", listOf(k, artistType, title))
        alias(id, title)
    }

    fun work(id: String, title: String, workType: String = "composition", status: String = "active") {
        entity(id, "work", title, status)
        val k = keys[id]!!
        exec("INSERT INTO works(entityKey,workType) VALUES(?,?)", listOf(k, workType))
        alias(id, title)
    }

    fun alias(id: String, value: String, language: String = "und") {
        val k = keys[id] ?: return
        exec("INSERT INTO aliases(entityKey,language,value,aliasType) VALUES(?,?,?,'name')", listOf(k, language, value))
        // add value to search doc
        val cur = connection.prepareStatement("SELECT text FROM search WHERE entityKey=?").use { s ->
            s.setLong(1, k); s.executeQuery().use { r -> if (r.next()) r.getString(1) else "" }
        }
        val newText = (cur + " " + CatalogueValidation.normalized(value)).trim()
        exec("UPDATE search SET text=? WHERE entityKey=?", listOf(newText, k))
        // token
        CatalogueValidation.normalized(value).split(' ').forEach { t ->
            if (t.isNotBlank()) exec("INSERT OR IGNORE INTO tokens(token) VALUES(?)", listOf(t))
        }
    }

    fun credit(workId: String, artistId: String, position: Int = 0, role: String = "composer", creditedAs: String = "") {
        val fromK = keys[workId] ?: return
        val toK = keys[artistId] ?: return
        exec(
            "INSERT INTO relationships(id,type,fromKey,toKey,position,medium,role,creditedAs) VALUES(?,'credit',?,?,?,1,?,?)",
            listOf(java.util.UUID.randomUUID().toString(), fromK, toK, position, role, creditedAs)
        )
    }

    fun redirect(fromId: String, toId: String, kind: String) = exec(
        "INSERT INTO redirect_revisions(sourceKey,revision,targetKey,kind,reason,evidence,reviewer) VALUES(?,1,?,?,?,?,?)",
        listOf(keys[fromId], toId.let { keys[it] }, kind, "merged duplicate", "same composer evidence", "test")
    )

    fun identity(provider: String, providerKind: String, externalId: String, entityId: String, reviewState: String = "observed") =
        exec("INSERT INTO external_identities(provider,providerKind,externalId,entityKey,evidence,reviewState,revision) VALUES(?,?,?,?,?,?,1)",
            listOf(provider, providerKind, externalId, keys[entityId], "test evidence", reviewState))

    fun source(id: String, provider: String) = exec(
        "INSERT INTO sources(id,provider,recordId,revision,payloadSha256,retrievedAt,sourceUrl) VALUES(?,?,?,?,?,?,?)",
        listOf(id, provider, "record", "rev", "0".repeat(64), "2026-01-01T00:00:00Z", "https://example.invalid")
    )

    fun assertion(id: String, entityId: String, field: String, value: String, sourceId: String) {
        val k = keys[entityId] ?: return
        exec("INSERT INTO assertions(id,entityKey,field,valueJson,sourceId,rightsId,selected) VALUES(?,?,?,?,?,'rights',1)",
            listOf(id, k, field, """{"value":"$value"}""", sourceId))
    }

    fun column(sql: String, args: List<Any?> = emptyList()): List<String> =
        connection.prepareStatement(sql).use { statement ->
            bind(statement, args)
            statement.executeQuery().use { rows -> buildList { while (rows.next()) add(rows.getString(1)) } }
        }

    override fun close() = connection.close()

    private fun placeholders(count: Int) = (1..count).joinToString(",") { "?" }

    private fun bindings(query: SupportSQLiteQuery): List<Any?> {
        val args = mutableListOf<Any?>()
        query.bindTo(object : SupportSQLiteProgram {
            override fun bindNull(index: Int) { args += null }
            override fun bindLong(index: Int, value: Long) { args += value }
            override fun bindDouble(index: Int, value: Double) { args += value }
            override fun bindString(index: Int, value: String) { args += value }
            override fun bindBlob(index: Int, value: ByteArray) { args += value }
            override fun clearBindings() { args.clear() }
            override fun close() {}
        })
        return args
    }

    private fun bind(statement: PreparedStatement, args: List<Any?>) {
        args.forEachIndexed { index, value ->
            when (value) {
                null -> statement.setNull(index + 1, Types.NULL)
                is String -> statement.setString(index + 1, value)
                is Long -> statement.setLong(index + 1, value)
                is Int -> statement.setInt(index + 1, value)
                is Double -> statement.setDouble(index + 1, value)
                is ByteArray -> statement.setBytes(index + 1, value)
                is Boolean -> statement.setBoolean(index + 1, value)
                else -> statement.setObject(index + 1, value)
            }
        }
    }

    companion object {
        fun open(
            file: File = File.createTempFile("gould-catalogue-", ".db").also { it.delete() },
            periods: CataloguePeriods = CataloguePeriods.EMPTY,
            generation: String = "jvm-test-generation"
        ): CatalogueJdbcStore {
            val connection = DriverManager.getConnection("jdbc:sqlite:${file.absolutePath}")
            CatalogueTestSchema.statements.forEach { sql -> connection.createStatement().use { stmt -> stmt.execute(sql) } }
            // rights row for assertions
            connection.createStatement().use { it.execute("INSERT OR IGNORE INTO rights(id,license,licenseUrl,attribution,reviewState,adaptation) VALUES('rights','CC0-1.0','https://creativecommons.org/publicdomain/zero/1.0/','test','approved','')") }
            return CatalogueJdbcStore(connection, generation, periods)
        }
    }
}
