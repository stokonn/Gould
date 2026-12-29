package com.opus.piano.ui

import com.opus.piano.i18n.L
import com.opus.piano.R
import com.opus.piano.preferences.Appearance
import com.opus.piano.preferences.AppearanceRules
import com.opus.piano.preferences.CardHeight
import com.opus.piano.preferences.CardLayout
import com.opus.piano.preferences.CardWidth
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/** Draft for one screen. Only layout and statistics are staged; visual settings stay immediate. */
data class ScreenDraft(val layout: List<CardLayout>, val statistics: List<String>) {
    fun encode(): String = statistics.joinToString(",") + "|" + AppearanceRules.encodeLayout(layout)
    companion object {
        fun decode(raw: String): ScreenDraft? {
            val parts = raw.split('|', limit = 2)
            if (parts.size != 2) return null
            val stats = AppearanceRules.canonicalHomeStatistics(parts[0].split(',').filter { it.isNotBlank() })
            val layout = AppearanceRules.decodeLayout(parts[1]) ?: return null
            return ScreenDraft(layout, stats)
        }
    }
}

internal fun draftFor(appearance: Appearance, profile: Boolean): ScreenDraft =
    if (profile) ScreenDraft(AppearanceRules.profileLayout(appearance), AppearanceRules.profileStatistics(appearance))
    else ScreenDraft(AppearanceRules.homeLayout(appearance), AppearanceRules.homeStatistics(appearance))

internal fun homeCardLabel(id: String): String = when (id) {
    "greeting" -> L.s(R.string.customization_card_greeting)
    "recent" -> L.s(R.string.home_continue_eyebrow)
    "statistics" -> L.s(R.string.label_statistics)
    "weekly_goal" -> L.s(R.string.activity_sessions_goal)
    "quote" -> L.s(R.string.daily_quote)
    else -> L.fixed(id)
}

internal fun profileCardLabel(id: String): String = when (id) {
    "profile_header" -> L.s(R.string.customization_card_profile_header)
    "statistics" -> L.s(R.string.label_statistics)
    "activity" -> L.s(R.string.msg_practice_activity_767e)
    "badges" -> L.s(R.string.msg_badge_showcase_6868)
    "frequent" -> L.s(R.string.msg_most_practiced_1b36)
    "history" -> L.s(R.string.msg_session_history_d7e9)
    "favorites" -> L.s(R.string.ui010_favorite_composers)
    else -> L.fixed(id)
}

private fun widthLabel(width: CardWidth): String = when (width) {
    CardWidth.FULL -> L.s(R.string.customization_width_full)
    CardWidth.TWO_THIRDS -> L.s(R.string.customization_width_two_thirds)
    CardWidth.HALF -> L.s(R.string.customization_width_half)
    CardWidth.THIRD -> L.s(R.string.customization_width_third)
}

private fun heightLabel(height: CardHeight): String = when (height) {
    CardHeight.COMPACT -> L.s(R.string.customization_height_compact)
    CardHeight.REGULAR -> L.s(R.string.customization_height_regular)
    CardHeight.TALL -> L.s(R.string.customization_height_tall)
}

/**
 * The single Home/Profile collage editor. Production screens and this editor share [CollageLayout],
 * [BalancedHome] and [ProfileScreen], so the preview is the real card implementation, not a mock.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CollageEditor(
    profileScreen: Boolean,
    draft: ScreenDraft,
    onDraftChange: (ScreenDraft) -> Unit,
    saved: ScreenDraft,
    preview: @Composable (ScreenDraft) -> Unit,
    extraSettings: @Composable () -> Unit = {},
) {
    val allowed = if (profileScreen) AppearanceRules.profileCardIds else AppearanceRules.homeCardIds
    val defaults = if (profileScreen) AppearanceRules.defaultProfileLayout() else AppearanceRules.defaultHomeLayout()
    val defaultStats = if (profileScreen) AppearanceRules.defaultProfileStatistics else AppearanceRules.defaultHomeStatistics
    val label: (String) -> String = if (profileScreen) ::profileCardLabel else ::homeCardLabel
    val clearance = LocalFloatingNavigationClearance.current
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(JournalSpace.page).padding(bottom = clearance),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        JournalCard {
            CompactSection(L.s(R.string.layout_preview))
            Text(L.s(R.string.customization_preview_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Box(
                Modifier.fillMaxWidth().height(380.dp).clip(RoundedCornerShape(18.dp))
                    .border(BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = .6f)), RoundedCornerShape(18.dp)),
            ) {
                preview(draft)
            }
        }

        JournalCard {
            CompactSection(L.s(if (profileScreen) R.string.layout_profile_metrics_title else R.string.layout_metrics_title))
            Text(L.s(R.string.layout_metrics_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            draft.statistics.forEachIndexed { index, id ->
                StatisticChoice(
                    label = L.s(if (index == 0) R.string.msg_first_statistic_d223 else R.string.msg_second_statistic_6575),
                    selectedId = id,
                    profileScreen = profileScreen,
                    onChoose = { value ->
                        val updated = if (profileScreen) AppearanceRules.replaceProfileMetric(draft.statistics, index, value)
                        else AppearanceRules.replaceMetric(draft.statistics, index, value)
                        onDraftChange(draft.copy(statistics = updated))
                    },
                )
            }
            Text(L.s(R.string.customization_statistics_limit), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        JournalCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    CompactSection(L.s(R.string.customization_cards_title))
                    Text(L.s(R.string.layout_drag_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                JournalTextButton(
                    onClick = { onDraftChange(ScreenDraft(defaults, defaultStats)) },
                    contentPadding = PaddingValues(horizontal = 8.dp),
                ) { Text(L.s(R.string.layout_restore_defaults), style = MaterialTheme.typography.labelMedium) }
            }
            if (draft.layout.isEmpty()) {
                Text(L.s(R.string.layout_no_sections), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            draft.layout.forEachIndexed { index, card ->
                CardEditorRow(
                    card = card,
                    label = label(card.id),
                    canMoveUp = index > 0,
                    canMoveDown = index < draft.layout.lastIndex,
                    onMove = { delta -> onDraftChange(draft.copy(layout = AppearanceRules.moveCard(draft.layout, card.id, delta))) },
                    onWidth = { width ->
                        onDraftChange(draft.copy(layout = draft.layout.map { if (it.id == card.id) it.copy(width = width) else it }))
                    },
                    onHeight = { height ->
                        onDraftChange(draft.copy(layout = draft.layout.map { if (it.id == card.id) it.copy(minHeight = height) else it }))
                    },
                    onRemove = { onDraftChange(draft.copy(layout = draft.layout.filterNot { it.id == card.id })) },
                )
            }
        }

        JournalCard {
            CompactSection(L.s(R.string.customization_available_cards))
            val present = draft.layout.map { it.id }.toSet()
            val absent = allowed.filterNot { it in present }
            if (absent.isEmpty()) {
                Text(L.s(R.string.customization_all_cards_visible), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    absent.forEach { id ->
                        val spec = defaults.firstOrNull { it.id == id } ?: CardLayout(id)
                        JournalSecondaryButton(
                            onClick = {
                                if (draft.layout.none { it.id == id }) onDraftChange(draft.copy(layout = draft.layout + spec))
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        ) {
                            Icon(Icons.Outlined.Add, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(label(id), style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }

        if (draft != saved) {
            Text(L.s(R.string.customization_unsaved_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
        }
        extraSettings()
    }
}

@Composable private fun CardEditorRow(
    card: CardLayout,
    label: String,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMove: (Int) -> Unit,
    onWidth: (CardWidth) -> Unit,
    onHeight: (CardHeight) -> Unit,
    onRemove: () -> Unit,
) {
    val density = LocalDensity.current
    val threshold = with(density) { 56.dp.toPx() }
    var drag by remember(card.id) { mutableFloatStateOf(0f) }
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = .5f)),
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(
                    Modifier.size(48.dp).pointerInput(card.id, canMoveUp, canMoveDown) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = { drag = 0f },
                            onDragEnd = { drag = 0f },
                            onDragCancel = { drag = 0f },
                            onDrag = { change, amount ->
                                change.consume()
                                drag += amount.y
                                if (drag > threshold && canMoveDown) { onMove(1); drag -= threshold }
                                else if (drag < -threshold && canMoveUp) { onMove(-1); drag += threshold }
                            },
                        )
                    },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Outlined.DragHandle, L.s(R.string.layout_drag_handle, label), Modifier.size(24.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(label, style = MaterialTheme.typography.bodyLarge)
                    Text("${widthLabel(card.width)} · ${heightLabel(card.minHeight)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                }
                IconButton(onClick = onRemove) {
                    Icon(Icons.Outlined.RemoveCircleOutline, L.s(R.string.layout_hide_section, label))
                }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                DimensionMenu(label = L.s(R.string.customization_width), value = widthLabel(card.width), values = CardWidth.entries, valueLabel = ::widthLabel, onChoose = onWidth, modifier = Modifier.weight(1f))
                DimensionMenu(label = L.s(R.string.customization_min_height), value = heightLabel(card.minHeight), values = CardHeight.entries, valueLabel = ::heightLabel, onChoose = onHeight, modifier = Modifier.weight(1f))
                IconButton(onClick = { onMove(-1) }, enabled = canMoveUp) { Icon(Icons.Outlined.ArrowUpward, L.s(R.string.layout_move_up, label)) }
                IconButton(onClick = { onMove(1) }, enabled = canMoveDown) { Icon(Icons.Outlined.ArrowDownward, L.s(R.string.layout_move_down, label)) }
            }
        }
    }
}

@Composable private fun <T> DimensionMenu(
    label: String,
    value: String,
    values: List<T>,
    valueLabel: (T) -> String,
    onChoose: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        JournalSecondaryButton(
            onClick = { open = true },
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
        ) {
            Text("$label: $value", Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Icon(Icons.Outlined.ExpandMore, null, Modifier.size(16.dp))
        }
        DropdownMenu(open, { open = false }) {
            values.forEach { option ->
                DropdownMenuItem(text = { Text(valueLabel(option)) }, onClick = { onChoose(option); open = false })
            }
        }
    }
}

@Composable private fun StatisticChoice(
    label: String,
    selectedId: String,
    profileScreen: Boolean,
    onChoose: (String) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        JournalSecondaryButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) {
            Text("$label: ${PracticeStatistics.label(selectedId)}", Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
            Icon(Icons.Outlined.ExpandMore, null)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            AppearanceRules.statistics.forEach { id ->
                DropdownMenuItem(
                    text = { Text(PracticeStatistics.label(id)) },
                    onClick = { onChoose(id); expanded = false },
                    leadingIcon = { if (id == selectedId) Icon(Icons.Outlined.Check, null) else null },
                )
            }
        }
    }
}
