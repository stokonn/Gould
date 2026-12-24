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

/** Semantic movement-state colours: independent of the selected theme accent, legible in every palette. */
@Composable internal fun movementStateColor(status: LearningStatus): Color {
    val semantics = LocalJournalSemantics.current
    return when (status) {
        LearningStatus.PLANNED -> semantics.learningPlanned
        LearningStatus.LEARNING -> semantics.learningLearning
        LearningStatus.POLISHING -> semantics.learningPolishing
        LearningStatus.READY -> semantics.learningReady
    }
}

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

@Composable internal fun StateBadge(status: LearningStatus) {
    Surface(shape = RoundedCornerShape(50), color = movementStateColor(status).copy(alpha = .14f)) {
        Text(movementStateShortLabel(status), Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelMedium, color = movementStateColor(status))
    }
}

internal data class ComposerCatalogueLoad(val loading: Boolean, val catalogues: ComposerCatalogues?)

/**
 * Distinguishes an in-flight asset read from a completed failure, so Discover can wait before
 * choosing between a curated composer page and the generic MusicBrainz artist page.
 */
@Composable internal fun rememberComposerCatalogueLoad(): ComposerCatalogueLoad {
    val context = LocalContext.current
    val state by produceState(ComposerCatalogueLoad(true, null)) {
        value = ComposerCatalogueLoad(true, null)
        val loaded = withContext(Dispatchers.IO) { runCatching { ComposerCatalogues.load(context) }.getOrNull() }
        value = ComposerCatalogueLoad(false, loaded)
    }
    return state
}

/** Loads every reviewed composer catalogue off the main thread; a parse problem is shown, never faked. */
@Composable internal fun rememberComposerCatalogues(): ComposerCatalogues? = rememberComposerCatalogueLoad().catalogues

// ---------------------------------------------------------------------------------------------
// Composer profile content (below the unchanged existing hero header)
// ---------------------------------------------------------------------------------------------

internal fun androidx.compose.foundation.lazy.LazyListScope.composerCatalogueItems(
    catalogue: ComposerCatalogue,
    language: String,
    openWork: (String) -> Unit,
    openCollection: (String) -> Unit,
) {
    item { EditorialSectionHeader(L.s(R.string.bach_about)) }
    if (catalogue.composer.biography.isNotBlank()) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(catalogue.composer.biography, style = MaterialTheme.typography.bodyMedium)
                if (catalogue.composer.biographyLanguage != language) {
                    Text(L.s(R.string.bach_bio_language), style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    } else {
        item {
            JournalCardSurface {
                Text(
                    L.s(R.string.composer_profile_no_biography),
                    Modifier.fillMaxWidth().padding(14.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
    val essentials = catalogue.composer.essentials.ifEmpty {
        buildList<CuratedEssential> {
            catalogue.composer.birth.takeIf { it.isNotBlank() }?.let { add(CuratedEssential(L.s(R.string.composer_profile_born), composerDate(it))) }
            catalogue.composer.death.takeIf { it.isNotBlank() }?.let { add(CuratedEssential(L.s(R.string.composer_profile_died), composerDate(it))) }
            catalogue.composer.epoch.takeIf { it.isNotBlank() }?.let { add(CuratedEssential(L.s(R.string.discover_field_period), favoritePeriodLabel(it))) }
        }
    }
    if (essentials.isNotEmpty()) item {
        JournalCardSurface {
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                essentials.forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(row.label, Modifier.width(92.dp), style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(row.value, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
    if (catalogue.collections.isNotEmpty()) {
        item {
            EditorialSectionHeader(
                L.s(R.string.bach_collections),
                catalogue.collectionsSubtitle.ifBlank { L.s(R.string.bach_collections_subtitle) },
            )
        }
        // Two per row keeps the cards readable with any number of collections.
        catalogue.collections.chunked(2).forEachIndexed { index, pair ->
            item(key = "collections-$index") {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    pair.forEach { collection ->
                        CollectionCard(collection, catalogue.assetDir, Modifier.weight(1f)) { openCollection(collection.id) }
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
    if (catalogue.works.isEmpty()) {
        item { EditorialSectionHeader(L.s(R.string.bach_works)) }
        item {
            JournalCardSurface {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(L.s(R.string.composer_profile_works_empty_title), style = MaterialTheme.typography.titleSmall)
                    Text(L.s(R.string.composer_profile_works_empty_body), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    } else {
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
}

private fun composerDate(raw: String): String =
    runCatching { java.time.LocalDate.parse(raw.take(10)) }.getOrNull()
        ?.let { java.time.format.DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.LONG).withLocale(L.locale).format(it) }
        ?: raw

/** Factual hero subtitle: period and lifespan when the catalogue knows them. */
internal fun composerProfileSubtitle(catalogue: ComposerCatalogue?): String? {
    catalogue ?: return null
    val years = if (catalogue.composer.birth.length >= 4 && catalogue.composer.death.length >= 4) {
        L.s(R.string.composer_years, catalogue.composer.birth.take(4), catalogue.composer.death.take(4))
    } else null
    return listOfNotNull(
        catalogue.composer.epoch.takeIf { it.isNotBlank() }?.let(::favoritePeriodLabel),
        years,
    ).joinToString(" · ").takeIf { it.isNotBlank() }
}

@Composable private fun CollectionCard(collection: CuratedCollection, assetDir: String, modifier: Modifier, open: () -> Unit) {
    val context = LocalContext.current
    val bitmap by produceState<android.graphics.Bitmap?>(null, collection.id) {
        value = withContext(Dispatchers.IO) {
            runCatching { context.assets.open(collection.image?.asset ?: "$assetDir/${collection.id}.jpg").use { android.graphics.BitmapFactory.decodeStream(it) } }.getOrNull()
        }
    }
    JournalCardSurface(onClick = open, modifier = modifier) {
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
                Text(collection.title, style = MaterialTheme.typography.titleSmall, maxLines = 2,
                    minLines = 1, overflow = TextOverflow.Ellipsis)
                Text(L.s(R.string.bach_collection), style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable private fun WorkCard(work: CuratedWork, modifier: Modifier, open: () -> Unit) {
    JournalCardSurface(onClick = open, modifier = modifier) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(work.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(work.catalogLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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

