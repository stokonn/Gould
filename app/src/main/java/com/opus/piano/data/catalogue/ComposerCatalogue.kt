package com.opus.piano.data.catalogue

import android.content.Context
import com.opus.piano.data.LearningStatus
import com.opus.piano.data.objects
import org.json.JSONObject

/**
 * A curated composer catalogue, read from a reviewed JSON asset.
 *
 * The same schema and the same Compose components serve every curated composer (Bach ships in
 * `bach/bach-catalogue.json`, Chopin in `chopin/chopin-catalogue.json`). Nothing in the model or
 * the screens is specific to one composer: the catalogue names its own composer id, asset
 * directory, sets, works, movements and collections.
 *
 * The catalogue is read-only reference data (like the bundled artwork manifest), so it ships as an
 * asset instead of being copied into the user's journal database. Only movement progress and the
 * movement-to-session links are user data and live in Room.
 */
data class CuratedMovement(
    val id: String,
    val position: Int,
    val title: String,
    val key: String = "",
)

data class CuratedWork(
    val id: String,
    val catalog: String,
    val catalogNumber: Int?,
    val title: String,
    val originalTitle: String,
    val key: String,
    val workType: String,
    val set: String,
    val instrumentation: String,
    val confidence: String,
    val arrangement: Boolean,
    val doubtful: Boolean,
    val note: String,
    val artworkWorkId: String?,
    val movements: List<CuratedMovement>,
    val composed: String = "",
    val published: String = "",
    val publication: String = "",
    val identifiers: List<String> = emptyList(),
) {
    /** Displayed catalogue identifier, e.g. "BWV 988" or "Op. 28". */
    val catalogLabel: String get() = catalog

    /** Bach-era aliases kept for existing callers and tests. */
    val bwv: String get() = catalog
    val bwvNumber: Int? get() = catalogNumber
    val movementCount: Int get() = movements.size
    val isDoubtful: Boolean get() = doubtful || confidence == "doubtful" || confidence == "disputed"
}

/**
 * Every curated work is practised as at least one unit. Works that ship without a parsed
 * movement list are one practice unit named after the work, with a stable id derived from the
 * work id, so a Repertoire entry can carry state and practice history like any other work.
 */
val CuratedWork.practiceMovements: List<CuratedMovement>
    get() = movements.ifEmpty { listOf(CuratedMovement("$id-m1", 1, title)) }

/**
 * Overall work state derived only from the states of its practice units, using the existing
 * four-state model: the work is Ready only when every unit is Ready; any unit in Learning makes
 * the work Learning; Polishing (or a partly Ready work) is Polishing; nothing started is To learn.
 */
fun overallWorkState(total: Int, statuses: Collection<LearningStatus>): LearningStatus {
    if (total <= 0) return LearningStatus.PLANNED
    if (statuses.count { it == LearningStatus.READY } >= total) return LearningStatus.READY
    if (statuses.any { it == LearningStatus.LEARNING }) return LearningStatus.LEARNING
    if (statuses.any { it == LearningStatus.POLISHING }) return LearningStatus.POLISHING
    if (statuses.any { it == LearningStatus.READY }) return LearningStatus.POLISHING
    return LearningStatus.PLANNED
}

data class CuratedSet(
    val id: String,
    val title: String,
    val subtitle: String,
    val artworkWorkId: String?,
)

data class CuratedCollectionEntry(
    val number: Int?,
    val title: String,
    val composer: String,
    val catalog: String,
    val confidence: String,
    val workId: String?,
)

data class CuratedCollectionImage(
    val asset: String,
    val sourceUrl: String,
    val license: String,
    val attribution: String,
)

data class CuratedCollection(
    val id: String,
    val title: String,
    val fullTitle: String,
    val year: Int,
    val description: String,
    val manuscript: String,
    /** Data-driven label for the source note: "Manuscript" for Bach, "Source" for later editions. */
    val sourceLabel: String,
    val image: CuratedCollectionImage?,
    val entries: List<CuratedCollectionEntry>,
)

data class CuratedEssential(val label: String, val value: String)

data class CuratedComposer(
    val id: String,
    val name: String,
    val birth: String,
    val death: String,
    val epoch: String,
    val biography: String,
    val biographyLanguage: String,
    val essentials: List<CuratedEssential>,
)

class ComposerCatalogue(
    val composer: CuratedComposer,
    val assetDir: String,
    val sets: List<CuratedSet>,
    val works: List<CuratedWork>,
    val collections: List<CuratedCollection>,
    /** Optional catalogue-specific subtitle; an empty value uses the shared localized default. */
    val collectionsSubtitle: String = "",
) {
    private val worksById = works.associateBy { it.id }
    private val setsById = sets.associateBy { it.id }
    private val collectionsById = collections.associateBy { it.id }

    fun work(id: String): CuratedWork? = worksById[id]
    fun set(id: String): CuratedSet? = setsById[id]
    fun collection(id: String): CuratedCollection? = collectionsById[id]
    fun worksIn(setId: String): List<CuratedWork> = works.filter { it.set == setId }
    fun movementCount(setId: String): Int = worksIn(setId).sumOf { it.movementCount }
    fun movement(workId: String, movementId: String): CuratedMovement? =
        work(workId)?.movements?.firstOrNull { it.id == movementId }
    fun collectionEntry(collectionId: String, entryIndex: Int): CuratedCollectionEntry? =
        collection(collectionId)?.entries?.getOrNull(entryIndex)

    /** Ordered sets that actually contain works, so the profile never renders empty headers. */
    val populatedSets: List<CuratedSet> get() = sets.filter { setId -> works.any { it.set == setId.id } }
    val movementCount: Int get() = works.sumOf { it.movements.size }

    companion object {
        const val BACH_ASSET = "bach/bach-catalogue.json"
        const val BACH_COMPOSER_ID = "24f1766e-9635-4d58-a4d4-9413f9f98a4c"
        const val CHOPIN_ASSET = "chopin/chopin-catalogue.json"
        const val CHOPIN_COMPOSER_ID = "09ff1fe8-d61c-4b98-bb82-18487c74d7b7"

        fun parse(json: String): ComposerCatalogue {
            val root = JSONObject(json)
            require(root.getInt("schemaVersion") == 1) { "Unsupported composer catalogue version" }
            val composerJson = root.getJSONObject("composer")
            val composer = CuratedComposer(
                id = composerJson.getString("id"),
                name = composerJson.getString("name"),
                birth = composerJson.optString("birth"),
                death = composerJson.optString("death"),
                epoch = composerJson.optString("epoch"),
                biography = composerJson.optString("biography"),
                biographyLanguage = composerJson.optString("biographyLanguage", "en"),
                essentials = composerJson.optJSONArray("essentials")?.objects().orEmpty().map {
                    CuratedEssential(it.getString("label"), it.getString("value"))
                },
            )
            val sets = root.getJSONArray("sets").objects().map {
                CuratedSet(
                    id = it.getString("id"),
                    title = it.getString("title"),
                    subtitle = it.optString("subtitle"),
                    artworkWorkId = it.optString("artworkWorkId").ifBlank { null },
                )
            }
            val setIds = sets.map { it.id }.toSet()
            val works = root.getJSONArray("works").objects().map { work ->
                val setId = work.getString("set")
                require(setId in setIds) { "Unknown set $setId" }
                val workId = work.getString("id")
                // The catalogue identifier key is "catalog"; older Bach assets used "bwv".
                val catalog = work.optString("catalog").ifBlank { work.getString("bwv") }
                CuratedWork(
                    id = workId,
                    catalog = catalog,
                    catalogNumber = if (work.has("catalogNumber")) work.optInt("catalogNumber")
                    else if (work.has("bwvNumber")) work.optInt("bwvNumber")
                    else catalog.filter(Char::isDigit).toIntOrNull(),
                    title = work.getString("title"),
                    originalTitle = work.optString("originalTitle"),
                    key = work.optString("key"),
                    workType = work.optString("workType"),
                    set = setId,
                    instrumentation = work.optString("instrumentation"),
                    confidence = work.optString("confidence", "secure"),
                    arrangement = work.optBoolean("arrangement"),
                    doubtful = work.optBoolean("doubtful"),
                    note = work.optString("note"),
                    artworkWorkId = work.optString("artworkWorkId").ifBlank { null },
                    movements = work.getJSONArray("movements").objects().map {
                        CuratedMovement(
                            id = it.getString("id"),
                            position = it.getInt("position"),
                            title = it.getString("title"),
                            key = it.optString("key"),
                        )
                    },
                    composed = work.optString("composed"),
                    published = work.optString("published"),
                    publication = work.optString("publication"),
                    identifiers = work.optJSONArray("identifiers")?.objects()
                        ?.map { row -> row.optString("value", row.toString()) }.orEmpty(),
                )
            }
            require(works.map { it.id }.toSet().size == works.size) { "Duplicate work ids" }
            require(works.map { it.catalog }.toSet().size == works.size) { "Duplicate catalogue identifiers" }
            val collections = root.getJSONArray("collections").objects().map { collection ->
                CuratedCollection(
                    id = collection.getString("id"),
                    title = collection.getString("title"),
                    fullTitle = collection.optString("fullTitle"),
                    year = collection.optInt("year"),
                    description = collection.optString("description"),
                    manuscript = collection.optString("manuscript"),
                    sourceLabel = collection.optString("sourceLabel"),
                    image = collection.optJSONObject("image")?.let {
                        CuratedCollectionImage(
                            asset = it.getString("asset"),
                            sourceUrl = it.optString("sourceUrl"),
                            license = it.optString("license"),
                            attribution = it.optString("attribution"),
                        )
                    },
                    entries = collection.getJSONArray("entries").objects().map { entry ->
                        CuratedCollectionEntry(
                            number = if (entry.has("number")) entry.getInt("number") else null,
                            title = entry.getString("title"),
                            composer = entry.getString("composer"),
                            catalog = entry.optString("catalog").ifBlank { entry.optString("bwv") },
                            confidence = entry.optString("confidence", "secure"),
                            workId = entry.optString("workId").ifBlank { null },
                        )
                    },
                )
            }
            val workIds = works.map { it.id }.toSet()
            collections.forEach { collection ->
                collection.entries.forEach { entry ->
                    entry.workId?.let { require(it in workIds) { "Collection links unknown work $it" } }
                }
            }
            val assetDir = root.optString("assetDir").ifBlank { "bach" }
            return ComposerCatalogue(composer, assetDir, sets, works, collections,
                collectionsSubtitle = root.optString("collectionsSubtitle"))
        }

        @Volatile private var cache: Map<String, ComposerCatalogue>? = null
        @Volatile private var cachedSnapshot: GouldCatalogueSnapshot? = null

        /**
         * Builds every curated composer catalogue directly from the installed Gould Catalogue 2.0
         * v3 database. The legacy JSON asset parser stays only for the historical asset tests;
         * production screens read the canonical CID catalogue.
         *
         * Call from a background thread: installation/opening is synchronous and cached.
         */
        @Synchronized
        fun loadFromStore(context: Context): Pair<Map<String, ComposerCatalogue>, GouldCatalogueSnapshot> {
            val existing = cache
            val existingSnapshot = cachedSnapshot
            if (existing != null && existingSnapshot != null) return existing to existingSnapshot
            val store = GouldCatalogueStore(context.applicationContext)
            check(store.ensureInstalledBlocking()) { "Gould catalogue could not be installed" }
            val snapshot = store.snapshot()
            val built = LinkedHashMap<String, ComposerCatalogue>()
            for (composer in snapshot.composers) {
                val catalogue = buildCatalogue(snapshot, composer)
                built[composer.assetDir.ifBlank { composer.cid }] = catalogue
            }
            cache = built
            cachedSnapshot = snapshot
            return built to snapshot
        }

        /** Parses every curated catalogue once per process; call from IO. */
        fun loadAll(context: Context): Map<String, ComposerCatalogue> = loadFromStore(context).first

        /** The Bach catalogue, kept for callers that are explicitly about Bach. */
        fun load(context: Context): ComposerCatalogue {
            val (all, snapshot) = loadFromStore(context)
            val cid = snapshot.resolve(BACH_COMPOSER_ID, "composer")
            return all.values.firstOrNull { it.composer.id == cid } ?: all.values.first()
        }

        private fun buildCatalogue(snapshot: GouldCatalogueSnapshot, composer: GouldComposer): ComposerCatalogue {
            val sets = snapshot.setsOf(composer.cid).map { set ->
                CuratedSet(id = set.setId, title = set.title, subtitle = set.subtitle, artworkWorkId = null)
            }
            val works = snapshot.worksOf(composer.cid).map { work ->
                CuratedWork(
                    id = work.cid,
                    catalog = work.catalog,
                    catalogNumber = work.catalog.filter(Char::isDigit).toIntOrNull(),
                    title = work.title,
                    originalTitle = work.originalTitle,
                    key = work.key,
                    workType = work.workType,
                    set = work.setId,
                    instrumentation = work.instrumentation,
                    confidence = work.confidence.ifBlank { "secure" },
                    arrangement = work.arrangement,
                    doubtful = work.doubtful,
                    note = work.note,
                    artworkWorkId = work.cid,
                    movements = snapshot.movementsOf(work.cid).map { movement ->
                        CuratedMovement(id = movement.cid, position = movement.position, title = movement.title, key = movement.key)
                    },
                    composed = work.composed,
                    published = work.published,
                    publication = work.publicationStatus,
                    identifiers = work.identifiers,
                )
            }
            val collections = snapshot.collectionsOf(composer.cid).map { collection ->
                CuratedCollection(
                    id = collection.cid,
                    title = collection.shortTitle.ifBlank { collection.title },
                    fullTitle = collection.title,
                    year = collection.year ?: 0,
                    description = collection.description,
                    manuscript = collection.manuscript,
                    sourceLabel = collection.sourceLabel,
                    image = collection.image?.let { CuratedCollectionImage(it.asset, it.sourceUrl, it.license, it.attribution) },
                    entries = collection.entries.map { entry ->
                        CuratedCollectionEntry(
                            number = entry.number,
                            title = entry.title,
                            composer = entry.composer,
                            catalog = entry.catalog,
                            confidence = entry.confidence,
                            workId = entry.workCid,
                        )
                    },
                )
            }
            return ComposerCatalogue(
                composer = CuratedComposer(
                    id = composer.cid,
                    name = composer.name,
                    birth = composer.birth,
                    death = composer.death,
                    epoch = composer.period,
                    biography = composer.biography,
                    biographyLanguage = composer.biographyLanguage,
                    essentials = composer.essentials.map { CuratedEssential(it.label, it.value) },
                ),
                assetDir = composer.assetDir,
                sets = sets,
                works = works,
                collections = collections,
                collectionsSubtitle = composer.collectionsSubtitle,
            )
        }
    }
}

/** Bach-specific names kept as aliases so existing call sites and tests stay source-compatible. */
typealias BachCatalogue = ComposerCatalogue
typealias BachWork = CuratedWork
typealias BachMovement = CuratedMovement
typealias BachSet = CuratedSet
typealias BachCollection = CuratedCollection
typealias BachCollectionEntry = CuratedCollectionEntry
typealias BachCollectionImage = CuratedCollectionImage
typealias BachComposer = CuratedComposer
typealias BachEssential = CuratedEssential

/** All curated catalogues available to the app, resolved by composer or by catalogue entry id. */
class ComposerCatalogues(
    private val byAsset: Map<String, ComposerCatalogue>,
    private val snapshot: GouldCatalogueSnapshot? = null,
) {
    val all: List<ComposerCatalogue> get() = byAsset.values.toList()
    val catalogueSnapshot: GouldCatalogueSnapshot? get() = snapshot

    /** Resolve a canonical composer CID or a legacy MBID to the curated profile. */
    fun forComposer(composerId: String): ComposerCatalogue? {
        val cid = snapshot?.resolve(composerId, "composer") ?: composerId
        return all.firstOrNull { it.composer.id == cid }
    }

    /** Resolve a canonical work CID or any legacy work ID (curated slug, verified MBID). */
    fun work(workId: String): CuratedWork? {
        val cid = snapshot?.resolve(workId, "work") ?: workId
        return all.firstNotNullOfOrNull { it.work(cid) }
    }

    fun catalogueOfWork(workId: String): ComposerCatalogue? {
        val cid = snapshot?.resolve(workId, "work") ?: workId
        return all.firstOrNull { it.work(cid) != null }
    }

    fun collection(collectionId: String): CuratedCollection? {
        val cid = snapshot?.resolve(collectionId, "collection") ?: collectionId
        return all.firstNotNullOfOrNull { it.collection(cid) }
    }

    fun catalogueOfCollection(collectionId: String): ComposerCatalogue? {
        val cid = snapshot?.resolve(collectionId, "collection") ?: collectionId
        return all.firstOrNull { it.collection(cid) != null }
    }

    /** Resolve a practice movement by work (CID or legacy) and movement (CID or legacy). */
    fun movement(workId: String, movementId: String): CuratedMovement? {
        val work = work(workId) ?: return null
        val cid = snapshot?.resolve(movementId, "movement") ?: movementId
        return work.practiceMovements.firstOrNull { it.id == cid }
    }



    companion object {
        @Volatile private var cache: ComposerCatalogues? = null

        fun load(context: Context): ComposerCatalogues = cache ?: synchronized(this) {
            cache ?: ComposerCatalogue.loadFromStore(context).let { (all, snapshot) ->
                ComposerCatalogues(all, snapshot)
            }.also { cache = it }
        }
    }
}

/** Aggregated learning state of one work, derived only from its movements' states. */
data class WorkProgressSummary(
    val total: Int,
    val planned: Int,
    val learning: Int,
    val polishing: Int,
    val ready: Int,
) {
    val started: Int get() = learning + polishing + ready
    val completed: Int get() = ready

    companion object {
        fun of(total: Int, statuses: Collection<LearningStatus>): WorkProgressSummary {
            fun count(state: LearningStatus) = statuses.count { it == state }
            return WorkProgressSummary(
                total = total,
                planned = total - statuses.size + count(LearningStatus.PLANNED),
                learning = count(LearningStatus.LEARNING),
                polishing = count(LearningStatus.POLISHING),
                ready = count(LearningStatus.READY),
            )
        }
    }
}
