package com.opus.piano

import com.opus.piano.data.*
import com.opus.piano.practice.PracticeState
import com.opus.piano.widgets.*
import org.junit.Assert.*
import org.junit.Test
import java.time.*

class WidgetProjectionTest {
    @Test fun weeklyWidgetChangesCompositionOnlyWhenBothDimensionsHaveRoom() {
        assertEquals(WeeklyWidgetLayout.COMPACT, weeklyWidgetLayout(120f, 220f, 1f))
        assertEquals(WeeklyWidgetLayout.COMPACT, weeklyWidgetLayout(300f, 90f, 1f))
        assertEquals(WeeklyWidgetLayout.COMPACT, weeklyWidgetLayout(300f, 180f, 1.6f))
        assertEquals(WeeklyWidgetLayout.WIDE, weeklyWidgetLayout(300f, 180f, 1f))
        assertEquals(WeeklyWidgetLayout.WIDE, weeklyWidgetLayout(280f, 160f, 1.5f))
    }
    @Test fun widgetChartHeightTracksAvailableSpaceAndFontScaleWithoutStretching() {
        assertEquals(60f, widgetHeatmapHeight(160f, 1f, false), .001f)
        assertEquals(96f, widgetHeatmapHeight(300f, 1f, false), .001f)
        assertEquals(32f, widgetHeatmapHeight(120f, 1f, true), .001f)
        assertEquals(24f, widgetHeatmapHeight(80f, 2f, false), .001f)
        assertTrue(widgetHeatmapLabelsVisible(112f, 48f))
        assertFalse(widgetHeatmapLabelsVisible(95f, 48f))
        assertFalse(widgetHeatmapLabelsVisible(112f, 41f))
        assertEquals("T", widgetDayLabel("Thu", 24f))
        assertEquals("Th", widgetDayLabel("Thu", 30f))
        assertEquals("čt", widgetDayLabel("čt", 30f))
    }
    @Test fun widgetRefreshObservesAllActivityAndCosmeticMutationTables() {
        assertTrue(widgetObservedTables.containsAll(setOf(
            "activity_settings", "activity_weekly_goals", "activity_weeks",
            "manual_activity_entries", "activity_reward_grants", "cosmetic_ownership", "cosmetic_loadout",
            "movement_session_links", "movement_progress",
        )))
    }
    private val prague = ZoneId.of("Europe/Prague")
    private val today = LocalDate.of(2026, 10, 29)
    private fun row(day: String, duration: Long = 60_000, elapsed: Long = 999_999): PracticeSession {
        val instant = LocalDate.parse(day).atTime(12, 0).atZone(prague).toInstant().toEpochMilli()
        return PracticeSession(pieceId = null, pieceTitle = "Actual journal", startedAt = instant - duration,
            completedAt = instant, durationMillis = duration, practiceDay = day, elapsedMillis = elapsed)
    }
    @Test fun calendarWeekIsMondayThroughSundayAndNeverTrailingSevenDays() {
        val rows = listOf(row("2026-10-25"), row("2026-10-26", 10_000), row("2026-11-01", 20_000), row("2026-11-02"))
        val week = widgetWeek(rows, today, prague)
        assertEquals(LocalDate.parse("2026-10-26"), week.monday)
        assertEquals(listOf(10_000L, 0L, 0L, 0L, 0L, 0L, 20_000L), week.credited)
        assertEquals(30_000L, week.total); assertEquals(2, week.sessions); assertEquals(2, week.practicedDays)
    }
    @Test fun totalsUseCreditedSessionRowsRatherThanElapsedOrRecordingTime() {
        val first = row("2026-10-29", 12_000, Long.MAX_VALUE)
        val second = row("2026-10-29", 23_000, 999_999_999)
        assertEquals(35_000L, widgetWeek(listOf(first, second), today, prague).total)
    }
    @Test fun weeklyHeatmapProjectionUsesValidPracticeAndStoredManualActivityDays() {
        val valid = row("2026-10-29", 12_000)
        val invalid = row("2026-10-29", 999)
        val manual = ManualActivityEntry("manual-1", "2026-10-28", prague.id, 90_000, 1)
        val week = widgetWeek(listOf(valid, invalid), today, prague, listOf(manual))
        assertEquals(listOf(0L, 0L, 90_000L, 12_000L, 0L, 0L, 0L), week.credited)
        assertEquals(2, week.sessions)
        assertEquals(102_000L, week.total)
    }
    @Test fun weeklyHeatmapIntensityHasFourOrderedLevelsAndAnInactiveState() {
        assertEquals(0, widgetIntensityBucket(0, 100))
        assertEquals(1, widgetIntensityBucket(1, 100))
        assertEquals(2, widgetIntensityBucket(25, 100))
        assertEquals(3, widgetIntensityBucket(50, 100))
        assertEquals(4, widgetIntensityBucket(75, 100))
        assertEquals(4, widgetIntensityBucket(100, 100))
        assertEquals(0, widgetIntensityBucket(0, 0))
    }
    @Test fun weeklyHeatmapCellsStayBalancedAcrossNarrowWideShortAndTallWidgets() {
        listOf(80f to 20f, 160f to 36f, 320f to 64f, 160f to 240f).forEach { (width, height) ->
            val slot = width / 7f
            val size = widgetHeatmapCellSize(slot, height)
            assertEquals(.12f, (slot - size.width) / slot, .0001f)
            assertTrue(size.height <= slot * 1.15f)
            assertTrue(size.width < slot)
            assertTrue(size.height < height)
        }
    }
    @Test fun yearBoundaryKeepsOneCalendarWeekAcrossBothYears() {
        val week = widgetWeek(listOf(row("2026-12-28"), row("2027-01-01"), row("2027-01-03")), LocalDate.parse("2027-01-01"), prague)
        assertEquals(LocalDate.parse("2026-12-28"), week.monday); assertEquals(180_000L, week.total)
    }
    @Test fun daylightSavingWeekStillHasSevenLocalDates() {
        val day = LocalDate.parse("2026-03-29")
        val week = widgetWeek((0..6).map { row("2026-03-${23 + it}") }, day, prague)
        assertEquals(7, week.credited.size); assertEquals(7, week.practicedDays)
        assertEquals(420_000L, week.total)
        val hours = Duration.between(week.monday.atStartOfDay(prague), week.monday.plusDays(7).atStartOfDay(prague)).toHours()
        assertEquals(167L, hours)
    }
    @Test fun storedPracticeDayIsNotReassignedWhenDeviceZoneChanges() {
        val stored = row("2026-10-26").copy(completedAt = Instant.parse("2026-10-25T23:30:00Z").toEpochMilli())
        val week = widgetWeek(listOf(stored), today, ZoneId.of("America/Los_Angeles"))
        assertEquals(60_000L, week.credited.first())
    }
    @Test fun legacyRowsUseExistingRecordedDayFallbackInCurrentZone() {
        val legacy = row("2026-10-26").copy(practiceDay = null, completedAt = Instant.parse("2026-10-26T00:30:00Z").toEpochMilli())
        assertEquals(60_000L, widgetWeek(listOf(legacy), today, prague).total)
        assertEquals(0L, widgetWeek(listOf(legacy), today, ZoneId.of("America/Los_Angeles")).total)
    }
    @Test fun genuineEmptyWeekHasVerifiedZerosWithoutInventingSessions() {
        val week = widgetWeek(emptyList(), today, prague)
        assertEquals(List(7) { 0L }, week.credited); assertEquals(0, week.sessions)
    }
    @Test(expected = ArithmeticException::class) fun overflowFailsInsteadOfPublishingWrappedTotals() {
        widgetWeek(listOf(row("2026-10-29", Long.MAX_VALUE), row("2026-10-29", 1000)), today, prague)
    }
    @Test(expected = IllegalArgumentException::class) fun corruptNegativeCreditCannotBecomeFreshZero() {
        widgetWeek(listOf(row("2026-10-29", -1)), today, prague)
    }
    @Test fun intelligentContextUsesLiveStateOverObsoleteSnapshotWithoutChangingIt() {
        val live = PracticeState(ready = true, running = true, token = "live",
            parts = listOf(SessionPart(pieceId = 7, title = "Dvořák original title")))
        val obsolete = live.copy(running = false, status = "Review", token = "old")
        assertEquals(WidgetPractice("active", "Dvořák original title", false), widgetPractice(live, obsolete, false))
        assertTrue(live.running); assertEquals("live", live.token)
    }
    @Test fun unreadableRecoveryAndDurableDraftNeverPretendReadyOrAutoResume() {
        assertEquals("recovery", widgetPractice(PracticeState(ready = false), null, true).mode)
        val durable = PracticeState(token = "unfinished", status = "Interrupted", ready = false)
        assertEquals("draft", widgetPractice(null, durable, false).mode)
        assertEquals("review", widgetPractice(null, durable.copy(status = "Review"), false).mode)
        assertEquals("ready", widgetPractice(null, null, false).mode)
        assertFalse(durable.running)
    }
    @Test fun staleChecksCoverAgeFutureClockWeekRolloverAndZoneChange() {
        val now = 1_800_000_000_000L; val monday = widgetMonday(today)
        assertFalse(widgetSnapshotStale(now - 1000, now, monday, today, prague.id, prague))
        assertTrue(widgetSnapshotStale(now - 6 * 3_600_000 - 1, now, monday, today, prague.id, prague))
        assertTrue(widgetSnapshotStale(now + 1, now, monday, today, prague.id, prague))
        assertTrue(widgetSnapshotStale(now, now, monday, today.plusWeeks(1), prague.id, prague))
        assertTrue(widgetSnapshotStale(now, now, monday, today, "UTC", prague))
    }
    @Test fun rolloverUsesLocalCalendarMidnightAcrossBothDstTransitions() {
        val spring = LocalDate.parse("2026-03-29").atStartOfDay(prague)
        val autumn = LocalDate.parse("2026-10-25").atStartOfDay(prague)
        assertEquals(23L, Duration.between(spring, widgetNextMidnight(spring)).toHours())
        assertEquals(25L, Duration.between(autumn, widgetNextMidnight(autumn)).toHours())
    }

    // --- Issue #55: a week generated on Sunday must stop being presented on Monday. ---
    @Test fun weeklySnapshotIsStaleTheMomentEuropePragueCrossesIntoMonday() {
        val sundayNight = LocalDate.parse("2026-11-22").atTime(23, 59).atZone(prague)
        val mondayMorning = LocalDate.parse("2026-11-23").atTime(0, 1).atZone(prague)
        val generated = sundayNight.toInstant().toEpochMilli()
        val now = mondayMorning.toInstant().toEpochMilli()
        val storedMonday = widgetMonday(LocalDate.parse("2026-11-22"))
        assertEquals(LocalDate.parse("2026-11-16"), storedMonday)

        // Fresh two minutes before midnight: still the correct, verified week.
        assertFalse(widgetSnapshotStale(generated, generated, storedMonday, LocalDate.parse("2026-11-22"), prague.id, prague))
        // Two minutes after midnight: same age, but the stored week is no longer this week.
        assertTrue(widgetSnapshotStale(generated, now, storedMonday, LocalDate.parse("2026-11-23"), prague.id, prague))
        // The rollover work must target local midnight, not a fixed delay.
        assertEquals(
            LocalDate.parse("2026-11-23"),
            widgetNextMidnight(sundayNight).toLocalDate(),
        )
    }

    @Test fun weeklyWidgetNeverLabelsAFinishedWeekAsTheCurrentOne() {
        val today = LocalDate.parse("2026-11-29") // Sunday, current week starts 23 November
        assertEquals(LocalDate.parse("2026-11-23"), widgetCurrentMonday(LocalDate.parse("2026-11-23"), today))
        // The reported defect: on 29 November the widget still said "Week of 16 November".
        assertNull(widgetCurrentMonday(LocalDate.parse("2026-11-16"), today))
        assertNull(widgetCurrentMonday(LocalDate.parse("2026-11-30"), today))
    }

    @Test fun annualActivityAggregatesRealPracticeByCalendarDay() {
        val rows = listOf(row("2026-10-25"), row("2026-10-26", 10_000), row("2026-11-01", 20_000), row("2026-11-02"))
        val year = widgetYear(rows, LocalDate.parse("2026-11-15"), prague)
        assertEquals(2026, year.year)
        assertEquals(365, year.days.size)
        assertEquals(60_000L + 10_000L, year.on(LocalDate.parse("2026-10-25")) + year.on(LocalDate.parse("2026-10-26")))
        assertEquals(20_000L, year.on(LocalDate.parse("2026-11-01")))
        assertEquals(4, year.sessions)
        assertEquals(4, year.practicedDays)
    }
    @Test fun annualActivityRespectsLeapYears() {
        val leapToday = LocalDate.parse("2024-02-29")
        val leapYear = widgetYear(emptyList(), leapToday, prague)
        assertEquals(366, leapYear.days.size)
        val normalYear = widgetYear(emptyList(), LocalDate.parse("2025-02-28"), prague)
        assertEquals(365, normalYear.days.size)
    }
    @Test fun annualActivityStaysInsideTheCalendarYearAcrossBoundaries() {
        val rows = listOf(row("2025-12-31"), row("2026-01-01"), row("2026-12-31"), row("2027-01-01"))
        val year = widgetYear(rows, LocalDate.parse("2026-12-31"), prague)
        assertEquals(60_000L, year.on(LocalDate.parse("2026-01-01")))
        assertEquals(60_000L, year.on(LocalDate.parse("2026-12-31")))
        assertEquals(0L, year.on(LocalDate.parse("2025-12-31")))
        assertEquals(0L, year.on(LocalDate.parse("2027-01-01")))
    }
    @Test fun annualActivityIncludesManualEntriesAndIgnoresFutureDays() {
        val manual = ManualActivityEntry("manual-1", "2026-10-28", prague.id, 90_000, 1)
        val future = ManualActivityEntry("manual-2", "2026-12-31", prague.id, 90_000, 2)
        val year = widgetYear(emptyList(), LocalDate.parse("2026-10-29"), prague, listOf(manual, future))
        assertEquals(90_000L, year.on(LocalDate.parse("2026-10-28")))
        assertEquals(0L, year.on(LocalDate.parse("2026-12-31")))
    }
    @Test fun annualCalendarLayoutAdaptsCellSizeAndLabels() {
        val small = annualCalendarLayout(160f, 120f, 1f, widgetYearWeeks(2026))
        val large = annualCalendarLayout(300f, 220f, 1f, widgetYearWeeks(2026))
        assertTrue(large.cellWidth >= small.cellWidth)
        assertTrue(large.cellHeight >= small.cellHeight)
        assertFalse(small.showMonthLabels)
        assertTrue(large.showMonthLabels)
        assertTrue(large.showWeekdayLabels)
        assertTrue(small.cellWidth > 0f && small.cellHeight > 0f)
        // The grid never overflows the available width.
        assertTrue(widgetYearWeeks(2026) * (large.cellWidth + large.gap) - large.gap <= 300f)
    }
    /**
     * Resizing must not stretch calendar cells: every size keeps square cells, fits the available
     * area exactly and never overflows it.
     */
    @Test fun annualCalendarCellsAreSquareAndAlwaysFitTheResizedWidget() {
        val weeks = widgetYearWeeks(2026)
        listOf(
            110f to 70f, 140f to 90f, 180f to 120f, 240f to 140f, 280f to 160f,
            300f to 220f, 360f to 200f, 420f to 260f, 500f to 400f,
        ).forEach { (width, height) ->
            listOf(1f, 1.3f, 2f).forEach { font ->
                val layout = annualCalendarLayout(width, height, font, weeks)
                assertEquals("$width x $height @$font keeps square cells", layout.cellWidth, layout.cellHeight, .0001f)
                assertTrue("used width fits", layout.usedWidth <= width + .001f)
                assertTrue("used height fits", layout.usedHeight <= height + .001f)
                assertTrue("cells stay drawable", layout.cellWidth >= 1f && layout.gap >= 1f)
                assertTrue("no excess tallness", layout.cellHeight <= layout.cellWidth * 1.0001f)
            }
        }
    }

    @Test fun annualCalendarLabelsOnlyAppearWhereTheyRemainLegible() {
        assertFalse(annualCalendarLayout(120f, 80f, 2f, 53).showWeekdayLabels)
        assertFalse(annualCalendarLayout(120f, 80f, 2f, 53).showMonthLabels)
        assertTrue(annualCalendarLayout(280f, 160f, 1f, 53).showMonthLabels)
        assertTrue(annualCalendarLayout(280f, 160f, 1f, 53).showWeekdayLabels)
        // Larger font scale reserves more label space instead of overlapping the grid.
        val normal = annualCalendarLayout(280f, 160f, 1f, 53)
        val scaled = annualCalendarLayout(280f, 160f, 2f, 53)
        assertTrue(scaled.weekdayLabelWidth > normal.weekdayLabelWidth)
        assertTrue(scaled.monthLabelHeight > normal.monthLabelHeight)
    }

    @Test fun annualWidgetNeverShowsAnotherYearsSnapshot() {
        val year = widgetYear(emptyList(), LocalDate.parse("2026-12-31"), prague)
        assertEquals(year, widgetCurrentYear(year, LocalDate.parse("2026-12-31")))
        assertNull(widgetCurrentYear(year, LocalDate.parse("2027-01-01")))
        assertNull(widgetCurrentYear(null, LocalDate.parse("2026-12-31")))
    }

    @Test fun annualCalendarWeeksCoverLeapAndNormalYears() {
        assertEquals(53, widgetYearWeeks(2024))
        assertEquals(53, widgetYearWeeks(2026))
        assertEquals(53, widgetYearWeeks(2025))
    }
    @Test fun practiceJustAfterMidnightBelongsToTheNewEuropePragueWeek() {
        // 00:30 Europe/Prague on Monday is still Sunday 23:30 in UTC.
        val instant = LocalDate.parse("2026-11-23").atTime(0, 30).atZone(prague).toInstant().toEpochMilli()
        assertEquals(
            LocalDate.parse("2026-11-22"),
            Instant.ofEpochMilli(instant).atZone(ZoneId.of("UTC")).toLocalDate(),
        )
        val legacy = PracticeSession(
            pieceId = null, pieceTitle = "Monday boundary", startedAt = instant - 60_000,
            completedAt = instant, durationMillis = 60_000, practiceDay = null, elapsedMillis = 60_000,
        )
        val week = widgetWeek(listOf(legacy), LocalDate.parse("2026-11-23"), prague)
        assertEquals(LocalDate.parse("2026-11-23"), week.monday)
        assertEquals(listOf(60_000L, 0L, 0L, 0L, 0L, 0L, 0L), week.credited)
        // Reading the same instant in UTC would wrongly credit the previous week.
        assertEquals(
            LocalDate.parse("2026-11-16"),
            widgetMonday(Instant.ofEpochMilli(instant).atZone(ZoneId.of("UTC")).toLocalDate()),
        )
    }

    @Test fun todayWidgetUsesOnlyValidCurrentDayPracticeAndManualActivity() {
        val manualToday = ManualActivityEntry("manual-today", today.toString(), prague.id, 30_000, 1)
        val manualYesterday = ManualActivityEntry("manual-yesterday", "2026-10-28", prague.id, 90_000, 2)
        val invalid = row(today.toString(), 999)
        val day = widgetDay(
            listOf(row(today.toString(), 12_000), row("2026-10-28", 44_000), invalid),
            today, prague, listOf(manualToday, manualYesterday),
        )
        assertEquals(today, day.date)
        assertEquals(42_000L, day.durationMillis)
        assertEquals(2, day.sessions)
        assertNull(widgetCurrentDay(day, today.plusDays(1)))
        assertEquals(day, widgetCurrentDay(day, today))
    }

    @Test fun weeklyGoalUsesActiveActivityGoalRulesAndNeverReportsEarlyCompletion() {
        val monday = widgetMonday(today)
        val sessions = listOf(row("2026-10-26", 20 * 60_000L), row("2026-10-27", 11 * 60_000L))
        val week = widgetWeek(sessions, today, prague)
        val goal = widgetGoal(listOf(ActivityWeeklyGoal(monday.toString(), requiredSessions = 2, minutesGoal = 30)), monday, week)
        assertEquals(2, goal.sessionsTarget)
        assertEquals(30, goal.minutesTarget)
        assertEquals(2, goal.sessions)
        assertEquals(31L, goal.minutes)
        assertTrue(goal.met)
        assertEquals(0, goal.remainingSessions)
        assertEquals(0L, goal.remainingMinutes)

        val defaultGoal = widgetGoal(emptyList(), monday, week)
        assertEquals(3, defaultGoal.sessionsTarget)
        assertNull(defaultGoal.minutesTarget)
        assertFalse(defaultGoal.met)
        assertEquals(1, defaultGoal.remainingSessions)
        assertNull(defaultGoal.remainingMinutes)
    }

    @Test fun continueWidgetUsesLatestValidPieceOrCuratedMovementAndRejectsDeadTargets() {
        val pieces = listOf(Piece(7, "Prelude", "Bach"))
        val pieceSession = PracticeSession(id = 1, pieceId = 7, pieceTitle = "Prelude", startedAt = 40_000,
            completedAt = 100_000, durationMillis = 60_000, practiceDay = today.toString())
        val pieceTarget = widgetContinueTarget(pieces, listOf(pieceSession), emptyList())
        assertNotNull(pieceTarget)
        assertEquals("piece", pieceTarget!!.kind)
        assertEquals(7L, pieceTarget.pieceId)
        assertEquals("Prelude", pieceTarget.title)
        assertEquals(PracticeLaunchTarget(pieceId = 7), pieceTarget.toLaunchTarget())

        val movementSession = PracticeSession(id = 2, pieceId = null, pieceTitle = "Menuet", startedAt = 140_000,
            completedAt = 200_000, durationMillis = 60_000, practiceDay = today.toString())
        val links = listOf(MovementSessionLink(sessionId = 2, movementId = "w1-m1", workId = "w1", durationMillis = 60_000))
        val movement = widgetContinueTarget(emptyList(), listOf(movementSession), emptyList(), links) { workId, movementId ->
            if (workId == "w1" && movementId == "w1-m1") WidgetMovementInfo("Menuet", "Suite", "Bach") else null
        }
        assertNotNull(movement)
        assertEquals("movement", movement!!.kind)
        assertEquals("Menuet", movement.title)
        assertEquals("Suite · Bach", movement.subtitle)
        assertEquals(PracticeLaunchTarget(workId = "w1", movementId = "w1-m1"), movement.toLaunchTarget())

        assertNull(widgetContinueTarget(emptyList(), listOf(movementSession), emptyList(), links) { _, _ -> null })
        assertNull(widgetContinueTarget(emptyList(), emptyList(), emptyList()))
    }

    @Test fun widgetLaunchExtrasAcceptOnlyOneWellFormedSavedOrCuratedTarget() {
        assertEquals(PracticeLaunchTarget(pieceId = 7), widgetLaunchTarget(7, null, null))
        assertEquals(PracticeLaunchTarget(pieceId = 7), widgetLaunchTarget(7, "w1", "w1-m1"))
        assertEquals(PracticeLaunchTarget(workId = "w1", movementId = "w1-m1"), widgetLaunchTarget(0, "w1", "w1-m1"))
        assertNull(widgetLaunchTarget(null, "w1", ""))
        assertNull(widgetLaunchTarget(-2, null, null))
        assertNull(widgetLaunchTarget(null, "w".repeat(201), "m1"))
    }
}
