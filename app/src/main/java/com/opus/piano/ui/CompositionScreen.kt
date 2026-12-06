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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.opus.piano.data.*

@OptIn(ExperimentalLayoutApi::class)
@Composable fun CompositionScreen(workId: String?, pieceId: Long?, catalogModel: CatalogViewModel,
    library: LibraryState, model: OpusViewModel, back: () -> Unit, composerPage: (String) -> Unit, history: (Long?, String?) -> Unit, practice: (Piece) -> Unit) {
    val snapshot by catalogModel.snapshot.collectAsStateWithLifecycle()
    val page by catalogModel.work.collectAsStateWithLifecycle()
    val adding by catalogModel.adding.collectAsStateWithLifecycle()
    val personal = library.pieces.firstOrNull { if (pieceId != null) it.id == pieceId else it.catalogWorkId == workId }
    // A saved 0.18 piece stores its catalogue link in the identity evidence, not in the legacy
    // catalogWorkId column; resolve it so the composition's own artwork can be shown.
    val context = androidx.compose.ui.platform.LocalContext.current
    val linkedWorkId by produceState<String?>(null, pieceId, workId) {
        value = if (pieceId != null && workId == null) {
            val catalogue = context.appContainer.catalogueRepertoire
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching { catalogue.catalogueWorkIds(listOf(pieceId))[pieceId] }.getOrNull()
            }
        } else null
    }
    val sourceId = workId ?: personal?.catalogWorkId ?: linkedWorkId
    val work = snapshot.works.firstOrNull { it.id == sourceId }
    // Identity-based lookup: two composers may share a display name, so only the work's stored
    // composer reference decides which composer screen opens.
    val composer = compositionComposer(work, snapshot.composers)
    val composerTarget = work?.composerId
    val title = if (pieceId != null) personal?.title ?: work?.title else work?.title ?: personal?.title
    val composerName = if (pieceId != null) personal?.composer ?: composer?.name.orEmpty() else composer?.name ?: personal?.composer.orEmpty()
    val key = sourceId?.let { "catalog:$it" } ?: pieceId?.let { "piece:$it" }
    var editor by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(sourceId) { if (pieceId == null) sourceId?.let { catalogModel.loadWork(it) } }
    val sessions=remember(library.sessions,library.parts,library.links,personal,sourceId) { PracticeInsights.forPiece(library.sessions,library.parts,personal?.id,sourceId,library.links) }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item { CatalogBack(L.s(R.string.msg_the_composition_53cf), back) }
        if (sourceId != null && page.loading) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        if (title == null) {
            if (library.loading || (sourceId != null && page.loading)) item { Text(L.s(R.string.msg_loading_composition_03a3), color = MaterialTheme.colorScheme.onSurfaceVariant) }
            else item { Panel { SectionTitle(L.s(R.string.msg_composition_unavailable_9973)); Text(L.s(R.string.msg_this_work_has_no_saved_information_on_this_d_c958), color = MaterialTheme.colorScheme.onSurfaceVariant) } }
        } else {
            // Header: verified title, composer attribution and catalogue designation; artwork only
            // from the real licensed portrait pipeline, with a graceful fallback (Stage 7A).
            // Rectangular work artwork, near the top. The detail screen never substitutes the
            // composer's photograph for missing work artwork; the shared neutral fallback is used.
            // Keyed by the composition's own catalogue id, which is present even when the legacy
            // personal catalogue has no row for it. Never switched to the composer's portrait.
            sourceId?.let { workId -> item {
                // The whole licensed picture is shown inside the same rounded slot; `Fit` avoids
                // cropping a 16:9 hero that is wider or narrower than the 1.78 slot.
                CompositionArtwork(workId, composer?.id, Modifier.fillMaxWidth().aspectRatio(16f / 9f), cornerRadius = 20.dp, fallbackToComposer = false, description = title, placeholderHeight = 96.dp, contentScale = ContentScale.Fit)
            } }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(JournalSpace.medium)) {
                    // No second image tile: the composition's own artwork already heads the page,
                    // and a composer portrait is never presented as this composition's cover.
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(title, style = MaterialTheme.typography.headlineMedium, maxLines = 4, overflow = TextOverflow.Ellipsis)
                        if (composerName.isNotBlank()) Text(composerName,
                            style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary, maxLines = 2, overflow = TextOverflow.Ellipsis,
                            modifier = if (composerTarget != null) Modifier.clickable(role = Role.Button, onClickLabel = L.s(R.string.msg_explore_composer_e4ca)) { composerPage(composerTarget) } else Modifier)
                        val catalogue = work?.catalogLabel.orEmpty().takeUnless { catalogText(title).contains(catalogText(it)) }.orEmpty()
                        if (catalogue.isNotBlank()) Text(catalogue, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            // Prominent primary action: practice selection for saved pieces, otherwise add to
            // repertoire with the existing duplicate prevention (UUID-safe catalogModel.add).
            if (personal != null) item {
                // Status label, primary action and its meaning stay one visual group (Stage 7A).
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(L.fixed(personal.status.label), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    JournalPrimaryButton(onClick = { practice(personal) }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(L.s(R.string.select_in_practice)) }
                }
            } else if (work != null && composer != null) item {
                val already = alreadyAdded(work, composer, library.pieces)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    JournalPrimaryButton(onClick = { catalogModel.add(work, composer) }, enabled = !already && work.id !in adding, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                        Text(if (already) L.s(R.string.msg_already_in_repertoire_eac8) else if (work.id in adding) L.s(R.string.msg_adding_ffb2) else L.s(R.string.msg_add_to_repertoire_f27e))
                    }
                    Text(L.s(R.string.msg_some_works_share_a_title_check_the_composer_a406), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            // Compact verified-metadata row: only fields that actually exist (Stage 7A).
            item {
                val cells = listOf(
                    (composer?.epoch?.let(L::fixed) ?: personal?.musicalEra.orEmpty()) to L.s(R.string.discover_field_period),
                    (work?.genre?.let(L::fixed) ?: personal?.genre.orEmpty()) to L.s(R.string.msg_genre_2aa3),
                    work?.catalogLabel.orEmpty() to L.s(R.string.discover_field_catalogue)
                ).filter { it.first.isNotBlank() }
                EditorialMetadata(cells)
            }
            if(!work?.subtitle.isNullOrBlank() || !personal?.notes.isNullOrBlank())item { EditorialSectionHeader(L.fixed("Overview")) }
            if (!work?.subtitle.isNullOrBlank()) item { Text(work!!.subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            if (!personal?.notes.isNullOrBlank()) item { Text(personal!!.notes, style = MaterialTheme.typography.bodyMedium) }
            item {
                Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surface) {
                    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(L.s(R.string.msg_my_practice_0448), style = MaterialTheme.typography.titleSmall)
                        Text("${localizedPracticeTime(sessions.sumOf { it.durationMillis })} · ${L.quantity(R.plurals.sessions_count, sessions.size)}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                        sessions.firstOrNull()?.let { Text(localDateTime(it.completedAt), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        JournalTextButton(onClick = { history(personal?.id, sourceId) }) { Text(L.s(R.string.msg_practice_history_76e7)) }
                    }
                }
            }
            if(composer!=null || sourceId!=null)item { EditorialSectionHeader(L.s(R.string.stage7a_sources_references)) }
            if (composer != null) item { JournalTextButton(onClick = { composerPage(composer.id) }) { Text(L.s(R.string.msg_explore_composer_e4ca)) } }
            if (personal != null) {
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
                item { JournalTextButton(onClick = { history(personal?.id, sourceId) }) { Text(L.s(R.string.msg_practice_history_4d00)) } }
            }
        }
        if (sourceId != null && page.id == sourceId) {
            page.error?.let { message -> item { CatalogFeedback(message) { catalogModel.loadWork(sourceId, true) } } }
            page.warning?.let { message -> item { CatalogFeedback(message) { catalogModel.loadWork(sourceId, true) } } }
            item { CacheCaption(page.fetchedAt); SourceLink(L.s(R.string.msg_source_open_opus_public_domain_9285), "https://api.openopus.org/work/detail/$sourceId.json") }
        }
    }
    if (editor && personal != null) PieceEditor(personal, { editor = false }, model::save)
}
@Composable private fun MetadataLine(label: String, value: String) {
    if(value.isNotBlank()) Column(verticalArrangement=Arrangement.spacedBy(3.dp)) { Text(L.fixed(label).uppercase(),style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.primary);Text(value,color=MaterialTheme.colorScheme.onSurface) }
}
