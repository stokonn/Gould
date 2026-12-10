package com.opus.piano.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.List
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.opus.piano.appContainer
import com.opus.piano.data.LearningStatus
import com.opus.piano.data.MovementProgress
import com.opus.piano.data.MovementRepository
import com.opus.piano.data.MovementSessionRow
import com.opus.piano.data.catalogue.*
import com.opus.piano.i18n.L
import com.opus.piano.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Semantic movement-state colours: independent of the selected accent, legible in both palettes. */
@Composable internal fun movementStateColor(status: LearningStatus): Color = when (status) {
    LearningStatus.PLANNED -> MaterialTheme.colorScheme.onSurfaceVariant
    LearningStatus.LEARNING -> if (MaterialTheme.colorScheme.background.luminance() < .5f) Color(0xFFE9C58A) else Color(0xFF8A5A1E)
    LearningStatus.POLISHING -> if (MaterialTheme.colorScheme.background.luminance() < .5f) Color(0xFFA8C7E0) else Color(0xFF3D5E7C)
    LearningStatus.READY -> if (MaterialTheme.colorScheme.background.luminance() < .5f) Color(0xFF8FD3A8) else Color(0xFF2F6B45)
}

private fun Color.luminance(): Float = 0.2126f * red + 0.7152f * green + 0.0722f * blue

internal fun movementStateShortLabel(status: LearningStatus): String = when (status) {
    LearningStatus.PLANNED -> L.s(R.string.bach_state_to_learn_short)
    LearningStatus.LEARNING -> L.s(R.string.bach_state_learning_short)
    LearningStatus.POLISHING -> L.s(R.string.bach_state_polishing_short)
    LearningStatus.READY -> L.s(R.string.bach_state_ready_short)
}

internal fun movementStateLabel(status: LearningStatus): String = when (status) {
    LearningStatus.PLANNED -> L.s(R.string.bach_state_to_learn)
    LearningStatus.LEARNING -> L.s(R.string.bach_state_learning)
    LearningStatus.POLISHING -> L.s(R.string.bach_state_polishing)
    LearningStatus.READY -> L.s(R.string.bach_state_ready)
}

@Composable private fun StateBadge(status: LearningStatus) {
    Surface(shape = RoundedCornerShape(50), color = movementStateColor(status).copy(alpha = .14f)) {
        Text(movementStateShortLabel(status), Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelMedium, color = movementStateColor(status))
    }
}

/** Loads the reviewed catalogue off the main thread; a parse problem is shown, never faked. */
@Composable internal fun rememberBachCatalogue(): BachCatalogue? {
    val context = LocalContext.current
    val state by produceState<BachCatalogue?>(null) {
        value = withContext(Dispatchers.IO) { runCatching { BachCatalogue.load(context) }.getOrNull() }
    }
    return state
}

// ---------------------------------------------------------------------------------------------
// Composer profile content (below the unchanged existing hero header)
// ---------------------------------------------------------------------------------------------

internal fun androidx.compose.foundation.lazy.LazyListScope.bachComposerItems(
    catalogue: BachCatalogue,
    language: String,
    openWork: (String) -> Unit,
    openCollection: (String) -> Unit,
) {
    item { EditorialSectionHeader(L.s(R.string.bach_about)) }
    item {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(catalogue.composer.biography, style = MaterialTheme.typography.bodyMedium)
            if (catalogue.composer.biographyLanguage != language) {
                Text(L.s(R.string.bach_bio_language), style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    item {
        Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                catalogue.composer.essentials.forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(row.label, Modifier.width(92.dp), style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(row.value, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
    item { EditorialSectionHeader(L.s(R.string.bach_collections), L.s(R.string.bach_collections_subtitle)) }
    item {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            catalogue.collections.forEach { collection ->
                CollectionCard(collection, Modifier.weight(1f)) { openCollection(collection.id) }
            }
        }
    }
    item { EditorialSectionHeader(L.s(R.string.bach_works), L.s(R.string.bach_works_subtitle, catalogue.works.size)) }
    catalogue.populatedSets.forEach { set ->
        val works = catalogue.worksIn(set.id)
        item(key = "set-${set.id}") {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.Bottom) {
                    Text(set.title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    Text(L.s(R.string.bach_set_summary, works.count { it.movementCount > 0 }, works.size),
                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(set.subtitle, style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        works.chunked(2).forEachIndexed { index, pair ->
            item(key = "set-${set.id}-row-$index") {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    pair.forEach { work -> WorkCard(work, Modifier.weight(1f)) { openWork(work.id) } }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable private fun CollectionCard(collection: BachCollection, modifier: Modifier, open: () -> Unit) {
    val context = LocalContext.current
    val bitmap by produceState<android.graphics.Bitmap?>(null, collection.id) {
        value = withContext(Dispatchers.IO) {
            runCatching { context.assets.open(collection.image?.asset ?: "bach/${collection.id}.jpg").use { android.graphics.BitmapFactory.decodeStream(it) } }.getOrNull()
        }
    }
    Surface(onClick = open, modifier = modifier, shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface) {
        Column {
            Box(Modifier.fillMaxWidth().height(150.dp)) {
                if (bitmap != null) {
                    Image(bitmap!!.asImageBitmap(), collection.fullTitle, Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop)
                } else {
                    Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(
                        MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.surfaceVariant))))
                    Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Outlined.List, null, Modifier.size(30.dp), tint = MaterialTheme.colorScheme.primary)
                        Text(L.fixed(collection.year.toString()), style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(collection.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(L.s(R.string.bach_collection), style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable private fun WorkCard(work: BachWork, modifier: Modifier, open: () -> Unit) {
    Surface(onClick = open, modifier = modifier, shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(work.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(work.bwv, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    if (work.movementCount > 0) L.s(R.string.bach_part_count, work.movementCount)
                    else L.s(R.string.bach_single_movement),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                if (work.arrangement) Text(L.s(R.string.bach_arrangement), style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (work.isDoubtful) Text(L.s(R.string.bach_doubtful), style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Collection screen
// ---------------------------------------------------------------------------------------------

@Composable internal fun BachCollectionScreen(collectionId: String, back: () -> Unit, openWork: (String) -> Unit) {
    val catalogue = rememberBachCatalogue()
    if (catalogue == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    val collection = catalogue.collection(collectionId)
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { TextButton(onClick = back) { Text(L.s(R.string.discover_back)) } }
        if (collection == null) {
            item { Text(L.s(R.string.bach_collection_missing)) }
            return@LazyColumn
        }
        item {
            val ctx = LocalContext.current
            val bitmap by produceState<android.graphics.Bitmap?>(null, collection.id) {
                value = withContext(Dispatchers.IO) {
                    runCatching {
                        ctx.assets.open(collection.image?.asset ?: "bach/${collection.id}.jpg").use {
                            android.graphics.BitmapFactory.decodeStream(it)
                        }
                    }.getOrNull()
                }
            }
            bitmap?.let {
                Image(it.asImageBitmap(), null, Modifier.fillMaxWidth().height(170.dp)
                    .clip(MaterialTheme.shapes.medium), contentScale = ContentScale.Fit)
            }
        }
        item {
            Text(collection.title, style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.semantics { heading() })
            Text(L.fixed(collection.fullTitle), style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        item { Text(collection.description, style = MaterialTheme.typography.bodyMedium) }
        item {
            Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surface) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(L.s(R.string.bach_manuscript), style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary)
                    Text(collection.manuscript, style = MaterialTheme.typography.bodyMedium)
                    collection.image?.let { image ->
                        Text("${image.license} · ${image.attribution}", style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(L.s(R.string.bach_entries_count, collection.entries.size),
                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        items(collection.entries) { entry ->
            val open = entry.workId
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surface,
                onClick = if (open != null) ({ openWork(open) }) else ({ }),
                enabled = open != null,
            ) {
                Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    entry.number?.let {
                        Text(L.fixed(it.toString()), Modifier.width(22.dp), style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(entry.title, style = MaterialTheme.typography.bodyMedium)
                        Text(listOf(entry.composer, entry.bwv).filter { it.isNotBlank() }.joinToString(" · "),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (entry.confidence != "secure") {
                        Text(L.s(if (entry.confidence == "doubtful") R.string.bach_doubtful else R.string.bach_attributed),
                            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Work detail: overview, progress and movement grid
// ---------------------------------------------------------------------------------------------

@Composable internal fun BachWorkScreen(workId: String, back: () -> Unit) {
    val catalogue = rememberBachCatalogue()
    val app = LocalContext.current.appContainer
    val scope = rememberCoroutineScope()
    if (catalogue == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    val work = catalogue.work(workId)
    if (work == null) {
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
                fallbackToComposer = false,
                description = work.title,
                placeholderHeight = 120.dp,
                contentScale = ContentScale.Fit,
            )
        }
        item {
            Text(work.title, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.semantics { heading() })
            Text(listOf(catalogue.composer.name, work.bwv, work.key).filter { it.isNotBlank() }.joinToString(" · "),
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
                    trackColor = MaterialTheme.colorScheme.primary.copy(alpha = .14f),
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
        item {
            val selected = units.firstOrNull { it.id == openMovement } ?: units.first()
            val status = progress.firstOrNull { it.movementId == selected.id }?.status ?: LearningStatus.PLANNED
            Surface(onClick = { openMovement = selected.id }, modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surface) {
                Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(selected.title, style = MaterialTheme.typography.titleSmall)
                        Text(L.s(R.string.bach_parts_hint), style = MaterialTheme.typography.labelSmall,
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

@Composable private fun MovementTile(movement: BachMovement, status: LearningStatus, modifier: Modifier, open: () -> Unit) {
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
@Composable private fun MovementPopup(
    work: BachWork,
    movement: BachMovement,
    catalogue: BachCatalogue,
    movements: MovementRepository,
    onClose: () -> Unit,
) {
    val width = LocalConfiguration.current.screenWidthDp
    val content: @Composable () -> Unit = {
        MovementPopupContent(work, movement, catalogue, movements, onClose)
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
    work: BachWork,
    movement: BachMovement,
    catalogue: BachCatalogue,
    movements: MovementRepository,
    onClose: () -> Unit,
) {
    val progress by movements.progress(work.id).collectAsStateWithLifecycle(emptyList())
    val status = progress.firstOrNull { it.movementId == movement.id }?.status ?: LearningStatus.PLANNED
    val history by movements.sessions(movement.id).collectAsStateWithLifecycle(emptyList())
    val scope = rememberCoroutineScope()
    val app = LocalContext.current.appContainer
    var editing by remember { mutableStateOf(false) }
    var adding by remember { mutableStateOf(false) }
    val total = history.sumOf { it.durationMillis }
    val days = history.mapNotNull { it.practiceDay }.distinct().size

    Column(Modifier.fillMaxWidth().heightIn(max = 640.dp).verticalScroll(rememberScrollState())
        .padding(horizontal = 18.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(JournalSpace.medium)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(L.s(R.string.bach_work_reference, catalogue.set(work.set)?.title ?: work.title, work.bwv),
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
                fallbackToComposer = false,
                description = work.title,
                placeholderHeight = 72.dp,
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(movement.title, style = MaterialTheme.typography.headlineSmall)
                Text(L.s(R.string.bach_movement_of, movement.position, work.practiceMovements.size),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(work.title, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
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

@Composable private fun AddSessionDialog(onDismiss: () -> Unit, onConfirm: (Int) -> Unit) {
    var minutes by remember { mutableIntStateOf(20) }
    val presets = listOf(10, 15, 20, 30, 45, 60)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(L.s(R.string.bach_add_practice)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(L.s(R.string.bach_practice_duration), style = MaterialTheme.typography.bodyMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    presets.forEach { preset ->
                        val selected = preset == minutes
                        Surface(
                            onClick = { minutes = preset },
                            shape = RoundedCornerShape(50),
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                        ) { Text(L.s(R.string.bach_minutes_short, preset), Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(minutes) }) { Text(L.s(R.string.bach_save_session)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(L.s(R.string.bach_cancel)) } },
    )
}

