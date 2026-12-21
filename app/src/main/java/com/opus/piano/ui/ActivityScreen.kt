package com.opus.piano.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.opus.piano.R
import com.opus.piano.appContainer
import com.opus.piano.activity.domain.DayActivity
import com.opus.piano.activity.domain.DayKind
import com.opus.piano.activity.domain.ActivityCosmetic
import com.opus.piano.activity.domain.ActivityCosmetics
import com.opus.piano.activity.domain.CosmeticCategory
import com.opus.piano.activity.domain.CosmeticRarity
import com.opus.piano.activity.domain.activityBoard
import com.opus.piano.activity.domain.goalMet
import com.opus.piano.activity.domain.manualActivityDates
import com.opus.piano.data.*
import com.opus.piano.i18n.L
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import java.util.Locale


@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun ActivityScreen(model: ActivityViewModel, customize: () -> Unit) {
    val state by model.state.collectAsStateWithLifecycle()
    val today by produceState(LocalDate.now(java.time.ZoneId.systemDefault())) {
        while (true) { value = LocalDate.now(java.time.ZoneId.systemDefault()); kotlinx.coroutines.delay(30_000) }
    }
    // The rendered week only advances when refresh() succeeds, so re-check it as soon as the
    // calendar day changes instead of trusting the background date watcher alone (Issue #55).
    LaunchedEffect(today) { model.revalidate(today) }
    var selectedDay by remember { mutableStateOf<DayActivity?>(null) }
    var selectedStat by remember { mutableIntStateOf(-1) }
    var addEditor by remember { mutableStateOf(false) }
    var deleteEntry by remember { mutableStateOf<ManualActivityEntry?>(null) }
    var editEntry by remember { mutableStateOf<ManualActivityEntry?>(null) }
    var goalEditor by remember { mutableStateOf(false) }
    var rewardToClaim by remember { mutableStateOf<ActivityRewardGrant?>(null) }
    var showAllManual by remember { mutableStateOf(false) }
    val app = LocalContext.current.appContainer
    val sessions by app.database.dao().observeSessions().collectAsStateWithLifecycle(initialValue = emptyList())
    val unifiedHistory = remember(sessions, state.manualEntries, today) {
        unifiedActivityHistory(sessions, state.manualEntries, today, java.time.ZoneId.systemDefault())
    }

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
      Column(Modifier.fillMaxHeight().widthIn(max = 720.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        TourAnchor("activity") { EditorialHeader(L.s(R.string.activity_title), actions = {
            IconButton(onClick = { goalEditor = true }, enabled = state.currentWeekSnapshot(today) != null, modifier = Modifier.testTag("activity-edit-goal-header")) {
                Icon(Icons.Outlined.Edit, L.s(R.string.activity_edit_goal))
            }
        }) }
        Text(L.s(R.string.activity_subtitle), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        state.error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }

        val rewardUiState = state.cosmeticRewardState(today)
        // Only the actual current week may be rendered. A snapshot left over from a finished week
        // (or a refresh that has not landed yet) is not a "this week" summary.
        val summary = state.currentWeekSnapshot(today)
        if (summary == null && state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        // This section is driven independently from the summary snapshot so a
        // persisted pending reward cannot be hidden while summary loading fails.
        if (summary != null || rewardUiState is WeeklyCosmeticRewardState.Claim || rewardUiState is WeeklyCosmeticRewardState.Claimed) {
            Panel(Modifier.testTag("activity-weekly-goal-section")) {
                Text(L.s(R.string.activity_sessions_goal), style = MaterialTheme.typography.titleLarge)
                summary?.let { summary ->
                    val minutesTarget = summary.goal.minutes
                    val remainingSessions = (summary.goal.sessions - summary.totals.sessions).coerceAtLeast(0)
                    val remainingMinutes = minutesTarget?.let { (it - summary.totals.minutes).coerceAtLeast(0) }
                    val met = goalMet(summary.totals, summary.goal)
                    // One authoritative explanation of what "complete" means, matching goalMet().
                    Text(L.s(if (minutesTarget == null) R.string.activity_goal_rule_sessions else R.string.activity_goal_rule_both),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(L.quantityFormat(R.plurals.activity_sessions_progress, summary.goal.sessions, summary.totals.sessions, summary.goal.sessions), style = MaterialTheme.typography.titleMedium)
                    LinearProgressIndicator(progress = { (summary.totals.sessions.toFloat() / summary.goal.sessions).coerceIn(0f, 1f) }, Modifier.fillMaxWidth(),
                        color = if (met) LocalJournalSemantics.current.success else MaterialTheme.colorScheme.primary,
                        trackColor = LocalJournalSemantics.current.controlTrack)
                    Text(if (minutesTarget == null) L.quantity(R.plurals.minutes_count, summary.totals.minutes) else L.quantityFormat(R.plurals.activity_minutes_progress, minutesTarget, summary.totals.minutes, minutesTarget), style = MaterialTheme.typography.titleMedium)
                    minutesTarget?.let { target -> LinearProgressIndicator(progress = { (summary.totals.minutes.toFloat() / target).coerceIn(0f, 1f) }, Modifier.fillMaxWidth(),
                        color = if (met) LocalJournalSemantics.current.success else MaterialTheme.colorScheme.secondary,
                        trackColor = LocalJournalSemantics.current.controlTrack) }
                    if (met) Text(L.s(R.string.activity_goal_met), style = MaterialTheme.typography.labelMedium, color = LocalJournalSemantics.current.success)
                    else {
                        if (remainingSessions > 0) Text(L.quantity(R.plurals.activity_goal_waiting, remainingSessions),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (remainingMinutes != null && remainingMinutes > 0) Text(L.quantity(R.plurals.activity_minutes_waiting, remainingMinutes),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                when (val reward = rewardUiState) {
                    WeeklyCosmeticRewardState.Loading -> Unit
                    WeeklyCosmeticRewardState.Locked -> Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        // Name the actual next reward so a locked week is never an anonymous lock icon.
                        val upcoming = state.upcomingReward
                        if (upcoming != null) CosmeticPreview(upcoming, Modifier.size(44.dp))
                        else Icon(Icons.Outlined.Lock, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(32.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(L.s(R.string.activity_reward_locked), style = MaterialTheme.typography.titleSmall)
                            if (upcoming != null) Text(cosmeticName(upcoming), style = MaterialTheme.typography.bodyMedium)
                            Text(L.s(R.string.activity_reward_locked_description), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (upcoming != null) Text(rarityLabel(upcoming.rarity), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                    is WeeklyCosmeticRewardState.Claim -> Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(L.s(R.string.activity_reward_available), style = MaterialTheme.typography.titleSmall, color = LocalJournalSemantics.current.action)
                            Text(L.s(R.string.activity_reward_week, formatDate(LocalDate.parse(reward.reward.weekMonday))), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            reward.reward.cosmeticId?.let(ActivityCosmetics.byId::get)?.let { cosmetic ->
                                Text(cosmeticName(cosmetic), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        JournalPrimaryButton(onClick = { rewardToClaim = reward.reward }) {
                            Icon(Icons.Outlined.CardGiftcard, null)
                            Spacer(Modifier.width(6.dp))
                            Text(L.s(R.string.activity_claim_reward))
                        }
                    }
                    is WeeklyCosmeticRewardState.Claimed -> Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(Icons.Outlined.CheckCircle, null, tint = LocalJournalSemantics.current.success, modifier = Modifier.size(32.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(L.s(R.string.activity_reward_claimed), style = MaterialTheme.typography.titleSmall, color = LocalJournalSemantics.current.success)
                            reward.reward.cosmeticId?.let(ActivityCosmetics.byId::get)?.let { Text(cosmeticName(it), style = MaterialTheme.typography.bodySmall) }
                            Text(L.s(R.string.activity_reward_week, formatDate(LocalDate.parse(reward.reward.weekMonday))), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }

        summary?.let { summary ->
            Panel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(L.s(R.string.activity_week_overview), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    Text(L.s(R.string.activity_freezes, summary.freezes.balance), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                }
                // State the exact week this card shows, so a stale week can never be mistaken
                // for the current one.
                Text(L.s(R.string.activity_week_of, formatDate(LocalDate.ofEpochDay(summary.week.monday))),
                    Modifier.testTag("activity-current-week-label"),
                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (summary.week.beta) Text(L.s(R.string.activity_beta_week), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                WeekOverview(summary)
                Text(L.s(R.string.activity_freezes_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                // Day states belong to the current-week strip; the year heatmap now encodes minutes.
                FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    ActivityLegend(DayKind.TRAINING, L.s(R.string.activity_training))
                    ActivityLegend(DayKind.DAY_OFF, L.s(R.string.activity_day_off))
                    ActivityLegend(DayKind.MISS, L.s(R.string.activity_miss))
                }
            }

            Panel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { model.selectYear(state.year - 1) }, enabled = state.year > 1) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, L.s(R.string.activity_previous_year)) }
                    Text(state.year.toString(), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    IconButton(onClick = { model.selectYear(state.year + 1) }, enabled = state.year < today.year) { Icon(Icons.Outlined.ChevronRight, L.s(R.string.activity_next_year)) }
                }
                val heatmapAccent = state.loadout.firstOrNull { it.category == "HEATMAP" }?.cosmeticId?.let(ActivityCosmetics.byId::get)?.let { Color(it.color.toInt()) }
                YearHeatmap(state.year, state.yearDays, today, heatmapAccent) { selectedDay = it }
                Text(L.s(R.string.activity_heatmap_subtitle), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    IntensityLegend(com.opus.piano.activity.domain.Intensity.NONE, L.s(R.string.activity_intensity_none), heatmapAccent)
                    IntensityLegend(com.opus.piano.activity.domain.Intensity.LOW, L.s(R.string.activity_intensity_low), heatmapAccent)
                    IntensityLegend(com.opus.piano.activity.domain.Intensity.MEDIUM, L.s(R.string.activity_intensity_medium), heatmapAccent)
                    IntensityLegend(com.opus.piano.activity.domain.Intensity.HIGH, L.s(R.string.activity_intensity_high), heatmapAccent)
                    // The same grid also encodes rest and missed days, so both meanings are named.
                    ActivityLegend(DayKind.DAY_OFF, L.s(R.string.activity_day_off))
                    ActivityLegend(DayKind.MISS, L.s(R.string.activity_miss))
                }
            }

            Text(L.s(R.string.activity_statistics), style = MaterialTheme.typography.titleLarge)
            val metrics = activityMetricRows(summary)
            TourAnchor("streaks") { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                metrics.chunked(2).forEachIndexed { rowIndex, row ->
                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEachIndexed { columnIndex, (label, value) ->
                            val index = rowIndex * 2 + columnIndex
                            JournalCardSurface(onClick = { selectedStat = index }, modifier = Modifier.weight(1f).fillMaxHeight().heightIn(min = 88.dp)) {
                                Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.Center) {
                                    Text(value, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold))
                                    Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            } }

            BoxWithConstraints(Modifier.fillMaxWidth()) {
                if (maxWidth < 420.dp) {
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(L.s(R.string.activity_add_manual), style = MaterialTheme.typography.titleLarge)
                        JournalPrimaryButton(onClick = { addEditor = true }, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Outlined.Add, null)
                            Spacer(Modifier.width(8.dp))
                            Text(L.s(R.string.activity_add))
                        }
                    }
                } else {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Text(L.s(R.string.activity_add_manual), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                        JournalPrimaryButton(onClick = { addEditor = true }) {
                            Icon(Icons.Outlined.Add, null)
                            Spacer(Modifier.width(8.dp))
                            Text(L.s(R.string.activity_add))
                        }
                    }
                }
            }
            if (unifiedHistory.isEmpty()) Text(L.s(R.string.activity_no_manual_entries), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            unifiedHistory.take(if (showAllManual) unifiedHistory.size else 12).forEach { historyEntry ->
                when (historyEntry) {
                    is PracticeHistoryEntry -> SessionRow(historyEntry.session)
                    is ManualHistoryEntry -> {
                        val entry = historyEntry.entry
                        JournalCardSurface {
                            Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Outlined.EditNote, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(end = 8.dp))
                                Column(Modifier.weight(1f).padding(vertical = 10.dp)) {
                                    Text(formatDate(LocalDate.parse(entry.activityDay)), style = MaterialTheme.typography.titleSmall)
                                    Text(L.quantity(R.plurals.minutes_count, entry.durationMillis / 60_000L), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                IconButton(onClick = { editEntry = entry }) { Icon(Icons.Outlined.Edit, L.s(R.string.activity_edit)) }
                                IconButton(onClick = { deleteEntry = entry }) { Icon(Icons.Outlined.DeleteOutline, L.s(R.string.activity_delete)) }
                            }
                        }
                    }
                }
            }
            if (unifiedHistory.size > 12) TextButton(onClick = { showAllManual = !showAllManual }) {
                Text(L.s(if (showAllManual) R.string.activity_show_recent else R.string.activity_show_all))
            }

        } ?: if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth()) else JournalSecondaryButton(onClick = model::refresh) { Text(L.s(R.string.activity_title)) }
        Spacer(Modifier.height(8.dp))
      }
    }

    selectedDay?.let { day ->
        val date = LocalDate.ofEpochDay(day.epochDay)
        AlertDialog(onDismissRequest = { selectedDay = null }, title = { Text(L.s(R.string.activity_day_details)) },
            text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(formatDate(date), style = MaterialTheme.typography.titleMedium)
                Text(L.quantity(R.plurals.activity_workout_count, day.workouts))
                Text(L.quantity(R.plurals.minutes_count, day.minutes))
            } },
            confirmButton = { JournalTextButton(onClick = { selectedDay = null }) { Text(L.s(R.string.activity_cancel)) } })
    }
    if (selectedStat >= 0) {
        // Same stale-week guard as the visible cards: never open a finished week's detail.
        val summary = state.currentWeekSnapshot(today)
        if (summary != null) {
            val detail = activityMetricRows(summary)[selectedStat]
            AlertDialog(onDismissRequest = { selectedStat = -1 }, title = { Text(detail.first) }, text = { Text(detail.second, style = MaterialTheme.typography.headlineMedium) },
                confirmButton = { JournalTextButton(onClick = { selectedStat = -1 }) { Text(L.s(R.string.activity_cancel)) } })
        }
    }
    if (addEditor) ManualActivityDialog(today, state.error, onDismiss = { addEditor = false; model.clearError() }, onAdd = { date, minutes -> model.addManual(date, minutes); addEditor = false })
    val currentWeek = state.currentWeekSnapshot(today)
    if (goalEditor && currentWeek != null) GoalEditor(currentWeek, state.goalHistory, model) { goalEditor = false }
    deleteEntry?.let { entry ->
        AlertDialog(onDismissRequest = { deleteEntry = null }, title = { Text(L.s(R.string.activity_delete_title)) }, text = { Text(L.s(R.string.activity_delete_message)) },
            confirmButton = { JournalPrimaryButton(onClick = { model.deleteManual(entry.id); deleteEntry = null }) { Text(L.s(R.string.activity_delete)) } },
            dismissButton = { JournalTextButton(onClick = { deleteEntry = null }) { Text(L.s(R.string.activity_cancel)) } })
    }
    editEntry?.let { entry ->
        ManualActivityEditDialog(entry, today, state.error, onDismiss = { editEntry = null; model.clearError() }, onSave = { date, minutes -> model.updateManual(entry.id, date, minutes); editEntry = null })
    }
    rewardToClaim?.let { reward ->
        RewardClaimDialog(
            reward = reward,
            claim = { model.claimReward(reward.weekMonday) },
            onDismiss = { rewardToClaim = null },
            onCollection = { rewardToClaim = null; customize() },
        )
    }
}

private object NumberFormatActivity {
    fun format(value: Long) = java.text.NumberFormat.getIntegerInstance(L.locale).format(value)
}

internal fun formatDate(date: LocalDate) = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(L.locale).format(date)

/** Single source of the five Activity statistic rows shared by the cards and the detail dialog. */
private fun activityMetricRows(summary: ActivitySnapshot): List<Pair<String, String>> = listOf(
    L.s(R.string.activity_total_workouts) to NumberFormatActivity.format(summary.allTimeWorkouts.toLong()),
    L.s(R.string.activity_total_minutes) to NumberFormatActivity.format(summary.allTimeMinutes),
    L.s(R.string.activity_current_streak) to L.quantity(R.plurals.activity_week_streak, summary.currentWeeklyStreak),
    L.s(R.string.activity_longest_streak) to L.quantity(R.plurals.activity_week_streak, summary.longestWeeklyStreak),
    L.s(R.string.activity_daily_streak) to L.quantity(R.plurals.days_count, summary.dailyStreak),
)
