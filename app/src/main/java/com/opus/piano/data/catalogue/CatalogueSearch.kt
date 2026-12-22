package com.opus.piano.data.catalogue

import java.text.Normalizer
import java.util.Locale

/** Accent-folded normalization shared by search queries and presentation. */
object SearchText {
    fun normalize(value: String): String {
        val folded = value.take(512).trim()
            .replace("þ", "th").replace("Þ", "Th").replace('ð', 'd').replace('Ð', 'D')
            .replace('ı', 'i').replace('İ', 'I').replace("ß", "ss")
        return Normalizer.normalize(folded, Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "").lowercase(Locale.ROOT)
            .replace(Regex("([a-z])([0-9])"), "$1 $2").replace(Regex("([0-9])([a-z])"), "$1 $2")
            .replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()
    }
    fun near(a: String, b: String): Boolean {
        if (kotlin.math.abs(a.length - b.length) > 1) return false
        var i = 0; var j = 0; var changes = 0
        while (i < a.length && j < b.length) {
            if (a[i] == b[j]) { i++; j++ } else {
                if (++changes > 1) return false
                if (a.length >= b.length) i++
                if (b.length >= a.length) j++
            }
        }
        return changes + (a.length - i) + (b.length - j) <= 1
    }
    fun hash(value: String) = com.opus.piano.data.sha256Hex(value.toByteArray())
}

/**
 * Search filter bound to the v3 catalogue. `artistIds` are canonical composer CIDs (or exact
 * legacy composer identifiers resolved at the query boundary). `workTypes` are the curated work
 * types present in the catalogue (Invention, Ballade, ...).
 */
data class SearchFilter(
    val category: String = "all",
    val artistId: String? = null,
    val period: String? = null,
    val artistIds: Set<String> = emptySet(),
    val periods: Set<String> = emptySet(),
    val workTypes: Set<String> = emptySet(),
    /** Orders an empty-query page by the owner-curated default composer list first. */
    val defaultOrder: Boolean = false,
) {
    init {
        require(category in setOf("all", "works", "artists", "albums"))
        artistId?.let { CatalogueValidation.entityId(it) }
        artistIds.forEach { CatalogueValidation.entityId(it) }
        require(period == null || period.length <= 80)
        require(periods.all { it.isNotBlank() && it.length <= 80 })
        require(workTypes.all { it in WORK_TYPES })
    }
    val effectiveArtists: Set<String> get() = (artistIds + listOfNotNull(artistId)).toSet()
    val effectivePeriods: Set<String> get() = (periods + listOfNotNull(period)).toSet()
    /** Legacy taxonomy kinds kept for compatibility helpers; v3 query code maps canonical kinds. */
    val kinds: List<String> get() = when (category) {
        "works" -> listOf("work", "arrangement")
        "artists" -> listOf("artist")
        "albums" -> listOf("album")
        else -> listOf("work", "arrangement", "artist", "album", "collection")
    }
    /** Stable binding for cursors and paging. */
    fun bindingKey(): String = listOf(
        category,
        effectiveArtists.sorted().joinToString(","),
        effectivePeriods.sorted().joinToString(","),
        workTypes.sorted().joinToString(","),
        if (defaultOrder) "default" else "",
    ).joinToString("|")

    companion object {
        /** Curated work forms present in the v3 Gould catalogue (validated by the v3 check script). */
        val WORK_TYPES: Set<String> = setOf("Air and variations", "Album leaf", "Allemande", "Applicatio", "Aria and variations", "Ballade", "Barcarolle", "Berceuse", "Boléro", "Bourrée", "Canon", "Capriccio", "Chamber work", "Character piece", "Concert allegro", "Concertante", "Concerto", "Concerto transcription", "Contredanse", "Duet", "Fantasia", "Fantasia and fugue", "Fantasy", "Folk setting", "Fragment", "Fugue", "Funeral march", "Galop", "Gigue", "Harmonization", "Impromptu", "Invention", "Mazurka", "Minuet", "Nocturne", "Overture", "Partita", "Polonaise", "Prelude", "Prelude and fugue", "Prelude and partita", "Prelude, fugue and allegro", "Rondo", "Sarabande and variations", "Scherzo", "Sinfonia", "Sonata", "Song", "Suite", "Tarantelle", "Toccata", "Transcription", "Variation", "Variations", "Waltz", "Écossaise", "Étude")
    }
}

/** Disposable display data that travels with a page; never identity. */
data class CatalogueRowInfo(
    val artistType: String? = null,
    val composers: List<String> = emptyList(),
    val providers: List<String> = emptyList(),
    /** Canonical composer CIDs in the same order as [composers]; never display names. */
    val composerIds: List<String> = emptyList(),
    /** Curated musical era for a bundled composer, e.g. "Baroque"; null when not curated. */
    val period: String? = null,
    val birth: String? = null,
    val death: String? = null,
)

data class CatalogueSearchPage(
    val items: List<CatalogueEntity>,
    val nextCursor: String?,
    val generation: String,
    val workTypes: Map<String, String> = emptyMap(),
    val rowInfo: Map<String, CatalogueRowInfo> = emptyMap(),
)

internal const val SUGGESTION_LIMIT = 3
