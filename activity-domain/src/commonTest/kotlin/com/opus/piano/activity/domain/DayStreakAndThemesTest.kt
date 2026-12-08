package com.opus.piano.activity.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Owner-confirmed Gould 1.0 rules for the shared Day streak, Weekly Goal completion, Day Off and
 * permanent theme ownership. Dates are epoch days; 2026-11-23 is a Monday.
 */
class DayStreakAndThemesTest {
    private val monday = 20_780L // 2026-11-23, Monday
    private val sunday = monday + 6

    private fun work(day: Long, minutes: Long = 10) =
        Workout(day, minutes * 60_000L, "w$day", WorkoutSource.PRACTICE_SESSION)

    private fun goal(sessions: Int, from: Long = monday - 70) = WeeklyGoal(from, sessions, null)

    /** One workout per distinct calendar date, starting on the week's Monday. */
    private fun earlyDays(count: Int, from: Long = monday) = (0 until count).map { work(from + it) }

    // --- Weekly Goal values and early completion -------------------------------------------

    @Test fun everyWeeklyGoalValueCompletesTheWholeWeekAtItsTarget() {
        // Goals 1, 2, 3, 5 and 7 are all supported by the domain (1..7).
        for (sessions in listOf(1, 2, 3, 5, 7)) {
            val workouts = earlyDays(sessions)
            val todayHasActivity = workouts.any { it.epochDay == sunday }
            // Sunday itself only counts once it carries activity, so a week completed earlier
            // reports its six finished days plus today's practice when present.
            assertEquals(
                if (todayHasActivity) 7 else 6,
                dayStreak(sunday, workouts, listOf(goal(sessions))),
                "Weekly Goal $sessions must complete the week",
            )
        }
    }

    @Test fun goalAchievedEarlyNeedsNoFurtherActivityThatWeek() {
        val workouts = earlyDays(3) // Monday, Tuesday, Wednesday
        // Thursday through Saturday are legitimate Day Off days: the week already succeeded.
        assertEquals(3, dayStreak(monday + 3, workouts, listOf(goal(3)))) // Thursday: today not credited yet
        assertEquals(4, dayStreak(monday + 4, workouts, listOf(goal(3))))
        assertEquals(5, dayStreak(monday + 5, workouts, listOf(goal(3))))
        assertEquals(6, dayStreak(monday + 6, workouts, listOf(goal(3))))
    }

    @Test fun goalAchievedOnTheFinalDayStillCompletesTheWeek() {
        val workouts = (0..4).map { work(monday + it) } // five days, goal 5
        assertEquals(5, dayStreak(monday + 4, workouts, listOf(goal(5))))
        assertEquals(5, dayStreak(monday + 5, workouts, listOf(goal(5))))
        assertEquals(6, dayStreak(monday + 6, workouts, listOf(goal(5))))
    }

    @Test fun todayWithoutActivityIsNotCreditedYet() {
        val workouts = listOf(work(monday))
        assertEquals(1, dayStreak(monday, workouts, listOf(goal(1))))
        assertEquals(1, dayStreak(monday + 1, workouts, listOf(goal(1))))
        assertEquals(2, dayStreak(monday + 2, workouts, listOf(goal(1))))
    }

    // --- Day Off ----------------------------------------------------------------------------

    @Test fun dayOffDoesNotInterruptAnAchievableOpenWeek() {
        val completedWeek = (0..6).map { work(monday - 7 + it) }
        // Nothing recorded this week yet; on Thursday the goal (3) can still be reached.
        assertEquals(10, dayStreak(monday + 3, completedWeek, listOf(goal(3))))
        // Same run plus real activity days later in the week.
        val withActivity = completedWeek + listOf(work(monday + 4), work(monday + 5), work(monday + 6))
        assertEquals(14, dayStreak(sunday, withActivity, listOf(goal(3))))
    }

    @Test fun oneOrMultipleDayOffDaysInsideACompletedWeekAllCount() {
        val oneDayOff = listOf(work(monday), work(monday + 1), work(monday + 2), work(monday + 4))
        // Goal 3 met; Friday is a Day Off and is not counted until it is over.
        assertEquals(5, dayStreak(monday + 5, oneDayOff, listOf(goal(3))))
        assertEquals(7, dayStreak(sunday, oneDayOff + work(sunday), listOf(goal(3))))
    }

    // --- Failed weeks ------------------------------------------------------------------------

    @Test fun aClosedWeekBelowItsGoalBreaksTheRun() {
        val successful = (0..6).map { work(monday - 14 + it) }
        val failed = listOf(work(monday - 7))
        val currentWeek = listOf(work(monday))
        // Tuesday after the failed week: continuity is broken, only Monday's practice counts.
        assertEquals(1, dayStreak(monday + 1, successful + failed + currentWeek, listOf(goal(3))))
    }

    @Test fun anOngoingWeekIsNotClassifiedAsFailedWhileItsTargetIsStillReachable() {
        // No activity at all this week, but Sunday can still host the remaining sessions.
        val workouts = (0..6).map { work(monday - 7 + it) }
        assertEquals(7, dayStreak(monday, workouts, listOf(goal(3)))) // the completed week, not the unfinished day
        assertEquals(8, dayStreak(monday + 1, workouts, listOf(goal(3))))
        assertEquals(9, dayStreak(monday + 2, workouts, listOf(goal(3))))
    }

    @Test fun unsuccessfulWeekBetweenSuccessfulWeeksResetsContinuity() {
        val firstWeek = (0..6).map { work(monday - 14 + it) }
        val failedWeek = listOf(work(monday - 7))
        val resumed = firstWeek + failedWeek + listOf(work(monday), work(monday + 1))
        assertEquals(2, dayStreak(monday + 1, resumed, listOf(goal(3))))
        assertEquals(2, dayStreak(monday + 2, resumed, listOf(goal(3)))) // Tuesday is a Day Off, continuity intact
    }

    @Test fun changedWeeklyGoalAppliesFromItsEffectiveMonday() {
        val goals = listOf(goal(3, monday - 70), WeeklyGoal(monday, 5, null))
        val threeDays = earlyDays(3)
        // The new Monday keeps goal 5, so the three recorded days do not complete it yet, but
        // Sunday can still host the two remaining sessions.
        assertEquals(6, dayStreak(sunday, threeDays, goals))
        // With five recorded days the week is complete under the new goal.
        assertEquals(6, dayStreak(sunday, earlyDays(5), goals))
    }

    // --- Boundaries, restore and Beta ------------------------------------------------------

    @Test fun mondayRolloverContinuesTheRunAcrossConsecutiveSuccessfulWeeks() {
        val twoWeeks = (0..13).map { work(monday - 7 + it) }
        assertEquals(14, dayStreak(monday + 6, twoWeeks, listOf(goal(7))))
        // Next Monday: the completed week remains credited, today is not.
        assertEquals(14, dayStreak(monday + 7, twoWeeks, listOf(goal(7))))
        val extended = twoWeeks + listOf(work(monday + 7), work(monday + 8))
        assertEquals(16, dayStreak(monday + 8, extended, listOf(goal(7))))
    }

    @Test fun restoredHistoricalActivityProducesTheSameStreakAsTheLiveJournal() {
        val workouts = (0..13).map { work(monday - 7 + it) }
        val goals = listOf(goal(7))
        val live = dayStreak(monday + 6, workouts, goals)
        // A restore keeps the same dates; order or duplicate rows must not change the result.
        val restored = dayStreak(monday + 6, workouts.reversed() + workouts.first(), goals)
        assertEquals(live, restored)
    }

    @Test fun betaWeekIsNeutralAndNeverBreaksTheRun() {
        val workouts = (0..6).map { work(monday + it) }
        assertEquals(7, dayStreak(sunday, workouts, listOf(goal(3)), betaWeekMondays = setOf(monday)))
    }

    @Test fun legacyActivityOnlyStreakIsUnchangedWithoutGoals() {
        val rows = listOf(work(monday + 4), work(monday + 5), work(monday + 5))
        assertEquals(2, currentActivityStreak(rows, monday + 5))
        assertEquals(0, currentActivityStreak(rows, monday + 7))
        assertEquals(2, currentActivityStreak(rows, monday + 6))
    }

    // --- Streak freezes are bounded, never unlimited ---------------------------------------

    @Test fun freezesProtectAFailedWeekOnlyWhileABalanceRemains() {
        // One freeze protects exactly one missed week; the next missed week resets the run.
        val protected = closeWeek(FreezeState(balance = 1, currentStreak = 4, longestStreak = 4), success = false).first
        assertEquals(0, protected.balance)
        assertEquals(4, protected.currentStreak)
        val broken = closeWeek(protected, success = false).first
        assertEquals(0, broken.currentStreak)
        assertEquals(0, broken.balance)
    }

    @Test fun repeatedFailuresCanNeverHoldAStreakForever() {
        var state = FreezeState(balance = 3, currentStreak = 12, longestStreak = 12)
        var protectedWeeks = 0
        repeat(10) {
            val (next, consumed) = closeWeek(state, success = false)
            if (consumed) protectedWeeks++
            state = next
        }
        // At most the earned balance (3) can be spent, then the streak must reset.
        assertEquals(3, protectedWeeks)
        assertEquals(0, state.currentStreak)
        assertEquals(0, state.balance)
    }

    @Test fun freezeBalanceIsCappedAndEarnedOnceEveryFourSuccessfulWeeks() {
        var state = FreezeState(balance = 3, currentStreak = 0)
        repeat(12) { state = closeWeek(state, success = true).first }
        assertEquals(3, state.balance, "A full balance never grows past three")
        assertEquals(12, state.currentStreak)

        var earning = FreezeState(balance = 0, currentStreak = 0)
        repeat(3) { earning = closeWeek(earning, success = true).first }
        assertEquals(0, earning.balance)
        assertEquals(3, earning.successfulWeeksTowardFreeze)
        earning = closeWeek(earning, success = true).first
        assertEquals(1, earning.balance)
        assertEquals(0, earning.successfulWeeksTowardFreeze)
    }

    @Test fun aProtectedWeekEarnsNoFreezeProgressAndABetaWeekChangesNothing() {
        val protected = closeWeek(FreezeState(balance = 1, successfulWeeksTowardFreeze = 2), success = false).first
        assertEquals(0, protected.successfulWeeksTowardFreeze)
        val betaState = FreezeState(balance = 2, currentStreak = 5, longestStreak = 5, successfulWeeksTowardFreeze = 3)
        val beta = closeWeek(betaState, success = false, beta = true).first
        assertEquals(betaState, beta)
    }

    @Test fun dayStreakEqualsSessionDaysPlusQualifyingRestDays() {
        // Three practice days and three Day Off days in a completed 3-session week.
        val workouts = listOf(work(monday), work(monday + 1), work(monday + 2))
        val streak = dayStreak(sunday, workouts, listOf(goal(3)))
        val activeDays = workouts.map { it.epochDay }.distinct().size
        assertEquals(6, streak)
        assertTrue(streak > activeDays, "Qualifying rest days legitimately exceed the session count")
    }

    @Test fun dayStreakNeverCreditsDaysBeforeTheFirstRecordedActivity() {
        val workouts = listOf(work(monday + 3), work(monday + 4))
        assertEquals(2, dayStreak(monday + 4, workouts, listOf(goal(3))))
        assertEquals(0, dayStreak(monday + 4, emptyList(), listOf(goal(3))))
    }

    // --- Theme unlock thresholds -----------------------------------------------------------

    @Test fun goldIsAlwaysAvailableAndThresholdsAreExact() {
        assertEquals(setOf(ActivityTheme.GOLD), unlockedThemes(0))
        assertEquals(setOf(ActivityTheme.GOLD), unlockedThemes(9))
        assertEquals(setOf(ActivityTheme.GOLD, ActivityTheme.SLATE), unlockedThemes(10))
        assertEquals(setOf(ActivityTheme.GOLD, ActivityTheme.SLATE), unlockedThemes(29))
        assertEquals(setOf(ActivityTheme.GOLD, ActivityTheme.SLATE, ActivityTheme.OLIVE), unlockedThemes(30))
        assertEquals(setOf(ActivityTheme.GOLD, ActivityTheme.SLATE, ActivityTheme.OLIVE), unlockedThemes(49))
        assertEquals(ActivityTheme.entries.toSet(), unlockedThemes(50))
        assertEquals(ActivityTheme.entries.toSet(), unlockedThemes(500))
    }

    @Test fun oneDayAboveEachThresholdKeepsEveryEarnedThemeUnlocked() {
        // Just past each threshold nothing re-locks and no later theme leaks in early.
        assertEquals(setOf(ActivityTheme.GOLD, ActivityTheme.SLATE), unlockedThemes(11))
        assertEquals(setOf(ActivityTheme.GOLD, ActivityTheme.SLATE, ActivityTheme.OLIVE), unlockedThemes(31))
        assertEquals(ActivityTheme.entries.toSet(), unlockedThemes(51))
        assertEquals(emptySet(), newlyUnlockedThemes(setOf("Gold", "Slate"), 11))
        assertEquals(setOf("Olive"), newlyUnlockedThemes(setOf("Gold", "Slate"), 31))
        assertEquals(setOf("Rose"), newlyUnlockedThemes(setOf("Gold", "Slate", "Olive"), 51))
    }

    @Test fun oneDayBelowEachThemeThresholdStaysLocked() {
        for (theme in listOf(ActivityTheme.SLATE, ActivityTheme.OLIVE, ActivityTheme.ROSE)) {
            assertFalse(theme.unlockedAt(theme.requiredDays - 1), theme.accent)
            assertTrue(theme.unlockedAt(theme.requiredDays), theme.accent)
        }
        assertEquals(setOf("Slate","Olive"), newlyUnlockedThemes(setOf("Gold"), 30))
        assertEquals(emptySet(), newlyUnlockedThemes(setOf("Gold","Slate","Olive"), 30))
    }

    @Test fun permanentOwnershipSurvivesAStreakResetAndDrivesSelection() {
        val persisted = setOf("Gold","Slate","Olive")
        // The live streak dropped back to 3 days, yet earned themes stay owned.
        assertEquals(emptySet(), newlyUnlockedThemes(persisted, 3))
        assertTrue(themeSelectable("Slate", persisted))
        assertTrue(themeSelectable("Olive", persisted))
        assertFalse(themeSelectable("Rose", persisted))
        assertEquals(20, ActivityTheme.remainingDays("Rose", 30, persisted))
        assertNull(ActivityTheme.remainingDays("Olive", 30, persisted))
    }

    // --- Backup restore precedence for Weekly Goal -----------------------------------------

    @Test fun backupWeeklyGoalWinsForItsOwnWeekOnly() {
        val destination = listOf(WeeklyGoal(monday, 3, null), WeeklyGoal(monday + 7, 4, null))
        val imported = listOf(WeeklyGoal(monday, 5, 30))
        val merged = mergedGoals(destination, imported)
        assertEquals(listOf(WeeklyGoal(monday, 5, 30), WeeklyGoal(monday + 7, 4, null)), merged)
    }

    @Test fun backupWithoutGoalsNeverResetsTheDestination() {
        val destination = listOf(WeeklyGoal(monday, 6, null))
        assertEquals(destination, mergedGoals(destination, emptyList()))
    }

    @Test fun repeatedImportIsIdempotentForWeeklyGoals() {
        val imported = listOf(WeeklyGoal(monday - 7, 2, null), WeeklyGoal(monday, 5, null))
        val once = mergedGoals(listOf(WeeklyGoal(monday, 3, null)), imported)
        val twice = mergedGoals(once, imported)
        assertEquals(once, twice)
        assertEquals(imported, once)
    }
}
