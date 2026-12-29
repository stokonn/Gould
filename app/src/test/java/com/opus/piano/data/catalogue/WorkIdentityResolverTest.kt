package com.opus.piano.data.catalogue

import com.opus.piano.data.Piece
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

/**
 * A saved repertoire entry resolves to a curated work only through exact stored identifiers.
 * The canonical CID, legacy curated id and identity-link evidence are accepted; composer ids,
 * missing ids and titles never resolve to a work.
 */
class WorkIdentityResolverTest {
    private fun asset(path: String): File = listOf(
        "src/main/assets/$path",
        "app/src/main/assets/$path",
        "../app/src/main/assets/$path",
    ).map(::File).firstOrNull { it.isFile } ?: error("asset not found: $path")

    private fun catalogues(): ComposerCatalogues = ComposerCatalogues(
        mapOf(
            "bach" to ComposerCatalogue.parse(asset("bach/bach-catalogue.json").readText()),
            "chopin" to ComposerCatalogue.parse(asset("chopin/chopin-catalogue.json").readText()),
        )
    )

    @Test fun goldbergResolvesFromItsCatalogIdOrIdentityLinkButNeverFromTitleOrComposer() {
        val catalogues = catalogues()
        val goldberg = catalogues.work("bach-bwv-988") ?: error("missing Goldberg")
        assertEquals("bach-bwv-988", goldberg.id)

        val byColumn = Piece(id = 1, title = "My Goldberg", composer = "Bach", catalogWorkId = "bach-bwv-988")
        assertEquals(goldberg.id, catalogues.resolve(byColumn, linkedWorkId = null)?.id)

        val byIdentityLink = Piece(id = 2, title = "My Goldberg", composer = "Bach")
        assertEquals(goldberg.id, catalogues.resolve(byIdentityLink, linkedWorkId = "bach-bwv-988")?.id)

        // A stale column falls back to the exact identity-link evidence.
        val staleColumn = Piece(id = 3, title = "My Goldberg", composer = "Bach", catalogWorkId = "deleted-work")
        assertEquals(goldberg.id, catalogues.resolve(staleColumn, linkedWorkId = "bach-bwv-988")?.id)

        val titleOnly = Piece(id = 4, title = "Goldberg Variations", composer = "Johann Sebastian Bach")
        assertNull(catalogues.resolve(titleOnly, linkedWorkId = null))
        assertNull(catalogues.resolve(titleOnly, linkedWorkId = "Goldberg Variations"))

        // A composer id is never a work id.
        val composerAsWork = Piece(
            id = 5, title = "Goldberg", composer = "Bach",
            catalogWorkId = ComposerCatalogue.BACH_COMPOSER_ID,
        )
        assertNull(catalogues.resolve(composerAsWork, linkedWorkId = ComposerCatalogue.BACH_COMPOSER_ID))
        assertNull(catalogues.resolveWorkId(ComposerCatalogue.BACH_COMPOSER_ID))
    }

    @Test fun chopinOp27ResolvesAsOneWorkWithTwoMovements() {
        val catalogues = catalogues()
        val op27 = catalogues.work("chopin-nocturne-op-27") ?: error("missing Chopin Op. 27")
        assertEquals("Two Nocturnes, Op. 27", op27.title)
        assertEquals(2, op27.movements.size)
        assertEquals(2, op27.practiceMovements.size)
        val saved = Piece(id = 1, title = "Nocturne Op. 27", composer = "Chopin", catalogWorkId = op27.id)
        assertEquals(op27.id, catalogues.resolve(saved, linkedWorkId = null)?.id)
    }

    @Test fun nocturneNo20IsOneWorkWithOneStablePracticeUnit() {
        val nocturne = catalogues().work("chopin-nocturne-b-49") ?: error("missing Nocturne no. 20")
        assertEquals("Nocturne no. 20 in C-sharp minor", nocturne.title)
        assertEquals(0, nocturne.movements.size)
        assertEquals(1, nocturne.practiceMovements.size)
        assertEquals("${nocturne.id}-m1", nocturne.practiceMovements.single().id)
        assertEquals(nocturne.title, nocturne.practiceMovements.single().title)
    }
}
