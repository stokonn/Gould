package com.opus.piano.data.catalogue

import com.opus.piano.data.catalogText

/**
 * Resolves the user's stored favorite-artist display name to one artist identity of the bundled
 * catalogue.
 *
 * The profile has always stored a display name (no id column and no backup-format change), so the
 * identity is resolved at read time against the same canonical artist rows the catalogue itself
 * shows. Rules:
 *
 * - Only an exact normalized-name match counts. A partial match could attach a different
 *   composer's portrait to the name on the card.
 * - [artists] is the catalogue's deterministic artist order (richest credited row first), so two
 *   genuinely different artists who share a display name always resolve to the same row.
 * - A blank name or no match resolves to null, and the caller then shows the neutral placeholder
 *   rather than an unrelated portrait.
 */
fun resolveCatalogueArtist(name: String, artists: List<CatalogueEntity>): CatalogueEntity? {
    val wanted = catalogText(name)
    if (wanted.isBlank()) return null
    return artists.firstOrNull { it.kind == "artist" && catalogText(it.title) == wanted }
}

/** Local, offline suggestions for the favorite-artist field; every match is a real artist row. */
fun catalogueArtistSuggestions(artists: List<CatalogueEntity>, query: String, limit: Int = 8): List<CatalogueEntity> {
    require(limit > 0)
    val tokens = catalogText(query).split(' ').filter { it.isNotBlank() }
    if (tokens.isEmpty()) return emptyList()
    return artists.asSequence()
        .filter { it.kind == "artist" && tokens.all { token -> catalogText(it.title).contains(token) } }
        .sortedWith(compareBy<CatalogueEntity>({ catalogText(it.title) }, { it.id }))
        .distinctBy { it.id }
        .take(limit)
        .toList()
}
