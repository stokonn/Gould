package com.opus.piano.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow
import java.text.Normalizer
import java.util.Locale

/** The same normalization is used for server queries and offline suggestions. */
fun catalogText(value: String): String = Normalizer.normalize(value, Normalizer.Form.NFD)
    .replace(Regex("\\p{M}+"), "").lowercase(Locale.ROOT)
    .replace("ø", "o").replace("ł", "l").replace("ß", "ss").replace("æ", "ae").replace("œ", "oe")
    .replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim().replace(Regex("\\s+"), " ")

@Entity(tableName = "catalog_composers")
data class CatalogComposer(
    @PrimaryKey val id: String,
    val name: String,
    val birth: String = "",
    val death: String = "",
    val epoch: String = ""
) {
    // Open Opus dates frequently use January 1 as a year placeholder. Never present those as exact dates.
    val years: String get() = listOf(birth.take(4).ifBlank { "?" }, death.take(4).ifBlank { "…" }).joinToString(" – ")
}

@Entity(tableName = "catalog_works", indices = [Index("composerId")])
data class CatalogWork(
    @PrimaryKey val id: String,
    val composerId: String,
    val title: String,
    val subtitle: String = "",
    val genre: String = "",
    val searchTerms: String = "",
    val catalogue: String = "",
    val catalogueNumber: String = "",
    val musicalKey: String = "",
    @ColumnInfo(defaultValue = "0") val popular: Boolean = false,
    @ColumnInfo(defaultValue = "0") val recommended: Boolean = false
) {
    val keyFromTitle: String get() = Regex("\\bin ([A-G](?: flat| sharp)? (?:major|minor))\\b").find(title)?.groupValues?.get(1).orEmpty()
    val catalogLabel: String get() = listOf(catalogue, catalogueNumber).filter { it.isNotBlank() }.joinToString(" ")
}

@Entity(tableName = "catalog_cache")
data class CatalogCache(@PrimaryKey val cacheKey: String, val payload: String, val fetchedAt: Long)

/** `composers` keeps every stored row for identity/links; `canonicalComposers` collapses only
 *  rows that share the same normalized name AND the same stored life dates/period (never name
 *  alone). `composerAliases` maps each collapsed legacy ID to the chosen canonical row so old
 *  favourites, sessions and deep links still resolve. */
data class CatalogSnapshot(
    val composers: List<CatalogComposer>,
    val works: List<CatalogWork>,
    val canonicalComposers: List<CatalogComposer> = composers,
    val composerAliases: Map<String, String> = emptyMap()
) {
    fun resolveComposerId(id: String): String = composerAliases[id] ?: id
    fun composerFor(id: String): CatalogComposer? {
        val resolved = resolveComposerId(id)
        return composers.firstOrNull { it.id == resolved }
    }
    fun composerGroup(id: String): Set<String> {
        val resolved = resolveComposerId(id)
        return composerAliases.filterValues { it == resolved }.keys + resolved
    }
}

/**
 * Collapses legacy catalogue rows that are demonstrably the same artist: identical normalized
 * display name, birth, death and period. A shared name alone is not identity evidence, so rows
 * with missing dates/period remain separate. The row with the most works wins (ties: smallest
 * stable ID); no database row is deleted or rewritten.
 */
fun canonicalCatalogueComposers(composers: List<CatalogComposer>, works: List<CatalogWork>): Pair<List<CatalogComposer>, Map<String, String>> {
    val workCounts = works.groupingBy { it.composerId }.eachCount()
    val groups = linkedMapOf<String, MutableList<CatalogComposer>>()
    composers.forEach { composer ->
        val birth = composer.birth.take(4)
        val death = composer.death.take(4)
        val period = catalogText(composer.epoch)
        val key = if (composer.name.isBlank() || (birth.isBlank() && death.isBlank() && period.isBlank())) {
            "id:${composer.id}"
        } else {
            listOf(catalogText(composer.name), birth, death, period).joinToString("|")
        }
        groups.getOrPut(key) { mutableListOf() } += composer
    }
    val canonical = mutableListOf<CatalogComposer>()
    val aliases = mutableMapOf<String, String>()
    groups.values.forEach { rows ->
        val chosen = rows.sortedWith(compareByDescending<CatalogComposer> { workCounts[it.id] ?: 0 }.thenBy { it.id }).first()
        canonical += chosen
        rows.filterNot { it.id == chosen.id }.forEach { aliases[it.id] = chosen.id }
    }
    canonical.sortBy { catalogText(it.name) }
    return canonical to aliases
}

data class Portrait(val url: String, val artist: String, val credit: String, val license: String, val licenseUrl: String, val sourceUrl: String)
data class ComposerProfile(
    val text: String = "", val articleUrl: String = "", val wikidataUrl: String = "",
    val birth: String = "", val death: String = "", val portrait: Portrait? = null,
    val license: String = "", val licenseUrl: String = "", val origin: String = ""
)
data class CatalogLoad<T>(val value: T, val cached: Boolean, val warning: String? = null, val fetchedAt: Long = 0L)

@Dao
interface CatalogDao {
    @Query("SELECT * FROM catalog_composers ORDER BY name COLLATE NOCASE") fun composers(): Flow<List<CatalogComposer>>
    @Query("SELECT * FROM catalog_works ORDER BY title COLLATE NOCASE") fun works(): Flow<List<CatalogWork>>
    @Query("SELECT * FROM catalog_composers") suspend fun allComposers(): List<CatalogComposer>
    @Query("SELECT * FROM catalog_works") suspend fun allWorks(): List<CatalogWork>
    @Query("SELECT * FROM catalog_composers WHERE id = :id") suspend fun composer(id: String): CatalogComposer?
    @Query("SELECT * FROM catalog_works WHERE id = :id") suspend fun work(id: String): CatalogWork?
    @Upsert suspend fun putComposers(items: List<CatalogComposer>)
    @Upsert suspend fun putWorks(items: List<CatalogWork>)
    @Query("SELECT * FROM catalog_cache WHERE cacheKey = :key") suspend fun cache(key: String): CatalogCache?
    @Upsert suspend fun putCache(value: CatalogCache)
}
