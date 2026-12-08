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
import com.opus.piano.i18n.L
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * One rectangular artwork slot for a composition, resolved through the shared image hierarchy:
 *
 * 1. the composition's own licensed bundled artwork (`BundledCompositionArtwork`, SHA-256 verified),
 * 2. only when `fallbackToComposer` is explicitly requested, the composer's licensed portrait,
 * 3. a neutral, themed staff-lines placeholder.
 *
 * Composition slots default to no composer fallback: a portrait is never presented as a work's
 * cover. Nothing in the app currently opts back in, so every list row and hero shows either the
 * work's own artwork or the deliberate placeholder.
 * Loading and decoding happen off the main thread and are cached by the two bundled loaders.
 */
@Composable internal fun CompositionArtwork(
    workId: String?,
    composerId: String?,
    modifier: Modifier,
    cornerRadius: Dp = 12.dp,
    fallbackToComposer: Boolean = false,
    description: String? = null,
    /** A hero slot keeps its full size for real artwork, but an empty slot stays compact. */
    placeholderHeight: Dp? = null,
    /**
     * Large slots (`Fit`) show the whole licensed picture inside the same clipped shape; small
     * thumbnails keep `Crop` so a 40–64 dp square stays filled instead of shrinking to a letterbox.
     */
    contentScale: ContentScale = ContentScale.Crop,
) {
    val app = LocalContext.current.appContainer
    val artwork by produceState<android.graphics.Bitmap?>(null, workId) {
        value = workId?.let { id -> withContext(Dispatchers.IO) { app.bundledArtwork.bitmap(id) } }
    }
    val composerPortrait by produceState<android.graphics.Bitmap?>(null, composerId, fallbackToComposer) {
        value = if (fallbackToComposer) composerId?.let { id ->
            withContext(Dispatchers.IO) { app.bundledPortraits.bitmap(id) }
        } else null
    }
    val image = artwork ?: composerPortrait
    val shape = RoundedCornerShape(cornerRadius)
    if (image != null) {
        Image(
            image.asImageBitmap(),
            contentDescription = description,
            modifier = modifier.clip(shape),
            contentScale = contentScale,
        )
    } else {
        // Deliberate fallback: a tinted staff-lines panel with one music note. It reads as
        // "no artwork for this work yet" instead of borrowing an unrelated composer portrait.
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
