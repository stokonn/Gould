package com.opus.piano.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.opus.piano.appContainer
import com.opus.piano.data.FavoriteComposers
import com.opus.piano.data.catalogue.CatalogueEntity
import com.opus.piano.data.catalogue.catalogueArtistSuggestions
import com.opus.piano.data.catalogText
import com.opus.piano.i18n.L
import com.opus.piano.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * One editor for every kind of favorite composer: catalogue cards, multiple selections and a
 * custom entry that is stored in the same table. The same list feeds Profile, Library and
 * Discover because all of them read `profile.favoriteComposers`.
 */
@Composable
internal fun FavoriteComposersSettingsEditor(profile: ProfileViewModel, enabled: Boolean) {
    val app = LocalContext.current.appContainer
    val favorites by profile.favoriteComposers.collectAsStateWithLifecycle()
    var artists by remember { mutableStateOf(emptyList<CatalogueEntity>()) }
    var loaded by remember { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var customName by rememberSaveable { mutableStateOf("") }
    var customExists by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        artists = withContext(Dispatchers.IO) {
            runCatching { app.discover.filters().artists }.getOrDefault(emptyList())
        }
        loaded = true
    }
    val artistsById = remember(artists) { artists.associateBy { it.id } }
    val selectedIds = favorites.map { it.composerId }
    val matches = remember(artists, query) {
        if (query.isBlank()) artists.sortedWith(compareBy({ catalogText(it.title) }, { it.id })).distinctBy { it.id }.take(24)
        else catalogueArtistSuggestions(artists, query)
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(L.s(R.string.ui010_favorite_composers), style = MaterialTheme.typography.titleMedium)
        if (favorites.isEmpty()) {
            Text(L.s(R.string.favorite_composers_none), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                favorites.forEach { favorite ->
                    val custom = FavoriteComposers.isCustom(favorite.composerId)
                    val name = if (custom) FavoriteComposers.customName(favorite.composerId)
                        else artistsById[favorite.composerId]?.title ?: L.s(R.string.favorite_composers_unavailable_name)
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(start = 12.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Outlined.Person, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(name, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                if (custom) Text(L.s(R.string.favorite_composers_custom_badge), style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(enabled = enabled, onClick = { profile.favoriteComposer(favorite.composerId, false) }) {
                                Icon(Icons.Outlined.Close, L.s(R.string.favorite_composers_custom_remove, name))
                            }
                        }
                    }
                }
            }
        }
        OutlinedTextField(
            query,
            { query = it.take(80) },
            label = { Text(L.s(R.string.favorite_composers_search)) },
            leadingIcon = { Icon(Icons.Outlined.Search, null) },
            enabled = enabled,
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        if (!loaded) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                Text(L.s(R.string.onboarding_composers_loading), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else if (matches.isEmpty()) {
            Text(L.s(R.string.onboarding_composers_empty), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            Column(
                Modifier.fillMaxWidth().heightIn(max = 220.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                matches.forEach { artist ->
                    val selected = artist.id in selectedIds
                    Surface(
                        onClick = { profile.favoriteComposer(artist.id, !selected) },
                        enabled = enabled,
                        modifier = Modifier.fillMaxWidth().semantics { role = Role.Checkbox },
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(artist.title, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                            Icon(
                                if (selected) Icons.Outlined.Check else Icons.Outlined.Add,
                                L.s(if (selected) R.string.onboarding_selected else R.string.favorite_composers_add),
                                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
        Text(L.s(R.string.favorite_composers_custom_label), style = MaterialTheme.typography.labelLarge)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                customName,
                { customName = it.take(FavoriteComposers.MAX_CUSTOM_NAME); customExists = false },
                label = { Text(L.s(R.string.favorite_composers_custom_hint)) },
                enabled = enabled,
                singleLine = true,
                isError = customExists,
                modifier = Modifier.weight(1f),
            )
            JournalSecondaryButton(
                enabled = enabled && customName.isNotBlank(),
                onClick = {
                    val id = FavoriteComposers.customId(customName)
                    if (id == null) return@JournalSecondaryButton
                    val duplicate = favorites.any {
                        it.composerId == id || (FavoriteComposers.isCustom(it.composerId) &&
                            FavoriteComposers.customName(it.composerId).equals(customName.trim(), ignoreCase = true))
                    }
                    if (duplicate) customExists = true
                    else { profile.favoriteComposerCustom(customName); customName = "" }
                },
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            ) { Text(L.s(R.string.favorite_composers_custom_add)) }
        }
        if (customExists) Text(L.s(R.string.favorite_composers_exists), color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodySmall)
    }
}
