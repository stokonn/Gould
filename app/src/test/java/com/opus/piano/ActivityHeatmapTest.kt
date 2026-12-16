package com.opus.piano

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.opus.piano.activity.domain.ActivityBoardCell
import com.opus.piano.activity.domain.DayActivity
import com.opus.piano.activity.domain.DayKind
import com.opus.piano.activity.domain.HeatmapDayState
import com.opus.piano.activity.domain.Intensity
import com.opus.piano.activity.domain.activityBoard
import com.opus.piano.activity.domain.heatmapDayState
import com.opus.piano.activity.domain.intensityLevel
import com.opus.piano.ui.heatmapCellFill
import com.opus.piano.ui.heatmapDayNumber
import com.opus.piano.ui.intensityFill
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * The heatmap must show the date in every in-year cell and always name the meaning of its colour:
 * practiced days by minute intensity, real Day Offs amber, genuinely missed days red, and future or
 * unclassified days neutral. A missing session alone is never evidence of a missed day.
 */
class ActivityHeatmapTest {
    private val palette = com.opus.piano.ui.themePalette(true, "Olive")
    private val background = palette.background
    private val surfaceVariant = palette.surfaceVariant
    private val accent = palette.primary.primary
    private val rest = Color(0xFF35291A)
    private val missed = Color(0xFFB65C63)

    private fun cell(
        epochDay: Long = LocalDate.of(2026, 2, 3).toEpochDay(),
        inYear: Boolean = true,
        future: Boolean = false,
        activity: DayActivity? = null,
    ) = ActivityBoardCell(epochDay, inYear, future, activity)

    private fun day(kind: DayKind, minutes: Long = 20L, workouts: Int = 1) =
        DayActivity(LocalDate.of(2026, 2, 3).toEpochDay(), workouts, minutes, kind)

    private fun fill(state: HeatmapDayState, level: Intensity? = null) =
        heatmapCellFill(state, level, accent, background, surfaceVariant, rest, missed)

    @Test fun authoritativeDayKindsMapToStates() {
        assertEquals(HeatmapDayState.PRACTICED, heatmapDayState(cell(activity = day(DayKind.TRAINING))))
        assertEquals(HeatmapDayState.REST, heatmapDayState(cell(activity = day(DayKind.DAY_OFF, minutes = 0, workouts = 0))))
        assertEquals(HeatmapDayState.MISSED, heatmapDayState(cell(activity = day(DayKind.MISS, minutes = 0, workouts = 0))))
        assertEquals(HeatmapDayState.EMPTY, heatmapDayState(cell(activity = null)))
        assertEquals(HeatmapDayState.FUTURE, heatmapDayState(cell(future = true)))
        assertEquals(HeatmapDayState.EMPTY, heatmapDayState(cell(inYear = false, activity = day(DayKind.MISS))))
    }

    @Test fun futureAndEmptyDaysAreNeverRedOrAmber() {
        val future = fill(HeatmapDayState.FUTURE)
        val empty = fill(HeatmapDayState.EMPTY)
        listOf(future, empty).forEach { colour ->
            assertNotEquals(missed, colour)
            assertNotEquals(rest, colour)
        }
        // Neutral cells stay close to the page background instead of shouting a status.
        assertTrue(future.luminance() < 0.2f)
        assertTrue(empty.luminance() < 0.2f)
    }

    @Test fun restDayIsAmberAndMissedDayIsRed() {
        assertEquals(rest, fill(HeatmapDayState.REST))
        assertEquals(missed, fill(HeatmapDayState.MISSED))
        // Rest (amber) keeps a visible green component; a missed day is dominated by red.
        assertTrue("amber needs a green component", rest.green > rest.blue)
        assertTrue("red dominates a missed day", missed.red - missed.green > rest.red - rest.green)
        assertNotEquals(fill(HeatmapDayState.REST), fill(HeatmapDayState.MISSED))
    }

    @Test fun practicedIntensityFollowsRecordedMinutes() {
        val low = intensityLevel(minutes = 5, peakMinutes = 60, workouts = 1)
        val medium = intensityLevel(minutes = 30, peakMinutes = 60, workouts = 1)
        val high = intensityLevel(minutes = 60, peakMinutes = 60, workouts = 1)
        assertEquals(Intensity.LOW, low)
        assertEquals(Intensity.MEDIUM, medium)
        assertEquals(Intensity.HIGH, high)

        val lowFill = fill(HeatmapDayState.PRACTICED, low)
        val highFill = fill(HeatmapDayState.PRACTICED, high)
        assertNotEquals(lowFill, highFill)
        // HIGH is closer to the accent than LOW, so more minutes visibly darken the cell.
        assertTrue(distance(highFill, accent) < distance(lowFill, accent))
        assertEquals(intensityFill(Intensity.HIGH, accent, background), highFill)
    }

    @Test fun practicedDayNeverLooksEmptyEvenWithoutWholeMinutes() {
        val zeroMinutePractice = fill(HeatmapDayState.PRACTICED, Intensity.NONE)
        val empty = fill(HeatmapDayState.EMPTY)
        assertNotEquals(empty, zeroMinutePractice)
    }

    @Test fun cellShowsTheActualDayOfMonth() {
        assertEquals(1, heatmapDayNumber(LocalDate.of(2026, 1, 1).toEpochDay()))
        assertEquals(9, heatmapDayNumber(LocalDate.of(2026, 3, 9).toEpochDay()))
        assertEquals(31, heatmapDayNumber(LocalDate.of(2026, 12, 31).toEpochDay()))
        assertEquals(29, heatmapDayNumber(LocalDate.of(2028, 2, 29).toEpochDay()))
    }

    @Test fun boardKeepsPastUnclassifiedDaysNeutralAndFutureDaysFuture() {
        val today = LocalDate.of(2026, 2, 10)
        val activities = listOf(DayActivity(LocalDate.of(2026, 1, 5).toEpochDay(), 1, 40, DayKind.TRAINING))
        val cells = activityBoard(2026, today.toEpochDay(), activities).flatMap { it.cells }

        val pastWithoutActivity = cells.first { it.epochDay == LocalDate.of(2026, 2, 1).toEpochDay() }
        assertEquals("a past day with no session is not automatically missed", HeatmapDayState.EMPTY, heatmapDayState(pastWithoutActivity))
        assertEquals(HeatmapDayState.EMPTY, heatmapDayState(cells.first { !it.inYear }))

        assertEquals(HeatmapDayState.PRACTICED, heatmapDayState(cells.first { it.epochDay == LocalDate.of(2026, 1, 5).toEpochDay() }))
        assertEquals(HeatmapDayState.FUTURE, heatmapDayState(cells.first { it.epochDay == LocalDate.of(2026, 12, 31).toEpochDay() }))
        assertEquals(HeatmapDayState.FUTURE, heatmapDayState(cells.first { it.epochDay == LocalDate.of(2026, 3, 9).toEpochDay() }))
    }

    private fun distance(a: Color, b: Color): Float =
        kotlin.math.abs(a.red - b.red) + kotlin.math.abs(a.green - b.green) + kotlin.math.abs(a.blue - b.blue)
}
