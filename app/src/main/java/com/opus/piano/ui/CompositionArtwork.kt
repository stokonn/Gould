package com.opus.piano.ui

import com.opus.piano.appContainer

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.opus.piano.R
import com.opus.piano.data.catalogue.ComposerCatalogues
import com.opus.piano.i18n.L
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class LoadedArtwork(val bitmap: android.graphics.Bitmap, val composerPortrait: Boolean)

/**
 * One rectangular artwork slot for a composition, resolved through the shared image hierarchy:
 *
 * 1. the composition's own licensed bundled artwork (`BundledCompositionArtwork`, SHA-256 verified),
 * 2. only when `fallbackToComposer` is requested, the composer's licensed bundled portrait,
 * 3. a neutral, themed staff-lines placeholder.
 *
 * Work detail and list slots enable the composer fallback so every curated work has a meaningful
 * visual representation. The credit action distinguishes a composer portrait from work-specific
 * artwork and exposes the bundled licence and source. Decoding is off the main thread, uses the
 * requested maximum side, and is cached by the bundled loaders.
 */
@Composable internal fun CompositionArtwork(
    workId: String?,
    composerId: String?,
    modifier: Modifier,
    cornerRadius: Dp = 12.dp,
    fallbackToComposer: Boolean = true,
    description: String? = null,
    placeholderHeight: Dp? = null,
    contentScale: ContentScale = ContentScale.Crop,
    maxSidePx: Int = 768,
) {
    val context = LocalContext.current
    val app = context.appContainer
    val artworkLoader = app.bundledArtwork
    val portraitLoader = app.bundledPortraits
    val loaded by produceState<LoadedArtwork?>(null, workId, composerId, fallbackToComposer, maxSidePx) {
        value = withContext(Dispatchers.IO) {
            val own = workId?.let { id ->
                runCatching { artworkLoader.bitmap(id, maxSidePx) }.getOrNull()
            }
            if (own != null) return@withContext LoadedArtwork(own, false)
            if (!fallbackToComposer) return@withContext null
            val resolvedComposer = composerId ?: workId?.let { id ->
                runCatching {
                    val all = ComposerCatalogues.load(context.applicationContext)
                    all.catalogueOfWork(id)?.composer?.id
                }.getOrNull()
            }
            resolvedComposer?.let { id ->
                runCatching { portraitLoader.bitmap(id, minOf(maxSidePx, 512)) }.getOrNull()
            }?.let { LoadedArtwork(it, true) }
        }
    }
    val shape = RoundedCornerShape(cornerRadius)
    if (loaded != null) {
        Image(
            loaded!!.bitmap.asImageBitmap(),
            contentDescription = if (loaded!!.composerPortrait) listOfNotNull(description, L.s(R.string.artwork_composer_portrait)).joinToString(" · ")
            else description,
            modifier = modifier.clip(shape),
            contentScale = contentScale,
        )
    } else {
        val placeholder = if (placeholderHeight != null) modifier.height(placeholderHeight) else modifier
        Box(
            placeholder.clip(shape).background(
                androidx.compose.ui.graphics.Brush.linearGradient(
                    listOf(
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = .85f),
                        MaterialTheme.colorScheme.primary.copy(alpha = .10f),
                    ),
                ),
            ),
            contentAlignment = Alignment.Center,
        ) {
            StaffLines(Modifier.matchParentSize(), MaterialTheme.colorScheme.primary, alpha = .16f)
            Icon(
                Icons.Outlined.MusicNote,
                contentDescription = description ?: L.s(R.string.stage7a_work_art_unavailable),
                modifier = Modifier.fillMaxSize(.45f),
                tint = MaterialTheme.colorScheme.primary.copy(alpha = .55f),
            )
        }
    }
}
