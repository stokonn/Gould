package com.opus.piano.data.catalogue

import androidx.room.*

import android.content.Context
import androidx.sqlite.db.SupportSQLiteDatabase

/** Persisted edge joined with both endpoint identities for the public model. */
data class CatalogueEdgeRow(
    val id: String,
    val type: String,
    val fromId: String,
    val fromKind: String,
    val toId: String,
    val toKind: String,
    val position: Int,
    val medium: Int,
    val role: String,
    val creditedAs: String,
    val sourceId: String?
)

@Dao
internal interface CatalogueDao {
    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun insert(row: CatalogueEntity): Long
    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun insert(row: CatalogueWork)
    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun insert(row: CatalogueArrangement)
    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun insert(row: CatalogueArtist)
    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun insert(row: CatalogueAlbum)
    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun insert(row: CatalogueRelease)
    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun insert(row: CatalogueRecording)
    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun insert(row: CatalogueCollection)
    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun insert(row: CatalogueEdge)
    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun insert(row: CatalogueIdentity)
    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun insert(row: CatalogueIdentityRevision)
    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun insert(row: CatalogueRedirect)
    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun insert(row: CatalogueAlias)
    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun insert(row: CatalogueSearchDoc)
    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun insert(row: CatalogueToken)
    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun insert(row: CatalogueSource)
    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun insert(row: CatalogueRights)
    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun insert(row: CatalogueAssertion)
    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun insert(row: CatalogueDocument)
    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun insert(row: CatalogueMedia)
    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun insert(row: CatalogueState)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertToken(row: CatalogueToken): Long

    @Query("SELECT entityKey FROM entities WHERE id=:id") suspend fun keyOf(id: String): Long?
    @Query("SELECT * FROM entities WHERE id = :id") suspend fun entity(id: String): CatalogueEntity?
    @Query("SELECT * FROM entities WHERE entityKey = :key") suspend fun entityByKey(key: Long): CatalogueEntity?
    @Query("SELECT workType FROM works WHERE entityKey=:key") suspend fun workType(key: Long): String?
    @Query("SELECT e.id AS id, w.workType AS workType FROM works w JOIN entities e ON e.entityKey=w.entityKey WHERE e.id IN (:ids)") suspend fun workTypes(ids: List<String>): List<CatalogueWorkTypeRow>
    @Query("SELECT * FROM relationships WHERE fromKey = :key OR toKey = :key ORDER BY type, medium, position, id LIMIT :limit") suspend fun edges(key: Long, limit: Int): List<CatalogueEdge>
    @Query("""SELECT r.id, r.type, f.id AS fromId, f.kind AS fromKind, t.id AS toId, t.kind AS toKind,
        r.position, r.medium, r.role, r.creditedAs, r.sourceId
        FROM relationships r JOIN entities f ON f.entityKey=r.fromKey JOIN entities t ON t.entityKey=r.toKey
        WHERE r.fromKey=:key OR r.toKey=:key ORDER BY r.type, r.medium, r.position, r.id LIMIT :limit""")
    suspend fun edgesWithIdentities(key: Long, limit: Int): List<CatalogueEdgeRow>
    @Query("""SELECT r.id, r.type, f.id AS fromId, f.kind AS fromKind, t.id AS toId, t.kind AS toKind,
        r.position, r.medium, r.role, r.creditedAs, r.sourceId
        FROM relationships r JOIN entities f ON f.entityKey=r.fromKey JOIN entities t ON t.entityKey=r.toKey
        WHERE r.fromKey=:key ORDER BY r.type, r.medium, r.position, r.id LIMIT :limit""")
    suspend fun edgesFrom(key: Long, limit: Int): List<CatalogueEdgeRow>
    @Query("SELECT COUNT(*) FROM relationships WHERE type='credit' AND toKey=:key") suspend fun creditCount(key: Long): Int
    @Query("SELECT * FROM assertions WHERE entityKey=:key AND (:field IS NULL OR field=:field) ORDER BY field, selected DESC, id LIMIT 200") suspend fun assertions(key: Long, field: String? = null): List<CatalogueAssertion>
    @Query("SELECT EXISTS(SELECT 1 FROM assertions WHERE entityKey=:key AND field=:field)") suspend fun hasAssertion(key: Long, field: String): Boolean
    @Query("SELECT EXISTS(SELECT 1 FROM assertions WHERE entityKey=:key AND field=:field AND sourceId=:source AND valueJson=:value)") suspend fun hasAssertionValue(key: Long, field: String, source: String, value: String): Boolean
    @Query("SELECT EXISTS(SELECT 1 FROM aliases WHERE entityKey=:key AND language=:language AND value=:value)") suspend fun hasAlias(key: Long, language: String, value: String): Boolean
    @Query("SELECT EXISTS(SELECT 1 FROM relationships WHERE fromKey=:from AND toKey=:to AND type=:type)") suspend fun hasEdge(from: Long, to: Long, type: String): Boolean
    @Query("SELECT * FROM external_identities WHERE provider = :provider AND providerKind = :kind AND externalId = :id") suspend fun identity(provider: String, kind: String, id: String): CatalogueIdentity?
    @Query("""SELECT x.provider,x.providerKind,x.externalId,e.id AS entityId,x.evidence,x.reviewState,x.revision,x.sourceId
        FROM external_identities x JOIN entities e ON e.entityKey=x.entityKey WHERE x.entityKey=:key
        ORDER BY x.provider,x.providerKind,x.externalId LIMIT 40""")
    suspend fun identities(key: Long): List<CatalogueIdentityRow>
    @Query("SELECT * FROM sources WHERE provider=:provider AND recordId=:recordId AND revision=:revision LIMIT 1") suspend fun sourceObservation(provider: String, recordId: String, revision: String): CatalogueSource?
    @Query("SELECT * FROM sources WHERE id=:id") suspend fun source(id: String): CatalogueSource?
    @Query("SELECT * FROM rights WHERE id = :id") suspend fun rights(id: String): CatalogueRights?
    @Query("SELECT * FROM redirect_revisions WHERE sourceKey = :key ORDER BY revision DESC LIMIT 1") suspend fun redirect(key: Long): CatalogueRedirect?
    @Query("SELECT token FROM tokens WHERE token>=:prefix AND token<:upper ORDER BY token LIMIT 200") suspend fun tokenPrefix(prefix: String, upper: String): List<String>
    @Query("SELECT DISTINCT valueJson FROM assertions WHERE field='epoch' AND selected=1 ORDER BY valueJson LIMIT 40") suspend fun availablePeriods(): List<String>
    @Query("SELECT DISTINCT workType FROM works ORDER BY workType LIMIT 20") suspend fun availableWorkTypes(): List<String>
    @Query("SELECT COUNT(*) FROM entities WHERE kind='artist' AND status='active'") suspend fun activeArtistCount(): Int
    @Query("SELECT COUNT(*) FROM entities WHERE status='active'") suspend fun activeEntityCount(): Int
    @Query("SELECT e.* FROM entities e WHERE e.id > :after AND (:kind IS NULL OR e.kind = :kind) ORDER BY e.id LIMIT :limit") suspend fun page(kind: String?, after: String, limit: Int): List<CatalogueEntity>
    @Query("""SELECT DISTINCT e.* FROM search_fts f JOIN search s ON s.rowid=f.rowid JOIN entities e ON e.entityKey=s.entityKey
        WHERE f.search_fts MATCH :query AND e.id > :after AND e.status='active' AND (:kind IS NULL OR e.kind=:kind)
        ORDER BY e.id LIMIT :limit""")
    suspend fun search(query: String, kind: String?, after: String, limit: Int): List<CatalogueEntity>
    @androidx.room.RawQuery suspend fun queryEntities(query: androidx.sqlite.db.SupportSQLiteQuery): List<CatalogueEntity>
    @Update suspend fun updateIdentity(row: CatalogueIdentity)
    @Query("SELECT * FROM catalogue_state WHERE `key` = :key") suspend fun state(key: String): CatalogueState?
    @Query("SELECT * FROM catalogue_state WHERE `key` LIKE :pattern ORDER BY `key` LIMIT :limit") suspend fun states(pattern: String, limit: Int): List<CatalogueState>
    @Query("SELECT COUNT(*) FROM catalogue_state WHERE `key` LIKE :pattern") suspend fun stateCount(pattern: String): Int
    @Query("SELECT item.* FROM catalogue_state item LEFT JOIN catalogue_state access ON access.`key`='access:'||item.`key` WHERE item.`key` LIKE :pattern ORDER BY COALESCE(access.value,'0000000000000000000'),item.`key` LIMIT :limit") suspend fun oldestStates(pattern: String, limit: Int): List<CatalogueState>
    @Query("DELETE FROM catalogue_state WHERE `key`=:key") suspend fun removeState(key: String)
    @Upsert suspend fun state(row: CatalogueState)
}

@Database(
    entities = [
        CatalogueEntity::class, CatalogueWork::class, CatalogueArrangement::class, CatalogueArtist::class,
        CatalogueAlbum::class, CatalogueRelease::class, CatalogueRecording::class, CatalogueCollection::class,
        CatalogueEdge::class, CatalogueIdentity::class, CatalogueIdentityRevision::class, CatalogueRedirect::class,
        CatalogueAlias::class, CatalogueSearchDoc::class, CatalogueSearchFts::class, CatalogueToken::class,
        CatalogueSource::class, CatalogueRights::class, CatalogueAssertion::class, CatalogueDocument::class,
        CatalogueMedia::class, CatalogueState::class
    ],
    version = 2,
    exportSchema = true
)
abstract class CatalogueDatabase : RoomDatabase() {
    internal abstract fun dao(): CatalogueDao
    companion object {
        /**
         * Schema 2 lives under a new file name. The catalogue is an application-owned, optional,
         * disposable generation; a schema-1 file is not migrated in place but replaced by a fresh
         * validation of the bundled asset, exactly as every other catalogue upgrade is. The old
         * generation is removed only after the new one has been published. Personal `opus.db` is
         * never part of this decision and is never opened, copied or deleted here.
         */
        const val FILENAME = "gould-catalogue.db"
        const val SCHEMA_VERSION = 2
        /** Filenames owned by the retired schema-1 catalogue; never personal data. */
        val LEGACY_FILENAMES = listOf("goldberg-catalogue.db")
        fun builder(context: Context, name: String = FILENAME) =
            Room.databaseBuilder(context.applicationContext, CatalogueDatabase::class.java, name)
                .addCallback(Validation)
                // Preserve corrupt generations: default SQLite helper may delete on corruption.
                .openHelperFactory(PreservingOpenHelperFactory())
        private object Validation : Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) { CatalogueValidation.install(db) }
            override fun onOpen(db: SupportSQLiteDatabase) { CatalogueValidation.installEvidenceGuards(db) }
        }
    }
}
