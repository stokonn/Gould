package com.opus.piano.data

import androidx.room.withTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Evaluation happens on relevant persisted mutations, never on timer ticks or application launches alone. */
class AchievementStore(
    private val db: OpusDatabase,
    private val now: () -> Long = System::currentTimeMillis,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
    /** Curated work id -> number of practice movements; supplied by the application catalogue. */
    private val workMovementTotals: () -> Map<String, Int> = { emptyMap() },
) {
    private data class Core(
        val pieces: List<Piece>,
        val sessions: List<PracticeSession>,
        val catalog: CatalogSnapshot,
        val unlocks: List<BadgeUnlock>,
    )

    private data class ActivityInput(
        val goals: List<ActivityWeeklyGoal>,
        val manual: List<ManualActivityEntry>,
        val betaWeekMondays: Set<String>,
    )

    private data class Input(
        val core: Core,
        val activity: ActivityInput,
        val events: List<AchievementEvent>,
    )

    private val base = combine(
        combine(
            db.dao().observePieces(), db.dao().observeSessions(),
            db.catalogDao().composers(), db.catalogDao().works(), db.experienceDao().unlocks(),
        ) { pieces, sessions, composers, works, unlocks ->
            Core(pieces, sessions, CatalogSnapshot(composers, works), unlocks)
        },
        // Day Off / Weekly Goal inputs: a rest day is part of the canonical streak, so changing a
        // goal or a manual activity entry must re-evaluate progress and can complete an award.
        combine(db.activityDao().goals(), db.activityDao().manualEntries(), db.activityDao().weeksFlow()) { goals, manual, weeks ->
            ActivityInput(goals, manual, weeks.asSequence().filter { it.beta }.mapTo(mutableSetOf()) { it.monday })
        },
        // Verified playback writes only event evidence (not a recording row), so progress must
        // observe the event feed instead of waiting for an unrelated database change.
        db.studioDao().eventsFlow(),
    ) { core, activity, events -> Input(core, activity, events) }
        .distinctUntilChanged().flowOn(Dispatchers.Default)

    val badges = combine(
        base, db.personalDao().parts(), db.studioDao().recordings(),
        db.movementDao().observeAll(), db.movementDao().linksFlow(),
    ) { data, parts, _, movements, movementLinks ->
        AchievementEngine.evaluate(
            facts(data.core, parts, data.activity, data.events, movements, movementLinks, now()),
            data.core.unlocks,
        )
    }.distinctUntilChanged().flowOn(Dispatchers.Default)

    suspend fun evaluate() = db.withTransaction { evaluateInTransaction() }

    /** Call inside the same Room transaction as a repertoire/session/catalogue mutation. */
    suspend fun evaluateInTransaction() {
        val pieces = db.dao().allPieces()
        val composers = db.catalogDao().allComposers()
        val works = db.catalogDao().allWorks()
        val catalog = CatalogSnapshot(composers, works)
        val workMap = works.associateBy { it.id }
        val pieceMap = pieces.associateBy { it.id }
        val composerMap = composers.associateBy { it.id }
        val evaluationZone = zone()
        val sessions = db.dao().allSessions().map { old ->
            val piece = pieceMap[old.pieceId]
            val workId = old.catalogWorkId ?: piece?.catalogWorkId
            val composerId = old.composerId ?: workId?.let { workMap[it]?.composerId } ?: piece?.let { ComposerIdentity.resolve(it, workMap) }
            val session = old.copy(
                practiceDay = old.practiceDay ?: AchievementEngine.recordedDay(old, evaluationZone).toString(),
                practiceZone = old.practiceZone ?: evaluationZone.id,
                catalogWorkId = workId,
                composerId = composerId,
                musicalEra = old.musicalEra.ifBlank { piece?.musicalEra.orEmpty() }.ifBlank { composerMap[composerId]?.epoch.orEmpty() }
            )
            if (session != old) db.dao().updateSession(session)
            session
        }
        val goals = db.activityDao().allGoals()
        val beta = db.activityDao().weeks().asSequence().filter { it.beta }.mapTo(mutableSetOf()) { it.monday }
        val activity = ActivityInput(goals, db.activityDao().allManualEntries(), beta)
        val core = Core(pieces, sessions, catalog, db.experienceDao().allUnlocks())
        val facts = facts(
            core, db.personalDao().allParts(), activity, db.studioDao().events(),
            db.movementDao().allProgress(), db.movementDao().links(), now(),
        )
        val newlyEarned = AchievementEngine.newlyEarned(facts, core.unlocks, now())
        if (newlyEarned.isNotEmpty()) {
            db.experienceDao().unlock(newlyEarned)
            // Queue unlock popup notices; backfilled historical awards are already acknowledged.
            newlyEarned.forEach { db.studioDao().notice(BadgeNotice(it.achievementId, it.unlockedAt)) }
        }
    }

    /** Single construction point so the reactive and transactional paths cannot disagree. */
    private fun facts(
        core: Core,
        parts: List<SessionPart>,
        activity: ActivityInput,
        events: List<AchievementEvent>,
        movements: List<MovementProgress>,
        movementLinks: List<MovementSessionLink>,
        evaluatedAt: Long,
    ): AchievementFacts {
        val evaluationZone = zone()
        val today = Instant.ofEpochMilli(evaluatedAt).atZone(evaluationZone).toLocalDate()
        val activityFacts = achievementActivityFacts(
            core.sessions, activity.manual, activity.goals, activity.betaWeekMondays,
            today, evaluationZone.id,
        )
        return AchievementEngine.facts(
            core.pieces, core.sessions, core.catalog, evaluationZone, parts, events,
            foundingVerifiedAt = evaluatedAt, streakDays = activityFacts.streakDays,
            movements = movements, movementLinks = movementLinks,
            workMovementTotals = workMovementTotals(),
            restDays = activityFacts.restDays, returnDays = activityFacts.returnDays,
        )
    }
}
