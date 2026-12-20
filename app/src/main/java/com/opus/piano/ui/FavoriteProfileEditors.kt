package com.opus.piano.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.opus.piano.AppContainer
import com.opus.piano.appContainer
import com.opus.piano.data.FavoritePeriods
import com.opus.piano.data.FavoriteWorks
import com.opus.piano.data.catalogue.CatalogueAccess
import com.opus.piano.data.catalogue.CatalogueEntity
import com.opus.piano.data.catalogue.CatalogueRowInfo
import com.opus.piano.data.catalogue.SearchFilter
import com.opus.piano.i18n.L
import com.opus.piano.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

internal data class FavoriteWorkInfo(
    val id: String,
    val title: String,
    val composer: String,
    val available: Boolean,
)

private suspend fun resolveFavoriteWork(app: AppContainer, id: String): FavoriteWorkInfo {
    val detail = try { app.discover.detail(id) } catch (c: CancellationException) { throw c } catch (_: Exception) { null }
    val value = (detail as? CatalogueAccess.Available)?.value
        ?: return FavoriteWorkInfo(id, "", "", false)
    val composers = value.relationships
        .filter { it.first.type == "credit" && it.second.kind == "artist" }
        .map { it.second.title }
        .filter { it.isNotBlank() }
        .distinct()
    return FavoriteWorkInfo(id, value.entity.title, composers.joinToString(", "), true)
}

/** Predefined period label; unknown historical values pass through unchanged. */
internal fun favoritePeriodLabel(period: String): String = when (period) {
    "Medieval" -> L.s(R.string.period_medieval)
    "Renaissance" -> L.s(R.string.period_renaissance)
    "Baroque" -> L.s(R.string.period_baroque)
    "Classical" -> L.s(R.string.period_classical)
    "Romantic" -> L.s(R.string.period_romantic)
    "Impressionism and Turn of the Century" -> L.s(R.string.period_impressionism_turn)
    "Impressionist" -> L.s(R.string.period_impressionist)
    "Modernism and 20th Century" -> L.s(R.string.period_modernism_20c)
    "Modern" -> L.s(R.string.period_modern)
    "Contemporary and Neoclassical" -> L.s(R.string.period_contemporary_neoclassical)
    "Ragtime, Jazz and American Music" -> L.s(R.string.period_ragtime_jazz)
    else -> L.fixed(period)
}

/**
 * Searchable bundled-catalogue work selector. It stores canonical catalogue work IDs in the
 * existing profile field; titles and composers are always resolved from the catalogue at display
 * time, so a missing catalogue entry degrades gracefully instead of losing the stored ID.
 */
@Composable internal fun FavoriteWorksEditor(storedValue: String, enabled: Boolean, change: (String) -> Unit) {
    val app = LocalContext.current.appContainer
    val ids = remember(storedValue) { FavoriteWorks.decode(storedValue) }
    val legacy = remember(storedValue) { FavoriteWorks.legacyText(storedValue) }
    var query by rememberSaveable { mutableStateOf("") }
    var results by remember { mutableStateOf(emptyList<CatalogueEntity>()) }
    var rowInfo by remember { mutableStateOf(emptyMap<String, CatalogueRowInfo>()) }
    var loading by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val details by produceState<Map<String, FavoriteWorkInfo>>(emptyMap(), ids) {
        value = withContext(Dispatchers.IO) { ids.associateWith { resolveFavoriteWork(app, it) } }
    }
    LaunchedEffect(query, enabled) {
        val trimmed = query.trim()
        if (!enabled || trimmed.isEmpty()) {
            results = emptyList(); rowInfo = emptyMap(); loading = false; failed = false
            return@LaunchedEffect
        }
        delay(250)
        loading = true; failed = false
        try {
            val page = withContext(Dispatchers.IO) { app.discover.page(trimmed, SearchFilter("works")) }
            results = page.items
            rowInfo = page.rowInfo
            loading = false
        } catch (c: CancellationException) {
            throw c
        } catch (_: Exception) {
            results = emptyList(); rowInfo = emptyMap(); failed = true; loading = false
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(L.s(R.string.favorite_works), style = MaterialTheme.typography.titleMedium)
        if (legacy != null) {
            FavoriteWorkRow(title = legacy, composer = "", removeLabel = L.s(R.string.favorite_works_remove, legacy), enabled = enabled) {
                change("")
            }
        }
        ids.forEach { id ->
            val info = details[id]
            val title = if (info?.available == true) info.title else L.s(R.string.favorite_works_unavailable)
            FavoriteWorkRow(
                title = title,
                composer = info?.composer.orEmpty(),
                removeLabel = L.s(R.string.favorite_works_remove, title),
                enabled = enabled,
                testTag = "favorite-work-selected-$id",
            ) { change(FavoriteWorks.remove(storedValue, id)) }
        }
        if (legacy == null && ids.isEmpty()) {
            Text(L.s(R.string.favorite_works_none), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (ids.size >= FavoriteWorks.MAX_WORKS) {
            Text(L.s(R.string.favorite_works_max, FavoriteWorks.MAX_WORKS),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        OutlinedTextField(
            query,
            { query = it.take(80) },
            label = { Text(L.s(R.string.favorite_works_search)) },
            leadingIcon = { Icon(Icons.Outlined.Search, null) },
            enabled = enabled,
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("favorite-works-search"),
        )
        if (loading) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                Text(L.s(R.string.favorite_works_loading), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else if (failed) {
            Text(L.s(R.string.favorite_works_failed), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error)
        } else if (query.isNotBlank() && results.isEmpty()) {
            Text(L.s(R.string.favorite_works_empty), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else if (results.isNotEmpty()) {
            Column(Modifier.fillMaxWidth().heightIn(max = 220.dp).verticalScroll(rememberScrollState())) {
                results.forEach { entity ->
                    val selected = entity.id in ids
                    val info = rowInfo[entity.id]
                    val composer = info?.composers.orEmpty().filter { it.isNotBlank() }.joinToString(", ")
                    val title = entity.title
                    val canAdd = enabled && !selected && ids.size < FavoriteWorks.MAX_WORKS &&
                        FavoriteWorks.fits(ids + entity.id)
                    Surface(
                        onClick = {
                            if (!selected && enabled) {
                                val next = FavoriteWorks.add(storedValue, entity.id)
                                if (FavoriteWorks.decode(next).size <= FavoriteWorks.MAX_WORKS &&
                                    next.length <= FavoriteWorks.FIELD_LIMIT) change(next)
                            }
                        },
                        enabled = enabled && !selected,
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth().testTag("favorite-work-result-${entity.id}"),
                    ) {
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 6.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(title, style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                                if (composer.isNotBlank()) {
                                    Text(composer, style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            if (selected) {
                                Icon(Icons.Outlined.Check, L.s(R.string.favorite_works_selected, title),
                                    tint = MaterialTheme.colorScheme.primary)
                            } else {
                                Icon(Icons.Outlined.Add, L.s(R.string.favorite_works_add, title),
                                    tint = if (canAdd) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = .45f))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable private fun FavoriteWorkRow(
    title: String,
    composer: String,
    removeLabel: String,
    enabled: Boolean,
    testTag: String? = null,
    remove: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth().then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 12.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (composer.isNotBlank()) {
                    Text(composer, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            IconButton(onClick = remove, enabled = enabled) {
                Icon(Icons.Outlined.Close, removeLabel)
            }
        }
    }
}

/**
 * Single-choice predefined period list. The stored profile model has one `favoriteEra` string,
 * so a single selection is the supported preference; tapping the selected row clears it.
 */
@Composable internal fun FavoritePeriodSelector(value: String, enabled: Boolean, change: (String) -> Unit) {
    val app = LocalContext.current.appContainer
    var loaded by remember { mutableStateOf(false) }
    var periods by remember { mutableStateOf(FavoritePeriods.options(emptyList())) }
    LaunchedEffect(Unit) {
        val available = withContext(Dispatchers.IO) {
            runCatching { app.discover.filters().periods }.getOrDefault(emptyList())
        }
        periods = FavoritePeriods.options(available)
        loaded = true
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(L.s(R.string.favorite_era), style = MaterialTheme.typography.titleMedium)
        if (!loaded) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                Text(L.s(R.string.favorite_era_loading), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            Column(Modifier.fillMaxWidth().selectableGroup(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                periods.forEachIndexed { index, period ->
                    val selected = value == period
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton,
                                onClick = { change(if (selected) "" else period) })
                            .testTag("favorite-period-$index")
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        RadioButton(selected = selected, onClick = null, enabled = enabled)
                        Text(favoritePeriodLabel(period), style = MaterialTheme.typography.bodyMedium)
                    }
                }
                if (value.isBlank()) {
                    Text(L.s(R.string.favorite_era_none), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 4.dp))
                }
            }
            if (value.isNotBlank() && value !in periods) {
                Text(L.s(R.string.favorite_era_legacy, value), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                JournalTextButton(enabled = enabled, onClick = { change("") }) {
                    Text(L.s(R.string.favorite_era_clear))
                }
            }
        }
    }
}
