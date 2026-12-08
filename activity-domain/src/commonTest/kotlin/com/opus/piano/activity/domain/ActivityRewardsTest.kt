package com.opus.piano.activity.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ActivityRewardsTest {
    private val monday = 20_052L // 2024-11-25, a Monday
    private val week = Week(monday, "Europe/Prague")
    private val goal = WeeklyGoal(monday, sessions = 3, minutes = 30)
    private val perfect = listOf(
        Workout(monday, 15 * 60_000L, "a", WorkoutSource.PRACTICE_SESSION),
        Workout(monday + 1, 15 * 60_000L, "b", WorkoutSource.PRACTICE_SESSION),
        Workout(monday + 2, 30 * 60_000L, "c", WorkoutSource.MANUAL_ENTRY),
    )

    @Test fun rewardUnlocksImmediatelyWhenTheGoalIsReachedInTheOpenWeek() {
        // The still-open current week unlocks as soon as its goal is met: no week-end wait.
        assertTrue(ActivityRewards.goalReached(week, goal, perfect))
        assertTrue(ActivityRewards.eligible(closedWeek = false, beta = false, week, goal, perfect))
        // A closed week with the same totals stays eligible (no regression for history).
        assertTrue(ActivityRewards.eligible(closedWeek = true, beta = false, week, goal, perfect))
        // An imperfect week never unlocks.
        assertFalse(ActivityRewards.goalReached(week, goal, perfect.drop(1)))
        assertFalse(ActivityRewards.eligible(closedWeek = false, beta = false, week, goal, perfect.drop(1)))
    }

    @Test fun sessionsAloneUnlockOnlyWhenNoMinutesGoalIsConfigured() {
        val sessionsOnly = WeeklyGoal(monday, sessions = 3, minutes = null)
        val threeShortSessions = listOf(
            Workout(monday, 5 * 60_000L, "a", WorkoutSource.PRACTICE_SESSION),
            Workout(monday + 1, 5 * 60_000L, "b", WorkoutSource.PRACTICE_SESSION),
            Workout(monday + 2, 5 * 60_000L, "c", WorkoutSource.PRACTICE_SESSION),
        )
        assertTrue(ActivityRewards.goalReached(week, sessionsOnly, perfect))
        // Without a minutes goal, three short sessions are enough.
        assertTrue(ActivityRewards.goalReached(week, sessionsOnly, threeShortSessions))
        assertFalse(ActivityRewards.goalReached(week, sessionsOnly, threeShortSessions.drop(1)))
    }

    @Test fun minutesAloneUnlockOnlyWhenTheMinuteGoalIsMet() {
        val minutesOnly = WeeklyGoal(monday, sessions = 3, minutes = 60)
        val sixtyMinutes = listOf(
            Workout(monday, 20 * 60_000L, "a", WorkoutSource.PRACTICE_SESSION),
            Workout(monday + 1, 20 * 60_000L, "b", WorkoutSource.PRACTICE_SESSION),
            Workout(monday + 2, 20 * 60_000L, "c", WorkoutSource.PRACTICE_SESSION),
        )
        val fiftyNineMinutes = sixtyMinutes.dropLast(1) + Workout(monday + 2, 19 * 60_000L, "c", WorkoutSource.PRACTICE_SESSION)
        assertTrue(ActivityRewards.goalReached(week, minutesOnly, sixtyMinutes))
        // The same three sessions one minute short of the minutes goal do not unlock.
        assertFalse(ActivityRewards.goalReached(week, minutesOnly, fiftyNineMinutes))
    }

    @Test fun bothConditionsAreRequiredWhenBothAreConfigured() {
        val strict = WeeklyGoal(monday, sessions = 3, minutes = 60)
        // 3 sessions but only 44 minutes: sessions met, minutes not.
        val enoughSessions = listOf(
            Workout(monday, 15 * 60_000L, "a", WorkoutSource.PRACTICE_SESSION),
            Workout(monday + 1, 15 * 60_000L, "b", WorkoutSource.PRACTICE_SESSION),
            Workout(monday + 2, 14 * 60_000L, "c", WorkoutSource.PRACTICE_SESSION),
        )
        assertFalse(ActivityRewards.goalReached(week, strict, enoughSessions))
        // 60 minutes but only 2 sessions: minutes met, sessions not.
        val enoughMinutes = listOf(
            Workout(monday, 30 * 60_000L, "a", WorkoutSource.PRACTICE_SESSION),
            Workout(monday + 1, 30 * 60_000L, "b", WorkoutSource.PRACTICE_SESSION),
        )
        assertFalse(ActivityRewards.goalReached(week, strict, enoughMinutes))
        // The final qualifying session on Wednesday completes both conditions.
        assertTrue(ActivityRewards.goalReached(week, strict, enoughMinutes + Workout(monday + 2, 1 * 60_000L, "c", WorkoutSource.MANUAL_ENTRY)))
    }

    @Test fun unlockIsScopedToItsOwnWeekAndNeverLeaksAcrossTheBoundary() {
        val nextWeek = Week(monday + DAYS_PER_WEEK, "Europe/Prague")
        val nextGoal = WeeklyGoal(monday + DAYS_PER_WEEK, sessions = 3, minutes = 30)
        assertTrue(ActivityRewards.goalReached(week, goal, perfect))
        // Last week's workouts do not unlock next week's reward.
        assertFalse(ActivityRewards.goalReached(nextWeek, nextGoal, perfect))
        // An empty week is never eligible.
        assertFalse(ActivityRewards.goalReached(week, goal, emptyList()))
    }

    @Test fun rewardSelectionIsDeterministicForTheSameKeyAndSet() {
        val available = ActivityCosmetics.all
        val first = ActivityRewards.select("2026-11-09", available)
        val again = ActivityRewards.select("2026-11-09", available)
        assertNotNull(first)
        assertEquals(first, again)
        // A different week key must not be pinned to the same cosmetic forever.
        val otherKeys = (0 until 8).map { ActivityRewards.select("2026-1${it}-0$it", available) }
        assertTrue(otherKeys.filterNotNull().distinct().size > 1)
    }

    @Test fun rewardSelectionSkipsReservedCosmeticsAndSignalsCollectionComplete() {
        val all = ActivityCosmetics.all
        val reservedAll = all.map { it.id }
        assertNull(ActivityRewards.select("2026-11-09", all.filterNot { it.id in reservedAll }))

        val oneLeft = all.filter { it.id == "graph_celestial" }
        val picked = ActivityRewards.select("2026-11-09", oneLeft)
        assertEquals("graph_celestial", picked?.id)
    }

    @Test fun claimableRewardsFireOnceAndOnlyForCosmeticGrants() {
        assertTrue(ActivityRewards.claimable("frame_meadow", REWARD_RESULT_COSMETIC, acknowledgedAt = 0L))
        assertFalse(ActivityRewards.claimable(null, REWARD_RESULT_COSMETIC, acknowledgedAt = 0L))
        assertFalse(ActivityRewards.claimable(null, REWARD_RESULT_COLLECTION_COMPLETE, 5L))
        assertFalse(ActivityRewards.claimable("frame_meadow", REWARD_RESULT_COSMETIC, acknowledgedAt = 9L))
        assertFalse(ActivityRewards.claimable("frame_meadow", "OTHER", acknowledgedAt = 0L))
    }
}
