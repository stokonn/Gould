package com.opus.piano.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PersonOutline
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
import androidx.compose.ui.unit.dp
import com.opus.piano.appContainer
import com.opus.piano.i18n.L
import com.opus.piano.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Compact rectangular composer portrait from the bundled, licensed asset set. Decoding happens
 * off the main thread and is cached by [com.opus.piano.data.catalogue.BundledPortraits]; a missing
 * or corrupt asset falls back to a neutral person placeholder, never to a broken image. The shape,
 * size and crop match [ComposerPortrait] so catalogue rows line up across catalogue surfaces.
 */
@Composable internal fun BundledComposerAvatar(composerId: String, modifier: Modifier = Modifier.size(width = 44.dp, height = 54.dp)) {
    val portraits = LocalContext.current.appContainer.bundledPortraits
    val bitmap by produceState<android.graphics.Bitmap?>(null, composerId) {
        value = withContext(Dispatchers.IO) { portraits.bitmap(composerId) }
    }
    val image = bitmap
    if (image != null) {
        Image(
            image.asImageBitmap(),
            contentDescription = L.s(R.string.discover_portrait_description),
            modifier = modifier.clip(ComposerImageCorner),
            contentScale = ContentScale.Crop
        )
    } else {
        Box(modifier.clip(ComposerImageCorner), contentAlignment = Alignment.Center) {
            Icon(
                Icons.Outlined.PersonOutline,
                contentDescription = L.s(R.string.msg_portrait_unavailable_6f4e),
                modifier = Modifier.fillMaxSize().padding(8.dp),
                tint = MaterialTheme.colorScheme.primary.copy(alpha = .45f)
            )
        }
    }
}
