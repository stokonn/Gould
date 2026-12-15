package com.opus.piano.activity.domain

/** Platform-free, common-compatible Activity rules. Dates are UTC epoch-day integers;
 * Android adapters convert LocalDate at the Room/UI boundary. Zone IDs are metadata only. */
internal const val DAYS_PER_WEEK = 7L
internal fun dayOfWeek(epochDay: Long): Int = (((epochDay + 3L) % DAYS_PER_WEEK + DAYS_PER_WEEK) % DAYS_PER_WEEK).toInt() + 1 // Monday=1
internal fun mondayOf(epochDay: Long): Long = epochDay - (dayOfWeek(epochDay) - 1)

enum class WorkoutSource { PRACTICE_SESSION, MANUAL_ENTRY }
data class Workout(val epochDay: Long, val durationMillis: Long, val sourceId: String, val source: WorkoutSource) {
    init { require(durationMillis > 0); require(sourceId.isNotBlank()) }
}

data class WeeklyGoal(val effectiveMonday: Long, val sessions: Int, val minutes: Int?) {
    init { require(dayOfWeek(effectiveMonday) == 1); require(sessions in 1..7); require(minutes == null || minutes > 0) }
}

data class Week(val monday: Long, val zoneId: String, val beta: Boolean = false) {
    init { require(dayOfWeek(monday) == 1); require(zoneId.isNotBlank()) }
    val sunday: Long get() = monday + 6L
    fun dates(through: Long = sunday): List<Long> = (monday..minOf(through, sunday)).toList()
}

enum class DayKind { TRAINING, DAY_OFF, MISS }
data class DayActivity(val epochDay: Long, val workouts: Int, val minutes: Long, val kind: DayKind)
data class WeekTotals(val sessions: Int, val minutes: Long)
/** Platform-neutral result used by Android and iOS activity screens. */
data class ActivityOverview(
    val week: Week,
    val goal: WeeklyGoal,
    val days: List<DayActivity>,
    val totals: WeekTotals,
    val goalMet: Boolean,
)
data class FreezeState(val balance: Int = 1, val successfulWeeksTowardFreeze: Int = 0, val currentStreak: Int = 0, val longestStreak: Int = 0) {
    init { require(balance in 0..3); require(successfulWeeksTowardFreeze in 0..3); require(currentStreak >= 0 && longestStreak >= currentStreak) }
}
data class WeekOutcome(val week: Week, val success: Boolean?, val streak: FreezeState, val freezeConsumed: Boolean)
data class WeeklyStreakSummary(val currentStreak: Int, val longestStreak: Int, val freezeBalance: Int, val successfulWeeksTowardFreeze: Int)

/** A Monday change itself applies next Monday, so goal edits never affect the current week. */
fun nextGoalMonday(changeEpochDay: Long): Long = mondayOf(changeEpochDay) + DAYS_PER_WEEK

fun activeGoal(goals: List<WeeklyGoal>, monday: Long): WeeklyGoal =
    goals.filter { it.effectiveMonday <= monday }.maxByOrNull { it.effectiveMonday }
        ?: WeeklyGoal(mondayOf(monday), sessions = 3, minutes = null)

fun weekFor(epochDay: Long, zoneId: String, firstUseEpochDay: Long? = null): Week {
    val monday = mondayOf(epochDay)
    val betaMonday = firstUseEpochDay?.takeIf { dayOfWeek(it) != 1 }?.let(::mondayOf)
    return Week(monday, zoneId, beta = betaMonday == monday)
}

/** True when a rendered week no longer matches today's Monday, so the UI must re-read it.
 *  Pure rollover guard for the weekly view (Issue #55): independent of any platform timer,
 *  process lifetime or timezone, because both sides are compared as Monday epoch days. */
fun weekRolloverRequired(snapshotMonday: Long, today: Long): Boolean =
    mondayOf(snapshotMonday) != mondayOf(today)

fun aggregate(workouts: List<Workout>, week: Week): WeekTotals {
    val rows = workouts.filter { it.epochDay in week.monday..week.sunday }
    return WeekTotals(rows.size, rows.fold(0L) { total, row -> saturatingAdd(total, row.durationMillis) } / 60_000L)
}

/** Builds the current activity view from repository data without owning persistence or time. */
fun activityOverview(
    today: Long,
    zoneId: String,
    goals: List<WeeklyGoal>,
    workouts: List<Workout>,
    beta: Boolean = false,
): ActivityOverview {
    val week = weekFor(today, zoneId).copy(beta = beta)
    val goal = activeGoal(goals, week.monday)
    val weeklyWorkouts = workouts.filter { it.epochDay in week.monday..week.sunday }
    val totals = aggregate(weeklyWorkouts, week)
    return ActivityOverview(week, goal, classifyWeek(week, goal, weeklyWorkouts, today), totals,
        !week.beta && goalMet(totals, goal))
}

/** One canonical weekly goal predicate for UI, streaks, freezes and rewards. */
fun goalMet(totals: WeekTotals, goal: WeeklyGoal): Boolean =
    totals.sessions >= goal.sessions && (goal.minutes == null || totals.minutes >= goal.minutes)

/** Manual entries are limited to today and the previous two calendar days. */
fun manualActivityDates(today: Long): List<Long> = (today - 2L..today).toList()

/** Activity-only day streak: a calendar date with at least one workout advances the run and a
 * gap breaks it. This is the week-agnostic variant consumed by the existing iOS projection; every
 * Android surface reads [dayStreak] instead, which also understands Weekly Goal completion and
 * Day Off. */
fun currentActivityStreak(workouts: List<Workout>, today: Long): Int {
    val days = workouts.asSequence().map { it.epochDay }.filter { it <= today }.toSet()
    var cursor = if (today in days) today else today - 1L
    var count = 0
    while (cursor in days) { count++; cursor-- }
    return count
}

/** One authoritative Day streak for every surface (Home, Profile, Activity, theme unlocks and
 * backup-restored history).
 *
 * A calendar date advances the run when either
 *  - it carries recorded activity (any source), or
 *  - it is a legitimate rest day: the date sits in a week that already met its configured
 *    Weekly Goal, or in the still-open current week that can still meet it.
 *
 * A closed week below its goal breaks the run, so an unfinished week is never treated as a
 * success. Days before the first recorded activity never count, so a new installation cannot be
 * credited for time it did not have. [betaWeekMondays] are neutral: they neither earn nor break.
 *
 * Without goals this degrades to the plain activity-only run, which keeps the historical
 * behaviour honest for projections that do not know the user's weekly target. */
fun dayStreak(
    today: Long,
    workouts: List<Workout>,
    goals: List<WeeklyGoal> = emptyList(),
    betaWeekMondays: Set<Long> = emptySet(),
): Int = dayStreakRuns(today, workouts, goals, betaWeekMondays).firstOrNull() ?: 0

/** Longest run of credited calendar days, using exactly the same rules as [dayStreak].
 *
 * Achievements must never invent a second streak definition: the 7-day and 30-day awards
 * (and their progress bars) are measured against this historical best, so a planned Day Off
 * inside a successful or still-achievable week counts exactly as it does on the Activity screen.
 * The scan starts at the newest day and walks back to the first recorded activity, so deleted
 * sessions can only shrink historical progress until an award has been permanently earned. */
fun longestDayStreak(
    today: Long,
    workouts: List<Workout>,
    goals: List<WeeklyGoal> = emptyList(),
    betaWeekMondays: Set<Long> = emptySet(),
): Int = dayStreakRuns(today, workouts, goals, betaWeekMondays).maxOrNull() ?: 0

/** Best number of Day Off days inside one completed week that met its goal.
 *
 * Only closed, non-Beta weeks qualify, so an open week can never earn a rest award early.
 * A seven-session goal has no Day Off days and correctly yields 0. */
fun bestRestDaysInSuccessfulWeek(
    today: Long,
    workouts: List<Workout>,
    goals: List<WeeklyGoal> = emptyList(),
    betaWeekMondays: Set<Long> = emptySet(),
): Int {
    val first = workouts.asSequence().map { it.epochDay }.filter { it <= today }.minOrNull() ?: return 0
    var monday = mondayOf(first)
    // Only a week strictly before the current Monday has closed; Sunday itself is still open.
    val lastClosedMonday = mondayOf(today) - DAYS_PER_WEEK
    var best = 0
    while (monday <= lastClosedMonday) {
        if (monday !in betaWeekMondays) {
            val week = Week(monday, "UTC")
            val goal = activeGoal(goals, monday)
            if (goalMet(aggregate(workouts, week), goal)) {
                best = maxOf(best, classifyWeek(week, goal, workouts).count { it.kind == DayKind.DAY_OFF })
            }
        }
        monday += DAYS_PER_WEEK
    }
    return best
}

/** Practice days in the best return window after a break of at least [minimumGapDays].
 *
 * Only real activity days count (a Day Off is not a return to the instrument). The window is
 * [windowDays] calendar days starting on the first practice day after the gap. */
fun longestReturnPracticeDays(
    today: Long,
    workouts: List<Workout>,
    minimumGapDays: Long = 14,
    windowDays: Long = 14,
): Int {
    require(minimumGapDays > 0 && windowDays > 0)
    val days = workouts.asSequence().map { it.epochDay }.filter { it <= today }.distinct().sorted().toList()
    var best = 0
    for (index in 1 until days.size) {
        if (days[index] - days[index - 1] < minimumGapDays) continue
        val start = days[index]
        val count = days.asSequence().drop(index).takeWhile { it - start < windowDays }.count()
        best = maxOf(best, count)
    }
    return best
}

/** All maximal credited runs, newest first. Shared by [dayStreak] and [longestDayStreak]. */
private fun dayStreakRuns(
    today: Long,
    workouts: List<Workout>,
    goals: List<WeeklyGoal>,
    betaWeekMondays: Set<Long>,
): List<Int> {
    val relevant = workouts.asSequence().filter { it.epochDay <= today }.toList()
    val activeDays = relevant.mapTo(mutableSetOf()) { it.epochDay }
    if (activeDays.isEmpty()) return emptyList()
    val firstActive = activeDays.min()
    // Weekly totals never change while scanning one snapshot, so compute them once.
    val totalsByWeek = relevant.groupBy { mondayOf(it.epochDay) }.mapValues { (_, rows) ->
        WeekTotals(rows.size, rows.fold(0L) { total, row -> saturatingAdd(total, row.durationMillis) } / 60_000L)
    }
    fun credited(cursor: Long): Boolean {
        if (cursor in activeDays) return true
        if (goals.isEmpty()) return false
        val monday = mondayOf(cursor)
        if (monday in betaWeekMondays) return true
        val week = Week(monday, "UTC")
        val goal = activeGoal(goals, monday)
        val totals = totalsByWeek[monday] ?: WeekTotals(0, 0)
        // A date is a Day Off when its week already reached the goal, or when the still-open
        // current week can still reach it. A closed week below its goal breaks the run.
        val closed = week.sunday < today
        val stillAchievable = !closed && totals.sessions + (week.sunday - cursor + 1) >= goal.sessions
        return goalMet(totals, goal) || stillAchievable
    }
    // Today only counts once it carries activity; an unfinished day is not a rest day yet.
    var cursor = if (today in activeDays) today else today - 1
    val runs = mutableListOf<Int>()
    var run = 0
    while (cursor >= firstActive) {
        if (credited(cursor)) run++ else if (run > 0) { runs += run; run = 0 }
        cursor--
    }
    if (run > 0) runs += run
    return runs
}

/** Restore precedence for the user's Weekly Goal: a goal explicitly present in an imported backup
 * wins for its own effective Monday, while goals already configured for other weeks are retained.
 * A backup that predates weekly goals therefore never resets the destination to a default. */
fun mergedGoals(destination: List<WeeklyGoal>, imported: List<WeeklyGoal>): List<WeeklyGoal> {
    val importedWeeks = imported.mapTo(mutableSetOf()) { it.effectiveMonday }
    return (destination.filterNot { it.effectiveMonday in importedWeeks } + imported)
        .distinctBy { it.effectiveMonday }
        .sortedBy { it.effectiveMonday }
}

/** Tests whether a week's totals meet every configured goal; callers decide eligibility timing and Beta treatment. */
fun perfectWeek(week: Week, goal: WeeklyGoal, workouts: List<Workout>): Boolean {
    return goalMet(aggregate(workouts, week), goal)
}

/** Actual work wins; then the earliest inactive dates use the allowance. */
fun classifyWeek(week: Week, goal: WeeklyGoal, workouts: List<Workout>, through: Long = week.sunday): List<DayActivity> {
    require(goal.effectiveMonday <= week.monday)
    val byDate = workouts.filter { it.epochDay in week.monday..week.sunday }.groupBy { it.epochDay }
    var dayOffRemaining = 7 - goal.sessions
    return week.dates(through).map { date ->
        val rows = byDate[date].orEmpty()
        val kind = when {
            rows.isNotEmpty() -> DayKind.TRAINING
            dayOffRemaining > 0 -> DayKind.DAY_OFF.also { dayOffRemaining-- }
            else -> DayKind.MISS
        }
        DayActivity(date, rows.size, rows.fold(0L) { total, row -> saturatingAdd(total, row.durationMillis) } / 60_000L, kind)
    }
}

/** A current or Beta Week is not a failed week. */
fun weekSuccess(week: Week, goal: WeeklyGoal, workouts: List<Workout>, evaluatedThrough: Long): Boolean? =
    if (week.beta || evaluatedThrough < week.sunday) null else perfectWeek(week, goal, workouts)

/** A protected failed week preserves the streak but earns no freeze progress. */
fun closeWeek(previous: FreezeState, success: Boolean, beta: Boolean = false): Pair<FreezeState, Boolean> {
    if (beta) return previous to false
    if (!success) {
        return if (previous.balance > 0) previous.copy(balance = previous.balance - 1, successfulWeeksTowardFreeze = 0) to true
        else previous.copy(currentStreak = 0, successfulWeeksTowardFreeze = 0) to false
    }
    val streak = previous.currentStreak + 1
    val longest = maxOf(previous.longestStreak, streak)
    if (previous.balance == 3) return previous.copy(currentStreak = streak, longestStreak = longest) to false
    val toward = previous.successfulWeeksTowardFreeze + 1
    return if (toward == 4) previous.copy(balance = previous.balance + 1, successfulWeeksTowardFreeze = 0, currentStreak = streak, longestStreak = longest) to false
    else previous.copy(successfulWeeksTowardFreeze = toward, currentStreak = streak, longestStreak = longest) to false
}

/** Evaluates weeks once, oldest first. Persistence must key outcomes/grants by week start. */
fun evaluateWeeks(initial: FreezeState, weeks: List<Pair<Week, Boolean?>>): List<WeekOutcome> {
    var state = initial
    var priorMonday: Long? = null
    return weeks.sortedBy { it.first.monday }.map { (week, success) ->
        require(priorMonday == null || week.monday > requireNotNull(priorMonday)) { "Duplicate weekly outcome" }
        priorMonday = week.monday
        if (success == null || week.beta) WeekOutcome(week, null, state, false)
        else {
            val (next, consumed) = closeWeek(state, success)
            state = next
            WeekOutcome(week, success, state, consumed)
        }
    }
}

/** Android-equivalent streak summary without exposing Kotlin Pair construction to Swift. */
fun weeklyStreakSummary(
    historyWeeks: List<Week>,
    currentWeek: Week,
    goals: List<WeeklyGoal>,
    workouts: List<Workout>,
): WeeklyStreakSummary {
    val outcomes = evaluateWeeks(FreezeState(), historyWeeks.filter { it.monday < currentWeek.monday }.map { week ->
        week to weekSuccess(week, activeGoal(goals, week.monday), workouts, week.sunday)
    })
    val closed = outcomes.lastOrNull()?.streak ?: FreezeState()
    val currentGoalMet = !currentWeek.beta && perfectWeek(currentWeek, activeGoal(goals, currentWeek.monday), workouts)
    val visibleCurrent = closed.currentStreak + if (currentGoalMet) 1 else 0
    return WeeklyStreakSummary(
        visibleCurrent,
        maxOf(closed.longestStreak, visibleCurrent),
        closed.balance,
        closed.successfulWeeksTowardFreeze,
    )
}

fun saturatingAdd(left: Long, right: Long): Long =
    if (right > 0 && Long.MAX_VALUE - left < right) Long.MAX_VALUE else left + right
