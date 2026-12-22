package com.opus.piano.data.catalogue

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import com.opus.piano.data.catalogue.providers.SourceState
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.Base64
import java.util.Locale

data class SearchSource(val provider: String, val state: SourceState, val error: String? = null, val refreshState: SourceState? = null, val requestKind: String? = null)

data class DiscoverSearch(
    val queryId: String,
    val page: CatalogueSearchPage,
    val sources: List<SearchSource> = emptyList(),
    val candidates: List<CatalogueCandidate> = emptyList(),
    val continuation: String? = null,
    val limitReached: Boolean = false,
    val providerEntityIds: Set<String> = emptySet(),
)

/**
 * Local-first catalogue repository backed entirely by the Gould Catalogue 2.0 v3 SQLite package.
 *
 * Discover, Library → Catalogue, composer profiles, work details, collections, movements, filters
 * and offline search all read canonical Gauss/`gould:` CIDs from [GouldCatalogueStore]. No
 * MusicBrainz core database, online ingestion or provider call is part of this path; the catalogue
 * is fully functional offline. Personal repertoire/progress links are resolved through the exact
 * `legacy_identity` alias table at the repository boundary.
 */
class DiscoverRepository(
    private val catalogue: GouldCatalogueStore,
    private val language: String = "en",
) {
    private data class Hit(val entity: CatalogueEntity, val rank: Int)

    private suspend fun snapshot(): GouldCatalogueSnapshot = withContext(Dispatchers.IO) {
        check(catalogue.ensureInstalledBlocking()) { "Gould catalogue could not be installed" }
        catalogue.snapshot()
    }

    private fun viewKind(kind: String): String = when (kind) {
        "composer" -> "artist"
        else -> kind
    }

    private fun entity(snapshot: GouldCatalogueSnapshot, cid: String, kind: String? = null): CatalogueEntity? = when (kind ?: kindOf(snapshot, cid)) {
        "composer" -> snapshot.composer(cid)?.let { CatalogueEntity(id = it.cid, kind = "artist", title = it.name) }
        "work" -> snapshot.work(cid)?.let { CatalogueEntity(id = it.cid, kind = "work", title = it.title) }
        "collection" -> snapshot.collection(cid)?.let { CatalogueEntity(id = it.cid, kind = "collection", title = it.shortTitle.ifBlank { it.title }) }
        "movement" -> snapshot.movement(cid)?.let { CatalogueEntity(id = it.cid, kind = "movement", title = it.title) }
        else -> null
    }

    private fun kindOf(snapshot: GouldCatalogueSnapshot, cid: String): String? = when {
        snapshot.composer(cid) != null -> "composer"
        snapshot.work(cid) != null -> "work"
        snapshot.collection(cid) != null -> "collection"
        snapshot.movement(cid) != null -> "movement"
        else -> null
    }

    private fun composerOf(snapshot: GouldCatalogueSnapshot, cid: String): String? = when (kindOf(snapshot, cid)) {
        "composer" -> cid
        "work" -> snapshot.work(cid)?.composerCid
        "movement" -> snapshot.movement(cid)?.workCid?.let { snapshot.work(it)?.composerCid }
        "collection" -> snapshot.collection(cid)?.composerCid
        else -> null
    }

    private fun rowInfo(snapshot: GouldCatalogueSnapshot, cid: String): CatalogueRowInfo? {
        return when (kindOf(snapshot, cid)) {
            "composer" -> snapshot.composer(cid)?.let { composer ->
                CatalogueRowInfo(artistType = "composer", period = composer.period.ifBlank { null },
                    birth = composer.birth.ifBlank { null }, death = composer.death.ifBlank { null })
            }
            "work" -> snapshot.work(cid)?.let { work ->
                val composer = snapshot.composer(work.composerCid)
                CatalogueRowInfo(composers = listOfNotNull(composer?.name),
                    composerIds = listOfNotNull(composer?.cid), period = composer?.period?.ifBlank { null })
            }
            "movement" -> snapshot.movement(cid)?.let { movement ->
                snapshot.work(movement.workCid)?.let { work -> rowInfo(snapshot, work.cid) }
            }
            "collection" -> snapshot.collection(cid)?.let { collection ->
                snapshot.composer(collection.composerCid)?.let { composer ->
                    CatalogueRowInfo(composers = listOf(composer.name), composerIds = listOf(composer.cid),
                        period = composer.period.ifBlank { null })
                }
            }
            else -> null
        }
    }

    private fun kindPriority(kind: String) = when (kind) {
        "composer" -> 0; "work" -> 1; "collection" -> 2; else -> 3
    }

    private fun matchesKinds(kind: String, category: String): Boolean = when (category) {
        "works" -> kind == "work" || kind == "movement"
        "artists" -> kind == "composer"
        "albums" -> false
        else -> true
    }

    private fun matchesFilters(
        snapshot: GouldCatalogueSnapshot,
        kind: String,
        cid: String,
        filter: SearchFilter,
        resolvedArtists: Set<String>,
        periodComposers: Set<String>,
        hasPeriodFilter: Boolean,
    ): Boolean {
        val composerCid = composerOf(snapshot, cid)
        if (filter.effectiveArtists.isNotEmpty()) {
            if (kind == "composer") { if (cid !in resolvedArtists) return false }
            else if (composerCid == null || composerCid !in resolvedArtists) return false
        }
        if (hasPeriodFilter) {
            if (kind == "composer") { if (cid !in periodComposers) return false }
            else if (composerCid == null || composerCid !in periodComposers) return false
        }
        if (filter.workTypes.isNotEmpty()) {
            when (kind) {
                "work" -> if (snapshot.work(cid)?.workType !in filter.workTypes) return false
                "movement" -> {
                    val work = snapshot.movement(cid)?.let { snapshot.work(it.workCid) }
                    if (work?.workType !in filter.workTypes) return false
                }
                else -> return false
            }
        }
        return true
    }

    private fun sortKey(snapshot: GouldCatalogueSnapshot, entity: CatalogueEntity, rank: Int): Triple<Int, String, String> =
        Triple(rank, SearchText.normalize(entity.title), entity.id)

    private suspend fun ordered(query: String, filter: SearchFilter, excluded: Set<String>): Pair<GouldCatalogueSnapshot, List<CatalogueEntity>> {
        val snapshot = snapshot()
        val resolvedArtists = filter.effectiveArtists.mapNotNull { snapshot.resolve(it, "composer") }.toSet()
        val hasPeriodFilter = filter.effectivePeriods.isNotEmpty()
        val periodComposers = if (hasPeriodFilter) snapshot.composers.filter { it.period in filter.effectivePeriods }.map { it.cid }.toSet() else emptySet()
        val candidates: List<Hit>
        if (query.isBlank()) {
            val all = snapshot.composers.map { "composer" to it.cid } +
                snapshot.works.map { "work" to it.cid } +
                snapshot.collections.map { "collection" to it.cid } +
                snapshot.movements.map { "movement" to it.cid }
            candidates = all.mapNotNull { (kind, cid) ->
                if (!matchesKinds(kind, filter.category)) return@mapNotNull null
                if (!matchesFilters(snapshot, kind, cid, filter, resolvedArtists, periodComposers, hasPeriodFilter)) return@mapNotNull null
                entity(snapshot, cid, kind)?.let { Hit(it, 0) }
            }
        } else {
            val hits = withContext(Dispatchers.IO) { catalogue.searchRaw(query, 500) }
            val seen = LinkedHashSet<String>()
            val list = mutableListOf<Hit>()
            hits.forEachIndexed { index, hit ->
                if (!seen.add(hit.cid)) return@forEachIndexed
                val kind = hit.kind
                if (!matchesKinds(kind, filter.category)) return@forEachIndexed
                if (!matchesFilters(snapshot, kind, hit.cid, filter, resolvedArtists, periodComposers, hasPeriodFilter)) return@forEachIndexed
                entity(snapshot, hit.cid, kind)?.let { list += Hit(it, index) }
            }
            candidates = list
        }
        val filtered = candidates.filter { it.entity.id !in excluded }
        val curatedOrder = snapshot.curatedComposerOrder()
        val curatedRank = curatedOrder.withIndex().associate { (index, cid) -> cid to index }
        val sorted = if (filter.defaultOrder && query.isBlank()) {
            filtered.sortedWith(compareBy<Hit>(
                { if (it.entity.id in curatedRank) curatedRank.getValue(it.entity.id) else curatedOrder.size },
                { SearchText.normalize(it.entity.title) }, { it.entity.id },
            )).map { it.entity }
        } else {
            filtered.sortedWith(compareBy<Hit>(
                { it.rank },
                { kindPriority(kindOf(snapshot, it.entity.id).orEmpty()) },
                { SearchText.normalize(it.entity.title) },
                { it.entity.id },
            )).map { it.entity }
        }
        return snapshot to sorted
    }

    private fun generation(snapshot: GouldCatalogueSnapshot): String = "gould-v3:${snapshot.composers.size}:${snapshot.works.size}:${snapshot.aliases.size}"

    private fun encodeCursor(binding: String, generation: String, offset: Int): String =
        Base64.getUrlEncoder().withoutPadding().encodeToString("4|$binding|$generation|$offset".toByteArray(Charsets.UTF_8))

    private fun decodeCursor(value: String, binding: String, generation: String): Int {
        require(value.length <= 1024) { "Invalid search cursor" }
        val parts = String(Base64.getUrlDecoder().decode(value), Charsets.UTF_8).split('|')
        require(parts.size == 4 && parts[0] == "4" && parts[1] == binding && parts[2] == generation) { "Stale or incompatible search cursor" }
        val offset = parts[3].toIntOrNull()
        require(offset != null && offset in 0..10000) { "Invalid search cursor" }
        return offset
    }

    private suspend fun pageAt(query: String, filter: SearchFilter, cursor: String?, limit: Int, excluded: Set<String>): CatalogueSearchPage {
        require(query.length <= 256 && limit in 1..40 && excluded.size <= 500)
        excluded.forEach { CatalogueValidation.entityId(it) }
        val normalized = SearchText.normalize(query)
        val (snapshot, ordered) = ordered(normalized, filter, excluded)
        val gen = generation(snapshot)
        val binding = SearchText.hash("$normalized|${filter.bindingKey()}")
        val offset = cursor?.let { decodeCursor(it, binding, gen) } ?: 0
        val slice = ordered.drop(offset).take(limit)
        val next = if (offset + limit < ordered.size) encodeCursor(binding, gen, offset + limit) else null
        val workTypes = slice.mapNotNull { entity ->
            if (entity.kind == "work" || entity.kind == "movement") {
                val work = if (entity.kind == "work") snapshot.work(entity.id) else snapshot.movement(entity.id)?.let { snapshot.work(it.workCid) }
                work?.let { entity.id to it.workType }
            } else null
        }.toMap()
        return CatalogueSearchPage(
            items = slice,
            nextCursor = next,
            generation = gen,
            workTypes = workTypes,
            rowInfo = slice.mapNotNull { entity -> rowInfo(snapshot, entity.id)?.let { entity.id to it } }.toMap(),
        )
    }

    suspend fun searchPage(query: String, filter: SearchFilter = SearchFilter(), cursor: String? = null, limit: Int = 40, excluded: Set<String> = emptySet()): CatalogueSearchPage =
        pageAt(query, filter, cursor, limit, excluded)

    /** The catalogue's opening list: the owner-curated composer order, shown before any query. */
    suspend fun landing(sessionId: String = java.util.UUID.randomUUID().toString()): CatalogueSearchPage =
        pageAt("", SearchFilter("artists", defaultOrder = true), null, 25, emptySet())

    /** Same local data, identity, pagination and detail path in both tabs. No network. */
    suspend fun library(query: String, category: String = "all", cursor: String? = null, sessionId: String = java.util.UUID.randomUUID().toString()): CatalogueSearchPage {
        require(query.length <= 256 && category in setOf("all", "artists", "works"))
        val curatedDefault = category == "all" && query.isBlank()
        return pageAt(query, SearchFilter(category = category, defaultOrder = curatedDefault), cursor, 40, emptySet())
    }

    internal suspend fun filters(@Suppress("UNUSED_PARAMETER") context: CataloguePerformance.Context): DiscoverFilters = filters()

    suspend fun filters(): DiscoverFilters {
        val snapshot = snapshot()
        val artists = snapshot.composers.map { composer ->
            CatalogueEntity(id = composer.cid, kind = "artist", title = composer.name)
        }.sortedWith(compareBy({ SearchText.normalize(it.title) }, { it.id }))
        val grouped = groupArtistFilterRows(artists)
        val periodOrder = listOf(
            "Medieval", "Renaissance", "Baroque", "Classical", "Romantic",
            "Impressionism and Turn of the Century", "Impressionist",
            "Modernism and 20th Century", "Modern", "Contemporary and Neoclassical",
            "Ragtime, Jazz and American Music",
        )
        val periods = snapshot.composers.map { it.period }.filter { it.isNotBlank() }.distinct()
            .sortedWith(compareBy({ periodOrder.indexOf(it).let { rank -> if (rank < 0) Int.MAX_VALUE else rank } }, { it }))
        val workTypes = snapshot.works.map { it.workType }.filter { it.isNotBlank() }.distinct().sorted()
        return DiscoverFilters(grouped.first, periods, workTypes, grouped.second)
    }

    suspend fun page(query: String, filter: SearchFilter, cursor: String? = null) = pageAt(query, filter, cursor, 40, emptySet())

    suspend fun suggestions(query: String, limit: Int = SUGGESTION_LIMIT): List<CatalogueEntity> {
        if (query.trim().length < 2) return emptyList()
        val snapshot = snapshot()
        val capped = minOf(limit, SUGGESTION_LIMIT)
        return withContext(Dispatchers.IO) { catalogue.searchRaw(query, 24) }
            .mapNotNull { hit -> entity(snapshot, hit.cid, hit.kind) }
            .sortedWith(compareBy({ if (it.kind == "artist") 0 else 1 }, { SearchText.normalize(it.title) }, { it.id }))
            .distinctBy { it.id }
            .take(capped)
    }

    /**
     * Local results are emitted immediately. The optional online search path is not part of the
     * canonical catalogue: the curated v3 package is complete offline and no provider response is
     * ingested, so this flow emits the same local page regardless of the consent flag.
     */
    fun automaticSearch(query: String, filter: SearchFilter, language: String, online: Boolean, sessionId: String = java.util.UUID.randomUUID().toString()): Flow<DiscoverSearch> = channelFlow {
        val page = pageAt(query, filter, null, 40, emptySet())
        send(DiscoverSearch(sessionId, page, emptyList(), emptyList(), page.nextCursor, false, emptySet()))
    }

    fun search(query: String, filter: SearchFilter, language: String, online: Boolean, sessionId: String = java.util.UUID.randomUUID().toString(), onlineStartedAtNanos: Long? = null, initial: DiscoverSearch? = null): Flow<DiscoverSearch> = channelFlow {
        require(query.length <= 256 && language in setOf("cs", "en"))
        val page = initial?.page ?: pageAt(query, filter, null, 40, emptySet())
        send(DiscoverSearch(sessionId, page, emptyList(), emptyList(), page.nextCursor, false, emptySet()))
    }

    suspend fun continueSearch(query: String, filter: SearchFilter, language: String, online: Boolean, cursor: String): DiscoverSearch {
        require(query.length <= 256 && language in setOf("cs", "en"))
        val page = pageAt(query, filter, cursor, 40, emptySet())
        return DiscoverSearch(java.util.UUID.randomUUID().toString(), page, emptyList(), emptyList(), page.nextCursor, false, emptySet())
    }

    suspend fun candidate(id: String): CatalogueCandidate? = null

    suspend fun resolveCandidate(candidate: CatalogueCandidate): String? = null

    suspend fun refreshMetadata(detail: DiscoverDetail): SearchSource = SearchSource("musicbrainz", SourceState.MISSING)

    suspend fun supplement(detail: DiscoverDetail, language: String): List<SearchSource> = emptyList()

    suspend fun portraitMetadata(id: String): JSONObject? = null

    suspend fun clearResponseCache() {}

    suspend fun detail(id: String): CatalogueAccess<DiscoverDetail?> {
        return try {
            val snapshot = snapshot()
            val cid = listOf("composer", "work", "collection", "movement")
                .firstNotNullOfOrNull { kind -> snapshot.resolve(id, kind) }
                ?: return CatalogueAccess.Available(null)
            val canonicalKind = kindOf(snapshot, cid) ?: return CatalogueAccess.Available(null)
            val viewKind = viewKind(canonicalKind)
            val base = entity(snapshot, cid, canonicalKind) ?: return CatalogueAccess.Available(null)
            val identities = snapshot.aliases.entries.filter { it.value == cid }.map { (key, target) ->
                CatalogueExternalIdentity(
                    provider = key.namespace,
                    providerKind = key.kind,
                    externalId = key.legacyId,
                    entityId = target,
                    evidence = "Verified legacy identity in Gould Catalogue v3",
                    reviewState = "reviewed",
                )
            }
            val texts = snapshot.editorial[cid].orEmpty()
            val assertions = texts.mapIndexed { index, text ->
                val sourceId = "curated:${text.field}:$index"
                val rightsId = "curated:rights"
                val payload = JSONObject().put("value", text.text).put("language", text.language).toString()
                SourcedAssertion(
                    CatalogueAssertion(id = "$cid:${text.field}:$index", entityKey = 0, field = text.field,
                        valueJson = payload, sourceId = sourceId, rightsId = rightsId, selected = true),
                    CatalogueSource(id = sourceId, provider = "gould", recordId = cid, revision = text.status,
                        payloadSha256 = SearchText.hash(text.text), retrievedAt = "2026-12-21T00:00:00Z",
                        sourceUrl = ""),
                    CatalogueRights(id = rightsId, license = "CC0-1.0",
                        licenseUrl = "https://creativecommons.org/publicdomain/zero/1.0/",
                        attribution = "Gould curated catalogue", reviewState = "approved", adaptation = ""),
                )
            }
            val relationships = mutableListOf<Pair<CatalogueRelationship, CatalogueEntity>>()
            fun related(fromId: String, fromKind: String, fromCanonicalKind: String, toId: String, toCanonicalKind: String, type: String, role: String = "", position: Int = 0) {
                val target = entity(snapshot, toId, toCanonicalKind) ?: return
                relationships += CatalogueRelationship(
                    id = "$type:$fromId:$toId", type = type,
                    fromId = fromId, fromKind = viewKind(fromCanonicalKind),
                    toId = toId, toKind = viewKind(toCanonicalKind),
                    position = position, role = role,
                ) to target
            }
            var workType: String? = null
            when (canonicalKind) {
                "work" -> {
                    val work = snapshot.work(cid)!!
                    workType = work.workType
                    related(cid, viewKind, "work", work.composerCid, "composer", "credit", "composer")
                    snapshot.collectionByComposerMembership(cid).forEach { (collection, position) ->
                        related(collection.cid, viewKind, "collection", cid, "work", "contains", position = position)
                    }
                    snapshot.movementsOf(cid).forEachIndexed { index, movement ->
                        related(movement.cid, viewKind, "movement", cid, "work", "part", position = index + 1)
                    }
                }
                "composer" -> {
                    snapshot.worksOf(cid).take(200).forEachIndexed { index, work ->
                        related(work.cid, viewKind, "work", cid, "composer", "credit", "composer", index + 1)
                    }
                }
                "movement" -> {
                    val movement = snapshot.movement(cid)!!
                    workType = snapshot.work(movement.workCid)?.workType
                    related(movement.cid, viewKind, "movement", movement.workCid, "work", "part")
                }
                "collection" -> {
                    snapshot.collection(cid)?.entries.orEmpty().forEach { entry ->
                        entry.workCid?.let { related(entry.workCid, viewKind, "work", cid, "collection", "contains") }
                    }
                }
            }
            CatalogueAccess.Available(
                DiscoverDetail(
                    entity = CatalogueEntity(id = base.id, kind = base.kind, title = base.title),
                    identities = identities,
                    assertions = assertions,
                    relationships = relationships,
                    workType = workType,
                    workTypes = emptyMap(),
                )
            )
        } catch (e: Exception) {
            CatalogueAccess.Unavailable(cause = e)
        }
    }

    companion object { const val FRESH_MILLIS = 24 * 60 * 60 * 1000L }
}

private fun GouldCatalogueSnapshot.collectionByComposerMembership(workCid: String): List<Pair<GouldCollection, Int>> =
    collections.flatMap { collection ->
        collection.entries.mapIndexedNotNull { index, entry ->
            if (entry.workCid == workCid) collection to (entry.number ?: index + 1) else null
        }
    }

data class SourcedAssertion(val assertion: CatalogueAssertion, val source: CatalogueSource, val rights: CatalogueRights)

data class DiscoverFilters(
    val artists: List<CatalogueEntity> = emptyList(),
    val periods: List<String> = emptyList(),
    val workTypes: List<String> = emptyList(),
    /** Picker label ID -> every entity ID the label stands for. Empty for single-entity labels. */
    val artistGroups: Map<String, List<String>> = emptyMap(),
)

internal fun groupArtistFilterRows(rows: List<CatalogueEntity>): Pair<List<CatalogueEntity>, Map<String, List<String>>> {
    val grouped = linkedMapOf<String, MutableList<CatalogueEntity>>()
    rows.forEach { row -> grouped.getOrPut(CatalogueValidation.normalized(row.title)) { mutableListOf() } += row }
    val artists = mutableListOf<CatalogueEntity>()
    val groups = linkedMapOf<String, List<String>>()
    grouped.values.forEach { members ->
        val representative = members.first()
        artists += representative
        if (members.size > 1) groups[representative.id] = members.map { it.id }
    }
    artists.sortWith(compareBy<CatalogueEntity>({ CatalogueValidation.normalized(it.title) }, { it.id }))
    return artists to groups
}

data class DiscoverDetail(
    val entity: CatalogueEntity,
    val identities: List<CatalogueExternalIdentity>,
    val assertions: List<SourcedAssertion>,
    val relationships: List<Pair<CatalogueRelationship, CatalogueEntity>>,
    val workType: String? = null,
    val workTypes: Map<String, String> = emptyMap(),
)

/** History contains opaque canonical CIDs only, no raw queries; separate from journal/backups. */
class DiscoverHistory(context: Context, private val preferenceName: String = "goldberg-discover-history") {
    private val preferences = context.getSharedPreferences(preferenceName, Context.MODE_PRIVATE)
    val enabled get() = preferences.getBoolean("enabled", true)
    fun entries(): List<String> = preferences.getString("ids", "").orEmpty().split(',')
        .filter { it.isNotBlank() && (runCatching { CatalogueValidation.uuid(it) }.isSuccess || GouldCatalogueStore.isCid(it)) }
        .distinct().take(20)
    fun opened(id: String) {
        CatalogueValidation.entityId(id)
        if (enabled) write(listOf(id) + entries().filterNot { it == id })
    }
    fun remove(id: String) = write(entries().filterNot { it == id })
    fun clear() = write(emptyList())
    fun enabled(value: Boolean) { check(preferences.edit().putBoolean("enabled", value).commit()); if (!value) clear() }
    private fun write(ids: List<String>) { check(preferences.edit().putString("ids", ids.take(20).joinToString(",")).commit()) }
}
