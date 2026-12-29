package com.opus.piano.data

import java.time.*

/** One practice target that Home can continue: a repertoire piece or a curated movement. */
sealed interface ContinueTarget {
    val completedAt: Long
    val sessionId: Long
    val totalMillis: Long
    /** Credited time in the latest session; breaks ties between parts of one session. */
    val sessionMillis: Long

    data class PiecePractice(
        val piece: Piece,
        override val completedAt: Long,
        override val sessionId: Long,
        override val totalMillis: Long,
        override val sessionMillis: Long,
    ) : ContinueTarget

    data class MovementPractice(
        val workId: String,
        val movementId: String,
        override val completedAt: Long,
        override val sessionId: Long,
        override val totalMillis: Long,
        override val sessionMillis: Long,
    ) : ContinueTarget
}

object PracticeInsights {
    fun metric(
        id:String,pieces:List<Piece>,sessions:List<PracticeSession>,today:LocalDate,zone:ZoneId,
        manualEntries:List<ManualActivityEntry> = emptyList(),
        goals:List<ActivityWeeklyGoal> = emptyList(),
        betaWeekMondays:Set<String> = emptySet(),
    ):Long {
        val valid=sessions.filter(AchievementEngine::valid)
        return when(id) {
            "pieces" -> pieces.size.toLong()
            "sessions" -> valid.size.toLong()
            "streak" -> currentActivityDayStreak(sessions,manualEntries,goals,betaWeekMondays,today,zone.id).toLong()
            else -> {
                val from=when(id) { "week" -> today.minusDays((today.dayOfWeek.value-1).toLong());"month" -> today.withDayOfMonth(1);else -> today }
                valid.filter { AchievementEngine.recordedDay(it,zone) in from..today }.sumOf { it.durationMillis }
            }
        }
    }
    /** Unified practice time for [from]..[to], including valid sessions and manual entries. */
    fun unifiedPracticeMillis(
        sessions: List<PracticeSession>,
        manualEntries: List<ManualActivityEntry>,
        today: LocalDate,
        zone: ZoneId,
        from: LocalDate,
        to: LocalDate = today,
    ): Long {
        if (from > to) return 0L
        val range = from.toEpochDay()..to.toEpochDay()
        return activityWorkouts(sessions, manualEntries, today, zone.id)
            .filter { it.epochDay in range }
            .sumOf { it.durationMillis }
    }

    /** Last [days] daily practice values in milliseconds, oldest first, ending on [today]. */
    fun unifiedRecentDays(
        sessions: List<PracticeSession>,
        manualEntries: List<ManualActivityEntry>,
        today: LocalDate,
        zone: ZoneId,
        days: Int = 7,
    ): List<Long> {
        require(days > 0)
        val byDay = activityWorkouts(sessions, manualEntries, today, zone.id)
            .groupBy { it.epochDay }
            .mapValues { (_, rows) -> rows.sumOf { it.durationMillis } }
        return (days - 1 downTo 0).map { byDay[today.minusDays(it.toLong()).toEpochDay()] ?: 0L }
    }

    fun forPiece(sessions:List<PracticeSession>,parts:List<SessionPart>,pieceId:Long?,catalogId:String?,links:List<SessionPieceLink> = emptyList()):List<PracticeSession> {
        val measured=attributedSessions(sessions.filter(AchievementEngine::valid),parts).filter { (pieceId!=null && it.pieceId==pieceId)||(catalogId!=null && it.catalogWorkId==catalogId) }
            .groupBy {it.id}.map {(_,rows)->rows.first().copy(durationMillis=rows.sumOf {it.durationMillis})}
        val annotated=links.filter {(pieceId!=null && it.pieceId==pieceId)||(catalogId!=null && it.catalogWorkId==catalogId)}.mapNotNull {link->sessions.firstOrNull {it.id==link.sessionId}?.copy(durationMillis=0)}
        return (measured+annotated).distinctBy {it.id}.sortedWith(compareByDescending<PracticeSession> {it.completedAt}.thenByDescending {it.id})
    }

    /**
     * One work-level history for a saved piece and its curated movements. A session linked to
     * both the piece and a movement is returned once; its credited time is the session duration,
     * never the sum of two independent attributions. Movement-only sessions are included too.
     */
    fun forWork(
        sessions: List<PracticeSession>, parts: List<SessionPart>, pieceId: Long?, catalogId: String?,
        links: List<SessionPieceLink> = emptyList(), movementLinks: List<MovementSessionLink> = emptyList(),
        workIds: Set<String> = listOfNotNull(catalogId).toSet(),
    ): List<PracticeSession> {
        val byId = sessions.filter(AchievementEngine::valid).associateBy { it.id }
        val pieceRows = forPiece(sessions, parts, pieceId, catalogId, links).associateBy { it.id }
        val grouped = movementLinks.filter { it.workId in workIds }.groupBy { it.sessionId }
        val result = linkedMapOf<Long, PracticeSession>()
        pieceRows.forEach { (id, row) -> result[id] = row }
        grouped.forEach { (sessionId, creditedLinks) ->
            val parent = byId[sessionId] ?: return@forEach
            val credited = creditedLinks.sumOf { it.durationMillis }.coerceIn(0L, parent.durationMillis)
            val existing = result[sessionId]
            result[sessionId] = parent.copy(
                durationMillis = if (existing != null) maxOf(existing.durationMillis, credited).coerceAtMost(parent.durationMillis) else credited,
            )
        }
        return result.values.sortedWith(compareByDescending<PracticeSession> { it.completedAt }.thenByDescending { it.id })
    }
    /**
     * Repertoire-piece targets from the shared journal attribution. Movement sessions have
     * `pieceId = null`, so they never appear here; [movementPracticeTargets] handles them.
     */
    private fun piecePracticeTargets(pieces:List<Piece>,sessions:List<PracticeSession>,parts:List<SessionPart>):List<ContinueTarget.PiecePractice> {
        val byId=pieces.associateBy {it.id}
        return attributedSessions(sessions.filter(AchievementEngine::valid),parts)
            .filter { it.durationMillis>0 && it.pieceId!=null && byId.containsKey(it.pieceId) }
            .groupBy {it.pieceId!!}
            .mapNotNull { (pieceId,rows) ->
                val piece=byId[pieceId] ?: return@mapNotNull null
                val latest=rows.maxWithOrNull(compareBy<PracticeSession> {it.completedAt}.thenBy {it.id}) ?: return@mapNotNull null
                ContinueTarget.PiecePractice(piece,latest.completedAt,latest.id,rows.sumOf {it.durationMillis},latest.durationMillis)
            }
    }
    /**
     * Curated movement targets come from `movement_session_links` joined with valid sessions.
     * Links whose catalogue work or movement no longer resolves are skipped, so a deleted
     * reference falls back to the next valid target instead of a dead Continue button.
     */
    private fun movementPracticeTargets(
        sessions:List<PracticeSession>,
        movementLinks:List<MovementSessionLink>,
        resolveMovement:(String,String)->Boolean,
    ):List<ContinueTarget.MovementPractice> {
        val byId=sessions.filter(AchievementEngine::valid).associateBy {it.id}
        return movementLinks
            .asSequence()
            .filter { it.durationMillis>0 && resolveMovement(it.workId,it.movementId) }
            .mapNotNull { link -> byId[link.sessionId]?.let { session -> link to session } }
            .groupBy {it.first.workId to it.first.movementId}
            .map { (key,rows) ->
                val latest=rows.maxWithOrNull(
                    compareBy<Pair<MovementSessionLink,PracticeSession>> {it.second.completedAt}
                        .thenBy {it.second.id}
                        .thenBy {it.first.durationMillis}
                        .thenBy {it.first.movementId}
                ) ?: return@map null
                ContinueTarget.MovementPractice(
                    workId=key.first,movementId=key.second,
                    completedAt=latest.second.completedAt,sessionId=latest.second.id,
                    totalMillis=rows.sumOf {it.first.durationMillis},sessionMillis=latest.first.durationMillis,
                )
            }
            .filterNotNull()
    }
    /**
     * One consistent history for Home's Continue hero and recent-practice lists: ordinary
     * repertoire sessions and curated movement sessions compete by completion time. Equal
     * timestamps prefer the newer session, then the longer credited part, then a stable key.
     */
    fun recentPractice(
        pieces:List<Piece>,sessions:List<PracticeSession>,parts:List<SessionPart>,
        movementLinks:List<MovementSessionLink> = emptyList(),
        resolveMovement:(String,String)->Boolean = { _,_ -> true },
        limit:Int = 2,
    ):List<ContinueTarget> {
        if(limit<=0) return emptyList()
        val targets=piecePracticeTargets(pieces,sessions,parts)+movementPracticeTargets(sessions,movementLinks,resolveMovement)
        return targets.sortedWith(
            compareByDescending<ContinueTarget> {it.completedAt}
                .thenByDescending {it.sessionId}
                .thenByDescending {it.sessionMillis}
                .thenBy { target ->
                    when(target) {
                        is ContinueTarget.PiecePractice -> "piece:${target.piece.id}"
                        is ContinueTarget.MovementPractice -> "movement:${target.workId}:${target.movementId}"
                    }
                }
        ).take(limit)
    }
    fun latestPractice(
        pieces:List<Piece>,sessions:List<PracticeSession>,parts:List<SessionPart>,
        movementLinks:List<MovementSessionLink> = emptyList(),
        resolveMovement:(String,String)->Boolean = { _,_ -> true },
    ):ContinueTarget? = recentPractice(pieces,sessions,parts,movementLinks,resolveMovement,1).firstOrNull()
    fun recent(pieces:List<Piece>,sessions:List<PracticeSession>,parts:List<SessionPart>):List<Piece> {
        val times=piecePracticeTargets(pieces,sessions,parts).associate {it.piece.id to it.completedAt}
        return pieces.filter { it.id in times }.sortedWith(compareByDescending<Piece> { times[it.id] }.thenBy { it.id }).take(2)
    }
    fun sorted(pieces:List<Piece>,order:String,last:Map<Long?,Long>):List<Piece> = when(order) {
        "Composer" -> pieces.sortedWith(compareBy({catalogText(it.composer)},{catalogText(it.title)},{it.id}))
        "Recently added" -> pieces.sortedWith(compareByDescending<Piece> { it.createdAt }.thenByDescending { it.id })
        "Alphabetical" -> pieces.sortedWith(compareBy({catalogText(it.title)},{it.id}))
        else -> pieces.sortedWith(compareByDescending<Piece> { last[it.id] ?: Long.MIN_VALUE }.thenBy { catalogText(it.title) }.thenBy { it.id })
    }
}
