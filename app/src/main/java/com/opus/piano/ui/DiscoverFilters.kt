package com.opus.piano.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.FilterAlt
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.opus.piano.R
import com.opus.piano.data.catalogue.CatalogueEntity
import com.opus.piano.data.catalogue.DiscoverFilters
import com.opus.piano.i18n.L

/**
 * Compact catalogue controls aligned to the upper-right: Sort and one compact Filter button that
 * opens a floating menu over the catalogue. Period, Composer and Type keep every existing option
 * and multi-select behaviour; the menu is bounded and scrolls, so it never becomes a full screen
 * or pushes the catalogue away on a narrow phone. Albums are not a catalogue filter any more
 * (album metadata in entity details is unaffected).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun CatalogueFilterRow(
    periods:List<String>,selectedPeriods:List<String>,
    artists:List<CatalogueEntity>,artistGroups:Map<String,List<String>>,selectedArtists:List<String>,
    types:List<String>,selectedTypes:List<String>,
    sortMode:String,onSort:(String)->Unit,
    onPeriods:(List<String>)->Unit,onArtists:(List<String>)->Unit,onTypes:(List<String>)->Unit,
    onChanged:()->Unit
) {
    FlowRow(Modifier, horizontalArrangement=Arrangement.spacedBy(6.dp,Alignment.End),
        verticalArrangement=Arrangement.spacedBy(6.dp),itemVerticalAlignment=Alignment.CenterVertically) {
        val sortOptions=listOf("curated" to R.string.artist_sort_curated,
            "az" to R.string.artist_sort_title_az,"za" to R.string.artist_sort_title_za)
        FilterCategory(L.s(R.string.msg_sort_adc4),0,Modifier.widthIn(min=116.dp),
            display=L.s(sortOptions.first {it.first==sortMode}.second)) { close->
            sortOptions.forEach {(mode,label)->
                DropdownMenuItem(text={Text(L.s(label))},
                    onClick={onSort(mode);close()},
                    leadingIcon={if(sortMode==mode)Icon(Icons.Outlined.Check,null) else null})
            }
        }
        FilterCategory(L.s(R.string.discover_filter),
            selectedPeriods.size+selectedArtists.size+selectedTypes.size,
            Modifier.widthIn(min=96.dp).testTag("catalogue-filter"),
                icon=Icons.Outlined.FilterList,
                enabled=periods.isNotEmpty() || artists.isNotEmpty() || types.isNotEmpty()) { close->
                CatalogueFilterMenu(periods,selectedPeriods,onPeriods,artists,artistGroups,selectedArtists,
                    onArtists,types,selectedTypes,onTypes,onChanged,close)
            }
    }
}

/**
 * The Filter menu shared by the standalone Discover header and the Library Catalogue tab, so both
 * surfaces offer exactly the same canonical period/composer/type options.
 */
@Composable private fun CatalogueFilterMenu(
    periods:List<String>,selectedPeriods:List<String>,onPeriods:(List<String>)->Unit,
    artists:List<CatalogueEntity>,artistGroups:Map<String,List<String>>,selectedArtists:List<String>,
    onArtists:(List<String>)->Unit,
    types:List<String>,selectedTypes:List<String>,onTypes:(List<String>)->Unit,
    onChanged:()->Unit,close:()->Unit
) {
    // The menu itself is height-bounded and scrollable; a nested scroll here would fight it on
    // short screens.
    Column(Modifier.widthIn(min=240.dp).testTag("catalogue-filter-menu")) {
        if(periods.isNotEmpty()) {
            FilterSectionHeader(L.s(R.string.discover_filter_period))
            FilterClearRow(selectedPeriods.isEmpty()){onPeriods(emptyList());close();onChanged()}
            periods.forEach {value->
                // Selecting a value applies it and dismisses the popover, as a menu selection
                // should; reopening shows the retained selection.
                DropdownMenuItem(text={Text(L.fixed(value))},
                    onClick={onPeriods(toggleSelection(selectedPeriods,value));onChanged();close()},
                    leadingIcon={Checkbox(checked=value in selectedPeriods,onCheckedChange=null)})
            }
        }
        // Short sections first: Composer carries the full 100-name index, so leaving it last
        // keeps Type reachable without scrolling through every composer.
        if(types.isNotEmpty()) {
            HorizontalDivider(Modifier.padding(vertical=4.dp))
            FilterSectionHeader(L.s(R.string.discover_filter_type))
            FilterClearRow(selectedTypes.isEmpty()){onTypes(emptyList());close();onChanged()}
            types.forEach {value->
                DropdownMenuItem(text={Text(kindLabel(value))},
                    onClick={onTypes(toggleSelection(selectedTypes,value));onChanged();close()},
                    leadingIcon={Checkbox(checked=value in selectedTypes,onCheckedChange=null)})
            }
        }
        if(artists.isNotEmpty()) {
            HorizontalDivider(Modifier.padding(vertical=4.dp))
            FilterSectionHeader(L.s(R.string.discover_filter_composer))
            FilterClearRow(selectedArtists.isEmpty()){onArtists(emptyList());close();onChanged()}
            artists.forEach {artist->
                // One label per displayed name; it selects every identity of that name.
                val ids=artistGroups[artist.id]?.takeIf {it.isNotEmpty()} ?: listOf(artist.id)
                val selected=ids.all {it in selectedArtists}
                DropdownMenuItem(text={Text(shownTitle("artist",artist.title),maxLines=1,overflow=TextOverflow.Ellipsis)},
                    onClick={onArtists(if(selected) selectedArtists.filterNot {it in ids} else (selectedArtists+ids).distinct());onChanged();close()},
                    leadingIcon={Checkbox(checked=selected,onCheckedChange=null)})
            }
        }
    }
}

/**
 * The Catalogue tab's own Filter control. It is rendered by the Library header only while the
 * Catalogue tab is active, reports its own selection count and never shares state with the
 * Repertoire Filter & Sort control.
 */
@Composable internal fun CatalogueFilterButton(filters:DiscoverFilters,selection:CatalogueFilterSelection) {
    FilterCategory(
        label = L.s(R.string.library_catalogue_filter),
        selectedCount = selection.count,
        modifier = Modifier.testTag("library-catalogue-filter"),
        icon = Icons.Outlined.FilterAlt,
        enabled = filters.periods.isNotEmpty() || filters.artists.isNotEmpty() || filters.workTypes.isNotEmpty(),
        iconOnly = true,
        iconDescription = L.s(R.string.library_catalogue_filter),
    ) { close->
        CatalogueFilterMenu(
            periods=filters.periods,selectedPeriods=selection.periods,onPeriods={selection.periods=it},
            artists=filters.artists,artistGroups=filters.artistGroups,selectedArtists=selection.artists,
            onArtists={selection.artists=it},
            types=filters.workTypes,selectedTypes=selection.types,onTypes={selection.types=it},
            onChanged={},close=close
        )
    }
}

@Composable private fun FilterSectionHeader(label:String) {
    Text(label,style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.primary,
        modifier=Modifier.padding(start=12.dp,top=6.dp,bottom=2.dp))
}

@Composable private fun FilterClearRow(clear:Boolean,onClick:()->Unit) {
    DropdownMenuItem(text={Text(L.s(R.string.discover_filter_clear))},onClick=onClick,
        leadingIcon={if(clear)Icon(Icons.Outlined.Check,null) else null})
}

private fun toggleSelection(selected:List<String>,value:String):List<String> =
    if(value in selected) selected-value else selected+value

@Composable private fun FilterCategory(label:String,selectedCount:Int,modifier:Modifier=Modifier,
    display:String?=null,icon:androidx.compose.ui.graphics.vector.ImageVector?=null,
    enabled:Boolean=true,iconOnly:Boolean=false,iconDescription:String=label,
    content:@Composable ColumnScope.(close:()->Unit)->Unit) {
    var expanded by remember {mutableStateOf(false) }
    val description = if (iconOnly && selectedCount > 0) L.s(R.string.library_catalogue_filter_count, selectedCount) else iconDescription
    Box {
        // Always present in the header; it only opens once the catalogue's filter values exist.
        if (iconOnly) {
            // Match the bare Repertoire filter: no square Surface, border or fill.
            IconButton(
                onClick = { expanded = true },
                enabled = enabled,
                modifier = modifier.semantics { contentDescription = description },
            ) {
                BadgedBox(badge = {
                    if (selectedCount > 0) Badge { Text(selectedCount.toString()) }
                }) {
                    icon?.let {
                        Icon(
                            it,
                            null,
                            Modifier.size(22.dp),
                            tint = if (selectedCount > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        } else {
        Surface(onClick={expanded=true},enabled=enabled,modifier=modifier.semantics { contentDescription = description },shape=MaterialTheme.shapes.small,
            color=if(selectedCount>0)MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
            border=BorderStroke(1.dp,MaterialTheme.colorScheme.outlineVariant)) {
            run {
                // Compact by design: the control wraps its own content inside the right-aligned
                // filter strip instead of claiming a full row.
                Row(Modifier.heightIn(min=48.dp).padding(horizontal=10.dp),
                    verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                    icon?.let { Icon(it,null,Modifier.size(18.dp),tint=if(selectedCount>0)MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.primary) }
                    Text(display?.let { "$label · $it" } ?: label,style=MaterialTheme.typography.labelLarge,
                        color=if(selectedCount>0)MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                        maxLines=1,softWrap=false,overflow=TextOverflow.Ellipsis)
                    if(selectedCount>0) Text(selectedCount.toString(),style=MaterialTheme.typography.labelSmall,
                        color=MaterialTheme.colorScheme.onPrimaryContainer,maxLines=1)
                    Icon(Icons.Outlined.ExpandMore,null,Modifier.size(18.dp),tint=MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        }
        DropdownMenu(expanded,{expanded=false},modifier=Modifier.widthIn(min=220.dp).heightIn(max=380.dp)) {
            content { expanded=false }
        }
    }
}
