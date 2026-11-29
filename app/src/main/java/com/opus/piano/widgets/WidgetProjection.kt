package com.opus.piano.widgets

import com.opus.piano.data.AchievementEngine
import com.opus.piano.data.ManualActivityEntry
import com.opus.piano.data.PracticeSession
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

fun widgetSnapshotStale(generatedAt: Long, now: Long, monday: LocalDate, today: LocalDate, zone: String, currentZone: ZoneId): Boolean =
    generatedAt <= 0 || generatedAt > now || now - generatedAt > 6 * 60 * 60 * 1000L ||
        monday != widgetMonday(today) || zone != currentZone.id
