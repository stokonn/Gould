package com.opus.piano.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.opus.piano.R
import com.opus.piano.data.CatalogComposer
import com.opus.piano.data.catalogue.CatalogueEntity
import com.opus.piano.data.catalogue.CatalogueRowInfo
import com.opus.piano.i18n.L

/** Local-only autocomplete panel. Bounded rows, type label, compact loading and empty states. */
@Composable internal fun SearchSuggestions(items:List<CatalogueEntity>,loading:Boolean,failed:Boolean=false,onSelect:(CatalogueEntity)->Unit) {
    Surface(shape=MaterialTheme.shapes.medium,color=MaterialTheme.colorScheme.surface,
        border=BorderStroke(1.dp,MaterialTheme.colorScheme.outlineVariant),
        shadowElevation=2.dp,modifier=Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().heightIn(max=300.dp).verticalScroll(rememberScrollState())) {
            if(loading && items.isEmpty()) {
                LinearProgressIndicator(Modifier.fillMaxWidth().height(2.dp))
                Text(L.s(R.string.discover_suggestions_loading),Modifier.padding(horizontal=12.dp,vertical=10.dp),
                    style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            } else if(failed) {
                Text(L.s(R.string.discover_suggestions_unavailable),Modifier.padding(horizontal=12.dp,vertical=12.dp),
                    style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            } else if(items.isEmpty()) {
                Text(L.s(R.string.discover_suggestions_empty),Modifier.padding(horizontal=12.dp,vertical=12.dp),
                    style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            }
            items.forEachIndexed { index,entity->
                Row(Modifier.fillMaxWidth().clickable{onSelect(entity)}.padding(horizontal=12.dp,vertical=10.dp)
                    .heightIn(min=32.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                    // Works carry their own licensed artwork here too; other kinds keep the
                    // category glyph so the panel stays compact.
                    if(entity.kind=="work") CompositionArtwork(entity.id,null,Modifier.size(40.dp),cornerRadius=8.dp,fallbackToComposer=true,description=entity.title,maxSidePx=160)
                    else Icon(categoryIcon(entity.kind),null,Modifier.size(18.dp),tint=MaterialTheme.colorScheme.primary)
                    Text(shownTitle(entity.kind,entity.title),Modifier.weight(1f),style=MaterialTheme.typography.titleSmall,
                        maxLines=1,overflow=TextOverflow.Ellipsis)
                    Text(if(entity.kind=="artist")L.s(R.string.discover_composer) else kindLabel(entity.kind),
                        style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant,maxLines=1)
                }
                if(index<items.lastIndex) HorizontalDivider(Modifier.padding(horizontal=12.dp),color=MaterialTheme.colorScheme.outlineVariant.copy(alpha=.5f))
            }
        }
    }
}


/** One row of the "Available offline" section; pieceId links personal repertoire, workId a cached catalogue work. */
internal class OfflineRow(val title:String,val composer:String,val meta:String,val pieceId:Long?,val workId:String,val composerRef:CatalogComposer?)
@Composable internal fun OfflineRowCard(row:OfflineRow,onClick:()->Unit) {
    JournalCardSurface(onClick=onClick) {
        Row(Modifier.fillMaxWidth().padding(horizontal=12.dp,vertical=12.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
            ComposerPortrait(row.composerRef)
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(2.dp)) {
                Text(row.title,style=MaterialTheme.typography.titleMedium,maxLines=2,overflow=TextOverflow.Ellipsis)
                if(row.composer.isNotBlank()) Text(row.composer,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant,maxLines=1,overflow=TextOverflow.Ellipsis)
                if(row.meta.isNotBlank()) Text(row.meta,style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant,maxLines=1,overflow=TextOverflow.Ellipsis)
            }
            AvailabilityPill(online=false)
            Icon(Icons.Outlined.ChevronRight,null,Modifier.size(18.dp),tint=MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
@Composable internal fun RecentCard(entity:CatalogueEntity,workType:String?,titleHeight: Dp,open:()->Unit,remove:()->Unit) {
    JournalCardSurface(onClick=open) {
        Column(Modifier.width(150.dp)) {
            Box(Modifier.fillMaxWidth().height(88.dp)) {
                if (entity.kind=="work" || entity.kind=="arrangement") CompositionArtwork(entity.id, null, Modifier.fillMaxSize(), cornerRadius = 12.dp, fallbackToComposer = true, description = entity.title, maxSidePx = 256)
                else Surface(Modifier.fillMaxSize(),color=MaterialTheme.colorScheme.surfaceVariant) {Icon(categoryIcon(entity.kind),null,Modifier.fillMaxSize().padding(26.dp),tint=MaterialTheme.colorScheme.primary)}
                AvailabilityPill(online=false,modifier=Modifier.align(Alignment.BottomStart).padding(6.dp))
                IconButton(onClick=remove,modifier=Modifier.align(Alignment.TopEnd).size(32.dp)) {Icon(Icons.Outlined.Close,L.s(R.string.discover_remove),Modifier.size(16.dp),tint=MaterialTheme.colorScheme.onSurfaceVariant)}
            }
            Column(Modifier.padding(start=10.dp,end=10.dp,top=8.dp,bottom=10.dp),verticalArrangement=Arrangement.spacedBy(2.dp)) {
                Box(Modifier.fillMaxWidth().height(titleHeight),contentAlignment=Alignment.CenterStart) {
                    Text(shownTitle(entity.kind,entity.title),style=MaterialTheme.typography.titleSmall,maxLines=2,overflow=TextOverflow.Ellipsis)
                }
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Text(kindLabel(workType ?: entity.kind),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant,modifier=Modifier.weight(1f),maxLines=1,overflow=TextOverflow.Ellipsis)
                    Icon(Icons.Outlined.ChevronRight,null,Modifier.size(16.dp),tint=MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

/**
 * One catalogue result row. The row opens its own entity; when [openComposer] is supplied, each
 * credited composer name inside the row is a separate link that opens that composer's profile by
 * canonical id. Names without a resolved id stay plain text, so nothing guesses identity.
 */
@Composable internal fun CatalogueRow(entity:CatalogueEntity,workType:String?=null,info:CatalogueRowInfo?=null,openComposer:((String)->Unit)?=null,onClick:()->Unit) {
    JournalCardSurface(onClick=onClick) {
        Row(Modifier.fillMaxWidth().padding(horizontal=12.dp,vertical=12.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
            if(entity.kind=="artist") BundledComposerAvatar(entity.id)
            // A composition row shows that composition's own artwork, keyed by its catalogue id.
            // The composer portrait is never substituted for work artwork in a list row.
            else if(entity.kind=="work" || entity.kind=="arrangement") CompositionArtwork(
                workId=entity.id,composerId=info?.composerIds?.firstOrNull(),
                modifier=Modifier.size(width=56.dp,height=44.dp),fallbackToComposer=true,description=entity.title,maxSidePx=192
            )
            else Icon(categoryIcon(entity.kind),null,tint=MaterialTheme.colorScheme.primary,modifier=Modifier.size(20.dp))
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(2.dp)) {
                Text(shownTitle(entity.kind,entity.title),style=MaterialTheme.typography.titleMedium,maxLines=2,overflow=TextOverflow.Ellipsis)
                val names=info?.composers.orEmpty()
                val ids=info?.composerIds.orEmpty()
                if(openComposer!=null && names.isNotEmpty() && ids.size==names.size) FlowRow {
                    names.forEachIndexed { index,name->
                        Text(name+(if(index<names.lastIndex) ", " else ""),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.primary,
                            modifier=Modifier.clickable(role=Role.Button,onClickLabel=L.s(R.string.composer_open_profile,name)){openComposer(ids[index])})
                    }
                } else if(names.isNotEmpty())Text(names.joinToString(", "),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.primary,maxLines=2,overflow=TextOverflow.Ellipsis)
                // Composer listings read "Romantic · 1810–1849": every row here is already a
                // composer, so the role word adds nothing. Person/group rows keep their type,
                // and the composer page header still names the role where it is meaningful.
                val period=info?.period?.takeIf{it.isNotBlank()}
                val years=composerYears(info?.birth,info?.death)
                val type=when {
                    period!=null || info?.artistType=="composer"->null
                    info?.artistType=="person"->L.s(R.string.discover_person)
                    info?.artistType=="group"->L.s(R.string.discover_group)
                    // Every row in this section is a composer; without a stored type there is no
                    // extra label worth showing.
                    entity.kind=="artist"->null
                    else->kindLabel(workType ?: entity.kind)
                }
                val metadata=listOfNotNull(type,period?.let(L::fixed),years)
                val metaText=if(metadata.size==3)L.s(R.string.composer_metadata,metadata[0],metadata[1],metadata[2]) else metadata.joinToString(" · ")
                // Source/provider labels stay in the detail's provenance section; the result row
                // shows only entity metadata so discovery reads as music, not as a data feed.
                Text(metaText,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant,maxLines=1,overflow=TextOverflow.Ellipsis)
            }
            Icon(Icons.Outlined.ChevronRight,null,Modifier.size(18.dp),tint=MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
