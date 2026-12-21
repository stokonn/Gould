package com.opus.piano.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.opus.piano.R
import com.opus.piano.activity.domain.*
import com.opus.piano.data.ActivitySnapshot
import com.opus.piano.i18n.L
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@Composable internal fun WeekOverview(summary: ActivitySnapshot) {
    val monday = LocalDate.ofEpochDay(summary.week.monday)
    val dayMap = summary.days.associateBy { it.epochDay }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        (0L..6L).forEach { offset ->
            val date = monday.plusDays(offset)
            val day = dayMap[date.toEpochDay()]
            val color = when (day?.kind) {
                DayKind.TRAINING -> LocalJournalSemantics.current.successContainer
                DayKind.DAY_OFF -> LocalJournalSemantics.current.streakContainer
                DayKind.MISS -> LocalJournalSemantics.current.miss
                null -> MaterialTheme.colorScheme.surfaceVariant
            }
            val ink = if (day != null) readableOn(color) else MaterialTheme.colorScheme.onSurfaceVariant
            Column(Modifier.weight(1f).semantics { contentDescription = "${date.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", L.locale))}, ${day?.kind?.let(::kindLabel).orEmpty()}" }, horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.fillMaxWidth().height(36.dp).clip(RoundedCornerShape(8.dp)).background(color), contentAlignment = Alignment.Center) {
                    Text(date.dayOfMonth.toString(), style = MaterialTheme.typography.labelMedium, color = ink)
                }
                Text(date.format(DateTimeFormatter.ofPattern("EEEEE", L.locale)), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/**
 * Year history as a dated minutes-intensity grid.
 *
 * Every in-year cell shows its day-of-month number, so the grid always reads as real dates. The
 * fill carries the authoritative day state: practiced days use minute intensity in the active
 * accent, a real Day Off is amber, a genuinely missed day is red, and future or unclassified
 * dates stay neutral. A cell is never painted red merely because it has no session. Cells are
 * 46 dp inside a 48 dp slot so they stay comfortable to tap without losing the compact grid.
 */
@Composable internal fun YearHeatmap(year: Int, days: List<DayActivity>, today: LocalDate, accent: Color?, onDay: (DayActivity) -> Unit) {
    val board = remember(year, today, days) { activityBoard(year, today.toEpochDay(), days) }
    val peak = remember(days, year) {
        days.filter { LocalDate.ofEpochDay(it.epochDay).year == year }.maxOfOrNull { it.minutes } ?: 0L
    }
    val scroll = rememberScrollState()
    val density = LocalDensity.current
    // Hoisted theme reads: the cell fill and ink are pure functions of these colours.
    val background = MaterialTheme.colorScheme.background
    val surfaceVariant = MaterialTheme.colorScheme.surfaceVariant
    val restColor = LocalJournalSemantics.current.streakContainer
    val missedColor = LocalJournalSemantics.current.miss
    val neutralInk = MaterialTheme.colorScheme.onSurfaceVariant
    val accentBase = accent ?: MaterialTheme.colorScheme.primary
    val slot = 48.dp
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Column(Modifier.width(24.dp).padding(top = 20.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            (0..6).forEach { dayIndex ->
                val labelDate = LocalDate.ofEpochDay(board.first().monday + dayIndex.toLong())
                Text(labelDate.format(DateTimeFormatter.ofPattern("EEEEE", L.locale)),
                    Modifier.height(slot - 2.dp).wrapContentHeight(Alignment.CenterVertically),
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        BoxWithConstraints(Modifier.weight(1f)) {
            LaunchedEffect(year, today, maxWidth, board.size) {
                val visibleWeeks = (maxWidth.value / slot.value).toInt().coerceAtLeast(1)
                val latestWeek = if (year == today.year) {
                    board.indexOfLast { week -> week.cells.any { it.inYear && !it.future } }.coerceAtLeast(0)
                } else 0
                val leadingWeek = (latestWeek - visibleWeeks + 1).coerceAtLeast(0)
                scroll.scrollTo(with(density) { (slot * leadingWeek.toFloat()).roundToPx() })
            }
            Row(Modifier.fillMaxWidth().horizontalScroll(scroll).semantics {
                contentDescription = L.s(R.string.activity_heatmap_accessibility, year)
            }, horizontalArrangement = Arrangement.spacedBy(0.dp)) {
                board.forEach { week ->
                    Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
                        Box(Modifier.height(20.dp).fillMaxWidth(), contentAlignment = Alignment.BottomStart) {
                            week.monthLabel?.let { month ->
                                Text(java.time.Month.of(month).getDisplayName(java.time.format.TextStyle.SHORT, L.locale),
                                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(start = 4.dp))
                            }
                        }
                        week.cells.forEach { cell ->
                            val date = LocalDate.ofEpochDay(cell.epochDay)
                            val activity = cell.activity
                            val state = com.opus.piano.activity.domain.heatmapDayState(cell)
                            val level = activity?.let {
                                com.opus.piano.activity.domain.intensityLevel(it.minutes, peak, it.workouts)
                            }
                            val fill = heatmapCellFill(state, level, accentBase, background, surfaceVariant, restColor, missedColor)
                            val neutral = state == com.opus.piano.activity.domain.HeatmapDayState.EMPTY ||
                                state == com.opus.piano.activity.domain.HeatmapDayState.FUTURE
                            val stateLabel = when (state) {
                                com.opus.piano.activity.domain.HeatmapDayState.PRACTICED ->
                                    "${activity!!.kind.let(::kindLabel)}, ${L.quantity(R.plurals.activity_workout_count, activity.workouts)}, " +
                                        "${L.quantity(R.plurals.minutes_count, activity.minutes)}, ${intensityLabel(level!!)}"
                                com.opus.piano.activity.domain.HeatmapDayState.REST -> activity!!.kind.let(::kindLabel)
                                com.opus.piano.activity.domain.HeatmapDayState.MISSED -> activity!!.kind.let(::kindLabel)
                                com.opus.piano.activity.domain.HeatmapDayState.FUTURE -> L.s(R.string.activity_heatmap_future)
                                com.opus.piano.activity.domain.HeatmapDayState.EMPTY -> L.s(R.string.activity_intensity_none)
                            }
                            val clickable = activity != null && state != com.opus.piano.activity.domain.HeatmapDayState.FUTURE
                            Box(Modifier.size(slot).semantics(mergeDescendants = true) {
                                if (cell.inYear) contentDescription = "${formatDate(date)}, $stateLabel"
                            }.then(if (clickable) Modifier.clickable(role = Role.Button) { onDay(activity!!) } else Modifier),
                                contentAlignment = Alignment.Center) {
                                if (cell.inYear) {
                                    Box(Modifier.size(slot - 4.dp).clip(RoundedCornerShape(6.dp)).background(fill)
                                        .then(if (state == com.opus.piano.activity.domain.HeatmapDayState.PRACTICED && accent != null)
                                            Modifier.border(BorderStroke(1.dp, accent), RoundedCornerShape(6.dp)) else Modifier),
                                        contentAlignment = Alignment.Center) {
                                        Text(heatmapDayNumber(cell.epochDay).toString(),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = heatmapCellInk(fill, neutral, neutralInk), maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable internal fun ActivityLegend(kind: DayKind, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.semantics { contentDescription = label }) {
        Box(Modifier.size(12.dp).clip(RoundedCornerShape(3.dp)).background(activityContainer(kind)))
        Text(label, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable internal fun IntensityLegend(level: com.opus.piano.activity.domain.Intensity, label: String, accent: Color?) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.semantics { contentDescription = label }) {
        Box(Modifier.size(12.dp).clip(RoundedCornerShape(3.dp)).background(intensityColor(level, accent)))
        Text(label, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable private fun intensityColor(level: com.opus.piano.activity.domain.Intensity, accent: Color?): Color {
    val base = accent ?: MaterialTheme.colorScheme.primary
    return intensityFill(level, base, MaterialTheme.colorScheme.background)
}

private fun intensityLabel(level: com.opus.piano.activity.domain.Intensity): String = L.s(when (level) {
    com.opus.piano.activity.domain.Intensity.NONE -> R.string.activity_intensity_none
    com.opus.piano.activity.domain.Intensity.LOW -> R.string.activity_intensity_low
    com.opus.piano.activity.domain.Intensity.MEDIUM -> R.string.activity_intensity_medium
    com.opus.piano.activity.domain.Intensity.HIGH -> R.string.activity_intensity_high
})

/** Day state as a filled container: green = completed practice, amber = continuity, red = missed. */
@Composable private fun activityContainer(kind: DayKind): Color = when (kind) {
    DayKind.TRAINING -> LocalJournalSemantics.current.successContainer
    DayKind.DAY_OFF -> LocalJournalSemantics.current.streakContainer
    DayKind.MISS -> LocalJournalSemantics.current.miss
}



private fun kindLabel(kind: DayKind) = L.s(when (kind) {
    DayKind.TRAINING -> R.string.activity_training
    DayKind.DAY_OFF -> R.string.activity_day_off
    DayKind.MISS -> R.string.activity_miss
})
