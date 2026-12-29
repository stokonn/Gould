package com.opus.piano.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.opus.piano.R
import com.opus.piano.appContainer
import com.opus.piano.data.LearningStatus
import com.opus.piano.data.catalogue.*
import com.opus.piano.i18n.L
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// ---------------------------------------------------------------------------------------------

@Composable internal fun CatalogueWorkScreen(workId: String, back: () -> Unit, openStudio: () -> Unit = {}, openComposer: (String) -> Unit = {}) {
    val catalogues = rememberComposerCatalogues()
    val app = LocalContext.current.appContainer
    val scope = rememberCoroutineScope()
    if (catalogues == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    val work = catalogues.work(workId)
    val catalogue = work?.let { catalogues.catalogueOfWork(it.id) }
    if (catalogue == null || work == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(L.s(R.string.bach_work_missing)) }
        return
    }
    val progress by app.movements.progress(work.id).collectAsStateWithLifecycle(emptyList())
    var openMovement by rememberSaveable(work.id) { mutableStateOf<String?>(null) }
    // A work without a parsed movement list is practised as its own single unit, so it can carry
    // the same state, practice history and Repertoire entry as a multi-movement work.
    val units = work.practiceMovements
    val summary = remember(progress, units.size) {
        WorkProgressSummary.of(units.size,
            progress.filter { row -> units.any { it.id == row.movementId } }.map { it.status })
    }
    // The whole work is the Repertoire unit; it is never added one movement at a time.
    var repertoireId by remember(work.id) { mutableStateOf<Long?>(null) }
    LaunchedEffect(work.id) {
        repertoireId = withContext(Dispatchers.IO) { app.movements.repertoirePiece(work.id) }
    }
    var addingWork by remember { mutableStateOf(false) }
    val set = catalogue.set(work.set)
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { TextButton(onClick = back) { Text(L.s(R.string.discover_back)) } }
        item {
            CompositionArtwork(
                workId = work.artworkWorkId,
                composerId = catalogue.composer.id,
                modifier = Modifier.fillMaxWidth().heightIn(min = 150.dp, max = 260.dp),
                fallbackToComposer = true,
                description = work.title,
                placeholderHeight = 120.dp,
                contentScale = ContentScale.Fit,
            )
        }
        item { WorkArtworkCreditAction(work.artworkWorkId, catalogue.composer.id, true) }
        item {
            Text(work.title, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.semantics { heading() })
            Text(catalogue.composer.name, style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary, maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clickable(role = Role.Button,
                    onClickLabel = L.s(R.string.msg_explore_composer_e4ca)) { openComposer(catalogue.composer.id) })
            Text(listOf(work.catalogLabel, work.key).filter { it.isNotBlank() }.joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            set?.takeIf { it.title != work.title }?.let {
                Text(it.title, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            }
            if (work.originalTitle.isNotBlank() && work.originalTitle != work.title) {
                Text(work.originalTitle, style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (work.note.isNotBlank()) Text(work.note, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (work.arrangement) Text(L.s(R.string.bach_arrangement_note), style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (work.isDoubtful) Text(L.s(R.string.bach_doubtful_note), style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (repertoireId == null) {
                    JournalPrimaryButton(enabled = !addingWork, modifier = Modifier.weight(1f),
                        onClick = {
                            addingWork = true
                            scope.launch {
                                runCatching {
                                    app.movements.addWorkToRepertoire(work.id, work.title, catalogue.composer.name)
                                }.onSuccess { saved ->
                                    repertoireId = saved
                                    app.practice.notice.value = L.s(R.string.added_repertoire)
                                }.onFailure { app.practice.notice.value = L.s(R.string.discover_error) }
                                addingWork = false
                            }
                        }) { Text(L.s(R.string.msg_add_to_repertoire_f27e)) }
                } else {
                    JournalSecondaryButton(enabled = false, modifier = Modifier.weight(1f), onClick = {}) {
                        Text(L.s(R.string.msg_in_repertoire_b185))
                    }
                }
            }
        }
        if (work.movements.isEmpty()) {
            item {
                Text(L.s(R.string.bach_single_movement_body), color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium)
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                        Text(L.s(R.string.bach_movements), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    Text(L.s(R.string.bach_started_of, summary.started, summary.total),
                        style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                }
                Text(L.s(R.string.bach_overall_progress), style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                LinearProgressIndicator(
                    progress = { if (summary.total == 0) 0f else summary.started.toFloat() / summary.total },
                    modifier = Modifier.fillMaxWidth().height(6.dp),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = LocalJournalSemantics.current.controlTrack,
                )
            }
        }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StateCount(summary.ready, movementStateShortLabel(LearningStatus.READY), LearningStatus.READY, Modifier.weight(1f))
                StateCount(summary.polishing, movementStateShortLabel(LearningStatus.POLISHING), LearningStatus.POLISHING, Modifier.weight(1f))
                StateCount(summary.learning, movementStateShortLabel(LearningStatus.LEARNING), LearningStatus.LEARNING, Modifier.weight(1f))
                StateCount(summary.planned, movementStateShortLabel(LearningStatus.PLANNED), LearningStatus.PLANNED, Modifier.weight(1f))
            }
        }
        if (units.size > 1) {
            item { Text(L.s(R.string.bach_parts), style = MaterialTheme.typography.titleMedium) }
            units.chunked(4).forEach { row ->
                item(key = "row-${row.first().id}") {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { movement ->
                            val status = progress.firstOrNull { it.movementId == movement.id }?.status ?: LearningStatus.PLANNED
                            MovementTile(movement, status, Modifier.weight(1f)) { openMovement = movement.id }
                        }
                        repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
        item {
            val selected = units.firstOrNull { it.id == openMovement } ?: units.first()
            val status = progress.firstOrNull { it.movementId == selected.id }?.status ?: LearningStatus.PLANNED
            JournalCardSurface(onClick = { openMovement = selected.id }, modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(if (units.size == 1) L.s(R.string.bach_whole_work) else selected.title,
                            style = MaterialTheme.typography.titleSmall)
                        Text(L.s(if (units.size == 1) R.string.bach_whole_work_hint else R.string.bach_parts_hint),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    StateBadge(status)
                }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(L.s(R.string.bach_independent_progress), style = MaterialTheme.typography.titleMedium)
                listOf(R.string.bach_independent_state, R.string.bach_independent_practice,
                    R.string.bach_independent_history).forEach { line ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
                        Box(Modifier.padding(top = 7.dp).size(5.dp)
                            .background(MaterialTheme.colorScheme.primary, CircleShape))
                        Text(L.s(line), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
        item {
            Text(L.s(R.string.bach_state_note), style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    val movementId = openMovement
    if (movementId != null) {
        val movement = units.firstOrNull { it.id == movementId }
        if (movement != null) {
            MovementPopup(
                work = work,
                movement = movement,
                catalogue = catalogue,
                movements = app.movements,
                onClose = { openMovement = null },
                onAddToStudio = openStudio,
            )
        }
    }
}

@Composable private fun StateCount(count: Int, label: String, status: LearningStatus, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(L.fixed(count.toString()), style = MaterialTheme.typography.titleMedium,
            color = if (count == 0) MaterialTheme.colorScheme.onSurfaceVariant else movementStateColor(status))
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable private fun MovementTile(movement: CuratedMovement, status: LearningStatus, modifier: Modifier, open: () -> Unit) {
    val color = movementStateColor(status)
    Surface(
        onClick = open,
        modifier = modifier.heightIn(min = 72.dp),
        shape = RoundedCornerShape(10.dp),
        color = if (status == LearningStatus.PLANNED) MaterialTheme.colorScheme.surfaceVariant
        else color.copy(alpha = .10f),
        border = androidx.compose.foundation.BorderStroke(
            if (status == LearningStatus.READY) 1.5.dp else 1.dp,
            if (status == LearningStatus.PLANNED) MaterialTheme.colorScheme.outlineVariant else color.copy(alpha = .55f),
        ),
    ) {
        Column(Modifier.fillMaxSize().padding(horizontal = 6.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Text(movement.title, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(3.dp))
            Text(movementStateShortLabel(status), style = MaterialTheme.typography.labelSmall, color = color,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Compatibility entry point used by the Bach instrumentation test. It delegates to the
// shared catalogue screen, so Bach and Chopin never run two parallel detail implementations.
// ---------------------------------------------------------------------------------------------

@Composable internal fun BachWorkScreen(workId: String, back: () -> Unit) = CatalogueWorkScreen(workId, back)
