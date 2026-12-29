package com.opus.piano.ui

import com.opus.piano.R
import com.opus.piano.data.AchievementEngine
import com.opus.piano.data.PracticeInsights
import com.opus.piano.data.ProfileSettings
import com.opus.piano.i18n.L
import java.time.LocalDate
import java.time.ZoneId

/** One value source and label for both Home and Profile statistics. */
object PracticeStatistics {
    fun label(id: String): String = when (id) {
        "practice_today" -> L.s(R.string.label_today)
        "practice_this_week" -> L.s(R.string.label_this_week)
        "practice_this_month" -> L.s(R.string.label_this_month)
        "total_practice" -> L.s(R.string.profile_total_practice)
        "repertoire_pieces" -> L.s(R.string.profile_repertoire_pieces)
        "practice_sessions" -> L.s(R.string.profile_practice_sessions)
        "weekly_streak" -> L.s(R.string.statistics_weekly_streak)
        "daily_streak" -> L.s(R.string.statistics_daily_streak)
        else -> L.fixed(id)
    }

    fun isDuration(id: String): Boolean = id in setOf("practice_today", "practice_this_week", "practice_this_month", "total_practice")

    fun rawValue(
        id: String,
        library: LibraryState,
        activity: ActivityUiState,
        today: LocalDate = LocalDate.now(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): Long {
        val snapshot = activity.snapshot
        val validSessions = library.sessions.filter(AchievementEngine::valid)
        val manualEntries = activity.manualEntries.filter {
            runCatching { !LocalDate.parse(it.activityDay).isAfter(today) }.getOrDefault(false)
        }
        return when (id) {
            "practice_today" -> PracticeInsights.unifiedPracticeMillis(
                library.sessions, activity.manualEntries, today, zone, today, today,
            )
            "practice_this_week" -> {
                val weekStart = today.minusDays((today.dayOfWeek.value - 1).toLong())
                PracticeInsights.unifiedPracticeMillis(library.sessions, activity.manualEntries, today, zone, weekStart, today)
            }
            "practice_this_month" -> PracticeInsights.unifiedPracticeMillis(
                library.sessions, activity.manualEntries, today, zone, today.withDayOfMonth(1), today,
            )
            "total_practice" -> snapshot?.allTimeDurationMillis
                ?: (validSessions.sumOf { it.durationMillis } + manualEntries.sumOf { it.durationMillis })
            "repertoire_pieces" -> library.pieces.size.toLong()
            "practice_sessions" -> (snapshot?.allTimeWorkouts ?: validSessions.size).toLong()
            "weekly_streak" -> (snapshot?.currentWeeklyStreak ?: 0).toLong()
            "daily_streak" -> snapshot?.dailyStreak?.toLong() ?: PracticeInsights.metric(
                "streak", library.pieces, library.sessions, today, zone,
                manualEntries = activity.manualEntries, goals = activity.goalHistory,
            )
            else -> 0L
        }
    }

    fun displayValue(
        id: String,
        library: LibraryState,
        activity: ActivityUiState,
        today: LocalDate = LocalDate.now(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): String {
        val value = rawValue(id, library, activity, today, zone)
        return when (id) {
            "weekly_streak" -> L.quantity(R.plurals.activity_week_streak, value.toInt())
            "daily_streak" -> L.quantity(R.plurals.days_count, value.toInt())
            "repertoire_pieces" -> L.quantity(R.plurals.pieces_count, value.toInt())
            "practice_sessions" -> L.quantity(R.plurals.sessions_count, value.toInt())
            else -> if (isDuration(id)) localizedPracticeTime(value) else value.toString()
        }
    }
}

/** Canonical label lookup for the legacy ProfileSettings statistics base list. */
internal fun profileMetricLabel(id: String): String {
    val canonical = com.opus.piano.preferences.AppearanceRules.canonicalProfileStatistic(id) ?: id
    return PracticeStatistics.label(canonical)
}
