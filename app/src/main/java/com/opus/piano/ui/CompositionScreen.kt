package com.opus.piano.ui

import com.opus.piano.appContainer
import com.opus.piano.i18n.L
import com.opus.piano.R
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.opus.piano.data.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Detail for one saved Repertoire entry.
 *
 * Curated Bach/Chopin works open their shared [CatalogueWorkScreen] instead; this screen is the
 * general piece detail, so it never fetches provider data. Catalogue label, original title and
 * composer identity come from the canonical bundled catalogues when the entry is linked to one,
 * and everything else is the user's own repertoire data.
 */
@Composable fun CompositionScreen(
    pieceId: Long,
    library: LibraryState,
    catalog: CatalogViewModel,
    model: OpusViewModel,
    back: () -> Unit,
    composerPage: (String) -> Unit,
    history: (Long?, String?) -> Unit,
    practice: (Piece) -> Unit,
) {
    val personal = library.pieces.firstOrNull { it.id == pieceId }
    val context = LocalContext.current
    val catalogues = rememberComposerCatalogues()
    // A saved 0.18 piece stores its catalogue link in the identity evidence, not in the legacy
    // catalogWorkId column; resolve it so the composition's own artwork can be shown.
    val linkedWorkId by produceState<String?>(null, pieceId) {
        value = withContext(Dispatchers.IO) {
            runCatching { context.appContainer.catalogueRepertoire.catalogueWorkIds(listOf(pieceId))[pieceId] }.getOrNull()
        }
    }
    val sourceId = personal?.catalogWorkId?.takeIf { it.isNotBlank() } ?: linkedWorkId
    val work = sourceId?.let { id -> catalogues?.work(id) }
    val composer = work?.id?.let { id -> catalogues?.catalogueOfWork(id)?.composer }
    // Pieces saved before the bundled catalogue keep their label and composer name in the
    // persisted legacy snapshot; never fetch it again, only read what is already on the device.
    val legacy by catalog.snapshot.collectAsStateWithLifecycle()
    val legacyWork = sourceId?.let { id -> legacy.works.firstOrNull { it.id == id } }
    val legacyComposer = legacyWork?.composerId?.let { id -> legacy.composers.firstOrNull { it.id == id } }
    val title = personal?.title
    val composerName = personal?.composer?.ifBlank { composer?.name ?: legacyComposer?.name.orEmpty() }.orEmpty()
    var editor by rememberSaveable { mutableStateOf(false) }
    val sessions = remember(library.sessions, library.parts, library.links, personal, sourceId) {
        PracticeInsights.forPiece(library.sessions, library.parts, personal?.id, sourceId, library.links)
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item { CatalogBack(L.s(R.string.msg_the_composition_53cf), back) }
        if (title == null) {
            item {
                if (library.loading) Text(L.s(R.string.msg_loading_composition_03a3), color = MaterialTheme.colorScheme.onSurfaceVariant)
                else Panel { SectionTitle(L.s(R.string.msg_composition_unavailable_9973)); Text(L.s(R.string.msg_this_work_has_no_saved_information_on_this_d_c958), color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        } else {
            sourceId?.let { workId -> item {
                // The work's own artwork only; a composer photograph is never presented as a cover.
                CompositionArtwork(workId, composer?.id, Modifier.fillMaxWidth().aspectRatio(16f / 9f), cornerRadius = 20.dp, fallbackToComposer = false, description = title, placeholderHeight = 96.dp, contentScale = ContentScale.Fit)
            } }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(title, style = MaterialTheme.typography.headlineMedium, maxLines = 4, overflow = TextOverflow.Ellipsis)
                    if (composerName.isNotBlank()) Text(composerName,
                        style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        modifier = if (composer != null) Modifier.clickable(role = Role.Button, onClickLabel = L.s(R.string.msg_explore_composer_e4ca)) { composerPage(composer.id) } else Modifier)
                    val catalogue = (work?.catalogLabel ?: legacyWork?.catalogLabel).orEmpty().takeUnless { catalogText(title).contains(catalogText(it)) }.orEmpty()
                    if (catalogue.isNotBlank()) Text(catalogue, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(L.fixed(personal.status.label), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    JournalPrimaryButton(onClick = { practice(personal) }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(L.s(R.string.select_in_practice)) }
                }
            }
            item {
                val cells = listOfNotNull(
                    (work?.workType ?: legacyWork?.genre)?.takeIf { it.isNotBlank() }?.let { L.fixed(it) to L.s(R.string.msg_genre_2aa3) },
                    (work?.catalogLabel ?: legacyWork?.catalogLabel)?.takeIf { it.isNotBlank() }?.to(L.s(R.string.discover_field_catalogue)),
                    personal.musicalEra.takeIf { it.isNotBlank() }?.let { L.fixed(it) to L.s(R.string.discover_field_period) },
                )
                if (cells.isNotEmpty()) EditorialMetadata(cells)
            }
            val overview = work?.originalTitle ?: legacyWork?.subtitle
            if (!overview.isNullOrBlank() || !personal.notes.isNullOrBlank()) item { EditorialSectionHeader(L.fixed("Overview")) }
            if (!overview.isNullOrBlank()) item { Text(overview, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            if (!personal.notes.isNullOrBlank()) item { Text(personal.notes, style = MaterialTheme.typography.bodyMedium) }
            item {
                Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surface) {
                    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(L.s(R.string.msg_my_practice_0448), style = MaterialTheme.typography.titleSmall)
                        Text("${localizedPracticeTime(sessions.sumOf { it.durationMillis })} · ${L.quantity(R.plurals.sessions_count, sessions.size)}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                        sessions.firstOrNull()?.let { Text(localDateTime(it.completedAt), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        JournalTextButton(onClick = { history(personal.id, sourceId) }) { Text(L.s(R.string.msg_practice_history_76e7)) }
                    }
                }
            }
            item {
                Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surface) {
                    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(L.s(R.string.msg_your_practice_e682), style = MaterialTheme.typography.titleSmall)
                        Choice(L.s(R.string.msg_learning_status_30b8), LearningStatus.entries.map { it.label }, personal.status.label) { label -> model.save(personal.copy(status = LearningStatus.entries.first { it.label == label })) {} }
                        JournalPrimaryButton(onClick = { practice(personal) }) { Text(L.s(R.string.select_in_practice)) }
                        JournalTextButton(onClick = { editor = true }) { Text(L.s(R.string.msg_edit_your_repertoire_entry_4636)) }
                    }
                }
            }
            items(sessions.take(3), key = { it.id }) { attributed ->
                val parent = library.sessions.first { it.id == attributed.id }
                SessionRow(parent, library.summary.partsBySession[parent.id].orEmpty())
            }
            item { JournalTextButton(onClick = { history(personal.id, sourceId) }) { Text(L.s(R.string.msg_practice_history_4d00)) } }
        }
    }
    if (editor && personal != null) PieceEditor(personal, { editor = false }, model::save)
}
