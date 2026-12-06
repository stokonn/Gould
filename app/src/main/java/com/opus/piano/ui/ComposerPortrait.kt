package com.opus.piano.ui

import com.opus.piano.appContainer

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.opus.piano.data.CatalogComposer
import com.opus.piano.data.catalogue.BundledPortraits
import com.opus.piano.i18n.L
import com.opus.piano.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** One corner radius for every composer image in the catalogue, profile and detail screens. */
internal val ComposerImageCorner = RoundedCornerShape(12.dp)

/**
 * Bundled-catalogue artist portrait, resolved by canonical artist identity (the catalogue's own
 * id, never a display-name guess). Used by the Favorite Artist card and the artist picker so both
 * show exactly the portrait of the artist they name. Decoding happens off the main thread through
 * the SHA-256 checked [BundledPortraits] loader; a missing or corrupt asset shows the neutral
 * person placeholder and never another artist's image.
 */
@Composable internal fun ArtistPortrait(
    artistId: String?,
    artistName: String?,
    modifier: Modifier = Modifier.size(width = 44.dp, height = 54.dp),
    placeholderDescription: String? = null,
    /** Inside another clickable card the portrait must not capture the tap for its credits. */
    creditsOnClick: Boolean = true,
) {
    val app = LocalContext.current.appContainer
    var entry by remember(artistId) { mutableStateOf<BundledPortraits.Entry?>(null) }
    val bitmap by produceState<android.graphics.Bitmap?>(null, artistId) {
        entry = null
        if (artistId != null) {
            val loaded = try { withContext(Dispatchers.IO) { app.bundledPortraits.bitmap(artistId) } }
                catch (c: CancellationException) { throw c }
                catch (_: Exception) { null }
            if (loaded != null) entry = app.bundledPortraits.entry(artistId)
            value = loaded
        }
    }
    var details by remember(artistId) { mutableStateOf(false) }
    val content: @Composable () -> Unit = {
        if (bitmap != null) Image(bitmap!!.asImageBitmap(), artistName, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        else Icon(Icons.Outlined.PersonOutline, placeholderDescription ?: L.s(R.string.msg_portrait_unavailable_6f4e), Modifier.padding(8.dp))
    }
    if (creditsOnClick) Surface(onClick = { if (entry != null) details = true }, modifier = modifier, shape = ComposerImageCorner,
        color = MaterialTheme.colorScheme.surfaceVariant) { content() }
    else Surface(modifier = modifier, shape = ComposerImageCorner, color = MaterialTheme.colorScheme.surfaceVariant) { content() }
    if (details) PortraitCreditsDialog(artistName, null, entry) { details = false }
}

/**
 * Rectangular composer image shared by the catalogue, the Favorite Artist card, the composer hero
 * header and work cards. The bundled, SHA-256 verified portrait is authoritative; downloaded
 * supplement portraits remain a fallback for composers outside the bundled set. A missing or
 * corrupt image falls back to a neutral person icon instead of a circular avatar or broken image.
 */
@Composable internal fun ComposerPortrait(composer: CatalogComposer?, modifier: Modifier = Modifier.size(width=44.dp,height=54.dp),
    fallbackIcon: androidx.compose.ui.graphics.vector.ImageVector = Icons.Outlined.PersonOutline, placeholderDescription: String? = null,
    /** Inside another clickable card the portrait must not capture the tap for its credits. */
    creditsOnClick: Boolean = true) {
    val app=LocalContext.current.appContainer
    val consent by app.media.cellular.collectAsState()
    var credit by remember(composer?.id) { mutableStateOf<com.opus.piano.data.Portrait?>(null) }
    var bundled by remember(composer?.id) { mutableStateOf<BundledPortraits.Entry?>(null) }
    val bitmap by produceState<android.graphics.Bitmap?>(null,composer?.id,consent) {
        bundled = null
        credit = null
        if(composer != null) {
            val local = try { withContext(Dispatchers.IO) { app.bundledPortraits.bitmap(composer.id) } }
                catch(c:CancellationException) { throw c } catch(_:Exception) { null }
            if (local != null) {
                bundled = app.bundledPortraits.entry(composer.id)
                value = local
                return@produceState
            }
            try {
                val portrait=app.catalogRepository.smallPortrait(composer);credit=portrait
                value=portrait?.let { app.catalogRepository.portrait(it.url) }
            } catch(c:CancellationException) { throw c } catch(_:Exception) { value=null }
        }
    }
    var details by remember { mutableStateOf(false) }
    val content: @Composable () -> Unit = {
        if(bitmap!=null) Image(bitmap!!.asImageBitmap(),composer?.name,contentScale=ContentScale.Crop,modifier=Modifier.fillMaxSize())
        else Icon(fallbackIcon, placeholderDescription ?: L.s(R.string.msg_portrait_unavailable_6f4e), Modifier.padding(8.dp))
    }
    if(creditsOnClick) Surface(onClick={if(bundled!=null || credit!=null) details=true},modifier=modifier,shape=ComposerImageCorner,color=MaterialTheme.colorScheme.surfaceVariant) { content() }
    else Surface(modifier=modifier,shape=ComposerImageCorner,color=MaterialTheme.colorScheme.surfaceVariant) { content() }
    if(details) PortraitCreditsDialog(composer?.name.orEmpty(), credit, bundled) { details=false }
}

/** The single provenance dialog for every portrait surface; never invents missing attribution. */
@Composable private fun PortraitCreditsDialog(
    title: String?,
    credit: com.opus.piano.data.Portrait?,
    bundled: BundledPortraits.Entry?,
    onDismiss: () -> Unit,
) {
    AlertDialog(onDismissRequest = onDismiss, title = { Text(title.orEmpty()) }, text = {
        Column {
            bundled?.let { p ->
                if (p.author.isNotBlank()) Text(p.author)
                if (p.credit.isNotBlank()) Text(p.credit)
                SourceLink(p.license, p.licenseUrl)
                SourceLink(L.s(R.string.msg_portrait_source_wikimedia_commons_a86c), p.sourceUrl)
            } ?: credit?.let { p ->
                Text(p.artist); Text(p.credit)
                SourceLink(p.license, p.licenseUrl)
                SourceLink(L.s(R.string.msg_portrait_source_wikimedia_commons_a86c), p.sourceUrl)
            }
        }
    }, confirmButton = { JournalTextButton(onClick = onDismiss) { Text(L.s(R.string.msg_close_bbfa)) } })
}
