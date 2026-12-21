package com.opus.piano.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.opus.piano.data.catalogue.CatalogueEntity
import com.opus.piano.data.catalogue.SearchText

/** Catalogue sort is display ordering of the rows already loaded; paging order is unchanged. */
internal fun catalogueDisplayOrder(rows:List<CatalogueEntity>,descending:Boolean):List<CatalogueEntity> =
    rows.sortedWith(
        if(descending) compareByDescending<CatalogueEntity>{SearchText.normalize(it.title)}.thenBy {it.id}
        else compareBy<CatalogueEntity>({SearchText.normalize(it.title)},{it.id})
    )

internal fun artistWorkProjection(rows:List<CatalogueEntity>,workTypes:Map<String,String>,selectedType:String,descending:Boolean):List<CatalogueEntity> =
    rows.filter {selectedType=="All" || workTypes[it.id]==selectedType}.sortedWith(
        if(descending) compareByDescending<CatalogueEntity>{SearchText.normalize(it.title)}.thenBy {it.id}
        else compareBy<CatalogueEntity>({SearchText.normalize(it.title)},{it.id})
    )

/** Nav-entry memory only. Queries survive detail/Back and recreation, never process storage. */
internal class DiscoverSearchSession:androidx.lifecycle.ViewModel() {
    var query by mutableStateOf("")
}

/** One canonical perf outcome string for local/online catalogue searches. */
internal fun catalogueOutcome(error:Boolean,rowCount:Int):String =
    "outcome=${if(error)"error" else if(rowCount==0)"empty" else "results"} result_count=$rowCount"
