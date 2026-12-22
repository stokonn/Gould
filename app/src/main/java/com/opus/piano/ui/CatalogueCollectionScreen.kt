package com.opus.piano.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.opus.piano.R
import com.opus.piano.i18n.L
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// ---------------------------------------------------------------------------------------------
// Collection screen
// ---------------------------------------------------------------------------------------------

@Composable internal fun CatalogueCollectionScreen(collectionId: String, back: () -> Unit, openWork: (String) -> Unit) {
    val catalogues = rememberComposerCatalogues()
    if (catalogues == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    val catalogue = catalogues.catalogueOfCollection(collectionId)
    if (catalogue == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(L.s(R.string.bach_collection_missing)) }
        return
    }
    val collection = catalogues.collection(collectionId)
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
                        ctx.assets.open(collection.image?.asset ?: "${catalogue.assetDir}/${collection.id}.jpg").use {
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
            JournalCardSurface {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(collection.sourceLabel.ifBlank { L.s(R.string.bach_manuscript) },
                        style = MaterialTheme.typography.labelSmall,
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
            JournalCardSurface(
                modifier = Modifier.fillMaxWidth(),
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
                        Text(listOf(entry.composer, entry.catalog).filter { it.isNotBlank() }.joinToString(" · "),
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
