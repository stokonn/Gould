package com.opus.piano.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.opus.piano.R
import com.opus.piano.appContainer
import com.opus.piano.data.LearningStatus
import com.opus.piano.data.MovementRepository
import com.opus.piano.data.catalogue.ComposerCatalogue
import com.opus.piano.data.catalogue.CuratedMovement
import com.opus.piano.data.catalogue.CuratedWork
import com.opus.piano.data.catalogue.practiceMovements
import com.opus.piano.i18n.L
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

// ---------------------------------------------------------------------------------------------
// Movement popup
// ---------------------------------------------------------------------------------------------

private val sessionDate = DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG)

private fun dayLabel(completedAt: Long): String =
    sessionDate.withLocale(L.locale).format(Instant.ofEpochMilli(completedAt).atZone(ZoneId.systemDefault()).toLocalDate())

private fun durationLabel(millis: Long): String {
    val minutes = millis / 60000
    return when {
        millis <= 0L -> L.s(R.string.bach_minutes_short, 0)
        minutes < 1 -> L.s(R.string.bach_under_minute)
        minutes < 60 -> L.s(R.string.bach_minutes_short, minutes.toInt())
        else -> L.s(R.string.bach_hours_minutes, (minutes / 60).toInt(), (minutes % 60).toInt())
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable internal fun MovementPopup(
    work: CuratedWork,
    movement: CuratedMovement,
    catalogue: ComposerCatalogue,
    movements: MovementRepository,
    onClose: () -> Unit,
    onAddToStudio: () -> Unit,
) {
    val width = LocalConfiguration.current.screenWidthDp
    val content: @Composable () -> Unit = {
        MovementPopupContent(work, movement, catalogue, movements, onClose, onAddToStudio)
    }
    if (width >= 600) {
        Dialog(onDismissRequest = onClose) {
            Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth().heightIn(max = 640.dp)) { content() }
        }
    } else {
        ModalBottomSheet(onDismissRequest = onClose, containerColor = MaterialTheme.colorScheme.surface) {
            content()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun MovementPopupContent(
    work: CuratedWork,
    movement: CuratedMovement,
    catalogue: ComposerCatalogue,
    movements: MovementRepository,
    onClose: () -> Unit,
    onAddToStudio: () -> Unit,
) {
    val app = LocalContext.current.appContainer
    val progress by movements.progress(work.id).collectAsStateWithLifecycle(emptyList())
    val status = progress.firstOrNull { it.movementId == movement.id }?.status ?: LearningStatus.PLANNED
    val history by movements.sessions(movement.id).collectAsStateWithLifecycle(emptyList())
    val scope = rememberCoroutineScope()
    var editing by remember { mutableStateOf(false) }
    var adding by remember { mutableStateOf(false) }
    val total = history.sumOf { it.durationMillis }
    val days = history.mapNotNull { it.practiceDay }.distinct().size

    Column(Modifier.fillMaxWidth().heightIn(max = 640.dp).verticalScroll(rememberScrollState())
        .padding(horizontal = 18.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(JournalSpace.medium)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(L.s(R.string.bach_work_reference, catalogue.set(work.set)?.title ?: work.title, work.catalogLabel),
                Modifier.weight(1f), style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            StateBadge(status)
            IconButton(onClick = onClose, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Outlined.Close, L.s(R.string.bach_close))
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            CompositionArtwork(
                workId = work.artworkWorkId,
                composerId = catalogue.composer.id,
                modifier = Modifier.size(72.dp).clip(RoundedCornerShape(8.dp)),
                fallbackToComposer = true,
                description = work.title,
                placeholderHeight = 72.dp,
                maxSidePx = 192,
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(movement.title, style = MaterialTheme.typography.headlineSmall)
                Text(if (work.practiceMovements.size == 1) L.s(R.string.bach_whole_work)
                    else L.s(R.string.bach_movement_of, movement.position, work.practiceMovements.size),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(work.title, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        WorkArtworkCreditAction(work.artworkWorkId, catalogue.composer.id, true)
        HorizontalDivider()
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(L.s(R.string.bach_my_progress), style = MaterialTheme.typography.titleMedium)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                Text(movementStateLabel(status), Modifier.weight(1f),
                    style = MaterialTheme.typography.headlineSmall, color = movementStateColor(status))
                Text(L.s(R.string.bach_state_by_user), style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                LearningStatus.entries.forEach { state ->
                    Box(Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(3.dp))
                        .background(movementStateColor(state).copy(
                            alpha = if (state != LearningStatus.PLANNED && state.ordinal <= status.ordinal) .9f else .18f)))
                }
            }
            Text(L.s(R.string.bach_state_note), style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Schedule, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Column { Text(durationLabel(total), style = MaterialTheme.typography.titleMedium)
                    Text(L.s(R.string.bach_total_time), style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.CalendarMonth, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Column { Text(L.fixed(days.toString()), style = MaterialTheme.typography.titleMedium)
                    Text(L.s(R.string.bach_practice_days), style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
        HorizontalDivider()
        Text(L.s(R.string.bach_history), style = MaterialTheme.typography.titleMedium)
        if (history.isEmpty()) {
            Text(L.s(R.string.bach_no_history), style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                history.forEach { row ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(dayLabel(row.completedAt), style = MaterialTheme.typography.bodyMedium)
                            Text(L.s(R.string.bach_practiced), style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(durationLabel(row.durationMillis), style = MaterialTheme.typography.bodyMedium)
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .5f))
                }
            }
        }
        if (editing) {
            Text(L.s(R.string.bach_edit_progress), style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                LearningStatus.entries.forEach { state ->
                    val selected = state == status
                    Surface(
                        onClick = { scope.launch { movements.setStatus(movement.id, work.id, state, work.practiceMovements.size); editing = false } },
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        color = if (selected) movementStateColor(state).copy(alpha = .14f) else MaterialTheme.colorScheme.surfaceVariant,
                        border = androidx.compose.foundation.BorderStroke(1.dp,
                            if (selected) movementStateColor(state) else MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(movementStateLabel(state), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                            if (selected) Icon(Icons.Outlined.Check, null, Modifier.size(18.dp),
                                tint = movementStateColor(state))
                        }
                    }
                }
            }
        }
        JournalPrimaryButton(onClick = { adding = true }, modifier = Modifier.fillMaxWidth()) {
            Text(L.s(R.string.bach_add_practice))
        }
        // Queues the same canonical Movement in Studio. It never creates a Repertoire entry or a
        // second Work: the part references this Work and Movement id until the session completes.
        JournalSecondaryButton(modifier = Modifier.fillMaxWidth(), onClick = {
            scope.launch {
                app.practice.queueMovement(work.id, work.title, movement.id, movement.title,
                    catalogue.composer.name)
                app.practice.notice.value = L.s(R.string.bach_added_to_studio)
                onClose()
                onAddToStudio()
            }
        }) { Text(L.s(R.string.bach_add_to_studio)) }
        if (editing) {
            JournalSecondaryButton(onClick = { editing = false }, modifier = Modifier.fillMaxWidth()) {
                Text(L.s(R.string.bach_close))
            }
        } else {
            JournalSecondaryButton(onClick = { editing = true }, modifier = Modifier.fillMaxWidth()) {
                Text(L.s(R.string.bach_edit_progress))
            }
        }
        Text(L.s(R.string.bach_practice_note), style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(8.dp))
    }
    if (adding) {
        AddSessionDialog(
            onDismiss = { adding = false },
            onConfirm = { minutes ->
                adding = false
                scope.launch {
                    runCatching {
                        movements.addSession(work.id, movement.id, work.title, movement.title,
                            minutes * 60_000L)
                    }.onSuccess { app.practice.notice.value = L.s(R.string.bach_practice_saved) }
                        .onFailure { app.practice.notice.value = L.s(R.string.bach_practice_failed) }
                }
            },
        )
    }
}

/**
 * Duration is chosen by the user: the presets are shortcuts, never a fixed session length. Any
 * whole number of minutes from 1 to 1440 can be entered, so a movement can be practised for as
 * long or as short as the user actually played.
 */
@Composable private fun AddSessionDialog(onDismiss: () -> Unit, onConfirm: (Int) -> Unit) {
    var text by remember { mutableStateOf("20") }
    val minutes = text.toIntOrNull()?.takeIf { it in 1..1440 }
    val presets = listOf(5, 10, 15, 20, 30, 45, 60)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(L.s(R.string.bach_add_practice)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(L.s(R.string.bach_practice_duration), style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(
                    value = text,
                    onValueChange = { value -> text = value.filter(Char::isDigit).take(4) },
                    singleLine = true,
                    label = { Text(L.s(R.string.bach_practice_minutes)) },
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                        keyboardType = androidx.compose.ui.text.input.KeyboardType.Number,
                    ),
                    isError = minutes == null,
                    modifier = Modifier.fillMaxWidth(),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    presets.forEach { preset ->
                        val selected = preset == minutes
                        Surface(
                            onClick = { text = preset.toString() },
                            shape = RoundedCornerShape(50),
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                        ) { Text(L.s(R.string.bach_minutes_short, preset), Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { minutes?.let(onConfirm) }, enabled = minutes != null) {
                Text(L.s(R.string.bach_save_session))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(L.s(R.string.bach_cancel)) } },
    )
}
