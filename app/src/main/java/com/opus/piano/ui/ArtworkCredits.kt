package com.opus.piano.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.opus.piano.R
import com.opus.piano.appContainer
import com.opus.piano.data.catalogue.ComposerCatalogues
import com.opus.piano.i18n.L
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class ArtworkCreditInfo(
    val workSpecific: Boolean,
    val title: String,
    val author: String,
    val credit: String,
    val license: String,
    val licenseUrl: String,
    val sourceUrl: String,
)

/** Resolves the exact bundled image that the slot shows: work artwork first, portrait fallback second. */
@Composable
internal fun rememberArtworkCredit(workId: String?, composerId: String?, fallbackToComposer: Boolean = true): ArtworkCreditInfo? {
    val context = LocalContext.current
    val app = context.appContainer
    val info by produceState<ArtworkCreditInfo?>(null, workId, composerId, fallbackToComposer) {
        value = withContext(Dispatchers.IO) {
            val workEntry = workId?.let { runCatching { app.bundledArtwork.entry(it) }.getOrNull() }
            if (workEntry != null) {
                return@withContext ArtworkCreditInfo(
                    workSpecific = true,
                    title = workEntry.title,
                    author = workEntry.author,
                    credit = workEntry.credit,
                    license = workEntry.license,
                    licenseUrl = workEntry.licenseUrl,
                    sourceUrl = workEntry.sourceUrl,
                )
            }
            if (!fallbackToComposer) return@withContext null
            val resolvedComposer = composerId ?: workId?.let { id ->
                runCatching { ComposerCatalogues.load(context.applicationContext).catalogueOfWork(id)?.composer?.id }.getOrNull()
            }
            val portrait = resolvedComposer?.let { runCatching { app.bundledPortraits.entry(it) }.getOrNull() }
            portrait?.let {
                ArtworkCreditInfo(
                    workSpecific = false,
                    title = it.name,
                    author = it.author,
                    credit = it.credit,
                    license = it.license,
                    licenseUrl = it.licenseUrl,
                    sourceUrl = it.sourceUrl,
                )
            }
        }
    }
    return info
}

@Composable
internal fun WorkArtworkCreditAction(workId: String?, composerId: String?, fallbackToComposer: Boolean = true) {
    val info = rememberArtworkCredit(workId, composerId, fallbackToComposer) ?: return
    var open by remember { mutableStateOf(false) }
    JournalTextButton(onClick = { open = true }, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 0.dp)) {
        Icon(Icons.Outlined.Info, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(L.s(R.string.artwork_credit_action), modifier = Modifier.padding(start = 6.dp),
            style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (open) ArtworkCreditDialog(info) { open = false }
}

@Composable
internal fun ComposerPortraitCreditAction(composerId: String?) {
    val info = rememberArtworkCredit(workId = null, composerId = composerId, fallbackToComposer = true) ?: return
    var open by remember { mutableStateOf(false) }
    JournalTextButton(onClick = { open = true }, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 0.dp)) {
        Icon(Icons.Outlined.Info, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(L.s(R.string.artwork_credit_action), modifier = Modifier.padding(start = 6.dp),
            style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (open) ArtworkCreditDialog(info) { open = false }
}

@Composable
private fun ArtworkCreditDialog(info: ArtworkCreditInfo, dismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(L.s(R.string.artwork_credit_title)) },
        text = {
            Column {
                Text(L.s(if (info.workSpecific) R.string.artwork_type_work else R.string.artwork_type_portrait),
                    style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(8.dp))
                if (info.title.isNotBlank()) Text(info.title, style = MaterialTheme.typography.titleSmall)
                if (info.author.isNotBlank()) Text(info.author, style = MaterialTheme.typography.bodySmall)
                if (info.credit.isNotBlank()) Text(info.credit, style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(6.dp))
                if (info.license.isNotBlank()) {
                    Text(L.s(R.string.artwork_credit_license) + ": " + info.license, style = MaterialTheme.typography.bodySmall)
                }
                if (info.licenseUrl.isNotBlank()) SourceLink(L.s(R.string.artwork_credit_license_link), info.licenseUrl)
                if (info.sourceUrl.isNotBlank()) SourceLink(L.s(R.string.artwork_credit_source_link), info.sourceUrl)
            }
        },
        confirmButton = { JournalTextButton(onClick = dismiss) { Text(L.s(R.string.msg_close_bbfa)) } },
    )
}
