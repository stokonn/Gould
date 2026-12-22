package com.opus.piano.data.catalogue

import com.opus.piano.data.catalogText

/** Resolves a stored favorite-artist display name to one composer identity of the v3 catalogue. */
fun resolveCatalogueArtist(name: String, artists: List<CatalogueEntity>): CatalogueEntity? {
    val wanted = catalogText(name)
    if (wanted.isBlank()) return null
    return artists.firstOrNull { (it.kind == "artist" || it.kind == "composer") && catalogText(it.title) == wanted }
}

/** Local, offline suggestions for the favorite-artist field; every match is a real composer row. */
fun catalogueArtistSuggestions(artists: List<CatalogueEntity>, query: String, limit: Int = 8): List<CatalogueEntity> {
    require(limit > 0)
    val tokens = catalogText(query).split(' ').filter { it.isNotBlank() }
    if (tokens.isEmpty()) return emptyList()
    return artists.asSequence()
        .filter { (it.kind == "artist" || it.kind == "composer") && tokens.all { token -> catalogText(it.title).contains(token) } }
        .sortedWith(compareBy<CatalogueEntity>({ catalogText(it.title) }, { it.id }))
        .distinctBy { it.id }
        .take(limit)
        .toList()
}
