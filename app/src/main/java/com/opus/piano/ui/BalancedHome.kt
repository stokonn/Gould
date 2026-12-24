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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.opus.piano.data.*
import com.opus.piano.data.catalogue.practiceMovements
import com.opus.piano.preferences.AppearanceRules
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
    browseRepertoire: () -> Unit,
    activity: ActivityViewModel,
    startMovement: (workId: String, workTitle: String, movementId: String, movementTitle: String, composer: String) -> Unit = { _, _, _, _, _ -> },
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
    val catalogues = rememberComposerCatalogues()
    val movementLinks by app.movements.sessionLinks().collectAsStateWithLifecycle(emptyList())
    // One shared history for repertoire pieces and curated movements; free practice has no
    // piece or movement to resume. Missing catalogue references are skipped by the resolver.
    val continueTarget = remember(library.pieces, library.sessions, library.parts, movementLinks, catalogues) {
        PracticeInsights.latestPractice(library.pieces, library.sessions, library.parts, movementLinks) { workId, movementId ->
            catalogues?.movement(workId, movementId) != null
        }
    }
    val pieceTarget = continueTarget as? ContinueTarget.PiecePractice
    val movementTarget = continueTarget as? ContinueTarget.MovementPractice
    val movementWork = movementTarget?.let { target -> catalogues?.work(target.workId) }
    val movement = movementTarget?.let { target -> catalogues?.movement(target.workId, target.movementId) }
    val movementComposer = movementTarget?.let { target -> catalogues?.catalogueOfWork(target.workId)?.composer?.name.orEmpty() }.orEmpty()
    val heroReady = pieceTarget != null || (movementTarget != null && movementWork != null && movement != null)
    // A catalogue-added piece keeps its identity in the durable link registry instead of the
    // legacy column, so the hero resolves artwork exactly as the Library does. Without this the
    // same saved piece showed its own artwork in Library and a placeholder on Home.
    val heroArtworkId by produceState(pieceTarget?.piece?.catalogWorkId, pieceTarget?.piece?.id) {
        val piece = pieceTarget?.piece
        value = piece?.let { saved ->
            runCatching { app.catalogueRepertoire.catalogueWorkIds(listOf(saved.id))[saved.id] }
                .getOrNull() ?: saved.catalogWorkId
        }
    }
    val snapshot = activityState.snapshot
    val streakDays = snapshot?.dailyStreak ?: 0
    val streakWeeks = snapshot?.currentWeeklyStreak ?: 0
    val currentWeek = activityState.currentWeekSnapshot(today)
    val appearance = LocalAppearance.current
    val sections = AppearanceRules.visible(appearance.homeSections, appearance.hiddenHome)
    JournalViewport {
        TourAnchor("home") {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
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

        if (sections.isEmpty()) {
            JournalSubtleCard {
                Text(L.s(R.string.appearance_layout_empty_home), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        sections.forEach { section ->
            when (section) {
                "recent" -> {
                    JournalHeroCard {
                        Text(L.s(R.string.home_continue_eyebrow), style = MaterialTheme.typography.labelSmall,
                            color = LocalJournalSemantics.current.action)
                        val target = continueTarget
                        if (target != null && heroReady) {
                            val title = pieceTarget?.piece?.title ?: movement!!.title
                            val subtitle = pieceTarget?.piece?.composer
                                ?: listOfNotNull(movementWork?.title, movementComposer.takeIf { it.isNotBlank() }).joinToString(" · ")
                            val artworkId = pieceTarget?.let { heroArtworkId } ?: movementWork?.artworkWorkId
                            Row(verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                CompositionArtwork(artworkId, null,
                                    Modifier.size(width = 64.dp, height = 78.dp), fallbackToComposer = false,
                                    description = pieceTarget?.piece?.title ?: movementWork?.title.orEmpty())
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(title, style = MaterialTheme.typography.headlineSmall,
                                        maxLines = 3, overflow = TextOverflow.Ellipsis)
                                    if (subtitle.isNotBlank()) Text(subtitle,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2,
                                        overflow = TextOverflow.Ellipsis)
                                    val total = target.totalMillis
                                    val day = Instant.ofEpochMilli(target.completedAt).atZone(ZoneId.systemDefault()).toLocalDate()
                                    Text(L.s(R.string.home_last_practiced, formatDate(day), localizedPracticeTime(total)),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2,
                                        overflow = TextOverflow.Ellipsis)
                                }
                            }
                            JournalPrimaryButton(onClick = {
                                if (pieceTarget != null) startPractice(pieceTarget.piece)
                                else if (movementTarget != null && movementWork != null && movement != null) {
                                    startMovement(movementWork.id, movementWork.title, movement.id,
                                        movement.title, movementComposer)
                                }
                            }, modifier = Modifier.fillMaxWidth()) {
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
                }
                "statistics" -> {
                    val zone = ZoneId.systemDefault()
                    val weekStart = today.minusDays((today.dayOfWeek.value - 1).toLong())
                    val monthStart = today.withDayOfMonth(1)
                    val metrics = appearance.metrics
                    JournalCard {
                        Text(L.s(R.string.home_momentum_title), style = MaterialTheme.typography.titleMedium)
                        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            metrics.forEachIndexed { index, metricId ->
                                val value = when (metricId) {
                                    "today" -> localizedPracticeTime(PracticeInsights.unifiedPracticeMillis(
                                        library.sessions, activityState.manualEntries, today, zone, today, today))
                                    "week" -> localizedPracticeTime(PracticeInsights.unifiedPracticeMillis(
                                        library.sessions, activityState.manualEntries, today, zone, weekStart, today))
                                    "month" -> localizedPracticeTime(PracticeInsights.unifiedPracticeMillis(
                                        library.sessions, activityState.manualEntries, today, zone, monthStart, today))
                                    "streak" -> L.quantity(R.plurals.days_count,
                                        snapshot?.dailyStreak ?: PracticeInsights.metric("streak", library.pieces, library.sessions, today, zone,
                                            manualEntries = activityState.manualEntries, goals = activityState.goalHistory).toInt())
                                    "sessions" -> L.quantity(R.plurals.sessions_count,
                                        PracticeInsights.metric("sessions", library.pieces, library.sessions, today, zone).toInt())
                                    "pieces" -> L.quantity(R.plurals.pieces_count, library.pieces.size)
                                    else -> ""
                                }
                                val accent = if (metricId == "streak") LocalJournalSemantics.current.streak else MaterialTheme.colorScheme.primary
                                if (index > 0) VerticalDivider(
                                    Modifier.fillMaxHeight().padding(vertical = 4.dp),
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .5f),
                                )
                                Column(
                                    Modifier.weight(1f).semantics(mergeDescendants = true) {},
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Icon(metricIcon(metricId), null, Modifier.size(18.dp), tint = accent)
                                        Text(metricLabel(metricId), style = MaterialTheme.typography.bodySmall,
                                            maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    }
                                    JournalNumberText(value,
                                        style = MaterialTheme.typography.headlineSmall,
                                        color = if (metricId == "streak") LocalJournalSemantics.current.streak else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 2)
                                    // "0 weeks" alone never says what is being counted; keep the unit self-describing.
                                    if (metricId == "streak") Text(L.quantity(R.plurals.activity_week_streak_in_row, streakWeeks),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
        }

        if (sections.isNotEmpty()) {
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
                    trackColor = LocalJournalSemantics.current.controlTrack)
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

private fun metricIcon(id: String): ImageVector = when (id) {
    "today" -> Icons.Outlined.CalendarToday
    "week" -> Icons.Outlined.DateRange
    "month" -> Icons.Outlined.CalendarMonth
    "streak" -> Icons.Outlined.LocalFireDepartment
    "sessions" -> Icons.Outlined.Timer
    "pieces" -> Icons.Outlined.LibraryMusic
    else -> Icons.Outlined.Insights
}
