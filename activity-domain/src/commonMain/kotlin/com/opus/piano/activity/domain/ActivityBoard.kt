package com.opus.piano.activity.domain

/**
 * Practice intensity of one calendar day, derived only from recorded minutes.
 *
 * Levels are relative to the busiest day in the displayed period, so a quiet year still shows
 * meaningful contrast instead of a single flat colour. A day that has recorded activity but
 * rounds down to zero whole minutes is never shown as "no activity".
 */
enum class Intensity { NONE, LOW, MEDIUM, HIGH }

fun intensityLevel(minutes: Long, peakMinutes: Long, workouts: Int): Intensity {
    if (minutes <= 0L && workouts <= 0) return Intensity.NONE
    val peak = peakMinutes.coerceAtLeast(1L)
    if (minutes <= 0L) return Intensity.LOW
    val share = minutes.toDouble() / peak.toDouble()
    return when {
        share <= 0.25 -> Intensity.LOW
        share <= 0.60 -> Intensity.MEDIUM
        else -> Intensity.HIGH
    }
}

/** One cell of the year board: a real calendar date rendered as a single grid slot.
 *  [inYear] marks cells belonging to other years (kept for continuous weekday
 *  alignment, rendered without content), [future] marks dates after [today]. */
data class ActivityBoardCell(
    val epochDay: Long,
    val inYear: Boolean,
    val future: Boolean,
    val activity: DayActivity?,
)

/**
 * What one heatmap cell means, decided only from the authoritative domain state.
 *
 * [PRACTICED] must be coloured by recorded minutes, [REST] is a legitimate Day Off, [MISSED] is
 * a day whose week had already used its Day Off allowance, [FUTURE] has not elapsed yet and
 * [EMPTY] carries no classification at all (for example time before the first recorded activity).
 * An empty cell is never guessed to be missed, and a future date is never red.
 */
enum class HeatmapDayState { EMPTY, FUTURE, PRACTICED, REST, MISSED }

/** Classifies one board cell for rendering without inventing rest or missed days. */
fun heatmapDayState(cell: ActivityBoardCell): HeatmapDayState = when {
    !cell.inYear -> HeatmapDayState.EMPTY
    cell.future -> HeatmapDayState.FUTURE
    cell.activity == null -> HeatmapDayState.EMPTY
    cell.activity.kind == DayKind.TRAINING -> HeatmapDayState.PRACTICED
    cell.activity.kind == DayKind.DAY_OFF -> HeatmapDayState.REST
    else -> HeatmapDayState.MISSED
}

/** A Monday-anchored week column. [monthLabel] is the month (1-12) whose first
 *  in-year day falls inside this week, so labels always sit above their own weeks. */
data class ActivityBoardWeek(
    val monday: Long,
    val cells: List<ActivityBoardCell>,
    val monthLabel: Int?,
)

/** Continuous GitHub-Contributions-style year grid: Monday columns, seven rows,
 *  no month gaps. Cells cover every day from the Monday on/before Jan 1 through
 *  the Sunday on/after Dec 31 of [year]. */
fun activityBoard(year: Int, today: Long, activities: List<DayActivity>): List<ActivityBoardWeek> {
    require(year >= 1)
    val first = epochDayOf(year, 1, 1)
    val last = epochDayOf(year, 12, 31)
    val startMonday = mondayOf(first)
    val endMonday = mondayOf(last)
    val byDay = activities.associateBy { it.epochDay }
    val weeks = mutableListOf<ActivityBoardWeek>()
    var monday = startMonday
    while (monday <= endMonday) {
        val cells = (0L..6L).map { offset ->
            val date = monday + offset
            val civil = civilFromEpochDay(date)
            ActivityBoardCell(
                epochDay = date,
                inYear = civil.year == year,
                future = date > today,
                activity = byDay[date],
            )
        }
        val monthLabel = cells.firstOrNull { cell ->
            cell.inYear && civilFromEpochDay(cell.epochDay).day == 1
        }?.let { civilFromEpochDay(it.epochDay).month }
        weeks += ActivityBoardWeek(monday, cells, monthLabel)
        monday += DAYS_PER_WEEK
    }
    return weeks
}
