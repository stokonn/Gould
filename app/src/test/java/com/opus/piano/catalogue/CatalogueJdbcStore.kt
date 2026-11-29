package com.opus.piano.catalogue

import androidx.sqlite.db.SupportSQLiteProgram
import androidx.sqlite.db.SupportSQLiteQuery
import com.opus.piano.data.catalogue.CatalogueEntity
import com.opus.piano.data.catalogue.CataloguePeriods
import com.opus.piano.data.catalogue.CatalogueRowInfo
import com.opus.piano.data.catalogue.CatalogueSearchStore
import com.opus.piano.data.catalogue.CatalogueValidation
import com.opus.piano.data.catalogue.CatalogueWork
import java.io.File
import java.sql.Connection
import java.sql.DriverManager
import java.sql.PreparedStatement
import java.sql.Types

/**
 * Isolated SQLite database that runs the production catalogue search pipeline on the JVM.
 *
 * The statements below are copied verbatim from the Room schema
 * `app/schemas/com.opus.piano.data.catalogue.CatalogueDatabase/1.json` (version 1, the shipped
 * schema), including Room's own `room_fts_content_sync_alias_fts_*` triggers. Aliases therefore
 * reach `alias_fts` exactly the way they do on a device, and [CatalogueSearchStore] methods map to
 * the same SQL the Room DAO emits. Only row assembly (Room's generated cursor mapping) is
 * reproduced here; the search, ranking, filtering, paging and suggestion logic under test is the
 * unmodified production implementation in `CatalogueSearch.kt`.
 */
internal object CatalogueTestSchema {
    private val tables = listOf(
        "CREATE TABLE IF NOT EXISTS `entities` (`id` TEXT NOT NULL, `kind` TEXT NOT NULL, `title` TEXT NOT NULL, `revision` INTEGER NOT NULL, `status` TEXT NOT NULL, PRIMARY KEY(`id`))",
        "CREATE TABLE IF NOT EXISTS `works` (`id` TEXT NOT NULL, `kind` TEXT NOT NULL, `workType` TEXT NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`id`, `kind`) REFERENCES `entities`(`id`, `kind`) ON UPDATE NO ACTION ON DELETE NO ACTION )",
        "CREATE TABLE IF NOT EXISTS `artists` (`id` TEXT NOT NULL, `kind` TEXT NOT NULL, `artistType` TEXT NOT NULL, `sortName` TEXT NOT NULL, `birth` TEXT, `birthPrecision` TEXT, `death` TEXT, `deathPrecision` TEXT, PRIMARY KEY(`id`), FOREIGN KEY(`id`, `kind`) REFERENCES `entities`(`id`, `kind`) ON UPDATE NO ACTION ON DELETE NO ACTION )",
        "CREATE TABLE IF NOT EXISTS `relationships` (`id` TEXT NOT NULL, `type` TEXT NOT NULL, `fromId` TEXT NOT NULL, `fromKind` TEXT NOT NULL, `toId` TEXT NOT NULL, `toKind` TEXT NOT NULL, `position` INTEGER NOT NULL, `medium` INTEGER NOT NULL, `role` TEXT NOT NULL, `creditedAs` TEXT NOT NULL, `sourceId` TEXT, PRIMARY KEY(`id`), FOREIGN KEY(`fromId`, `fromKind`) REFERENCES `entities`(`id`, `kind`) ON UPDATE NO ACTION ON DELETE NO ACTION , FOREIGN KEY(`toId`, `toKind`) REFERENCES `entities`(`id`, `kind`) ON UPDATE NO ACTION ON DELETE NO ACTION , FOREIGN KEY(`sourceId`) REFERENCES `sources`(`id`) ON UPDATE NO ACTION ON DELETE NO ACTION )",
        "CREATE TABLE IF NOT EXISTS `external_identities` (`provider` TEXT NOT NULL, `providerKind` TEXT NOT NULL, `externalId` TEXT NOT NULL, `entityId` TEXT NOT NULL, `evidence` TEXT NOT NULL, `reviewState` TEXT NOT NULL, `revision` INTEGER NOT NULL, `sourceId` TEXT, PRIMARY KEY(`provider`, `providerKind`, `externalId`), FOREIGN KEY(`entityId`) REFERENCES `entities`(`id`) ON UPDATE NO ACTION ON DELETE NO ACTION , FOREIGN KEY(`sourceId`) REFERENCES `sources`(`id`) ON UPDATE NO ACTION ON DELETE NO ACTION )",
        "CREATE TABLE IF NOT EXISTS `redirect_revisions` (`sourceId` TEXT NOT NULL, `revision` INTEGER NOT NULL, `targetId` TEXT, `kind` TEXT NOT NULL, `reason` TEXT NOT NULL, `evidence` TEXT NOT NULL, `reviewer` TEXT NOT NULL, PRIMARY KEY(`sourceId`, `revision`), FOREIGN KEY(`sourceId`, `kind`) REFERENCES `entities`(`id`, `kind`) ON UPDATE NO ACTION ON DELETE NO ACTION , FOREIGN KEY(`targetId`, `kind`) REFERENCES `entities`(`id`, `kind`) ON UPDATE NO ACTION ON DELETE NO ACTION )",
        "CREATE TABLE IF NOT EXISTS `aliases` (`rowid` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `entityId` TEXT NOT NULL, `language` TEXT NOT NULL, `value` TEXT NOT NULL, `normalized` TEXT NOT NULL, `aliasType` TEXT NOT NULL, FOREIGN KEY(`entityId`) REFERENCES `entities`(`id`) ON UPDATE NO ACTION ON DELETE NO ACTION )",
        "CREATE VIRTUAL TABLE IF NOT EXISTS `alias_fts` USING FTS4(`normalized` TEXT NOT NULL, tokenize=unicode61, content=`aliases`)",
        "CREATE TABLE IF NOT EXISTS `sources` (`id` TEXT NOT NULL, `provider` TEXT NOT NULL, `recordId` TEXT NOT NULL, `revision` TEXT NOT NULL, `payloadSha256` TEXT NOT NULL, `retrievedAt` TEXT NOT NULL, `sourceUrl` TEXT NOT NULL, PRIMARY KEY(`id`))",
        "CREATE TABLE IF NOT EXISTS `assertions` (`id` TEXT NOT NULL, `entityId` TEXT NOT NULL, `field` TEXT NOT NULL, `valueJson` TEXT NOT NULL, `sourceId` TEXT NOT NULL, `rightsId` TEXT NOT NULL, `selected` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`entityId`) REFERENCES `entities`(`id`) ON UPDATE NO ACTION ON DELETE NO ACTION , FOREIGN KEY(`sourceId`) REFERENCES `sources`(`id`) ON UPDATE NO ACTION ON DELETE NO ACTION , FOREIGN KEY(`rightsId`) REFERENCES `rights`(`id`) ON UPDATE NO ACTION ON DELETE NO ACTION )",
        "CREATE TABLE IF NOT EXISTS `rights` (`id` TEXT NOT NULL, `license` TEXT NOT NULL, `licenseUrl` TEXT NOT NULL, `attribution` TEXT NOT NULL, `reviewState` TEXT NOT NULL, `adaptation` TEXT NOT NULL, PRIMARY KEY(`id`))",
        "CREATE INDEX IF NOT EXISTS `index_entities_kind_title_id` ON `entities` (`kind`, `title`, `id`)",
        "CREATE INDEX IF NOT EXISTS `index_relationships_type_fromId_position` ON `relationships` (`type`, `fromId`, `position`)",
        "CREATE INDEX IF NOT EXISTS `index_relationships_toId_toKind` ON `relationships` (`toId`, `toKind`)",
        "CREATE INDEX IF NOT EXISTS `index_aliases_normalized_entityId` ON `aliases` (`normalized`, `entityId`)",
        "CREATE UNIQUE INDEX IF NOT EXISTS `index_aliases_entityId_language_value` ON `aliases` (`entityId`, `language`, `value`)",
        "CREATE UNIQUE INDEX IF NOT EXISTS `index_entities_id_kind` ON `entities` (`id`, `kind`)",
        "CREATE INDEX IF NOT EXISTS `index_works_id_kind` ON `works` (`id`, `kind`)",
        "CREATE INDEX IF NOT EXISTS `index_artists_id_kind` ON `artists` (`id`, `kind`)",
        // Room's FTS4 content-sync triggers for @Fts4(contentEntity = CatalogueAlias::class).
        "CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_alias_fts_BEFORE_UPDATE BEFORE UPDATE ON aliases BEGIN DELETE FROM alias_fts WHERE docid=OLD.rowid; END",
        "CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_alias_fts_BEFORE_DELETE BEFORE DELETE ON aliases BEGIN DELETE FROM alias_fts WHERE docid=OLD.rowid; END",
        "CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_alias_fts_AFTER_UPDATE AFTER UPDATE ON aliases BEGIN INSERT INTO alias_fts(docid,normalized) VALUES(NEW.rowid,NEW.normalized); END",
        "CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_alias_fts_AFTER_INSERT AFTER INSERT ON aliases BEGIN INSERT INTO alias_fts(docid,normalized) VALUES(NEW.rowid,NEW.normalized); END"
    )
    val statements: List<String> = tables
}

internal class CatalogueJdbcStore(
    private val connection: Connection,
    private val generation: String = "jvm-test-generation",
    private val periods: CataloguePeriods = CataloguePeriods.EMPTY
) : CatalogueSearchStore, AutoCloseable {

    override suspend fun generation() = generation

    override suspend fun queryEntities(query: SupportSQLiteQuery): List<CatalogueEntity> {
        val args = bindings(query)
        return connection.prepareStatement(query.sql).use { statement ->
            bind(statement, args)
            statement.executeQuery().use { rows ->
                buildList {
                    while (rows.next()) add(
                        CatalogueEntity(
                            rows.getString("id"), rows.getString("kind"), rows.getString("title"),
                            rows.getLong("revision"), rows.getString("status")
                        )
                    )
                }
            }
        }
    }

    override fun postingCount(match: String): Long =
        connection.prepareStatement("SELECT COUNT(*) FROM alias_fts WHERE alias_fts MATCH ?").use { statement ->
            statement.setString(1, match)
            statement.executeQuery().use { rows -> rows.next(); rows.getLong(1) }
        }

    override suspend fun workTypes(ids: List<String>): List<CatalogueWork> {
        if (ids.isEmpty()) return emptyList()
        return connection.prepareStatement("SELECT id, kind, workType FROM works WHERE id IN (${placeholders(ids.size)})").use { statement ->
            bind(statement, ids)
            statement.executeQuery().use { rows ->
                buildList { while (rows.next()) add(CatalogueWork(rows.getString("id"), rows.getString("kind"), rows.getString("workType"))) }
            }
        }
    }

    /** Display context only: the same three bounded reads the Room-backed store performs. */
    override fun rowInfo(ids: List<String>): Map<String, CatalogueRowInfo> {
        if (ids.isEmpty()) return emptyMap()
        val types = mutableMapOf<String, String>()
        val providers = mutableMapOf<String, MutableSet<String>>()
        val composers = mutableMapOf<String, MutableSet<String>>()
        connection.prepareStatement("SELECT id, artistType FROM artists WHERE id IN (${placeholders(ids.size)})").use { statement ->
            bind(statement, ids)
            statement.executeQuery().use { rows -> while (rows.next()) types[rows.getString(1)] = rows.getString(2) }
        }
        connection.prepareStatement("SELECT entityId, provider, providerKind FROM external_identities WHERE reviewState='reviewed' AND entityId IN (${placeholders(ids.size)}) ORDER BY provider").use { statement ->
            bind(statement, ids)
            statement.executeQuery().use { rows ->
                while (rows.next()) {
                    val id = rows.getString(1); val provider = rows.getString(2)
                    providers.getOrPut(id) { linkedSetOf() }.add(provider)
                    if (provider == "openopus" && rows.getString(3) == "composer") types[id] = "composer"
                }
            }
        }
        connection.prepareStatement("SELECT r.fromId, e.title FROM relationships r JOIN entities e ON e.id=r.toId WHERE r.type='credit' AND r.role='composer' AND r.fromId IN (${placeholders(ids.size)}) ORDER BY r.position, e.id").use { statement ->
            bind(statement, ids)
            statement.executeQuery().use { rows -> while (rows.next()) composers.getOrPut(rows.getString(1)) { linkedSetOf() }.add(rows.getString(2)) }
        }
        return ids.associateWith { CatalogueRowInfo(types[it], composers[it]?.toList().orEmpty(), providers[it]?.toList().orEmpty()) }
    }

    override suspend fun aliasPrefix(prefix: String): List<String> =
        connection.prepareStatement("SELECT normalized FROM aliases WHERE normalized>=? AND normalized<? ORDER BY normalized LIMIT 200").use { statement ->
            statement.setString(1, prefix); statement.setString(2, prefix + "\uffff")
            statement.executeQuery().use { rows -> buildList { while (rows.next()) add(rows.getString(1)) } }
        }

    override fun composerIds(selected: Set<String>) = periods.composerIds(selected)

    // ---- fixture writing -------------------------------------------------------------------

    fun exec(sql: String, args: List<Any?> = emptyList()) {
        connection.prepareStatement(sql).use { statement -> bind(statement, args); statement.execute() }
    }

    fun entity(id: String, kind: String, title: String, status: String = "active") =
        exec("INSERT INTO entities(id,kind,title,revision,status) VALUES(?,?,?,1,?)", listOf(id, kind, title, status))

    fun artist(id: String, title: String, artistType: String = "person", status: String = "active") {
        entity(id, "artist", title, status)
        exec("INSERT INTO artists(id,kind,artistType,sortName) VALUES(?,'artist',?,?)", listOf(id, artistType, title))
        alias(id, title)
    }

    fun work(id: String, title: String, workType: String = "composition", status: String = "active") {
        entity(id, "work", title, status)
        exec("INSERT INTO works(id,kind,workType) VALUES(?,'work',?)", listOf(id, workType))
        alias(id, title)
    }

    /** Uses the production normalisation and lets the Room FTS trigger index the alias. */
    fun alias(id: String, value: String, language: String = "und") =
        exec("INSERT INTO aliases(entityId,language,value,normalized,aliasType) VALUES(?,?,?,?,'name')", listOf(id, language, value, CatalogueValidation.normalized(value)))

    fun credit(workId: String, artistId: String, position: Int = 0, role: String = "composer", creditedAs: String = "") =
        exec(
            "INSERT INTO relationships(id,type,fromId,fromKind,toId,toKind,position,medium,role,creditedAs) VALUES(?,'credit',?,'work',?,'artist',?,1,?,?)",
            listOf(java.util.UUID.randomUUID().toString(), workId, artistId, position, role, creditedAs)
        )

    fun redirect(fromId: String, toId: String, kind: String) = exec(
        "INSERT INTO redirect_revisions(sourceId,revision,targetId,kind,reason,evidence,reviewer) VALUES(?,1,?,?,?,?,?)",
        listOf(fromId, toId, kind, "merged duplicate", "same composer evidence", "test")
    )

    fun identity(provider: String, providerKind: String, externalId: String, entityId: String, reviewState: String = "observed") =
        exec("INSERT INTO external_identities(provider,providerKind,externalId,entityId,evidence,reviewState,revision) VALUES(?,?,?,?,?,?,1)",
            listOf(provider, providerKind, externalId, entityId, "test evidence", reviewState))

    fun source(id: String, provider: String) = exec(
        "INSERT INTO sources(id,provider,recordId,revision,payloadSha256,retrievedAt,sourceUrl) VALUES(?,?,?,?,?,?,?)",
        listOf(id, provider, "record", "rev", "0".repeat(64), "2026-01-01T00:00:00Z", "https://example.invalid")
    )

    fun assertion(id: String, entityId: String, field: String, value: String, sourceId: String) = exec(
        "INSERT INTO assertions(id,entityId,field,valueJson,sourceId,rightsId,selected) VALUES(?,?,?,?,?,'rights',1)",
        listOf(id, entityId, field, """{"value":"$value"}""", sourceId)
    )

    /** Raw SQL row helper for fixture assertions and schema probes. */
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
        /** Create an empty isolated catalogue database file (or open an existing catalogue). */
        fun open(
            file: File = File.createTempFile("gould-catalogue-", ".db").also { it.delete() },
            periods: CataloguePeriods = CataloguePeriods.EMPTY,
            generation: String = "jvm-test-generation"
        ): CatalogueJdbcStore {
            val connection = DriverManager.getConnection("jdbc:sqlite:${file.absolutePath}")
            connection.createStatement().use { statement -> CatalogueTestSchema.statements.forEach { statement.execute(it) } }
            connection.autoCommit = true
            return CatalogueJdbcStore(connection, generation, periods)
        }
    }
}
