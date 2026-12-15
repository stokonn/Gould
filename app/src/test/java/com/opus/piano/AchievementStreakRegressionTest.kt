package com.opus.piano

import com.opus.piano.activity.domain.WeeklyGoal
import com.opus.piano.activity.domain.Workout
import com.opus.piano.activity.domain.WorkoutSource
import com.opus.piano.activity.domain.dayStreak
import com.opus.piano.activity.domain.longestDayStreak
import com.opus.piano.data.*
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

/**
 * Regression coverage for the Gould 0.19 achievement audit.
 *
 * Days Off are derived from the Weekly Goal (there is no separately persisted "planned rest day"
 * row): a date with no activity is a Day Off when its week met the configured goal, or when the
 * still-open current week can still meet it. These tests pin that one rule for the 7-day and
 * 30-day achievements so they can never drift back to "consecutive active sessions only".
 */
class AchievementStreakRegressionTest {
    private val utc = ZoneId.of("UTC")
    private val catalog = CatalogSnapshot(emptyList(), emptyList())
    /** 2026-01-05 is a Monday. */
    private val firstMonday = LocalDate.of(2026, 1, 5)

    private fun session(
        day: LocalDate,
        id: Long,
        duration: Long = 60_000,
        completedAt: Long = day.atTime(12, 0).toInstant(ZoneOffset.UTC).toEpochMilli(),
    ) = PracticeSession(
        id = id, pieceId = null, pieceTitle = "Fixture",
        startedAt = completedAt - duration, completedAt = completedAt,
        durationMillis = duration, practiceDay = day.toString(), practiceZone = "UTC",
    )

    private fun daily(start: LocalDate, count: Int, duration: Long = 60_000) =
        (0 until count).map { offset -> session(start.plusDays(offset.toLong()), offset + 1L, duration) }

    /** Mon/Tue/Wed practice in every week, leaving Thu-Sun as derived Day Off days. */
    private fun threeDayWeeks(weeks: Int, extraDays: Int = 0, start: LocalDate = firstMonday): List<PracticeSession> {
        val rows = mutableListOf<PracticeSession>()
        var id = 1L
        repeat(weeks) { week ->
            repeat(3) { day -> rows += session(start.plusDays(week * 7L + day.toLong()), id++) }
        }
        repeat(extraDays) { day -> rows += session(start.plusDays(weeks * 7L + day.toLong()), id++) }
        return rows
    }

    private fun goal(sessions: Int, from: LocalDate = LocalDate.of(2025, 12, 1)) =
        ActivityWeeklyGoal(from.toString(), sessions, null)

    private fun longest(sessions: List<PracticeSession>, goals: List<ActivityWeeklyGoal>, today: LocalDate) =
        longestActivityDayStreak(sessions, emptyList(), goals, emptySet(), today, "UTC")

    private fun facts(sessions: List<PracticeSession> = emptyList(), pieces: List<Piece> = emptyList(), streakDays: Long? = null) =
        AchievementEngine.facts(pieces, sessions, catalog, utc, streakDays = streakDays)

    private fun earned(facts: AchievementFacts, unlocked: List<BadgeUnlock> = emptyList()) =
        AchievementEngine.newlyEarned(facts, unlocked, 1_234L).map { it.achievementId }.toSet()

    // --- Streaks and Days Off ---------------------------------------------------------------

    @Test fun oneSevenFourteenAndThirtyConsecutivePracticeDaysUseExactThresholds() {
        assertEquals(1, longest(daily(firstMonday, 1), emptyList(), firstMonday))
        assertEquals(7, longest(daily(firstMonday, 7), emptyList(), firstMonday.plusDays(6)))
        assertEquals(14, longest(daily(firstMonday, 14), emptyList(), firstMonday.plusDays(13)))
        assertEquals(30, longest(daily(firstMonday, 30), emptyList(), firstMonday.plusDays(29)))

        assertFalse("week_streak" in earned(facts(daily(firstMonday, 6), streakDays = 6)))
        assertTrue("week_streak" in earned(facts(daily(firstMonday, 7), streakDays = 7)))
        assertFalse("month_streak" in earned(facts(daily(firstMonday, 29), streakDays = 29)))
        assertTrue("month_streak" in earned(facts(daily(firstMonday, 30), streakDays = 30)))
        assertTrue("month_streak" in earned(facts(daily(firstMonday, 31), streakDays = 31)))
    }

    @Test fun plannedDayOffInsideACompletedWeekCountsAndUnlocksWeekStreak() {
        // Three practice days satisfy a 3-session week; Thursday-Saturday are already past Day
        // Off days, while today (Sunday) is only credited once it has activity.
        val sessions = threeDayWeeks(weeks = 1)
        assertEquals(6, longest(sessions, listOf(goal(3)), firstMonday.plusDays(6)))
        // On the following Monday the completed week contributes all seven days.
        assertEquals(7, longest(sessions, listOf(goal(3)), firstMonday.plusDays(7)))
        assertTrue("week_streak" in earned(facts(sessions, streakDays = 7)))
    }

    @Test fun multipleDayOffDaysAcrossWeeksReachThirtyDaysAndTheMonthBadge() {
        // Four complete 3-session weeks (28 credited days) plus Monday/Tuesday of the fifth week.
        val sessions = threeDayWeeks(weeks = 4, extraDays = 2)
        val today = firstMonday.plusDays(29) // 2026-02-03, a Tuesday
        assertEquals(30, longest(sessions, listOf(goal(3)), today))
        val facts = facts(sessions, streakDays = 30)
        assertTrue("week_streak" in earned(facts))
        assertTrue("month_streak" in earned(facts))
    }

    @Test fun missedNonRestDayBreaksTheRunAndNoEarlierWeekBridgesIt() {
        val successful = threeDayWeeks(weeks = 1, start = firstMonday)
        // Second week records only two sessions: closed below the 3-session goal.
        val failed = listOf(
            session(firstMonday.plusDays(7), 100L),
            session(firstMonday.plusDays(8), 101L),
        )
        // Third week is complete again.
        val resumed = failed + (0..2).map { session(firstMonday.plusDays(14L + it), (110 + it).toLong()) }
        // The failed week interrupts continuity, so the earlier 7-day run starts a new best (9).
        assertEquals(9, longest(successful + resumed, listOf(goal(3)), firstMonday.plusDays(20)))
        assertFalse("month_streak" in earned(facts(successful + resumed, streakDays = 9)))
    }

    @Test fun aRestDayBeforeTheFirstPracticeDayIsNeverCredited() {
        // First activity is Tuesday; achievable Monday rest days before it must not count.
        val sessions = listOf(
            session(firstMonday.plusDays(1), 1L),
            session(firstMonday.plusDays(2), 2L),
            session(firstMonday.plusDays(3), 3L),
        )
        assertEquals(3, longest(sessions, listOf(goal(3)), firstMonday.plusDays(3)))
    }

    @Test fun trailingDayOffDaysCountButTodayNeedsActivityToBeCredited() {
        val sessions = threeDayWeeks(weeks = 1) // Mon/Tue/Wed
        assertEquals(5, longest(sessions, listOf(goal(3)), firstMonday.plusDays(5))) // Sat: Fri/Thu + Mon-Wed
        assertEquals(6, longest(sessions, listOf(goal(3)), firstMonday.plusDays(6))) // Sun: Sat/Fri/Thu + Mon-Wed
        val withSunday = sessions + session(firstMonday.plusDays(6), 99L)
        assertEquals(7, longest(withSunday, listOf(goal(3)), firstMonday.plusDays(6)))
    }

    @Test fun changingTheWeeklyGoalReclassifiesPastRestDays() {
        val sessions = threeDayWeeks(weeks = 1)
        val closed = firstMonday.plusDays(7) // following Monday: first week is closed
        assertEquals(7, longest(sessions, listOf(goal(3)), closed))
        assertEquals(3, longest(sessions, listOf(goal(5)), closed))
    }

    @Test fun deletingARestDayEquivalentByRaisingTheGoalBreaksTheAwardProgress() {
        val sessions = threeDayWeeks(weeks = 2)
        assertEquals(13, longest(sessions, listOf(goal(3)), firstMonday.plusDays(13)))
        // Raising the goal to 7 removes every derived Day Off. Thursday is still credited while
        // the open week can host the four remaining sessions, then the run stops at Wednesday.
        assertEquals(4, longest(sessions, listOf(goal(7)), firstMonday.plusDays(13)))
    }

    @Test fun editingASessionDateRecalculatesTheStreak() {
        val sessions = daily(firstMonday, 5).toMutableList()
        assertEquals(5, longest(sessions, emptyList(), firstMonday.plusDays(4)))
        // Move the middle day outside the run.
        sessions[2] = sessions[2].copy(practiceDay = firstMonday.plusDays(10).toString())
        assertEquals(2, longest(sessions, emptyList(), firstMonday.plusDays(10)))
    }

    @Test fun deletingAContributingSessionLowersProgressWithoutRevokingAnEarnedBadge() {
        val ten = daily(firstMonday, 10)
        val unlock = AchievementEngine.newlyEarned(facts(ten), emptyList(), 500L)
        assertTrue(unlock.any { it.achievementId == "dedicated_musician" })
        val after = AchievementEngine.evaluate(facts(ten.dropLast(1)), unlock)
            .first { it.definition.id == "dedicated_musician" }
        assertTrue("Earned badges are permanent", after.unlocked)
        assertEquals(500L, after.unlockedAt)
        assertEquals(9L, after.current)
    }

    // --- Date and time zone boundaries ------------------------------------------------------

    @Test fun midnightUsesTheRecordedLocalDayAndSurvivesZoneChanges() {
        val before = session(firstMonday, 1L).copy(
            practiceDay = null, practiceZone = null,
            completedAt = Instant.parse("2026-01-05T23:59:59Z").toEpochMilli(),
        )
        val after = session(firstMonday.plusDays(1), 2L).copy(
            practiceDay = null, practiceZone = null,
            completedAt = Instant.parse("2026-01-06T00:00:01Z").toEpochMilli(),
        )
        assertEquals(2, longest(listOf(before, after), emptyList(), firstMonday.plusDays(1)))
        // Stored practiceDay wins over later device-zone changes.
        val frozen = after.copy(practiceDay = "2026-01-06", practiceZone = "UTC")
        assertEquals(
            AchievementEngine.recordedDay(frozen, utc),
            AchievementEngine.recordedDay(frozen, ZoneId.of("America/Los_Angeles")),
        )
    }

    @Test fun aSessionJustAfterLocalMidnightBelongsToTheNextDay() {
        val prague = ZoneId.of("Europe/Prague")
        val session = PracticeSession(
            id = 1, pieceId = null, pieceTitle = "Fixture", startedAt = 0,
            completedAt = Instant.parse("2026-03-29T22:30:00Z").toEpochMilli(), // 00:30 CEST on 30 March
            durationMillis = 60_000, practiceDay = null, practiceZone = null,
        )
        assertEquals(LocalDate.of(2026, 3, 30), AchievementEngine.recordedDay(session, prague))
        assertEquals(1, longestActivityDayStreak(listOf(session), emptyList(), emptyList(), emptySet(), LocalDate.of(2026, 3, 30), prague.id))
    }

    @Test fun monthAndWeekBoundariesDoNotResetAConsecutiveRun() {
        val start = LocalDate.of(2026, 1, 15)
        val sessions = daily(start, 30)
        val today = start.plusDays(29) // 2026-02-13, crosses a month boundary
        assertEquals(30, longest(sessions, emptyList(), today))
        assertTrue("month_streak" in earned(facts(sessions, streakDays = 30)))
    }

    @Test fun manualActivityContributesToTheCanonicalDayStreak() {
        val manual = listOf(
            ManualActivityEntry("m1", firstMonday.toString(), "UTC", 600_000, 1),
            ManualActivityEntry("m2", firstMonday.plusDays(1).toString(), "UTC", 600_000, 2),
        )
        val sessions = listOf(session(firstMonday.plusDays(2), 1L))
        assertEquals(3, longestActivityDayStreak(sessions, manual, listOf(goal(3)), emptySet(), firstMonday.plusDays(2), "UTC"))
    }

    @Test fun goalMinutesAreRespectedWhenClassifyingDayOffDays() {
        val sessions = threeDayWeeks(weeks = 1)
        val short = listOf(ActivityWeeklyGoal(LocalDate.of(2025, 12, 1).toString(), 3, 90))
        val closed = firstMonday.plusDays(7)
        // 3 sessions x 1 minute do not reach a 90-minute goal, so the closed week fails.
        assertEquals(3, longest(sessions, short, closed))
    }

    // --- Threshold, duplication and Work/Movement semantics ---------------------------------

    @Test fun exactlyAtThresholdUnlocksOnceAndRepeatedEvaluationNeverDuplicates() {
        val one = facts(daily(firstMonday, 1))
        val first = AchievementEngine.newlyEarned(one, emptyList(), 100)
        assertTrue(first.any { it.achievementId == "first_notes" })
        assertTrue(AchievementEngine.newlyEarned(one, first, 200).isEmpty())
        assertEquals(33, AchievementRegistry.definitions.size)
    }

    @Test fun multipleAchievementsCanUnlockFromTheSamePersistedFacts() {
        val pieces = (1..10).map { id -> Piece(id.toLong(), "Work $id", "Composer", status = LearningStatus.LEARNING) }
        val sessions = daily(firstMonday, 10)
        val now = earned(facts(sessions, pieces, streakDays = 10))
        assertTrue(setOf("first_notes", "dedicated_musician", "first_piece", "growing_collection").all { it in now })
    }

    @Test fun zeroProgressNeverUnlocksAnything() {
        assertTrue(earned(facts()).isEmpty())
        val evaluated = AchievementEngine.evaluate(AchievementFacts(emptyMap()), emptyList())
        assertTrue(evaluated.none { it.unlocked })
        assertTrue(evaluated.all { it.current == 0L })
        assertTrue(evaluated.all { it.fraction == 0f })
    }

    @Test fun oneSessionWithThreeMovementsCountsOnceButUnlocksVersatilePianist() {
        val session = session(firstMonday, 1L, duration = 300_000)
        val parts = listOf(
            SessionPart(sessionId = 1, catalogWorkId = "w1", title = "A", durationMillis = 100_000),
            SessionPart(sessionId = 1, catalogWorkId = "w2", title = "B", durationMillis = 100_000),
            SessionPart(sessionId = 1, catalogWorkId = "w3", title = "C", durationMillis = 100_000),
        )
        val measured = AchievementEngine.facts(emptyList(), listOf(session), catalog, utc, parts)
        assertEquals(1L, measured[AchievementMetric.SESSIONS])
        assertEquals(1L, measured[AchievementMetric.VERSATILE_SESSIONS])
        assertEquals(1L, measured[AchievementMetric.STREAK])
    }

    @Test fun repeatedPracticeOfOneMovementCountsSessionsButOnlyOneDistinctBaroqueWork() {
        val sessions = (1..5).map { id ->
            session(firstMonday, id.toLong()).copy(catalogWorkId = "same", composerId = ComposerIdentity.BACH, musicalEra = "Baroque")
        }
        val measured = facts(sessions)
        assertEquals(5L, measured[AchievementMetric.SESSIONS])
        assertEquals(1L, measured[AchievementMetric.STREAK])
        assertEquals(1L, measured[AchievementMetric.BAROQUE_PRACTICED])
        assertFalse("baroque_lover" in earned(measured))
    }

    @Test fun severalSessionsOnOneDayCountForSessionsButOnlyOnceForTheStreak() {
        val sessions = (0 until 4).map { id -> session(firstMonday, id + 1L) }
        assertEquals(4L, facts(sessions)[AchievementMetric.SESSIONS])
        assertEquals(1, longestActivityDayStreak(sessions, emptyList(), emptyList(), emptySet(), firstMonday, "UTC"))
    }

    @Test fun oneUnitAboveAThresholdKeepsTheBadgeEarnedAndNeverRelocks() {
        val unlocked = listOf(BadgeUnlock("month_streak", 42))
        val evaluated = AchievementEngine.evaluate(facts(streakDays = 31), unlocked)
            .first { it.definition.id == "month_streak" }
        assertTrue(evaluated.unlocked)
        assertEquals(42L, evaluated.unlockedAt)
        assertEquals(31L, evaluated.current)
        assertEquals(1f, evaluated.fraction, 0f)
    }

    // --- Domain-level rule equivalence ------------------------------------------------------

    @Test fun achievementAdapterAndActivityDayStreakShareOneDefinition() {
        val sessions = threeDayWeeks(weeks = 2)
        val goals = listOf(goal(3))
        val today = firstMonday.plusDays(13)
        val workouts = sessions.map { Workout(it.practiceDay!!.let(LocalDate::parse).toEpochDay(), it.durationMillis, "practice:${it.id}", WorkoutSource.PRACTICE_SESSION) }
        val domainGoals = listOf(WeeklyGoal(firstMonday.toEpochDay(), 3, null))
        // Today (Sunday) has no activity, so the newest credited run stops at Saturday.
        assertEquals(13, dayStreak(today.toEpochDay(), workouts, domainGoals))
        assertEquals(13, longestDayStreak(today.toEpochDay(), workouts, domainGoals))
        assertEquals(13, longestActivityDayStreak(sessions, emptyList(), goals, emptySet(), today, "UTC"))
    }
}
