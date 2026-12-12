package com.opus.piano

import com.opus.piano.data.catalogue.CatalogueEntity
import org.junit.Assert.*
import org.junit.Test

class CatalogueNavigationTest {
    @Test fun catalogueDisplayOrderSortsByTitleAndId() {
        val rows = listOf(
            CatalogueEntity(id = "b", kind = "work", title = "Beta"),
            CatalogueEntity(id = "a", kind = "work", title = "Alpha"),
            CatalogueEntity(id = "c", kind = "work", title = "Alpha")
        )
        val ascending = com.opus.piano.ui.catalogueDisplayOrder(rows, false).map { it.id }
        assertEquals(listOf("a", "c", "b"), ascending)
        val descending = com.opus.piano.ui.catalogueDisplayOrder(rows, true).map { it.id }
        assertEquals(listOf("b", "a", "c"), descending)
    }
}
