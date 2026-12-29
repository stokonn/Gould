package com.opus.piano.ui

import com.opus.piano.appContainer

import com.opus.piano.i18n.L
import com.opus.piano.R
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.opus.piano.data.catalogue.practiceMovements
import com.opus.piano.data.catalogue.resolve
import com.opus.piano.preferences.AppearanceRules
import com.opus.piano.preferences.CardLayout
import java.time.*

/**
 * Home answers one question: "What should I practice now?" It is a real responsive collage of
 * removable content cards. The same composable renders the production screen and the customization
 * preview; [previewMode] disables inner actions and dialogs.
 */
@Composable internal fun BalancedHome(
    library: LibraryState,
    name: String,
    startPractice: (Piece) -> Unit,
    history: () -> Unit,
    browseRepertoire: () -> Unit,
    activity: ActivityViewModel,
    startMovement: (workId: String, workTitle: String, movementId: String, movementTitle: String, composer: String) -> Unit = { _, _, _, _, _ -> },
    layoutOverride: List<CardLayout>? = null,
    previewMode: Boolean = false,
) {
    val activityState by activity.state.collectAsStateWithLifecycle()
    val activitySnapshot = activityState.snapshot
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
    val movementComposerId = movementTarget?.let { target -> catalogues?.catalogueOfWork(target.workId)?.composer?.id }
    val heroReady = pieceTarget != null || (movementTarget != null && movementWork != null && movement != null)
    val heroArtworkId by produceState(pieceTarget?.piece?.catalogWorkId, pieceTarget?.piece?.id) {
        val piece = pieceTarget?.piece
        value = piece?.let { saved ->
            runCatching { app.catalogueRepertoire.catalogueWorkIds(listOf(saved.id))[saved.id] }
                .getOrNull() ?: saved.catalogWorkId
        }
    }
    val heroWork = remember(pieceTarget?.piece?.id, pieceTarget?.piece?.catalogWorkId, heroArtworkId, catalogues) {
        val piece = pieceTarget?.piece ?: return@remember null
        catalogues?.resolve(piece, heroArtworkId)
    }
    val heroComposerId = pieceTarget?.let { heroWork?.let { w -> catalogues?.catalogueOfWork(w.id)?.composer?.id } } ?: movementComposerId
    val currentWeek = activityState.currentWeekSnapshot(today)
    val appearance = LocalAppearance.current
    val layout = layoutOverride ?: AppearanceRules.homeLayout(appearance)
    val statisticIds = AppearanceRules.homeStatistics(appearance)
    JournalViewport {
        TourAnchor("home") {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (layout.isEmpty()) {
                    JournalSubtleCard {
                        Text(L.s(R.string.appearance_layout_empty_home), style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                CollageLayout(layout) { card, cardModifier ->
                    Box(cardModifier) {
                        when (card.id) {
                            "greeting" -> {
                                Column(Modifier.fillMaxWidth().padding(horizontal = 2.dp, vertical = 2.dp)) {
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
                                            CompositionArtwork(artworkId, heroComposerId,
                                                Modifier.size(width = 64.dp, height = 78.dp), fallbackToComposer = true,
                                                description = pieceTarget?.piece?.title ?: movementWork?.title.orEmpty(), maxSidePx = 192)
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
                                        JournalPrimaryButton(
                                            onClick = {
                                                if (previewMode) return@JournalPrimaryButton
                                                if (pieceTarget != null) startPractice(pieceTarget.piece)
                                                else if (movementTarget != null && movementWork != null && movement != null) {
                                                    startMovement(movementWork.id, movementWork.title, movement.id,
                                                        movement.title, movementComposer)
                                                }
                                            },
                                            enabled = !previewMode,
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Icon(Icons.Outlined.PlayArrow, null)
                                            Spacer(Modifier.width(6.dp))
                                            Text(L.s(R.string.home_continue_action))
                                        }
                                    } else {
                                        Text(L.s(R.string.home_continue_empty_title), style = MaterialTheme.typography.titleLarge)
                                        Text(L.s(R.string.home_continue_empty_body), style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        JournalPrimaryButton(onClick = browseRepertoire, enabled = !previewMode, modifier = Modifier.fillMaxWidth()) {
                                            Icon(Icons.Outlined.LibraryMusic, null)
                                            Spacer(Modifier.width(6.dp))
                                            Text(L.s(R.string.home_browse_repertoire))
                                        }
                                    }
                                }
                            }
                            "statistics" -> {
                                JournalCard {
                                    Text(L.s(R.string.home_momentum_title), style = MaterialTheme.typography.titleMedium)
                                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                        statisticIds.forEachIndexed { index, id ->
                                            val accent = if (id == "daily_streak" || id == "weekly_streak") LocalJournalSemantics.current.streak else MaterialTheme.colorScheme.primary
                                            if (index > 0) VerticalDivider(
                                                Modifier.fillMaxHeight().padding(vertical = 4.dp),
                                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .5f),
                                            )
                                            Column(
                                                Modifier.weight(1f).semantics(mergeDescendants = true) {},
                                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                            ) {
                                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    Icon(metricIcon(id), null, Modifier.size(18.dp), tint = accent)
                                                    Text(PracticeStatistics.label(id), style = MaterialTheme.typography.bodySmall,
                                                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                                                }
                                                JournalNumberText(
                                                    PracticeStatistics.displayValue(id, library, activityState, today),
                                                    style = MaterialTheme.typography.headlineSmall,
                                                    color = if (id == "daily_streak" || id == "weekly_streak") LocalJournalSemantics.current.streak else MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 2,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            "weekly_goal" -> {
                                currentWeek?.let { summary ->
                                    val goal = summary.goal
                                    val totals = summary.totals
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
                                        JournalTextButton(onClick = history, enabled = !previewMode, contentPadding = PaddingValues(horizontal = 0.dp)) {
                                            Text(L.s(R.string.home_view_activity), style = MaterialTheme.typography.labelMedium)
                                            Icon(Icons.Outlined.ChevronRight, null, Modifier.size(16.dp))
                                        }
                                    }
                                }
                            }
                            "quote" -> {
                                JournalSubtleCard {
                                    NatureQuoteCard(
                                        if (previewMode) Modifier else Modifier.clickable(onClickLabel = L.s(R.string.ui010_read_quote), role = Role.Button) {
                                            quoteExpanded = true
                                        },
                                    ) {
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
                    }
                }
            }
        }
    }
    if (quoteExpanded && !previewMode) AlertDialog(onDismissRequest = { quoteExpanded = false },
        title = { Text(L.s(R.string.daily_quote)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(L.s(quote.textResource))
                Text(L.s(R.string.quote_attribution), style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { JournalTextButton(onClick = { quoteExpanded = false }) { Text(L.s(R.string.msg_close_bbfa)) } })
}

private fun metricIcon(id: String): androidx.compose.ui.graphics.vector.ImageVector = when (id) {
    "practice_today" -> Icons.Outlined.CalendarToday
    "practice_this_week" -> Icons.Outlined.DateRange
    "practice_this_month" -> Icons.Outlined.CalendarMonth
    "weekly_streak", "daily_streak" -> Icons.Outlined.LocalFireDepartment
    "practice_sessions" -> Icons.Outlined.Timer
    "repertoire_pieces" -> Icons.Outlined.LibraryMusic
    else -> Icons.Outlined.Insights
}
