package com.opus.piano.data.catalogue

import org.json.JSONArray

/**
 * Musical periods for the bundled 100-composer selection, keyed by the composer's
 * MusicBrainz artist ID. The values come from the packaged curated selection
 * (`assets/catalogue/classical-composers.json`); they are not inferred from life dates.
 */
class CataloguePeriods(
    val byComposer: Map<String, String> = emptyMap(),
    val periods: List<String> = emptyList()
) {
    fun composerIds(selected: Set<String>): List<String> =
        byComposer.filterValues { it in selected }.keys.sorted()

    companion object {
        val EMPTY = CataloguePeriods()

        /** Chronological display order; unknown values keep their first-seen order at the end. */
        private val order = listOf(
            "Medieval", "Renaissance", "Baroque", "Classical", "Romantic",
            "Impressionism and Turn of the Century", "Impressionist",
            "Modernism and 20th Century", "Modern",
            "Contemporary and Neoclassical", "Ragtime, Jazz and American Music",
        )

        fun parse(json: String): CataloguePeriods {
            val rows = JSONArray(json)
            val byComposer = LinkedHashMap<String, String>()
            val seen = LinkedHashSet<String>()
            for (index in 0 until rows.length()) {
                val row = rows.optJSONObject(index) ?: continue
                val id = row.optString("mbid").takeIf { it.isNotBlank() } ?: continue
                val period = row.optString("period").takeIf { it.isNotBlank() && it.length <= 80 } ?: continue
                byComposer.putIfAbsent(id, period)
                seen += period
            }
            val ordered = seen.sortedWith(compareBy({ order.indexOf(it).let { rank -> if (rank < 0) Int.MAX_VALUE else rank } }, { it }))
            return CataloguePeriods(byComposer, ordered)
        }
    }
}
