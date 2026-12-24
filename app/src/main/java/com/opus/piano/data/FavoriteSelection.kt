package com.opus.piano.data

/**
 * Favourite works are catalogue work IDs stored in the existing `favoritePiece` profile field,
 * so no Room schema or backup format changes. A value without the [PREFIX] is a historical
 * free-text favourite and is preserved untouched until the user chooses catalogue works.
 */
object FavoriteWorks {
    const val PREFIX = "w:"
    /** Maximum selections that fit the existing 240-character backup validation limit. */
    const val MAX_WORKS = 6

    fun decode(value: String): List<String> {
        if (!value.startsWith(PREFIX)) return emptyList()
        return value.removePrefix(PREFIX).split(',')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
    }

    fun legacyText(value: String): String? =
        value.trim().takeIf { it.isNotEmpty() && !it.startsWith(PREFIX) }

    fun encode(ids: List<String>): String {
        val unique = ids.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(MAX_WORKS)
        return if (unique.isEmpty()) "" else PREFIX + unique.joinToString(",")
    }

    fun add(value: String, id: String): String = encode(decode(value) + id.trim())

    fun remove(value: String, id: String): String = encode(decode(value) - id)

    fun fits(ids: List<String>): Boolean {
        val encoded = encode(ids)
        return encoded.length in 0..FIELD_LIMIT
    }

    const val FIELD_LIMIT = 240
}

/**
 * Unified favorite composer rows. Catalogue entries keep their canonical catalogue id; a
 * composer that is not in the catalogue uses a stable `custom:<name>` id in the same
 * `favorite_composers` table. Both kinds share one ordered list on every screen.
 */
object FavoriteComposers {
    const val CUSTOM_PREFIX = "custom:"
    const val MAX_CUSTOM_NAME = 120

    fun isCustom(id: String): Boolean = id.startsWith(CUSTOM_PREFIX)
    fun customId(name: String): String? {
        val clean = name.trim().replace(Regex("\\s+"), " ").take(MAX_CUSTOM_NAME)
        return if (clean.isEmpty()) null else CUSTOM_PREFIX + clean
    }
    fun customName(id: String): String = if (isCustom(id)) id.removePrefix(CUSTOM_PREFIX) else id
    fun validId(id: String): Boolean = id.isNotBlank() && id.length <= 160
}

/**
 * Period options come from the bundled catalogue taxonomy. The fallback matches the reviewed
 * `classical-composers.json` periods when the catalogue is not yet available; no category is
 * invented and the stored value stays the canonical catalogue term.
 */
object FavoritePeriods {
    val defaults: List<String> = listOf(
        "Baroque",
        "Classical",
        "Romantic",
        "Impressionism and Turn of the Century",
        "Modernism and 20th Century",
        "Contemporary and Neoclassical",
        "Ragtime, Jazz and American Music",
    )

    private val order: List<String> = listOf(
        "Medieval",
        "Renaissance",
        "Baroque",
        "Classical",
        "Romantic",
        "Impressionism and Turn of the Century",
        "Impressionist",
        "Modernism and 20th Century",
        "Modern",
        "Contemporary and Neoclassical",
        "Ragtime, Jazz and American Music",
    )

    fun options(available: List<String>): List<String> {
        val values = available.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
            .ifEmpty { defaults }
        return values.sortedWith(
            compareBy(
                { order.indexOf(it).let { rank -> if (rank < 0) Int.MAX_VALUE else rank } },
                { it },
            )
        )
    }

    fun isKnown(value: String, available: List<String>): Boolean =
        value.isNotBlank() && value in options(available)
}
