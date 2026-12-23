package com.opus.piano.data

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.transform

/**
 * User-owned progress for one movement of a curated work. Learning state is the existing Gould
 * state machine; no percentage mastery replaces it. The curated catalogue itself (titles, BWV
 * numbers, movement lists) ships read-only in `assets/bach/bach-catalogue.json`, so only the
 * user's own rows live in the journal database.
 */
@Entity(tableName = "movement_progress", indices = [Index("workId")])
data class MovementProgress(
    @PrimaryKey val movementId: String,
    val workId: String,
    val status: LearningStatus = LearningStatus.PLANNED,
    val updatedAt: Long = 0,
)

/**
 * Links one completed journal session to one of the movements it practised. A single Studio
 * session can contain several queued movements, so the identity is (sessionId, movementId), and
 * the credited duration is the part's own time rather than the whole session's. The session stays
 * the source of truth for streaks and statistics; the link is created and deleted with it.
 */
@Entity(
    tableName = "movement_session_links",
    primaryKeys = ["sessionId", "movementId"],
    foreignKeys = [ForeignKey(
        entity = PracticeSession::class,
        parentColumns = ["id"],
        childColumns = ["sessionId"],
        onDelete = ForeignKey.CASCADE,
    )],
    indices = [Index("movementId"), Index("workId")],
)
data class MovementSessionLink(
    val sessionId: Long,
    val movementId: String,
    val workId: String,
    @ColumnInfo(defaultValue = "0") val durationMillis: Long = 0,
)

/** Draft-only association between a stable Studio part index and a curated Movement. */
data class QueuedMovement(val workId: String, val movementId: String) {
    val queueId: Long get() = movementQueueId(workId, movementId)
}

/**
 * Stable, always-negative queue identity for a curated Movement part. Negative values can never
 * collide with a persisted `pieces.id`, so the shared queue can remove catalogue movements and
 * library pieces through the same [Long] removal ledger.
 */
fun movementQueueId(workId: String, movementId: String): Long {
    var hash = -3750763034362895579L // FNV-1a 64-bit offset basis
    for (character in "$workId\u0000$movementId") {
        hash = hash xor character.code.toLong()
        hash *= 1099511628211L
    }
    return -((hash ushr 1) + 1)
}

data class WorkPracticeTotal(val workId: String, val total: Long, val lastCompletedAt: Long?)

data class MovementSessionRow(
    val sessionId: Long,
    val completedAt: Long,
    val durationMillis: Long,
    val practiceDay: String?,
    val sessionTitle: String,
)

@Dao
interface MovementDao {
    @Query("SELECT * FROM movement_progress WHERE workId = :workId") fun observe(workId: String): Flow<List<MovementProgress>>
    @Query("SELECT * FROM movement_progress WHERE workId IN (:workIds)") fun observeAny(workIds: List<String>): Flow<List<MovementProgress>>
    @Query("SELECT * FROM movement_progress") fun observeAll(): Flow<List<MovementProgress>>
    @Query("SELECT * FROM movement_progress") suspend fun allProgress(): List<MovementProgress>
    @Query("SELECT * FROM movement_progress WHERE movementId = :movementId") suspend fun existing(movementId: String): MovementProgress?
    @Query("SELECT * FROM movement_progress WHERE movementId IN (:movementIds) LIMIT 1") suspend fun existingAny(movementIds: List<String>): MovementProgress?
    @Query("SELECT status FROM movement_progress WHERE movementId = :movementId") suspend fun status(movementId: String): LearningStatus?
    @Query("SELECT status FROM movement_progress WHERE workId = :workId") suspend fun statuses(workId: String): List<LearningStatus>
    @Query("SELECT status FROM movement_progress WHERE workId IN (:workIds)") suspend fun statusesAny(workIds: List<String>): List<LearningStatus>
    @Query("SELECT * FROM pieces WHERE catalogWorkId IN (:catalogWorkIds) LIMIT 1") suspend fun pieceForCatalogWork(catalogWorkIds: List<String>): Piece?
    /** Practice time of a whole work, summed from each linked movement's own credited time. */
    @Query("SELECT l.workId AS workId, SUM(l.durationMillis) AS total, MAX(s.completedAt) AS lastCompletedAt " +
        "FROM movement_session_links l JOIN sessions s ON s.id = l.sessionId GROUP BY l.workId")
    fun observeWorkTotals(): Flow<List<WorkPracticeTotal>>
    @Upsert suspend fun save(progress: MovementProgress)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun link(link: MovementSessionLink): Long
    @Query("SELECT * FROM movement_session_links") suspend fun links(): List<MovementSessionLink>
    @Query("SELECT * FROM movement_session_links") fun linksFlow(): Flow<List<MovementSessionLink>>
    @Query("SELECT s.id AS sessionId, s.completedAt, l.durationMillis AS durationMillis, s.practiceDay, s.sessionTitle " +
        "FROM movement_session_links l JOIN sessions s ON s.id = l.sessionId " +
        "WHERE l.movementId = :movementId ORDER BY s.completedAt DESC")
    fun observeSessions(movementId: String): Flow<List<MovementSessionRow>>
    @Query("SELECT s.id AS sessionId, s.completedAt, l.durationMillis AS durationMillis, s.practiceDay, s.sessionTitle " +
        "FROM movement_session_links l JOIN sessions s ON s.id = l.sessionId " +
        "WHERE l.movementId IN (:movementIds) ORDER BY s.completedAt DESC")
    fun observeSessionsAny(movementIds: List<String>): Flow<List<MovementSessionRow>>
}

class MovementRepository(
    private val db: OpusDatabase,
    private val journal: OpusRepository,
    /** Exact catalogue alias resolver `(storedId, kind) -> {cid + verified legacy ids}`. */
    private val aliases: suspend (String, String) -> Set<String> = { value, _ -> setOf(value) },
) {
    private val dao = db.movementDao()

    private suspend fun ids(value: String, kind: String): Set<String> {
        val resolved = runCatching { aliases(value, kind) }.getOrDefault(setOf(value))
        return resolved.ifEmpty { setOf(value) }
    }

    private fun canonical(set: Set<String>, kind: String): String =
        set.firstOrNull { com.opus.piano.data.catalogue.GouldCatalogueStore.isCid(it, kind) } ?: set.first()

    fun progress(workId: String): Flow<List<MovementProgress>> = flow {
        emitAll(dao.observeAny(ids(workId, "work").toList()))
    }
    fun allProgress(): Flow<List<MovementProgress>> = dao.observeAll().transform { rows ->
        emit(rows.map { row ->
            val works = ids(row.workId, "work"); val movements = ids(row.movementId, "movement")
            row.copy(workId = canonical(works, "work"), movementId = canonical(movements, "movement"))
        })
    }
    fun sessions(movementId: String): Flow<List<MovementSessionRow>> = flow {
        // Historical links may store a legacy movement id; newer links store the movement CID.
        emitAll(dao.observeSessionsAny(ids(movementId, "movement").toList()))
    }

    /** All movement-to-session links, used by Home to resolve the latest movement practice. */
    fun sessionLinks(): Flow<List<MovementSessionLink>> = dao.linksFlow().transform { rows ->
        emit(rows.map { row ->
            val works = ids(row.workId, "work"); val movements = ids(row.movementId, "movement")
            row.copy(workId = canonical(works, "work"), movementId = canonical(movements, "movement"))
        })
    }

    fun workPracticeTotals(): Flow<List<WorkPracticeTotal>> = dao.observeWorkTotals().transform { rows ->
        val merged = linkedMapOf<String, WorkPracticeTotal>()
        rows.forEach { row ->
            val key = canonical(ids(row.workId, "work"), "work")
            val previous = merged[key]
            merged[key] = WorkPracticeTotal(key, (previous?.total ?: 0) + row.total,
                maxOf(previous?.lastCompletedAt ?: Long.MIN_VALUE, row.lastCompletedAt ?: Long.MIN_VALUE).takeIf { it != Long.MIN_VALUE })
        }
        emit(merged.values.toList())
    }

    /** The Repertoire entry for a curated work, if the user already added it. */
    suspend fun repertoirePiece(workId: String): Long? = dao.pieceForCatalogWork(ids(workId, "work").toList())?.id

    /**
     * Adds an entire work to the Repertoire as one canonical entry. The pieces table's unique
     * catalogue id is the duplicate guard: adding the same work again returns the existing entry
     * instead of creating a second one. No movement is ever added on its own.
     */
    suspend fun addWorkToRepertoire(workId: String, title: String, composer: String): Long = db.withTransaction {
        require(workId.isNotBlank() && title.isNotBlank())
        val workIds = ids(workId, "work")
        dao.pieceForCatalogWork(workIds.toList())?.let { return@withTransaction it.id }
        val canonicalId = canonical(workIds, "work")
        val inserted = db.dao().insertCatalogPiece(
            Piece(title = title, composer = composer, difficulty = Difficulty.UNRATED,
                status = LearningStatus.PLANNED, catalogWorkId = canonicalId,
                createdAt = System.currentTimeMillis()),
        )
        if (inserted > 0) inserted else requireNotNull(dao.pieceForCatalogWork(workIds.toList())).id
    }

    /**
     * Saves one movement's state and keeps the work's Repertoire entry in step with the derived
     * overall state. The movements stay the source of truth; the piece row only mirrors it.
     */
    suspend fun setStatus(movementId: String, workId: String, status: LearningStatus,
                          totalUnits: Int? = null) = db.withTransaction {
        require(movementId.isNotBlank() && workId.isNotBlank())
        val movementIds = ids(movementId, "movement")
        val workIds = ids(workId, "work")
        // Existing historical rows keep their stored ids; new rows use the canonical CID.
        val existing = dao.existingAny(movementIds.toList())
        if (existing != null) {
            dao.save(existing.copy(status = status, updatedAt = System.currentTimeMillis()))
        } else {
            dao.save(MovementProgress(movementId = canonical(movementIds, "movement"),
                workId = canonical(workIds, "work"), status = status,
                updatedAt = System.currentTimeMillis()))
        }
        if (totalUnits != null) {
            val overall = com.opus.piano.data.catalogue.overallWorkState(totalUnits, dao.statusesAny(workIds.toList()))
            dao.pieceForCatalogWork(workIds.toList())?.takeIf { it.status != overall }
                ?.let { db.dao().save(it.copy(status = overall)) }
        }
    }

    /**
     * Records a completed practice session for one movement through the normal journal path, so it
     * counts towards practice statistics, streaks and history like every other session. Sessions
     * stay independent rows; the movement association is a link, not a copy of the session.
     */
    suspend fun addSession(
        workId: String,
        movementId: String,
        workTitle: String,
        movementTitle: String,
        durationMillis: Long,
        completedAt: Long = System.currentTimeMillis(),
    ): Long = db.withTransaction {
        require(workId.isNotBlank() && movementId.isNotBlank())
        require(durationMillis > 0 && durationMillis <= 24L * 60 * 60 * 1000)
        require(completedAt >= durationMillis)
        val sessionId = journal.complete(
            PracticeSession(
                pieceId = null,
                pieceTitle = "$workTitle · $movementTitle",
                startedAt = completedAt - durationMillis,
                completedAt = completedAt,
                durationMillis = durationMillis,
                practiceMode = "Manual",
                timingQuality = "Legacy",
                sessionTitle = movementTitle.take(120),
            )
        )
        dao.link(MovementSessionLink(sessionId = sessionId, movementId = movementId, workId = workId,
            durationMillis = durationMillis))
        sessionId
    }
}
