package com.opus.piano.ui

import com.opus.piano.appContainer

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
 * 2. the composer's licensed bundled portrait (same asset as the catalogue row and the hero header),
 * 3. a neutral, themed music placeholder.
 *
 * Rows use the composer portrait as a visual anchor when no work artwork exists; the detail screen
 * disables that step so a large composer photograph is never presented as the work's cover.
 * Loading and decoding happen off the main thread and are cached by the two bundled loaders.
 */
@Composable internal fun CompositionArtwork(
    workId: String?,
    composerId: String?,
    modifier: Modifier,
    cornerRadius: Dp = 12.dp,
    fallbackToComposer: Boolean = true,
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
        val placeholder = if (placeholderHeight != null) modifier.height(placeholderHeight) else modifier
        Surface(modifier = placeholder.clip(shape), color = MaterialTheme.colorScheme.surfaceVariant) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    Icons.Outlined.MusicNote,
                    contentDescription = description ?: L.s(R.string.stage7a_work_art_unavailable),
                    modifier = Modifier.fillMaxSize().padding(10.dp),
                    tint = MaterialTheme.colorScheme.primary.copy(alpha = .45f),
                )
            }
        }
    }
}
