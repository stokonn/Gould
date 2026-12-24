package com.opus.piano.ui

import com.opus.piano.appContainer
import com.opus.piano.i18n.L
import com.opus.piano.R
import com.opus.piano.preferences.Appearance
import com.opus.piano.preferences.AppearanceRules
import com.opus.piano.preferences.AppearanceStore
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.opus.piano.data.StatisticLayout

/** Localized labels for the stable ids stored in Appearance. */
internal fun homeSectionLabel(id: String): String = when (id) {
    "recent" -> L.s(R.string.home_continue_eyebrow)
    "statistics" -> L.s(R.string.label_statistics)
    else -> L.fixed(id)
}
internal fun profileSectionLabel(id: String): String = when (id) {
    "statistics" -> L.s(R.string.label_statistics)
    "activity" -> L.s(R.string.msg_practice_activity_767e)
    "badges" -> L.s(R.string.msg_badge_showcase_6868)
    "frequent" -> L.s(R.string.msg_most_practiced_1b36)
    "history" -> L.s(R.string.msg_session_history_d7e9)
    else -> L.fixed(id)
}
internal fun metricLabel(id: String): String = when (id) {
    "today" -> L.s(R.string.label_today)
    "week" -> L.s(R.string.label_this_week)
    "month" -> L.s(R.string.label_this_month)
    "streak" -> L.s(R.string.activity_daily_streak)
    "sessions" -> L.s(R.string.profile_practice_sessions)
    "pieces" -> L.s(R.string.profile_repertoire_pieces)
    else -> L.fixed(id)
}

/** One editing surface for Home order/visibility, Profile order/visibility and the metric slots. */
@Composable internal fun AppearanceLayoutTab(profile: ProfileViewModel? = null) {
    val appearance = LocalAppearance.current
    val store = LocalContext.current.appContainer.appearance
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(JournalSpace.page).padding(bottom = LocalFloatingNavigationClearance.current),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        HomeLayoutCard(appearance, store)
        ProfileLayoutCard(appearance, store)
        MetricsCard(appearance, store)
        SharedStatisticsCard(profile)
        ProfileMetricsCard(appearance, store)
    }
}

/** Shared profile-statistics base configuration: order plus the optional daily streak. */
@Composable private fun SharedStatisticsCard(profile: ProfileViewModel?) {
    if (profile == null) return
    val settings by profile.settings.collectAsStateWithLifecycle()
    val ids = StatisticLayout.normalize(settings.statistics.split(','))
    JournalCard {
        Text(L.s(R.string.layout_shared_statistics_title), style = MaterialTheme.typography.titleMedium)
        Text(L.s(R.string.layout_shared_statistics_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        ids.forEachIndexed { index, id ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(profileMetricLabel(id), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                if (id == "daily_streak") {
                    IconButton(onClick = { profile.statistics(ids - id) }) {
                        Icon(Icons.Outlined.Close, L.s(R.string.favorite_composers_custom_remove, profileMetricLabel(id)))
                    }
                }
                IconButton(enabled = index > 0, onClick = {
                    profile.statistics(ids.toMutableList().apply { java.util.Collections.swap(this, index, index - 1) })
                }) { Icon(Icons.Outlined.ArrowUpward, L.s(R.string.layout_move_up, profileMetricLabel(id))) }
                IconButton(enabled = index < ids.lastIndex, onClick = {
                    profile.statistics(ids.toMutableList().apply { java.util.Collections.swap(this, index, index + 1) })
                }) { Icon(Icons.Outlined.ArrowDownward, L.s(R.string.layout_move_down, profileMetricLabel(id))) }
            }
        }
        if ("daily_streak" !in ids) {
            JournalTextButton(onClick = { profile.statistics(ids + "daily_streak") }) {
                Text(L.s(R.string.statistics_add_daily_streak), style = MaterialTheme.typography.labelMedium)
                Icon(Icons.Outlined.Add, null, Modifier.size(16.dp))
            }
        }
    }
}

@Composable private fun HomeLayoutCard(appearance: Appearance, store: AppearanceStore) {
    SectionLayoutCard(
        title = L.s(R.string.msg_home_layout_e196),
        order = appearance.homeSections,
        hidden = appearance.hiddenHome,
        label = ::homeSectionLabel,
        onMove = { id, delta ->
            store.edit { it.copy(homeSections = AppearanceRules.move(it.homeSections, id, delta)) }
        },
        onToggle = { id, hide ->
            store.edit { it.copy(hiddenHome = AppearanceRules.toggleHidden(it.hiddenHome, id, hide)) }
        },
        onReset = { store.edit { it.copy(homeSections = AppearanceRules.home, hiddenHome = emptySet()) } },
    )
}

@Composable private fun ProfileLayoutCard(appearance: Appearance, store: AppearanceStore) {
    SectionLayoutCard(
        title = L.s(R.string.msg_profile_layout_5879),
        order = appearance.profileSections,
        hidden = appearance.hiddenProfile,
        label = ::profileSectionLabel,
        onMove = { id, delta ->
            store.edit { it.copy(profileSections = AppearanceRules.move(it.profileSections, id, delta)) }
        },
        onToggle = { id, hide ->
            store.edit { it.copy(hiddenProfile = AppearanceRules.toggleHidden(it.hiddenProfile, id, hide)) }
        },
        onReset = { store.edit { it.copy(profileSections = AppearanceRules.profile, hiddenProfile = emptySet()) } },
    )
}

@Composable private fun SectionLayoutCard(
    title: String,
    order: List<String>,
    hidden: Set<String>,
    label: (String) -> String,
    onMove: (String, Int) -> Unit,
    onToggle: (String, Boolean) -> Unit,
    onReset: () -> Unit,
) {
    val visible = AppearanceRules.visible(order, hidden)
    JournalCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            JournalTextButton(onClick = onReset, contentPadding = PaddingValues(horizontal = 8.dp)) {
                Text(L.s(R.string.layout_restore_defaults), style = MaterialTheme.typography.labelMedium)
            }
        }
        Text(L.s(R.string.layout_drag_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            order.forEachIndexed { index, id ->
                SectionRow(
                    id = id,
                    label = label(id),
                    hidden = id in hidden,
                    canMoveUp = index > 0,
                    canMoveDown = index < order.lastIndex,
                    onMove = { delta -> onMove(id, delta) },
                    onToggle = { hide -> onToggle(id, hide) },
                )
            }
        }
        CompactSection(L.s(R.string.layout_preview))
        JournalSubtleCard(padding = PaddingValues(10.dp)) {
            if (visible.isEmpty()) {
                Text(L.s(R.string.layout_no_sections), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                visible.forEach { id ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Outlined.DragHandle, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                        Text(label(id), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}

@Composable private fun SectionRow(
    id: String,
    label: String,
    hidden: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMove: (Int) -> Unit,
    onToggle: (Boolean) -> Unit,
) {
    val density = LocalDensity.current
    val threshold = with(density) { 56.dp.toPx() }
    var drag by remember(id) { mutableFloatStateOf(0f) }
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = if (hidden) MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = .55f) else MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (hidden) .25f else .5f)),
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(
                    Modifier.size(48.dp).pointerInput(id) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = { drag = 0f },
                            onDragEnd = { drag = 0f },
                            onDragCancel = { drag = 0f },
                            onDrag = { change, amount ->
                                change.consume()
                                drag += amount.y
                                if (drag > threshold) { onMove(1); drag -= threshold }
                                else if (drag < -threshold) { onMove(-1); drag += threshold }
                            },
                        )
                    },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Outlined.DragHandle, L.s(R.string.layout_drag_handle, label), Modifier.size(24.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        label,
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (hidden) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                        textDecoration = if (hidden) TextDecoration.LineThrough else null,
                    )
                    Text(
                        L.s(if (hidden) R.string.layout_hidden_status else R.string.layout_visible_status),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (hidden) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
                    )
                }
                Switch(
                    checked = !hidden,
                    onCheckedChange = { checked -> onToggle(!checked) },
                    modifier = Modifier.semantics {
                        contentDescription = L.s(if (hidden) R.string.layout_show_section else R.string.layout_hide_section, label)
                    },
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                IconButton(onClick = { onMove(-1) }, enabled = canMoveUp) {
                    Icon(Icons.Outlined.ArrowUpward, L.s(R.string.layout_move_up, label))
                }
                IconButton(onClick = { onMove(1) }, enabled = canMoveDown) {
                    Icon(Icons.Outlined.ArrowDownward, L.s(R.string.layout_move_down, label))
                }
            }
        }
    }
}

@Composable private fun MetricsCard(appearance: Appearance, store: AppearanceStore) {
    JournalCard {
        Text(L.s(R.string.layout_metrics_title), style = MaterialTheme.typography.titleMedium)
        Text(L.s(R.string.layout_metrics_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        appearance.metrics.forEachIndexed { index, id ->
            MetricChoice(
                label = L.s(if (index == 0) R.string.msg_first_statistic_d223 else R.string.msg_second_statistic_6575),
                selectedId = id,
                onChoose = { value ->
                    store.edit { it.copy(metrics = AppearanceRules.replaceMetric(it.metrics, index, value)) }
                },
            )
        }
        JournalTextButton(onClick = { store.edit { it.copy(metrics = AppearanceRules.defaultMetrics) } }) {
            Text(L.s(R.string.layout_restore_defaults), style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable private fun MetricChoice(label: String, selectedId: String, onChoose: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        JournalSecondaryButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) {
            Text("$label: ${metricLabel(selectedId)}", Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
            Icon(Icons.Outlined.ExpandMore, null)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            AppearanceRules.metricsChoices.forEach { id ->
                DropdownMenuItem(
                    text = { Text(metricLabel(id)) },
                    onClick = { onChoose(id); expanded = false },
                )
            }
        }
    }
}

/** Localized labels for the shared profile statistics; weekly and daily streak stay distinct. */
internal fun profileMetricLabel(id: String): String = when (id) {
    "time" -> L.s(R.string.profile_total_practice)
    "pieces" -> L.s(R.string.profile_repertoire_pieces)
    "sessions" -> L.s(R.string.profile_practice_sessions)
    "streak" -> L.s(R.string.statistics_weekly_streak)
    "daily_streak" -> L.s(R.string.statistics_daily_streak)
    else -> L.fixed(id)
}

@Composable private fun ProfileMetricsCard(appearance: Appearance, store: AppearanceStore) {
    JournalCard {
        Text(L.s(R.string.layout_profile_metrics_title), style = MaterialTheme.typography.titleMedium)
        Text(L.s(R.string.layout_profile_metrics_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        appearance.profileMetrics.forEachIndexed { index, id ->
            ProfileMetricChoice(
                label = L.s(if (index == 0) R.string.msg_first_statistic_d223 else R.string.msg_second_statistic_6575),
                selectedId = id,
                onChoose = { value ->
                    store.edit { it.copy(profileMetrics = replaceProfileMetric(it.profileMetrics, index, value)) }
                },
            )
        }
        JournalTextButton(onClick = { store.edit { it.copy(profileMetrics = AppearanceRules.defaultProfileMetrics) } }) {
            Text(L.s(R.string.layout_restore_defaults), style = MaterialTheme.typography.labelMedium)
        }
    }
}

private fun replaceProfileMetric(current: List<String>, index: Int, value: String): List<String> {
    if (value !in AppearanceRules.profileMetrics || index !in 0..1) return current
    val base = (current.filter { it in AppearanceRules.profileMetrics }.distinct() +
        AppearanceRules.profileMetrics.filter { it !in current }).take(2).toMutableList()
    val other = if (index == 0) 1 else 0
    if (base[other] == value) { val previous = base[index]; base[index] = value; base[other] = previous }
    else base[index] = value
    return base.distinct().take(2)
}

@Composable private fun ProfileMetricChoice(label: String, selectedId: String, onChoose: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        JournalSecondaryButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) {
            Text("$label: ${profileMetricLabel(selectedId)}", Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
            Icon(Icons.Outlined.ExpandMore, null)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            AppearanceRules.profileMetrics.forEach { id ->
                DropdownMenuItem(
                    text = { Text(profileMetricLabel(id)) },
                    onClick = { onChoose(id); expanded = false },
                )
            }
        }
    }
}
