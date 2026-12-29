package com.opus.piano.data.catalogue

import com.opus.piano.data.Piece

/**
 * Resolves one saved repertoire entry to the canonical curated work.
 *
 * Both the legacy column and the versioned identity-link evidence are exact identifiers. The
 * resolver never guesses by title and never treats a composer id as a work id.
 */
fun ComposerCatalogues.resolve(piece: Piece, linkedWorkId: String?): CuratedWork? {
    val candidates = listOfNotNull(
        piece.catalogWorkId?.takeIf { it.isNotBlank() },
        linkedWorkId?.takeIf { it.isNotBlank() },
    ).distinct()
    return candidates.firstNotNullOfOrNull { work(it) }
}

fun ComposerCatalogues.resolveWorkId(value: String?): String? =
    value?.takeIf { it.isNotBlank() }?.let { work(it)?.id }
