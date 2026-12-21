package com.opus.piano.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.opus.piano.R
import com.opus.piano.activity.domain.ActivityCosmetics
import com.opus.piano.activity.domain.manualActivityDates
import com.opus.piano.data.*
import com.opus.piano.i18n.L
import java.time.LocalDate

@Composable internal fun GoalEditor(snapshot: ActivitySnapshot?, history: List<ActivityWeeklyGoal>, model: ActivityViewModel, onDismiss: () -> Unit) {
    val current = snapshot ?: return
    val currentMonday = LocalDate.ofEpochDay(current.week.monday)
    val futureGoal = history.firstOrNull { LocalDate.parse(it.effectiveMonday) > currentMonday }
    var sessions by remember(current.week.monday, futureGoal) { mutableIntStateOf(futureGoal?.requiredSessions ?: current.goal.sessions) }
    var minutes by remember(current.week.monday, futureGoal) { mutableStateOf((futureGoal?.minutesGoal ?: current.goal.minutes)?.toString().orEmpty()) }
    var invalidMinutes by remember(current.week.monday, futureGoal) { mutableStateOf(false) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(L.s(R.string.activity_sessions_goal)) }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(L.s(R.string.activity_goal_minimum), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                IconButton(onClick = { sessions = (sessions - 1).coerceAtLeast(1) }, enabled = sessions > 1) { Icon(Icons.Outlined.Remove, null) }
                Text(L.quantityFormat(R.plurals.activity_sessions_goal_value, sessions, sessions), style = MaterialTheme.typography.titleMedium)
                IconButton(onClick = { sessions = (sessions + 1).coerceAtMost(7) }, enabled = sessions < 7) { Icon(Icons.Outlined.Add, null) }
            }
            OutlinedTextField(minutes, { minutes = it.filter(Char::isDigit).take(10); invalidMinutes = false }, label = { Text(L.s(R.string.activity_optional_minutes_goal)) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, isError = invalidMinutes, modifier = Modifier.fillMaxWidth())
            if (invalidMinutes) Text(L.s(R.string.activity_goal_minutes_invalid), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            Text(L.s(R.string.activity_goal_changes_next_monday), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }, confirmButton = { JournalPrimaryButton(onClick = {
        val value = minutes.toIntOrNull()
        if (minutes.isNotBlank() && (value == null || value <= 0)) invalidMinutes = true
        else { model.changeGoals(sessions, value); onDismiss() }
    }) { Text(L.s(R.string.activity_save_goals)) } },
        dismissButton = { JournalTextButton(onClick = onDismiss) { Text(L.s(R.string.activity_cancel)) } })
}

@Composable internal fun ManualActivityDialog(today: LocalDate, error: String?, onDismiss: () -> Unit, onAdd: (LocalDate, Int) -> Unit) {
    val allowedDays = remember(today) { manualActivityDates(today.toEpochDay()).map { LocalDate.ofEpochDay(it) } }
    var date by remember(allowedDays) { mutableStateOf(today.takeIf { it in allowedDays } ?: allowedDays.lastOrNull() ?: today) }
    var minutes by remember { mutableStateOf("") }
    var validation by remember { mutableStateOf<String?>(null) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(L.s(R.string.activity_add_manual)) }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(L.s(R.string.activity_add_date), style = MaterialTheme.typography.labelLarge)
            allowedDays.forEach { candidate ->
                val label = when (candidate) {
                    today -> R.string.activity_date_today
                    today.minusDays(1) -> R.string.activity_date_yesterday
                    else -> R.string.activity_date_two_days_ago
                }
                val description = "${L.s(label)}, ${formatDate(candidate)}"
                Row(Modifier.fillMaxWidth().clickable(role = Role.RadioButton) { date = candidate }.semantics {
                    contentDescription = description
                }, verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = date == candidate, onClick = { date = candidate })
                    Column {
                        Text(L.s(label), style = MaterialTheme.typography.bodyMedium)
                        Text(formatDate(candidate), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            OutlinedTextField(minutes, { minutes = it.filter(Char::isDigit).take(4); validation = null }, label = { Text(L.s(R.string.activity_duration_minutes)) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.fillMaxWidth())
            validation?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        }
    }, confirmButton = { JournalPrimaryButton(onClick = {
        val value = minutes.toIntOrNull()
        if (value == null || value !in 1..1440) validation = L.s(R.string.activity_duration_invalid)
        else if (date !in allowedDays) validation = L.s(R.string.activity_date_past_only)
        else onAdd(date, value)
    }) { Text(L.s(R.string.activity_add)) } }, dismissButton = { JournalTextButton(onClick = onDismiss) { Text(L.s(R.string.activity_cancel)) } })
}

@Composable internal fun ManualActivityEditDialog(entry: ManualActivityEntry, today: LocalDate, error: String?, onDismiss: () -> Unit, onSave: (LocalDate, Int) -> Unit) {
    val originalDay = entry.activityDay
    val allowedDays = remember(entry.id, today) {
        (listOf(originalDay) + manualActivityDates(today.toEpochDay()).map { LocalDate.ofEpochDay(it).toString() })
            .distinct()
            .mapNotNull { runCatching { LocalDate.parse(it) }.getOrNull() }
    }
    var date by remember(entry.id, allowedDays) { mutableStateOf(runCatching { LocalDate.parse(originalDay) }.getOrNull() ?: today) }
    var minutes by remember(entry.id) { mutableStateOf((entry.durationMillis / 60_000L).toString()) }
    var validation by remember { mutableStateOf<String?>(null) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(L.s(R.string.activity_add_manual)) }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(L.s(R.string.activity_add_date), style = MaterialTheme.typography.labelLarge)
            allowedDays.forEach { candidate ->
                val label = when (candidate) {
                    today -> R.string.activity_date_today
                    today.minusDays(1) -> R.string.activity_date_yesterday
                    today.minusDays(2) -> R.string.activity_date_two_days_ago
                    else -> null
                }
                val description = formatDate(candidate)
                Row(Modifier.fillMaxWidth().clickable(role = Role.RadioButton) { date = candidate }.semantics {
                    contentDescription = description
                }, verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = date == candidate, onClick = { date = candidate })
                    Column {
                        Text(if (label == null) formatDate(candidate) else L.s(label), style = MaterialTheme.typography.bodyMedium)
                        if (label != null) Text(formatDate(candidate), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            OutlinedTextField(minutes, { minutes = it.filter(Char::isDigit).take(4); validation = null }, label = { Text(L.s(R.string.activity_duration_minutes)) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.fillMaxWidth())
            validation?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        }
    }, confirmButton = { JournalPrimaryButton(onClick = {
        val value = minutes.toIntOrNull()
        if (value == null || value !in 1..1440) validation = L.s(R.string.activity_duration_invalid)
        else if (!manualActivityEditDayAllowed(originalDay, date.toString(), today)) validation = L.s(R.string.activity_date_past_only)
        else onSave(date, value)
    }) { Text(L.s(R.string.activity_save_goals)) } }, dismissButton = { JournalTextButton(onClick = onDismiss) { Text(L.s(R.string.activity_cancel)) } })
}

@Composable internal fun RewardClaimDialog(
    reward: ActivityRewardGrant,
    claim: suspend () -> Boolean,
    onDismiss: () -> Unit,
    onCollection: () -> Unit,
) {
    val cosmetic = reward.cosmeticId?.let(ActivityCosmetics.byId::get)
    val burstColors = listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.tertiary, MaterialTheme.colorScheme.secondary)
    val burstHalo = MaterialTheme.colorScheme.primary.copy(alpha = .18f)
    val progress = remember(reward.weekMonday) { Animatable(0f) }
    var attempt by remember(reward.weekMonday) { mutableIntStateOf(0) }
    var complete by remember(reward.weekMonday) { mutableStateOf(false) }
    var claimed by remember(reward.weekMonday) { mutableStateOf(false) }
    LaunchedEffect(reward.weekMonday, attempt) {
        complete = false
        progress.snapTo(0f)
        progress.animateTo(1f, animationSpec = tween(1100, easing = FastOutSlowInEasing))
        claimed = claim()
        complete = true
    }
    Dialog(onDismissRequest = { if (complete) onDismiss() }) {
        Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surface, tonalElevation = 8.dp) {
            Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(L.s(R.string.activity_reward_title), style = MaterialTheme.typography.headlineSmall)
                Text(L.s(R.string.activity_reward_week, formatDate(LocalDate.parse(reward.weekMonday))), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Box(Modifier.size(152.dp), contentAlignment = Alignment.Center) {
                    Canvas(Modifier.fillMaxSize()) {
                        if (progress.value < 1f) {
                            repeat(18) { index ->
                                val angle = (index * (Math.PI * 2 / 18)).toFloat()
                                val distance = (18f + (index % 4) * 7f) * progress.value * density
                                val center = androidx.compose.ui.geometry.Offset(
                                    size.width / 2 + kotlin.math.cos(angle) * distance,
                                    size.height / 2 + kotlin.math.sin(angle) * distance,
                                )
                                drawCircle(burstColors[index % burstColors.size], radius = (2.5f + (index % 3)) * density * (1f - progress.value * .35f), center = center)
                            }
                            drawCircle(burstHalo.copy(alpha = 1f - progress.value),
                                radius = size.minDimension * (.18f + .34f * progress.value),
                                center = androidx.compose.ui.geometry.Offset(size.width / 2, size.height / 2), style = Stroke(width = 2.dp.toPx()))
                        }
                    }
                    if (cosmetic != null) CosmeticPreview(cosmetic, Modifier.size(84.dp).graphicsLayer {
                        val scale = .42f + .58f * progress.value
                        scaleX = scale; scaleY = scale; rotationZ = (1f - progress.value) * -135f
                    })
                }
                if (complete && claimed && cosmetic != null) {
                    Text(L.s(R.string.activity_reward_unlocked), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                    Text(cosmeticName(cosmetic), style = MaterialTheme.typography.titleLarge)
                    Text(rarityLabel(cosmetic.rarity), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
                } else if (complete && !claimed) {
                    Text(L.s(R.string.activity_reward_claim_failed), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                } else {
                    Text(L.s(R.string.activity_reward_unlocking), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (complete && claimed) {
                    // Stacked, not side by side: "Open cosmetic collection" + "Close" in one row
                    // squeezed the primary label into two lines ("Clo se") at this dialog width.
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        JournalPrimaryButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
                            Text(L.s(R.string.activity_reward_close), maxLines = 1)
                        }
                        JournalTextButton(onClick = onCollection) { Text(L.s(R.string.activity_view_collection)) }
                    }
                } else if (complete) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                        JournalTextButton(onClick = onDismiss) { Text(L.s(R.string.activity_cancel)) }
                        JournalPrimaryButton(onClick = { attempt++ }) { Text(L.s(R.string.activity_reward_try_again)) }
                    }
                }
            }
        }
    }
}
