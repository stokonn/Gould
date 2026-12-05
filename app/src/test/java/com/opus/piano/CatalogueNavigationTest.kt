package com.opus.piano

import com.opus.piano.data.CatalogWork
import com.opus.piano.data.CatalogComposer
import com.opus.piano.data.catalogue.CatalogueEntity
import org.junit.Assert.*
import org.junit.Test

class CatalogueNavigationTest {
    @Test fun composerRouteUsesIdNotDisplayName() {
        assertEquals("catalog/composer/abc-123", com.opus.piano.ui.composerRoute("abc-123"))
    }

    @Test fun compositionComposerResolvesByIdEvenWithDuplicateNames() {
        val composers = listOf(
            CatalogComposer(id = "id-1", name = "Johann Strauss"),
            CatalogComposer(id = "id-2", name = "Johann Strauss")
        )
        val work = CatalogWork(id = "w1", composerId = "id-2", title = "Waltz")
        assertEquals("id-2", com.opus.piano.ui.compositionComposer(work, composers)?.id)
    }

    @Test fun compositionComposerReturnsNullForMissingComposer() {
        val work = CatalogWork(id = "w1", composerId = "missing", title = "Waltz")
        assertNull(com.opus.piano.ui.compositionComposer(work, emptyList()))
    }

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
