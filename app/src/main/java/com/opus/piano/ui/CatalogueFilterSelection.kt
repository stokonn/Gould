package com.opus.piano.ui

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue
import com.opus.piano.data.catalogue.SearchFilter

/**
 * One independent catalogue filter selection: period, composer and work type, the same values the
 * canonical catalogue search binds to. The Library keeps a single instance for its Catalogue tab,
 * so these choices never mix with the Repertoire sort/practice-stage filter and survive switching
 * between the two tabs for as long as the Library screen is alive.
 */
@Stable
internal class CatalogueFilterSelection {
    var periods by mutableStateOf(emptyList<String>())
    var artists by mutableStateOf(emptyList<String>())
    var types by mutableStateOf(emptyList<String>())

    val count: Int get() = periods.size + artists.size + types.size
    val isActive: Boolean get() = count > 0

    fun clear() {
        periods = emptyList()
        artists = emptyList()
        types = emptyList()
    }

    /** A filter over canonical catalogue metadata only; no repertoire state participates. */
    fun searchFilter(category: String = "all"): SearchFilter = SearchFilter(
        category = category,
        artistIds = artists.toSet(),
        periods = periods.toSet(),
        workTypes = types.toSet(),
    )
}

/** Persists a selection across recreation. Entity ids, curated periods and work types never
 *  contain the unit separator, so one saveable string per section is lossless. */
private const val SECTION_SEPARATOR = '\u0001'

internal val CatalogueFilterSelectionSaver = listSaver<CatalogueFilterSelection, String>(
    save = { listOf(it.periods.joinToString(SECTION_SEPARATOR.toString()),
        it.artists.joinToString(SECTION_SEPARATOR.toString()),
        it.types.joinToString(SECTION_SEPARATOR.toString())) },
    restore = { saved ->
        fun section(index: Int) = saved.getOrNull(index).orEmpty()
            .split(SECTION_SEPARATOR).filter { it.isNotBlank() }
        CatalogueFilterSelection().apply {
            periods = section(0)
            artists = section(1)
            types = section(2)
        }
    },
)
