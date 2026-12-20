package com.opus.piano.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.opus.piano.appContainer
import com.opus.piano.data.*
import com.opus.piano.data.catalogue.CatalogueEntity
import com.opus.piano.i18n.L
import com.opus.piano.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The one favorite-composer star. The filled star on the accent colour is the saved state, the
 * hollow star on a muted colour is the unsaved state, so the two are distinguishable at a glance.
 * [tint] and [container] let the overlaid hero header keep the star readable on a portrait.
 */
@Composable internal fun ComposerFavoriteButton(composer:CatalogComposer,selected:Boolean,toggle:(String,Boolean)->Unit,
    tint:Color?=null,container:Color?=null,modifier:Modifier=Modifier) = ComposerFavoriteButton(composer.id,composer.name,selected,toggle,tint,container,modifier)

@Composable internal fun ComposerFavoriteButton(composerId:String,composerName:String,selected:Boolean,toggle:(String,Boolean)->Unit,
    tint:Color?=null,container:Color?=null,modifier:Modifier=Modifier) {
    val activeTint=tint ?: MaterialTheme.colorScheme.primary
    val inactiveTint=tint ?: MaterialTheme.colorScheme.onSurfaceVariant
    IconToggleButton(checked=selected,onCheckedChange={toggle(composerId,it)},
        modifier=if(container!=null) modifier.background(container,CircleShape) else modifier) {
        Icon(if(selected) Icons.Filled.Star else Icons.Outlined.StarBorder,
            L.s(if(selected) R.string.composer_favorite_remove else R.string.composer_favorite_add,composerName),
            tint=if(selected) activeTint else inactiveTint)
    }
}

/**
 * Editorial composer header: the bundled portrait as a wide image, the name overlaid bottom-left
 * with its favorite star beside it, and a bottom scrim that keeps both readable. Without a portrait
 * the same information is laid out beside a neutral placeholder, so nothing overlaps at any font
 * scale. The portrait is resolved by canonical catalogue id only.
 */
@Composable internal fun ComposerProfileHero(artistId:String?,name:String,subtitle:String?,favorite:Boolean,onToggleFavorite:(()->Unit)?,
    modifier:Modifier=Modifier) {
    val app=LocalContext.current.appContainer
    val bitmap by produceState<android.graphics.Bitmap?>(null,artistId) {
        value=artistId?.let {id->
            try {withContext(Dispatchers.IO){app.bundledPortraits.bitmap(id,1440)}}
            catch(c:CancellationException){throw c} catch(_:Exception){null}
        }
    }
    val image=bitmap
    val semantics=LocalJournalSemantics.current
    if(image!=null) {
        BoxWithConstraints(modifier.fillMaxWidth()) {
            val heroHeight=(maxWidth*0.54f).coerceIn(210.dp,320.dp)
            Box(Modifier.fillMaxWidth().heightIn(min=heroHeight).clip(RoundedCornerShape(20.dp)),contentAlignment=Alignment.BottomStart) {
                Surface(Modifier.fillMaxSize(),color=MaterialTheme.colorScheme.surfaceVariant) {
                    Image(image.asImageBitmap(),L.s(R.string.stage7a_portrait_of_artist,name),contentScale=ContentScale.Crop)
                }
                                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Transparent,.45f to semantics.scrimSoft,1f to semantics.scrimStrong)))
                Column(Modifier.padding(20.dp),verticalArrangement=Arrangement.spacedBy(JournalSpace.tiny)) {
                    // The star sits on the name's last line, so a wrapped name never leaves it floating.
                    Row(verticalAlignment=Alignment.Bottom,horizontalArrangement=Arrangement.spacedBy(JournalSpace.small)) {
                        Text(name,Modifier.weight(1f),style=MaterialTheme.typography.headlineLarge,color=semantics.onScrim,maxLines=3,overflow=TextOverflow.Ellipsis)
                        onToggleFavorite?.let {ComposerFavoriteButton(artistId.orEmpty(),name,favorite,{_,_->it()},tint=semantics.onScrim,container=semantics.scrimSoft) }
                    }
                    subtitle?.takeIf {it.isNotBlank()}?.let {Text(it,style=MaterialTheme.typography.bodyMedium,color=semantics.onScrim.copy(alpha=.90f),maxLines=2,overflow=TextOverflow.Ellipsis)}
                }
            }
        }
    } else {
        Surface(modifier.fillMaxWidth().heightIn(min=140.dp),color=MaterialTheme.colorScheme.surfaceVariant) {
            Row(Modifier.fillMaxWidth().padding(16.dp),horizontalArrangement=Arrangement.spacedBy(JournalSpace.medium),verticalAlignment=Alignment.CenterVertically) {
                Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(JournalSpace.tiny)) {
                    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(JournalSpace.small)) {
                        Text(name,Modifier.weight(1f),style=MaterialTheme.typography.headlineMedium,color=MaterialTheme.colorScheme.onSurface,maxLines=3,overflow=TextOverflow.Ellipsis)
                        onToggleFavorite?.let {ComposerFavoriteButton(artistId.orEmpty(),name,favorite,{_,_->it()})}
                    }
                    subtitle?.takeIf {it.isNotBlank()}?.let {Text(it,style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant,maxLines=2,overflow=TextOverflow.Ellipsis)}
                }
                Icon(Icons.Outlined.PersonOutline,L.s(R.string.msg_portrait_unavailable_6f4e),Modifier.size(96.dp),tint=MaterialTheme.colorScheme.primary.copy(alpha=.45f))
            }
        }
    }
}

/**
 * Compact Spotify-style shortcut row for the bundled catalogue: portraits and names resolved by
 * canonical artist id, in the order the favourites were saved. Absent while nothing is saved, so
 * the screen never reserves space for an empty section.
 */
@Composable internal fun CatalogueFavoriteComposerRow(artists:List<CatalogueEntity>,favorites:List<FavoriteComposer>,open:(String)->Unit,modifier:Modifier=Modifier,toggle:(String,Boolean)->Unit) {
    val byId=artists.associateBy {it.id}
    val saved=favorites.mapNotNull {byId[it.composerId]}
    if(saved.isEmpty()) return
    val semantics=LocalJournalSemantics.current
    Column(modifier,verticalArrangement=Arrangement.spacedBy(10.dp)) {
        CompactSection(L.s(R.string.ui010_favorite_composers))
        LazyRow(horizontalArrangement=Arrangement.spacedBy(10.dp)) {
            items(saved,key={it.id}) {artist->
                JournalCardSurface(onClick={open(artist.id)}) {
                    Column(Modifier.width(140.dp).padding(10.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                        Box {
                            ArtistPortrait(artist.id,artist.title,Modifier.fillMaxWidth().height(88.dp),creditsOnClick=false)
                            // Overlaid on the portrait so the shortcut stays compact at any width.
                            ComposerFavoriteButton(artist.id,artist.title,true,toggle,tint=semantics.onScrim,container=semantics.scrimSoft,
                                modifier=Modifier.align(Alignment.TopEnd).padding(4.dp))
                        }
                        Text(artist.title,style=MaterialTheme.typography.labelLarge,maxLines=2,overflow=TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable internal fun FavoriteComposerStrip(catalog:CatalogSnapshot,favorites:List<FavoriteComposer>,open:(String)->Unit,toggle:(String,Boolean)->Unit) {
    val composers=favorites.mapNotNull {favorite->catalog.composers.find {it.id==favorite.composerId}}
    // No favorites, no section: the screen never reserves space for an empty shortcut row.
    if(composers.isEmpty()) return
    val semantics=LocalJournalSemantics.current
    Column(verticalArrangement=Arrangement.spacedBy(10.dp)) {
        CompactSection(L.s(R.string.ui010_favorite_composers))
        LazyRow(horizontalArrangement=Arrangement.spacedBy(10.dp)) {
            items(composers,key={it.id}) {composer->
                JournalCardSurface(onClick={open(composer.id)}) {
                    Column(Modifier.width(140.dp).padding(10.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                        Box {
                            ComposerPortrait(composer,Modifier.fillMaxWidth().height(88.dp),creditsOnClick=false)
                            ComposerFavoriteButton(composer,true,toggle,tint=semantics.onScrim,container=semantics.scrimSoft,
                                modifier=Modifier.align(Alignment.TopEnd).padding(4.dp))
                        }
                        Text(composer.name,style=MaterialTheme.typography.labelLarge,maxLines=2,overflow=TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}
