package com.opus.piano.ui

import com.opus.piano.i18n.L
import com.opus.piano.R
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp

/** Shared building blocks for the catalogue, piece detail and reference screens. */

@Composable internal fun CatalogBack(label: String, back: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        JournalBackButton(back)
        Text(L.fixed(label).uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable internal fun CatalogFeedback(message: String, retry: () -> Unit) {
    Panel {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.CloudOff, null, tint = MaterialTheme.colorScheme.primary)
            Text(message, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        }
        JournalTextButton(onClick = retry) { Text(L.s(R.string.msg_try_again_042c)) }
    }
}

@Composable internal fun SourceLink(label: String, url: String) {
    val uri = LocalUriHandler.current
    if (url.startsWith("https://")) JournalTextButton(onClick = { try { uri.openUri(url) } catch (_: IllegalArgumentException) { } catch (_: android.content.ActivityNotFoundException) { } }) {
        Icon(Icons.AutoMirrored.Outlined.OpenInNew, null, Modifier.size(14.dp))
        Spacer(Modifier.width(8.dp))
        Text(L.fixed(label))
    }
}

@Composable internal fun SmallStatistic(value: String, label: String) {
    Column(verticalArrangement = Arrangement.spacedBy(JournalSpace.tiny)) {
        Text(value, style = MaterialTheme.typography.titleMedium.copy(fontSize = MaterialTheme.typography.titleLarge.fontSize, lineHeight = MaterialTheme.typography.titleLarge.lineHeight, fontFeatureSettings = "tnum"), color = MaterialTheme.colorScheme.primary)
        Text(L.fixed(label), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
