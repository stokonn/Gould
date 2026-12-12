package com.opus.piano.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.opus.piano.data.CatalogRepository
import com.opus.piano.data.CatalogSnapshot
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn

/**
 * Read-only projection of the persisted legacy catalogue rows.
 *
 * Gould no longer browses or searches the online Open Opus catalogue. What remains is the
 * metadata that older installations already stored in `catalog_composers` / `catalog_works`:
 * it supplies catalogue labels and composer names for personal repertoire entries that were
 * saved before the canonical bundled catalogue existed. New browsing, search and adding all go
 * through [com.opus.piano.data.catalogue.DiscoverRepository] and [com.opus.piano.data.catalogue.ComposerCatalogues].
 */
class CatalogViewModel(repository: CatalogRepository) : ViewModel() {
    val snapshot = repository.snapshot.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        CatalogSnapshot(emptyList(), emptyList()),
    )
}
