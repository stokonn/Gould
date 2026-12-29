package com.opus.piano.ui

import com.opus.piano.appContainer
import com.opus.piano.i18n.L
import com.opus.piano.R
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.opus.piano.data.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Detail for one saved Repertoire entry. Curated works open their shared [CatalogueWorkScreen]
 * when selected in the Library; this screen remains the saved-record detail with notes, editing,
 * practice, status, metrics and history.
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
    // catalogWorkId column. Resolve both exact identifiers through the canonical catalogue.
    val linkedWorkId by produceState<String?>(null, pieceId) {
        value = withContext(Dispatchers.IO) {
            runCatching { context.appContainer.catalogueRepertoire.catalogueWorkIds(listOf(pieceId))[pieceId] }.getOrNull()
        }
    }
    val directId = personal?.catalogWorkId?.takeIf { it.isNotBlank() }
    val candidates = listOfNotNull(directId, linkedWorkId).distinct()
    val work = candidates.firstNotNullOfOrNull { id -> catalogues?.work(id) }
    val resolvedId = work?.id ?: candidates.firstOrNull()
    val composer = work?.let { w -> catalogues?.catalogueOfWork(w.id)?.composer }
    val legacy by catalog.snapshot.collectAsStateWithLifecycle()
    val legacyWork = resolvedId?.let { id -> legacy.works.firstOrNull { it.id == id } }
    val legacyComposer = legacyWork?.composerId?.let { id -> legacy.composers.firstOrNull { it.id == id } }
    val title = personal?.title
    val composerName = personal?.composer?.ifBlank { composer?.name ?: legacyComposer?.name.orEmpty() }.orEmpty()
    var editor by rememberSaveable { mutableStateOf(false) }
    val movementLinks by context.appContainer.movements.sessionLinks().collectAsStateWithLifecycle(emptyList())
    val sessions = remember(library.sessions, library.parts, library.links, personal, resolvedId, movementLinks) {
        PracticeInsights.forWork(
            library.sessions, library.parts, personal?.id, resolvedId, library.links, movementLinks,
            listOfNotNull(resolvedId).toSet(),
        )
    }
    val totalMillis = sessions.sumOf { it.durationMillis }
    val lastSession = sessions.firstOrNull()

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item { CatalogBack(L.s(R.string.msg_the_composition_53cf), back) }
        if (title == null || personal == null) {
            item {
                if (library.loading) Text(L.s(R.string.msg_loading_composition_03a3), color = MaterialTheme.colorScheme.onSurfaceVariant)
                else Panel {
                    SectionTitle(L.s(R.string.msg_composition_unavailable_9973))
                    Text(L.s(R.string.msg_this_work_has_no_saved_information_on_this_d_c958), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        } else {
            resolvedId?.let { workId -> item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    CompositionArtwork(workId, composer?.id, Modifier.fillMaxWidth().aspectRatio(16f / 9f), cornerRadius = 20.dp,
                        fallbackToComposer = true, description = title, placeholderHeight = 96.dp,
                        contentScale = ContentScale.Fit)
                    WorkArtworkCreditAction(workId, composer?.id, true)
                }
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
                val cells = listOfNotNull(
                    (work?.workType ?: legacyWork?.genre)?.takeIf { it.isNotBlank() }?.let { L.fixed(it) to L.s(R.string.msg_genre_2aa3) },
                    (work?.catalogLabel ?: legacyWork?.catalogLabel)?.takeIf { it.isNotBlank() }?.to(L.s(R.string.discover_field_catalogue)),
                    personal.musicalEra.takeIf { it.isNotBlank() }?.let { L.fixed(it) to L.s(R.string.discover_field_period) },
                )
                if (cells.isNotEmpty()) EditorialMetadata(cells)
            }
            val overview = work?.originalTitle ?: legacyWork?.subtitle
            if (!overview.isNullOrBlank() || !personal.notes.isNullOrBlank()) item { EditorialSectionHeader(L.s(R.string.label_overview)) }
            if (!overview.isNullOrBlank()) item { Text(overview, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            if (!personal.notes.isNullOrBlank()) item { Text(personal.notes, style = MaterialTheme.typography.bodyMedium) }

            // One clear "Your practice" surface. It owns the current state, the primary action,
            // the practice information and the single history destination.
            item {
                JournalHeroCard {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(L.s(R.string.msg_your_practice_e682), style = MaterialTheme.typography.labelSmall,
                            color = LocalJournalSemantics.current.action, modifier = Modifier.weight(1f))
                        StateBadge(personal.status)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(L.fixed(personal.status.label), style = MaterialTheme.typography.headlineSmall,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        PracticeMetric(Modifier.weight(1f), Icons.Outlined.Schedule,
                            localizedPracticeTime(totalMillis), L.s(R.string.label_total_practice))
                        PracticeMetric(Modifier.weight(1f), Icons.Outlined.History,
                            L.quantity(R.plurals.sessions_count, sessions.size), L.s(R.string.label_practice_sessions))
                    }
                    Spacer(Modifier.height(12.dp))
                    JournalPrimaryButton(onClick = { practice(personal) }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                        Icon(Icons.Outlined.PlayArrow, null)
                        Spacer(Modifier.width(6.dp))
                        Text(L.s(R.string.select_in_practice))
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        JournalTextButton(onClick = { editor = true }, contentPadding = PaddingValues(horizontal = 0.dp)) {
                            Icon(Icons.Outlined.Edit, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(L.s(R.string.msg_edit_your_repertoire_entry_4636))
                        }
                    }
                }
            }
            item {
                JournalCard {
                    Text(L.s(R.string.msg_learning_status_30b8), style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(6.dp))
                    Choice(L.s(R.string.msg_learning_status_30b8), LearningStatus.entries.map { it.label }, personal.status.label) { label ->
                        model.save(personal.copy(status = LearningStatus.entries.first { it.label == label })) {}
                    }
                }
            }
            item {
                JournalCard {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(L.s(R.string.msg_practice_history_76e7), style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.weight(1f))
                        JournalTextButton(onClick = { history(personal.id, resolvedId) }, contentPadding = PaddingValues(horizontal = 8.dp)) {
                            Text(L.s(R.string.msg_view_all_efd8), style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    if (sessions.isEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        Text(L.s(R.string.msg_no_sessions_yet_your_practice_will_appear_he_37e7),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        lastSession?.let {
                            Spacer(Modifier.height(4.dp))
                            Text(L.s(R.string.profile_last_practice, localDateTime(it.completedAt)),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Spacer(Modifier.height(8.dp))
                        sessions.take(3).forEachIndexed { index, attributed ->
                            if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .45f))
                            val parent = library.sessions.firstOrNull { it.id == attributed.id } ?: attributed
                            SessionRow(parent, library.summary.partsBySession[parent.id].orEmpty())
                        }
                    }
                }
            }
        }
    }
    if (editor && personal != null) PieceEditor(personal, { editor = false }, model::save)
}

@Composable private fun PracticeMetric(modifier: Modifier, icon: androidx.compose.ui.graphics.vector.ImageVector, value: String, label: String) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(icon, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
        Column {
            Text(value, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}
