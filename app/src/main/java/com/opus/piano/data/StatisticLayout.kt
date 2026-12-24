package com.opus.piano.data

/** Stable IDs are stored instead of translated labels. Unknown future IDs fall back safely. */
object StatisticLayout {
    /** `streak` is the weekly streak; `daily_streak` is the distinct daily streak. */
    val defaults = listOf("time", "pieces", "sessions", "streak")
    val available = listOf("time", "pieces", "sessions", "streak", "daily_streak")
    fun normalize(ids: List<String>): List<String> = (ids.filter { it in available }.distinct() + defaults).distinct()
    /** Existing backups with exactly the four defaults and newer configs with daily_streak are valid. */
    fun valid(raw: String): Boolean {
        val ids = raw.split(',')
        return ids.isNotEmpty() && ids.all { it in available } && ids.distinct() == ids
    }
    fun validIds(ids: List<String>): Boolean = ids.all { it in available } && ids.distinct() == ids
}

data class JournalSummary(
    val totalMillis: Long = 0,
    val attributed: List<PracticeSession> = emptyList(),
    val partsBySession: Map<Long, List<SessionPart>> = emptyMap(),
    val practiceTotals: Map<Long?, Long> = emptyMap(),
    val lastPractice: Map<Long?, Long> = emptyMap()
)
fun summarizeJournal(sessions: List<PracticeSession>, parts: List<SessionPart>): JournalSummary {
    val attributed = attributedSessions(sessions.filter(AchievementEngine::valid), parts)
    val groups = attributed.groupBy { it.pieceId }
    return JournalSummary(sessions.sumOf { it.durationMillis }, attributed, parts.groupBy { it.sessionId },
        groups.mapValues { (_, rows) -> rows.sumOf { it.durationMillis } },
        groups.mapValues { (_, rows) -> rows.maxOf { it.completedAt } })
}
