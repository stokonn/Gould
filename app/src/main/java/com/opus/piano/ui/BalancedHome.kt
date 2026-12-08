package com.opus.piano.ui

import com.opus.piano.appContainer

import com.opus.piano.i18n.L
import com.opus.piano.R
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.opus.piano.data.*
import java.time.*

/**
 * Home answers one question: "What should I practice now?"
 *
 * The hero is the last practised composition and its one-tap practice action. Everything else is
 * deliberately lighter: today's practice, continuity (streaks with explicit units), this week's
 * goal progress and one quiet motivational quote. Week-by-week history belongs to Activity.
 */
@Composable internal fun BalancedHome(
    library: LibraryState,
    name: String,
    startPractice: (Piece) -> Unit,
    history: () -> Unit,
    settings: () -> Unit,
    browseRepertoire: () -> Unit,
    activity: ActivityViewModel,
) {
    val activityState by activity.state.collectAsStateWithLifecycle()
    val app = LocalContext.current.appContainer
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val today by produceState(LocalDate.now(), lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) { value = LocalDate.now(); kotlinx.coroutines.delay(30000) }
        }
    }
    val quote by produceState(QuoteLibrary.forDay(today), today) { value = app.quotes.daily(today) }
    var quoteExpanded by remember { mutableStateOf(false) }
    val fontScale = LocalDensity.current.fontScale
    // The hero is the most recently practised *composition*; free practice has no piece to resume.
    val lastPracticed by remember(library.pieces, library.summary.lastPractice) {
        derivedStateOf {
            val pieces = library.pieces.associateBy { it.id }
            library.summary.lastPractice.entries
                .filter { it.key != null && pieces.containsKey(it.key) }
                .maxByOrNull { it.value }
                ?.let { entry -> pieces[entry.key]?.let { piece -> piece to entry.value } }
        }
    }
    // A catalogue-added piece keeps its identity in the durable link registry instead of the
    // legacy column, so the hero resolves artwork exactly as the Library does. Without this the
    // same saved piece showed its own artwork in Library and a placeholder on Home.
    val heroArtworkId by produceState(lastPracticed?.first?.catalogWorkId, lastPracticed?.first?.id) {
        val piece = lastPracticed?.first
        value = piece?.let { saved ->
            runCatching { app.catalogueRepertoire.catalogueWorkIds(listOf(saved.id))[saved.id] }
                .getOrNull() ?: saved.catalogWorkId
        }
    }
    val snapshot = activityState.snapshot
    val streakDays = snapshot?.dailyStreak ?: 0
    val streakWeeks = snapshot?.currentWeeklyStreak ?: 0
    val currentWeek = activityState.currentWeekSnapshot(today)
    JournalViewport {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(JournalSpace.small)) {
            Box(Modifier.weight(1f)) {
                TourAnchor("home") {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(L.s(when (LocalTime.now().hour) {
                            in 5..11 -> R.string.ui010_morning
                            in 12..17 -> R.string.ui010_afternoon
                            else -> R.string.ui010_evening
                        }), style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(name.takeUnless { it.isBlank() || it == "Musician" } ?: L.s(R.string.ui010_pianist),
                            style = MaterialTheme.typography.headlineLarge, maxLines = 2,
                            overflow = TextOverflow.Ellipsis, modifier = Modifier.semantics { heading() })
                        Text(L.s(R.string.ui010_home_support), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            // Settings stays a first-class affordance on Home, in the established top-right slot.
            IconButton(onClick = settings, modifier = Modifier.semantics {
                contentDescription = L.s(R.string.msg_settings_c7f7)
            }) {
                Icon(Icons.Outlined.Settings, L.s(R.string.msg_settings_c7f7),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        JournalHeroCard {
            Text(L.s(R.string.home_continue_eyebrow), style = MaterialTheme.typography.labelSmall,
                color = LocalJournalSemantics.current.action)
            val piece = lastPracticed
            if (piece != null) {
                Row(verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    CompositionArtwork(heroArtworkId, null,
                        Modifier.size(width = 64.dp, height = 78.dp), fallbackToComposer = false,
                        description = piece.first.title)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(piece.first.title, style = MaterialTheme.typography.headlineSmall,
                            maxLines = 3, overflow = TextOverflow.Ellipsis)
                        if (piece.first.composer.isNotBlank()) Text(piece.first.composer,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2,
                            overflow = TextOverflow.Ellipsis)
                        val total = library.summary.practiceTotals[piece.first.id] ?: 0L
                        val day = Instant.ofEpochMilli(piece.second).atZone(ZoneId.systemDefault()).toLocalDate()
                        Text(L.s(R.string.home_last_practiced, formatDate(day), localizedPracticeTime(total)),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2,
                            overflow = TextOverflow.Ellipsis)
                    }
                }
                JournalPrimaryButton(onClick = { startPractice(piece.first) }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Outlined.PlayArrow, null)
                    Spacer(Modifier.width(6.dp))
                    Text(L.s(R.string.home_continue_action))
                }
            } else {
                Text(L.s(R.string.home_continue_empty_title), style = MaterialTheme.typography.titleLarge)
                Text(L.s(R.string.home_continue_empty_body), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                JournalPrimaryButton(onClick = browseRepertoire, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Outlined.LibraryMusic, null)
                    Spacer(Modifier.width(6.dp))
                    Text(L.s(R.string.home_browse_repertoire))
                }
            }
        }

        // Today + continuity. A streak number never appears without its unit.
        Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            JournalSubtleCard(Modifier.weight(1f).fillMaxHeight()) {
                Row(verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Outlined.CalendarToday, null, Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.primary)
                    Text(L.s(R.string.today_practice), style = MaterialTheme.typography.bodySmall,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                JournalNumberText(
                    localizedPracticeTime(snapshot?.todayDurationMillis
                        ?: PracticeInsights.metric("today", library.pieces, library.sessions, today, ZoneId.systemDefault())),
                    style = MaterialTheme.typography.headlineSmall, maxLines = 2,
                )
            }
            JournalSubtleCard(Modifier.weight(1f).fillMaxHeight()) {
                Row(verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Outlined.LocalFireDepartment, null, Modifier.size(18.dp),
                        tint = LocalJournalSemantics.current.streak)
                    Text(L.s(R.string.activity_daily_streak), style = MaterialTheme.typography.bodySmall,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                JournalNumberText(L.quantity(R.plurals.days_count, streakDays),
                    style = MaterialTheme.typography.headlineSmall,
                    color = LocalJournalSemantics.current.streak, maxLines = 2)
                // "0 weeks" alone never says what is being counted; keep the unit self-describing.
                Text(L.quantity(R.plurals.activity_week_streak_in_row, streakWeeks),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
        }

        currentWeek?.let { summary ->
            val goal = summary.goal
            val totals = summary.totals
            // Read the nullable goal into a local: a cross-module public property cannot be smart cast.
            val minutesGoal = goal.minutes
            val met = totals.sessions >= goal.sessions && (minutesGoal == null || totals.minutes >= minutesGoal)
            JournalCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(L.s(R.string.activity_sessions_goal), Modifier.weight(1f),
                        style = MaterialTheme.typography.titleSmall)
                    if (met) Text(L.s(R.string.activity_goal_met),
                        style = MaterialTheme.typography.labelSmall,
                        color = LocalJournalSemantics.current.success)
                }
                Text(L.quantityFormat(R.plurals.activity_sessions_progress, goal.sessions,
                        totals.sessions, goal.sessions),
                    style = MaterialTheme.typography.bodyMedium)
                LinearProgressIndicator(
                    progress = { (totals.sessions.toFloat() / goal.sessions).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth(),
                    color = if (met) LocalJournalSemantics.current.success else MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant)
                goal.minutes?.let { target ->
                    Text(L.quantityFormat(R.plurals.activity_minutes_progress, target, totals.minutes, target),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                JournalTextButton(onClick = history, contentPadding = PaddingValues(horizontal = 0.dp)) {
                    Text(L.s(R.string.home_view_activity), style = MaterialTheme.typography.labelMedium)
                    Icon(Icons.Outlined.ChevronRight, null, Modifier.size(16.dp))
                }
            }
        }

        JournalSubtleCard {
            NatureQuoteCard(Modifier.clickable(onClickLabel = L.s(R.string.ui010_read_quote), role = Role.Button) {
                quoteExpanded = true
            }) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Outlined.FormatQuote, null, Modifier.size(20.dp),
                        tint = MaterialTheme.colorScheme.primary)
                    Column(Modifier.semantics(mergeDescendants = true) {
                        contentDescription = L.s(quote.textResource) + " · " + L.s(R.string.quote_attribution)
                    }, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(L.s(quote.textResource), style = MaterialTheme.typography.bodySmall,
                            maxLines = if (fontScale > 1.3f) 6 else 3, overflow = TextOverflow.Ellipsis)
                        Text(L.s(R.string.quote_attribution), style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary, maxLines = 2)
                    }
                }
            }
        }
    }
    if (quoteExpanded) AlertDialog(onDismissRequest = { quoteExpanded = false },
        title = { Text(L.s(R.string.daily_quote)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(L.s(quote.textResource))
                Text(L.s(R.string.quote_attribution), style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { JournalTextButton(onClick = { quoteExpanded = false }) { Text(L.s(R.string.msg_close_bbfa)) } })
}

/** One compact metric used by secondary screens. */
@Composable internal fun MetricTile(value: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        JournalNumberText(value, style = MaterialTheme.typography.headlineSmall)
    }
}

/**
 * Seven-day summary drawn as a piano keyboard: each day is a white key whose filled height is that
 * day's practice time, so the strip reads as music rather than as a generic bar chart. Values,
 * weekday labels and accessibility descriptions are unchanged from the previous chart.
 */
@Composable internal fun WeeklyJournalChart(
    activityDurations: List<Long>?,
    sessions: List<PracticeSession>,
    today: LocalDate,
    history: () -> Unit = {},
) {
    val fontScale = LocalDensity.current.fontScale
    val compactWeekdays = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp < 360 || fontScale > 1.2f
    val zone = ZoneId.systemDefault()
    val days = (6 downTo 0).map { today.minusDays(it.toLong()) }
    val totals = activityDurations ?: days.map { day ->
        sessions.filter { AchievementEngine.valid(it) && AchievementEngine.recordedDay(it, zone) == day }
            .sumOf { it.durationMillis }
    }
    val peak = totals.maxOrNull()?.coerceAtLeast(1L) ?: 1L
    val keyInk = MaterialTheme.colorScheme.primary
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(L.s(R.string.ui010_weekly_activity), Modifier.weight(1f),
                style = MaterialTheme.typography.titleSmall)
            JournalTextButton(onClick = history, contentPadding = PaddingValues(0.dp)) {
                Text(localizedPracticeTime(totals.sum()), style = MaterialTheme.typography.labelSmall)
                Icon(Icons.Outlined.ChevronRight, null, Modifier.size(16.dp))
            }
        }
        // Hoisted out of the Canvas draw lambda, where theme reads are not composable.
        val trackInk = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = .45f)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            days.forEachIndexed { index, day ->
                val label = com.opus.piano.i18n.JournalFormatting.weekday(day, L.locale)
                Column(Modifier.weight(1f).semantics(mergeDescendants = true) {
                    contentDescription = "$label: ${localizedPracticeTime(totals[index])}"
                }, horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.fillMaxWidth().height(64.dp), contentAlignment = Alignment.BottomCenter) {
                        Canvas(Modifier.fillMaxSize()) {
                            val keyWidth = size.width * .86f
                            val left = (size.width - keyWidth) / 2f
                            // White key outline: the day's "key".
                            drawRoundRect(trackInk,
                                topLeft = androidx.compose.ui.geometry.Offset(left, 0f),
                                size = androidx.compose.ui.geometry.Size(keyWidth, size.height),
                                cornerRadius = androidx.compose.ui.geometry.CornerRadius(4.dp.toPx()))
                            if (totals[index] > 0) {
                                val height = maxOf(3.dp.toPx(), size.height * totals[index].toFloat() / peak)
                                drawRoundRect(keyInk,
                                    topLeft = androidx.compose.ui.geometry.Offset(left, size.height - height),
                                    size = androidx.compose.ui.geometry.Size(keyWidth, height),
                                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(4.dp.toPx()))
                            }
                        }
                    }
                    Text(if (compactWeekdays) label.take(2).trimEnd('.', ',') else label,
                        style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false,
                        overflow = TextOverflow.Clip)
                }
            }
        }
    }
}

internal fun metricLabel(id: String) = when (id) {
    "today" -> "Today"; "week" -> "This week"; "month" -> "This month"
    "streak" -> "Current streak"; "sessions" -> "Practice sessions"; else -> "Repertoire pieces"
}
