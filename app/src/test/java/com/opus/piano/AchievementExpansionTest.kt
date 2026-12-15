package com.opus.piano

import com.opus.piano.activity.domain.WeeklyGoal
import com.opus.piano.activity.domain.Workout
import com.opus.piano.activity.domain.WorkoutSource
import com.opus.piano.activity.domain.bestRestDaysInSuccessfulWeek
import com.opus.piano.activity.domain.longestReturnPracticeDays
import com.opus.piano.data.*
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

/** Regression coverage for the ten 0.19 expansion achievements and the canonical streak cleanup. */
class AchievementExpansionTest {
    private val utc = ZoneId.of("UTC")
    private val monday = LocalDate.of(2026, 1, 5)

    private fun session(
        id: Long,
        day: LocalDate = monday,
        pieceId: Long? = null,
        workId: String? = null,
        composerId: String? = null,
        duration: Long = 60_000,
    ): PracticeSession {
        val completed = day.atTime(12, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
        return PracticeSession(
            id = id, pieceId = pieceId, pieceTitle = "Fixture", startedAt = completed - duration,
            completedAt = completed, durationMillis = duration, practiceDay = day.toString(),
            practiceZone = "UTC", catalogWorkId = workId, composerId = composerId,
        )
    }

    private fun piece(
        id: Long,
        composer: String,
        workId: String? = null,
        status: LearningStatus = LearningStatus.LEARNING,
    ) = Piece(id = id, title = "Work $id", composer = composer, status = status, catalogWorkId = workId)

    private fun facts(
        pieces: List<Piece> = emptyList(),
        sessions: List<PracticeSession> = emptyList(),
        catalog: CatalogSnapshot = CatalogSnapshot(emptyList(), emptyList()),
        movements: List<MovementProgress> = emptyList(),
        links: List<MovementSessionLink> = emptyList(),
        totals: Map<String, Int> = emptyMap(),
        restDays: Long = 0,
        returnDays: Long = 0,
    ) = AchievementEngine.facts(
        pieces, sessions, catalog, utc,
        movements = movements, movementLinks = links, workMovementTotals = totals,
        restDays = restDays, returnDays = returnDays,
    )

    private fun earned(facts: AchievementFacts) =
        AchievementEngine.newlyEarned(facts, emptyList(), 1_000L).map { it.achievementId }.toSet()

    private fun movement(id: String, work: String, status: LearningStatus) =
        MovementProgress(movementId = id, workId = work, status = status)

    @Test fun firstMovementReadyNeedsOneReadyMovement() {
        assertFalse("first_movement_ready" in earned(facts(movements = listOf(movement("m1", "w1", LearningStatus.POLISHING)))))
        assertTrue("first_movement_ready" in earned(facts(movements = listOf(movement("m1", "w1", LearningStatus.READY)))))
        assertEquals(2L, facts(movements = listOf(
            movement("m1", "w1", LearningStatus.READY),
            movement("m2", "w1", LearningStatus.READY),
        ))[AchievementMetric.MOVEMENTS_READY])
    }

    @Test fun workCompleteRequiresEveryKnownMovementAndAtLeastTwo() {
        val allReady = listOf(movement("m1", "w1", LearningStatus.READY), movement("m2", "w1", LearningStatus.READY))
        val partial = listOf(movement("m1", "w1", LearningStatus.READY), movement("m2", "w1", LearningStatus.POLISHING))
        assertTrue("work_complete" in earned(facts(movements = allReady, totals = mapOf("w1" to 2))))
        assertFalse("Incomplete work" in earned(facts(movements = partial, totals = mapOf("w1" to 2))))
        assertFalse("Unknown totals cannot prove completion" in earned(facts(movements = allReady, totals = emptyMap())))
        assertFalse("Single-movement works are excluded" in earned(facts(movements = allReady, totals = mapOf("w1" to 1))))
        assertFalse("More catalogue movements remain" in earned(facts(movements = allReady, totals = mapOf("w1" to 3))))
    }

    @Test fun workCycleRequiresEveryKnownMovementToBeLinked() {
        fun link(id: String, work: String = "w1") = MovementSessionLink(sessionId = id.hashCode().toLong(), movementId = id, workId = work, durationMillis = 1000)
        assertFalse("work_cycle" in earned(facts(links = listOf(link("m1"), link("m2")), totals = mapOf("w1" to 3))))
        assertTrue("work_cycle" in earned(facts(links = listOf(link("m1"), link("m2"), link("m3")), totals = mapOf("w1" to 3))))
        assertTrue("Repeated movement links count once", "work_cycle" in earned(facts(
            links = listOf(link("m1"), link("m1"), link("m2")), totals = mapOf("w1" to 2),
        )))
        assertFalse("Single-unit works are excluded", "work_cycle" in earned(facts(links = listOf(link("m1")), totals = mapOf("w1" to 1))))
    }

    @Test fun repertoireTrioCountsDistinctResolvedComposers() {
        val works = listOf(
            CatalogWork("w1", ComposerIdentity.CHOPIN, "Chopin work"),
            CatalogWork("w2", ComposerIdentity.BACH, "Bach work"),
        )
        val two = listOf(
            piece(1, "Chopin", "w1"),
            piece(2, "Bach", "w2"),
            piece(3, "Ignored", "w1"),
        )
        assertEquals(2L, facts(pieces = two, catalog = CatalogSnapshot(emptyList(), works))[AchievementMetric.REPERTOIRE_COMPOSERS])
        assertFalse("repertoire_trio" in earned(facts(pieces = two, catalog = CatalogSnapshot(emptyList(), works))))
        val three = two + piece(4, "Claude Debussy")
        val measured = facts(pieces = three, catalog = CatalogSnapshot(emptyList(), works))
        assertEquals(3L, measured[AchievementMetric.REPERTOIRE_COMPOSERS])
        assertTrue("repertoire_trio" in earned(measured))
    }

    @Test fun repertoireGardenerCountsOnlyRealMonthLongReturns() {
        val pieces = (1L..5L).map { piece(it, "Composer") }
        val visits = pieces.flatMap { p ->
            listOf(
                session(id = p.id * 10, day = monday, pieceId = p.id),
                session(id = p.id * 10 + 1, day = monday.plusDays(31), pieceId = p.id),
            )
        }
        assertEquals(5L, facts(pieces = pieces, sessions = visits)[AchievementMetric.REPERTOIRE_REVISITED])
        assertTrue("repertoire_gardener" in earned(facts(pieces = pieces, sessions = visits)))

        val tooSoon = pieces.map { p -> session(id = p.id, day = monday, pieceId = p.id) } +
            pieces.map { p -> session(id = 100 + p.id, day = monday.plusDays(20), pieceId = p.id) }
        assertEquals(0L, facts(pieces = pieces, sessions = tooSoon)[AchievementMetric.REPERTOIRE_REVISITED])
        assertFalse("repertoire_gardener" in earned(facts(pieces = pieces, sessions = tooSoon)))
    }

    @Test fun restWellAndGentleReturnUnlockAtTheirThresholds() {
        assertFalse("rest_well" in earned(facts(restDays = 2)))
        assertTrue("rest_well" in earned(facts(restDays = 3)))
        assertFalse("gentle_return" in earned(facts(returnDays = 2)))
        assertTrue("gentle_return" in earned(facts(returnDays = 3)))
    }

    @Test fun restDaysUseAClosedSuccessfulWeekAndIgnoreBetaWeeks() {
        val workouts = (0L..2L).map { day ->
            Workout(monday.plusDays(day).toEpochDay(), 60_000, "p$day", WorkoutSource.PRACTICE_SESSION)
        }
        val goals = listOf(WeeklyGoal(monday.minusDays(7).toEpochDay(), 3, null))
        // Following Monday: the week is closed and met, so Thursday-Sunday are Day Off days.
        assertEquals(4, bestRestDaysInSuccessfulWeek(monday.plusDays(7).toEpochDay(), workouts, goals))
        assertEquals(0, bestRestDaysInSuccessfulWeek(monday.plusDays(7).toEpochDay(), workouts, goals, setOf(monday.toEpochDay())))
        assertEquals(0, bestRestDaysInSuccessfulWeek(monday.plusDays(2).toEpochDay(), workouts, goals))
    }

    @Test fun returnWindowNeedsARealFortnightGapAndCountsOnlyPracticeDays() {
        fun work(day: Long) = Workout(day, 60_000, "w$day", WorkoutSource.PRACTICE_SESSION)
        val days = listOf(work(monday.toEpochDay()), work(monday.plusDays(20).toEpochDay()),
            work(monday.plusDays(22).toEpochDay()), work(monday.plusDays(24).toEpochDay()))
        assertEquals(3, longestReturnPracticeDays(monday.plusDays(24).toEpochDay(), days))
        val shortGap = listOf(work(monday.toEpochDay()), work(monday.plusDays(13).toEpochDay()),
            work(monday.plusDays(15).toEpochDay()), work(monday.plusDays(17).toEpochDay()))
        assertEquals(0, longestReturnPracticeDays(monday.plusDays(17).toEpochDay(), shortGap))
        val spread = listOf(work(monday.toEpochDay()), work(monday.plusDays(20).toEpochDay()),
            work(monday.plusDays(30).toEpochDay()), work(monday.plusDays(40).toEpochDay()))
        // The 20-day break qualifies; the 14-day window then contains two practice days.
        assertEquals(2, longestReturnPracticeDays(monday.plusDays(40).toEpochDay(), spread))
    }

    @Test fun hundredSessionsIsExactAndCountsValidRowsOnce() {
        val ninetyNine = (1L..99L).map { session(it) }
        assertFalse("hundred_sessions" in earned(facts(sessions = ninetyNine)))
        val hundred = ninetyNine + session(100)
        assertEquals(100L, facts(sessions = hundred)[AchievementMetric.SESSIONS])
        assertTrue("hundred_sessions" in earned(facts(sessions = hundred)))
    }

    @Test fun bachAndChopinPathsCountDistinctPractisedWorksOnly() {
        val bach = (1L..4L).map { session(it, workId = "b$it", composerId = ComposerIdentity.BACH) }
        assertFalse("bach_path" in earned(facts(sessions = bach)))
        val fiveBach = bach + session(5, workId = "b5", composerId = ComposerIdentity.BACH)
        assertEquals(5L, facts(sessions = fiveBach)[AchievementMetric.BACH_PRACTICED])
        assertTrue("bach_path" in earned(facts(sessions = fiveBach)))
        assertEquals("Repeating one work does not add breadth", 5L,
            facts(sessions = fiveBach + session(6, workId = "b1", composerId = ComposerIdentity.BACH))[AchievementMetric.BACH_PRACTICED])

        val chopin = (1L..5L).map { session(100 + it, workId = "c$it", composerId = ComposerIdentity.CHOPIN) }
        assertTrue("chopin_path" in earned(facts(sessions = chopin)))
        assertEquals(0L, facts(sessions = fiveBach)[AchievementMetric.CHOPIN_PRACTICED])
    }

    @Test fun practiceInsightsStreakUsesTheCanonicalDayOffAwareRule() {
        val sessions = (0L..2L).map { session(it + 1, day = monday.plusDays(it)) }
        val goals = listOf(ActivityWeeklyGoal(monday.toString(), 3, null))
        // Sunday after a 3-session week: six credited days (today is not credited without activity).
        val insight = PracticeInsights.metric(
            "streak", emptyList(), sessions, monday.plusDays(6), utc, goals = goals,
        )
        assertEquals(6L, insight)
        assertEquals(6, longestActivityDayStreak(sessions, emptyList(), goals, emptySet(), monday.plusDays(6), "UTC"))
    }
}
