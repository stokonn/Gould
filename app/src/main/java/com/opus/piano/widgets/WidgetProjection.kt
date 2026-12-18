package com.opus.piano.widgets

import com.opus.piano.activity.domain.WeekTotals
import com.opus.piano.activity.domain.WeeklyGoal
import com.opus.piano.activity.domain.activeGoal
import com.opus.piano.activity.domain.goalMet
import com.opus.piano.data.AchievementEngine
import com.opus.piano.data.ActivityWeeklyGoal
import com.opus.piano.data.ContinueTarget
import com.opus.piano.data.ManualActivityEntry
import com.opus.piano.data.MovementSessionLink
import com.opus.piano.data.Piece
import com.opus.piano.data.PracticeInsights
import com.opus.piano.data.PracticeSession
import com.opus.piano.data.SessionPart
import com.opus.piano.practice.PracticeState
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.TemporalAdjusters

data class WidgetWeek(val monday: LocalDate, val credited: List<Long>, val sessions: Int) {
    init { require(credited.size == 7 && credited.all { it >= 0 } && sessions >= 0) }
    val total: Long get() = credited.fold(0L, Math::addExact)
    val practicedDays: Int get() = credited.count { it > 0 }
}

data class WidgetHeatmapCellSize(val width: Float, val height: Float)

internal enum class WeeklyWidgetLayout { COMPACT, WIDE }

internal fun weeklyWidgetLayout(widthDp: Float, heightDp: Float, fontScale: Float): WeeklyWidgetLayout =
    if (widthDp >= 250f && heightDp >= 150f && fontScale <= 1.5f) WeeklyWidgetLayout.WIDE
    else WeeklyWidgetLayout.COMPACT

internal fun widgetHeatmapHeight(widgetHeightDp: Float, fontScale: Float, wide: Boolean): Float {
    require(widgetHeightDp > 0f && fontScale > 0f)
    val reserved = (if (wide) 88f else 100f) * fontScale.coerceAtMost(2f)
    return minOf(96f * fontScale.coerceAtMost(1.5f), (widgetHeightDp - reserved).coerceAtLeast(24f))
}

internal fun widgetHeatmapLabelsVisible(chartWidthDp: Float, chartHeightDp: Float): Boolean =
    chartWidthDp >= 96f && chartHeightDp >= 42f

internal fun widgetDayLabel(label: String, slotWidthDp: Float): String = label.take(if (slotWidthDp < 26f) 1 else 2)

/** Keep only a small, proportional inset around contribution cells at every widget size. */
fun widgetHeatmapCellSize(slotWidth: Float, gridHeight: Float): WidgetHeatmapCellSize {
    require(slotWidth > 0f && gridHeight > 0f)
    return WidgetHeatmapCellSize(width = slotWidth * .88f, height = minOf(gridHeight * .82f, slotWidth * 1.15f))
}

/** Compact four-step intensity for the weekly heatmap; zero remains visibly inactive. */
fun widgetIntensityBucket(durationMillis: Long, weeklyMaximumMillis: Long): Int {
    require(durationMillis >= 0 && weeklyMaximumMillis >= 0)
    if (durationMillis == 0L || weeklyMaximumMillis == 0L) return 0
    val fraction = (durationMillis.toDouble() / weeklyMaximumMillis.toDouble()).coerceIn(0.0, 1.0)
    return when {
        fraction < .25 -> 1
        fraction < .5 -> 2
        fraction < .75 -> 3
        else -> 4
    }
}

fun widgetMonday(day: LocalDate): LocalDate = day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
fun widgetNextMidnight(now: ZonedDateTime): ZonedDateTime = now.toLocalDate().plusDays(1).atStartOfDay(now.zone)

/** One local calendar day's credited practice, used by the Today widget. */
data class WidgetDay(val date: LocalDate, val durationMillis: Long, val sessions: Int) {
    init { require(durationMillis >= 0 && sessions >= 0) }
}

/** Current-week practice against the active weekly goal; no goal is invented or altered here. */
data class WidgetGoal(
    val sessionsTarget: Int,
    val minutesTarget: Int?,
    val sessions: Int,
    val minutes: Long,
    val met: Boolean,
) {
    init { require(sessionsTarget in 1..7 && (minutesTarget == null || minutesTarget > 0) && sessions >= 0 && minutes >= 0) }

    val remainingSessions: Int get() = (sessionsTarget - sessions).coerceAtLeast(0)
    val remainingMinutes: Long? get() = minutesTarget?.let { (it - minutes).coerceAtLeast(0) }
}

/** Display-only description of a curated movement; the snapshot stores only its IDs and labels. */
data class WidgetMovementInfo(val title: String, val workTitle: String, val composer: String)

/** The latest valid piece or curated-movement target; free practice has no target to resume. */
data class WidgetContinue(
    val kind: String,
    val title: String,
    val subtitle: String = "",
    val pieceId: Long? = null,
    val workId: String? = null,
    val movementId: String? = null,
    val totalMillis: Long = 0,
    val lastSessionMillis: Long = 0,
) {
    init {
        require(kind in setOf("piece", "movement"))
        require(title.isNotBlank() && totalMillis >= 0 && lastSessionMillis >= 0)
        if (kind == "piece") require(pieceId != null && pieceId > 0)
        else require(!workId.isNullOrBlank() && !movementId.isNullOrBlank())
    }
}

/** Aggregate real practice and manual activity for one local day. */
fun widgetDay(
    sessions: List<PracticeSession>,
    today: LocalDate,
    zone: ZoneId,
    manualEntries: List<ManualActivityEntry> = emptyList(),
): WidgetDay {
    var duration = 0L
    var count = 0
    sessions.forEach { session ->
        require(session.durationMillis >= 0)
        if (!AchievementEngine.valid(session)) return@forEach
        if (AchievementEngine.recordedDay(session, zone) == today) {
            duration = Math.addExact(duration, session.durationMillis)
            count++
        }
    }
    manualEntries.forEach { entry ->
        val day = runCatching { LocalDate.parse(entry.activityDay) }.getOrNull() ?: return@forEach
        if (day == today) {
            duration = Math.addExact(duration, entry.durationMillis)
            count++
        }
    }
    return WidgetDay(today, duration, count)
}

/** Derive the current week's goal from the same Activity rules used by the Activity screen. */
fun widgetGoal(goals: List<ActivityWeeklyGoal>, monday: LocalDate, week: WidgetWeek): WidgetGoal {
    require(widgetMonday(monday) == monday)
    val domainGoals = goals.map {
        WeeklyGoal(LocalDate.parse(it.effectiveMonday).toEpochDay(), it.requiredSessions, it.minutesGoal)
    }
    val active = activeGoal(domainGoals, monday.toEpochDay())
    val minutes = week.total / 60_000L
    val totals = WeekTotals(week.sessions, minutes)
    return WidgetGoal(active.sessions, active.minutes, week.sessions, minutes, goalMet(totals, active))
}

/**
 * Resolve the single latest valid practice target from the shared journal projection. Missing
 * catalogue references are rejected by [resolveMovement], which makes the resolver fall back
 * to the next valid target instead of exposing a dead widget tap.
 */
fun widgetContinueTarget(
    pieces: List<Piece>,
    sessions: List<PracticeSession>,
    parts: List<SessionPart>,
    movementLinks: List<MovementSessionLink> = emptyList(),
    resolveMovement: (String, String) -> WidgetMovementInfo? = { _, _ -> null },
): WidgetContinue? = when (val target = PracticeInsights.latestPractice(pieces, sessions, parts, movementLinks) { workId, movementId ->
    resolveMovement(workId, movementId) != null
}) {
    is ContinueTarget.PiecePractice -> WidgetContinue(
        kind = "piece", title = target.piece.title, subtitle = target.piece.composer,
        pieceId = target.piece.id, totalMillis = target.totalMillis, lastSessionMillis = target.sessionMillis,
    )
    is ContinueTarget.MovementPractice -> {
        val info = resolveMovement(target.workId, target.movementId) ?: return null
        WidgetContinue(
            kind = "movement", title = info.title,
            subtitle = listOf(info.workTitle, info.composer).filter { it.isNotBlank() }.joinToString(" · "),
            workId = target.workId, movementId = target.movementId,
            totalMillis = target.totalMillis, lastSessionMillis = target.sessionMillis,
        )
    }
    null -> null
}

/** A Today snapshot from another date is never presented as today's practice. */
fun widgetCurrentDay(day: WidgetDay?, today: LocalDate): WidgetDay? = day?.takeIf { it.date == today }

/** Consume session rows, never expanded per-piece attribution or elapsed/recording durations. */
fun widgetWeek(sessions: List<PracticeSession>, today: LocalDate, zone: ZoneId, manualEntries: List<ManualActivityEntry> = emptyList()): WidgetWeek {
    val monday = widgetMonday(today)
    val days = MutableList(7) { 0L }
    var count = 0
    sessions.forEach { session ->
        require(session.durationMillis >= 0)
        if (!AchievementEngine.valid(session)) return@forEach
        val day = AchievementEngine.recordedDay(session, zone)
        val offset = java.time.temporal.ChronoUnit.DAYS.between(monday, day)
        if (offset in 0..6) {
            days[offset.toInt()] = Math.addExact(days[offset.toInt()], session.durationMillis)
            count++
        }
    }
    manualEntries.forEach { entry ->
        val day = LocalDate.parse(entry.activityDay)
        val offset = java.time.temporal.ChronoUnit.DAYS.between(monday, day)
        if (day <= today && offset in 0..6) {
            days[offset.toInt()] = Math.addExact(days[offset.toInt()], entry.durationMillis)
            count++
        }
    }
    return WidgetWeek(monday, days, count).also { it.total }
}

data class WidgetPractice(val mode: String, val title: String = "", val freePractice: Boolean = true)

/** No practice writer, permissions, service starts or intent extras are involved in this projection. */
fun widgetPractice(live: PracticeState?, durable: PracticeState?, unreadable: Boolean): WidgetPractice {
    if (unreadable && live?.ready != true) return WidgetPractice("recovery")
    val state = live?.takeIf { it.ready } ?: durable ?: return WidgetPractice("ready")
    val part = state.parts.getOrNull(state.active)
    val free = part == null || (part.pieceId == null && part.catalogWorkId == null && part.title == "Free practice")
    val mode = when {
        state.running -> "active"
        state.status == "Review" -> "review"
        state.token.isNotBlank() -> "draft"
        else -> "ready"
    }
    return WidgetPractice(mode, if (free) "" else part!!.title.take(500), free)
}

/** A weekly widget may only label a week that is still the current week. A snapshot from a
 *  finished week is kept for its numbers until the worker refreshes, but presenting its Monday as
 *  "this week" (the reported "Week from 16 November" on 29 November) is never allowed. */
fun widgetCurrentMonday(snapshotMonday: LocalDate, today: LocalDate): LocalDate? =
    snapshotMonday.takeIf { widgetMonday(today) == it }

data class WidgetYear(
    val year: Int,
    val days: List<Long>,
    val sessions: Int = 0,
) {
    init {
        require(year in 1..9999)
        require(days.size == java.time.Year.of(year).length()) { "A calendar year has ${java.time.Year.of(year).length()} days" }
        require(days.all { it >= 0 } && sessions >= 0)
    }
    val total: Long get() = days.fold(0L, Math::addExact)
    val practicedDays: Int get() = days.count { it > 0 }
    fun on(date: LocalDate): Long = if (date.year == year) days[date.dayOfYear - 1] else 0L
}

/** Aggregate real practice and manual activity across one complete calendar year. */
fun widgetYear(
    sessions: List<PracticeSession>,
    today: LocalDate,
    zone: ZoneId,
    manualEntries: List<ManualActivityEntry> = emptyList(),
): WidgetYear {
    val year = today.year
    val days = MutableList(java.time.Year.of(year).length()) { 0L }
    var count = 0
    sessions.forEach { session ->
        if (!AchievementEngine.valid(session)) return@forEach
        val day = AchievementEngine.recordedDay(session, zone)
        if (day.year == year && day <= today) {
            val offset = day.dayOfYear - 1
            days[offset] = Math.addExact(days[offset], session.durationMillis)
            count++
        }
    }
    manualEntries.forEach { entry ->
        val day = runCatching { LocalDate.parse(entry.activityDay) }.getOrNull() ?: return@forEach
        if (day.year == year && day <= today) {
            val offset = day.dayOfYear - 1
            days[offset] = Math.addExact(days[offset], entry.durationMillis)
            count++
        }
    }
    return WidgetYear(year, days, count)
}

/** Number of Monday-to-Sunday weeks needed to cover a calendar year. */
fun widgetYearWeeks(year: Int): Int {
    val first = widgetMonday(LocalDate.of(year, 1, 1))
    val last = widgetMonday(LocalDate.of(year, 12, 31)).plusDays(6)
    return (java.time.temporal.ChronoUnit.DAYS.between(first, last) / 7 + 1).toInt()
}

/**
 * Geometry for the annual contribution grid (one column per Monday-to-Sunday week, seven rows).
 *
 * Cells are always square, so no launcher size can stretch them into tall rectangles; the cell
 * size is the largest square grid that fits the width and height left after the optional month
 * and weekday labels. Every value is in dp.
 */
data class AnnualCalendarLayout(
    val cellWidth: Float,
    val cellHeight: Float,
    val gap: Float,
    val weekdayLabelWidth: Float,
    val monthLabelHeight: Float,
    val showWeekdayLabels: Boolean,
    val showMonthLabels: Boolean,
    val weeks: Int,
) {
    val usedWidth: Float get() = weekdayLabelWidth + weeks * cellWidth + (weeks - 1) * gap
    val usedHeight: Float get() = monthLabelHeight + 7f * cellHeight + 6f * gap
    val squareCells: Boolean get() = cellWidth == cellHeight
}

fun annualCalendarLayout(widthDp: Float, heightDp: Float, fontScale: Float, weeks: Int = 53): AnnualCalendarLayout {
    require(widthDp > 0f && heightDp > 0f && fontScale > 0f && weeks in 1..60)
    val font = fontScale.coerceIn(1f, 2f)
    // Labels are only drawn when there is room for them to stay legible.
    val showMonthLabels = widthDp >= 180f && heightDp >= 56f
    val showWeekdayLabels = showMonthLabels && widthDp >= 200f && heightDp >= 84f
    val weekdayLabelWidth = if (showWeekdayLabels) 18f * font else 0f
    val monthLabelHeight = if (showMonthLabels) 12f * font else 0f
    val gridWidth = (widthDp - weekdayLabelWidth).coerceAtLeast(1f)
    val gridHeight = (heightDp - monthLabelHeight).coerceAtLeast(1f)
    val pitch = minOf(gridWidth / weeks, gridHeight / 7f)
    val gap = (pitch * 0.18f).coerceIn(1f, 3f)
    val cell = minOf(
        (gridWidth - gap * (weeks - 1)) / weeks,
        (gridHeight - gap * 6f) / 7f,
    ).coerceAtLeast(1f)
    return AnnualCalendarLayout(
        cellWidth = cell,
        cellHeight = cell,
        gap = gap,
        weekdayLabelWidth = weekdayLabelWidth,
        monthLabelHeight = monthLabelHeight,
        showWeekdayLabels = showWeekdayLabels,
        showMonthLabels = showMonthLabels,
        weeks = weeks,
    )
}

/** The annual widget only presents a year that is still the actual current year. */
fun widgetCurrentYear(year: WidgetYear?, today: LocalDate): WidgetYear? =
    year?.takeIf { it.year == today.year }

fun widgetSnapshotStale(generatedAt: Long, now: Long, monday: LocalDate, today: LocalDate, zone: String, currentZone: ZoneId): Boolean =
    generatedAt <= 0 || generatedAt > now || now - generatedAt > 6 * 60 * 60 * 1000L ||
        monday != widgetMonday(today) || zone != currentZone.id
