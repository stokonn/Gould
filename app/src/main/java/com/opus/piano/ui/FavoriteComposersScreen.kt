package com.opus.piano.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.opus.piano.appContainer
import com.opus.piano.data.FavoriteComposer
import com.opus.piano.data.catalogue.CatalogueEntity
import com.opus.piano.i18n.L
import com.opus.piano.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

private sealed interface FavoriteComposerLoad {
    data object Loading : FavoriteComposerLoad
    data class Ready(val artists: List<CatalogueEntity>) : FavoriteComposerLoad
}

/**
 * Dedicated favorite-composers gallery opened by the Repertoire toolbar star. Two cards per row,
 * full-bleed bundled portraits, names overlaid at the bottom centre, and the persisted favorite
 * order. Tapping a card opens the existing composer detail screen.
 */
@Composable internal fun FavoriteComposersScreen(
    favoritesFlow: Flow<List<FavoriteComposer>>,
    back: () -> Unit,
    openComposer: (String) -> Unit,
) {
    val app = LocalContext.current.appContainer
    var favorites by remember { mutableStateOf<List<FavoriteComposer>?>(null) }
    LaunchedEffect(favoritesFlow) {
        favoritesFlow.collect { favorites = it }
    }
    var load by remember { mutableStateOf<FavoriteComposerLoad>(FavoriteComposerLoad.Loading) }
    LaunchedEffect(Unit) {
        val artists = withContext(Dispatchers.IO) {
            runCatching { app.discover.filters().artists }.getOrDefault(emptyList())
        }
        load = FavoriteComposerLoad.Ready(artists)
    }
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 12.dp, bottom = 4.dp)) {
            CatalogBack(L.s(R.string.ui010_favorite_composers), back)
        }
        val saved = favorites
        val artists = (load as? FavoriteComposerLoad.Ready)?.artists
        if (saved == null || artists == null) {
            Column(
                Modifier.fillMaxSize().padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                CircularProgressIndicator()
                Spacer(Modifier.height(12.dp))
                Text(L.s(R.string.favorite_composers_loading), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            val byId = artists.associateBy { it.id }
            val resolved = favoriteComposerDisplays(saved, byId)
            if (saved.isEmpty()) {
                FavoriteComposerMessage(
                    title = L.s(R.string.ui010_favorite_composers),
                    body = L.s(R.string.favorite_composers_empty),
                )
            } else if (resolved.isEmpty()) {
                FavoriteComposerMessage(
                    title = L.s(R.string.ui010_favorite_composers),
                    body = L.s(R.string.favorite_composers_unavailable),
                )
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    modifier = Modifier.fillMaxSize().testTag("favorite-composers-grid"),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(resolved, key = { it.key }) { entry ->
                        FavoriteComposerCard(entry) { id -> openComposer(id) }
                    }
                }
            }
        }
    }
}

@Composable private fun FavoriteComposerMessage(title: String, body: String) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(Icons.Outlined.StarBorder, null, Modifier.size(48.dp),
            tint = MaterialTheme.colorScheme.primary.copy(alpha = .55f))
        Spacer(Modifier.height(12.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(body, style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}

@Composable private fun FavoriteComposerCard(entry: FavoriteComposerDisplay, open: (String) -> Unit) {
    val app = LocalContext.current.appContainer
    val isCatalogue = entry is FavoriteComposerDisplay.Catalogue
    val bitmap by produceState<android.graphics.Bitmap?>(null, entry.key, isCatalogue) {
        value = if (isCatalogue) try {
            withContext(Dispatchers.IO) { app.bundledPortraits.bitmap(entry.key, 720) }
        } catch (c: CancellationException) { throw c } catch (_: Exception) { null } else null
    }
    val tokens = journalCardTokens()
    val semantics = LocalJournalSemantics.current
    val shape = tokens.shape
    Box(
        Modifier.fillMaxWidth().aspectRatio(0.78f).clip(shape)
            .semantics {
                contentDescription = if (isCatalogue) L.s(R.string.composer_open_profile, entry.name)
                else L.s(R.string.favorite_composers_custom_badge) + ": " + entry.name
            },
    ) {
        if (isCatalogue) {
            Surface(
                onClick = { open(entry.key) },
                modifier = Modifier.fillMaxSize().testTag("favorite-composer-${entry.key}"),
                shape = shape,
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = tokens.border,
                tonalElevation = 0.dp,
                shadowElevation = tokens.shadowElevation,
            ) {
                FavoriteComposerCardContent(entry, bitmap, semantics)
            }
        } else {
            Surface(
                modifier = Modifier.fillMaxSize().testTag("favorite-composer-${entry.key}"),
                shape = shape,
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = tokens.border,
                tonalElevation = 0.dp,
                shadowElevation = tokens.shadowElevation,
            ) {
                FavoriteComposerCardContent(entry, null, semantics)
            }
        }
    }
}

@Composable private fun FavoriteComposerCardContent(
    entry: FavoriteComposerDisplay,
    bitmap: android.graphics.Bitmap?,
    semantics: JournalSemantics,
) {
    Box(Modifier.fillMaxSize()) {
        if (bitmap != null) {
            Image(
                bitmap.asImageBitmap(),
                L.s(R.string.stage7a_portrait_of_artist, entry.name),
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        } else {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Icon(
                    Icons.Outlined.PersonOutline,
                    if (entry is FavoriteComposerDisplay.Custom) L.s(R.string.favorite_composers_custom_badge)
                    else L.s(R.string.msg_portrait_unavailable_6f4e),
                    modifier = Modifier.size(56.dp),
                    tint = MaterialTheme.colorScheme.primary.copy(alpha = .45f),
                )
            }
        }
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0.5f to Color.Transparent,
                    0.78f to semantics.scrimSoft,
                    1f to semantics.scrimStrong,
                )
            )
        )
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            if (entry is FavoriteComposerDisplay.Custom) {
                Text(
                    L.s(R.string.favorite_composers_custom_badge),
                    style = MaterialTheme.typography.labelSmall,
                    color = semantics.onScrim.copy(alpha = .82f),
                    textAlign = TextAlign.Center,
                )
            }
            Text(
                entry.name,
                style = MaterialTheme.typography.titleSmall,
                color = semantics.onScrim,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
