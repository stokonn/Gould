package com.opus.piano.data.catalogue

import androidx.sqlite.db.SimpleSQLiteQuery
import java.util.Base64
import java.security.MessageDigest

object SearchText {
    fun normalize(value:String)=CatalogueValidation.normalized(value.take(256)).replace(Regex("([a-z])([0-9])"),"$1 $2")
    /** One edit only, no fuzzy equivalence for identity. */
    fun near(a:String,b:String):Boolean {
        if(kotlin.math.abs(a.length-b.length)>1)return false
        var i=0;var j=0;var changes=0
        while(i<a.length && j<b.length){if(a[i]==b[j]){i++;j++}else{if(++changes>1)return false;if(a.length>=b.length)i++;if(b.length>=a.length)j++}}
        return changes+(a.length-i)+(b.length-j)<=1
    }
    fun hash(value:String)=MessageDigest.getInstance("SHA-256").digest(value.toByteArray()).joinToString(""){"%02x".format(it)}
}
data class SearchFilter(
    val category:String="all",
    val artistId:String?=null,
    val period:String?=null,
    val artistIds:Set<String> = emptySet(),
    val periods:Set<String> = emptySet(),
    val workTypes:Set<String> = emptySet(),
    /** Orders an empty-query page by the owner-curated default composer list, then everything
     *  else exactly as before. It never excludes rows; a text query ignores it entirely. */
    val defaultOrder:Boolean = false
) {
    init {
        require(category in setOf("all","works","artists","albums"))
        artistId?.let {CatalogueValidation.uuid(it)}
        artistIds.forEach {CatalogueValidation.uuid(it)}
        require(period==null || period.length<=80)
        require(periods.all {it.isNotBlank() && it.length<=80})
        require(workTypes.all {it in WORK_TYPES})
    }
    val effectiveArtists:Set<String> get()=(artistIds+listOfNotNull(artistId)).toSet()
    val effectivePeriods:Set<String> get()=(periods+listOfNotNull(period)).toSet()
    val kinds get()=when(category){"works"->listOf("work","arrangement");"artists"->listOf("artist");"albums"->listOf("album");else->listOf("work","arrangement","artist","album","collection")}
    /** Stable binding for cursors and paging; order is irrelevant for a filter selection. */
    fun bindingKey():String = listOf(
        category,
        effectiveArtists.sorted().joinToString(","),
        effectivePeriods.sorted().joinToString(","),
        workTypes.sorted().joinToString(","),
        if(defaultOrder) "default" else ""
    ).joinToString("|")
    companion object { val WORK_TYPES = setOf("composition","movement","part","medley","mashup") }
}
/** Highest accepted cursor rank: FTS uses 0..1, curated foreground pages their positions. */
private const val CURATED_MAX_RANK = 255

/** Keyset position of the last delivered row. */
data class SearchCursor(val queryHash:String,val generation:String,val lastRank:Int,val lastId:String,val lastTitle:String?=null) {
    /** FTS pages keep their original version; curated foreground pages carry positions 0..25 and
     *  use a distinct version so a cursor from one ordering can never be replayed into the other. */
    private val version get()=if(lastRank<=1) "relevance-title-id-v5" else "curated-title-id-v6"
    fun encode()=Base64.getUrlEncoder().withoutPadding().encodeToString(listOf("3",queryHash,generation,version,lastRank.toString(),
        Base64.getUrlEncoder().withoutPadding().encodeToString(lastTitle.orEmpty().toByteArray()),lastId).joinToString("|").toByteArray())
    companion object {
        fun decode(value:String,hash:String,generation:String):SearchCursor {
            require(value.length<=1024)
            val parts=String(Base64.getUrlDecoder().decode(value),Charsets.UTF_8).split('|')
            require(parts.size==7 && parts[0]=="3" && parts[1]==hash && parts[2]==generation
                && parts[3] in setOf("relevance-title-id-v5","curated-title-id-v6")) {"Stale or incompatible search cursor"}
            CatalogueValidation.uuid(parts[6])
            val title=String(Base64.getUrlDecoder().decode(parts[5]),Charsets.UTF_8).takeIf {it.isNotEmpty()}
            return SearchCursor(hash,generation,parts[4].toInt().also {require(it in 0..CURATED_MAX_RANK)},parts[6],title)
        }
    }
}
/** Work subtype (movement/part/medley/mashup/composition) travels with the page so rows can
 *  label results accurately without a per-row query. Disposable display data, not identity. */
data class CatalogueRowInfo(
    val artistType:String?=null,
    val composers:List<String> = emptyList(),
    val providers:List<String> = emptyList(),
    /** Canonical composer entity IDs in the same order as [composers]; never display names. */
    val composerIds:List<String> = emptyList(),
    /** Curated musical era for a bundled artist, e.g. "Baroque"; null when not curated. */
    val period:String? = null,
    /** ISO life dates already stored on the artist row; rendered as years only. */
    val birth:String? = null,
    val death:String? = null,
)
/**
 * The database primitives the search pipeline needs, and nothing else. Production binds this to
 * Room ([CatalogueRepository]); JVM tests bind it to an isolated SQLite database so the real
 * ranking, filtering, cursor and mapping code runs unchanged outside Android.
 */
internal interface CatalogueSearchStore {
    suspend fun generation(): String
    suspend fun queryEntities(query: androidx.sqlite.db.SupportSQLiteQuery): List<CatalogueEntity>
    fun postingCount(match: String): Long
    suspend fun workTypes(ids: List<String>): List<CatalogueWorkTypeRow>
    fun rowInfo(ids: List<String>): Map<String, CatalogueRowInfo>
    suspend fun aliasPrefix(prefix: String): List<String>
    fun composerIds(periods: Set<String>): List<String>
}
data class CatalogueSearchPage(val items:List<CatalogueEntity>,val nextCursor:String?,val generation:String,val workTypes:Map<String,String> = emptyMap(),val rowInfo:Map<String,CatalogueRowInfo> = emptyMap())

internal suspend fun CatalogueSearchStore.searchPage(query:String,filter:SearchFilter=SearchFilter(),cursor:String?=null,limit:Int=40,excluded:Set<String> = emptySet()):CatalogueSearchPage {
    require(query.length<=256 && limit in 1..40 && excluded.size<=500)
    excluded.forEach {CatalogueValidation.uuid(it)}
    val normalized=SearchText.normalize(query);val generation=generation()
    val binding=SearchText.hash("$normalized|${filter.bindingKey()}")
    val after=cursor?.let {SearchCursor.decode(it,binding,generation)}
    val args=mutableListOf<Any>()
    val placeholders=filter.kinds.joinToString(","){"?"}
    val match=if(normalized.isNotBlank()) CatalogueValidation.query(normalized) else ""
    val hasQuery=match.isNotBlank()

    // rankExpr must be the first bound parameter when hasQuery (it lives in the SELECT list).
    // Curated defaults only reorder an unfiltered browse: a text query keeps FTS relevance, and a
    // default-ranked page still pages through every remaining entity after the curated 25.
    val curated=if(filter.defaultOrder && !hasQuery) CuratedDefaults.ids else emptyList()
    val rankExpr=when {
        curated.isNotEmpty() -> "COALESCE(d.pos, ${curated.size})"
        hasQuery -> "CASE WHEN e.entityKey IN (SELECT s.entityKey FROM search_fts f JOIN search s ON s.rowid=f.rowid WHERE f.search_fts MATCH ?) THEN 0 ELSE 1 END"
        else -> "0"
    }
    if(hasQuery) args.add(match)
    // Bound in textual order: the placeholders live in the FROM join, before WHERE. Each curated
    // composer binds its canonical id and its reviewed position.
    curated.forEachIndexed { index, id -> args.add(id); args.add(index) }

    var where="e.status='active' AND e.kind IN ($placeholders)"
    where+=" AND NOT EXISTS(SELECT 1 FROM redirect_revisions rr WHERE rr.sourceKey=e.entityKey AND rr.targetKey IS NOT NULL AND rr.revision=(SELECT MAX(latest.revision) FROM redirect_revisions latest WHERE latest.sourceKey=e.entityKey))"
    args.addAll(filter.kinds)
    if(excluded.isNotEmpty()){where+=" AND e.id NOT IN (${excluded.joinToString(","){"?"}})";args.addAll(excluded.sorted())}
    if(hasQuery) {
        // Direct matches OR works credited to a matched composer. This is the composer->work
        // expansion the audit requires: searching "Rachmaninoff" must expose his compositions.
        where+=" AND (e.entityKey IN (SELECT s.entityKey FROM search_fts f JOIN search s ON s.rowid=f.rowid WHERE f.search_fts MATCH ?)"
        where+=" OR e.entityKey IN (SELECT r.fromKey FROM relationships r WHERE r.type='credit' AND r.toKey IN (SELECT s.entityKey FROM search_fts f JOIN search s ON s.rowid=f.rowid WHERE f.search_fts MATCH ?)))"
        args.add(match);args.add(match)
    }
    val artists=filter.effectiveArtists
    if(artists.isNotEmpty()) {
        where+=" AND e.id IN (SELECT ef.id FROM relationships r JOIN entities ef ON ef.entityKey=r.fromKey JOIN entities et ON et.entityKey=r.toKey WHERE r.type='credit' AND et.id IN (${artists.joinToString(","){"?"}}))"
        args.addAll(artists.sorted())
    }
    val selectedPeriods=filter.effectivePeriods
    if(selectedPeriods.isNotEmpty()) {
        val composers=composerIds(selectedPeriods)
        if(composers.isEmpty()) where+=" AND 0"
        else {
            val ph=composers.joinToString(","){"?"}
            where+=" AND (e.id IN ($ph) OR e.id IN (SELECT ef.id FROM relationships r JOIN entities ef ON ef.entityKey=r.fromKey JOIN entities et ON et.entityKey=r.toKey WHERE r.type='credit' AND et.id IN ($ph)))"
            args.addAll(composers);args.addAll(composers)
        }
    }
    if(filter.workTypes.isNotEmpty()) {
        where+=" AND e.id IN (SELECT e2.id FROM works w JOIN entities e2 ON e2.entityKey=w.entityKey WHERE w.workType IN (${filter.workTypes.sorted().joinToString(","){"?"}}))"
        args.addAll(filter.workTypes.sorted())
    }
    val from=if(curated.isEmpty()) "entities e" else
        "entities e LEFT JOIN (SELECT column1 AS id, column2 AS pos FROM (VALUES ${curated.indices.joinToString(",") { "(?,?)" }})) AS d ON d.id=e.id"
    var sql="SELECT * FROM (SELECT e.*, $rankExpr AS searchRank FROM $from WHERE $where)"
    if(after!=null) {
        sql+=" WHERE searchRank > ? OR (searchRank=? AND (title COLLATE NOCASE > ? OR (title COLLATE NOCASE = ? AND id > ?)))"
        args+=after.lastRank;args+=after.lastRank;args+=after.lastTitle.orEmpty();args+=after.lastTitle.orEmpty();args+=after.lastId
    }
    sql+=" ORDER BY searchRank, title COLLATE NOCASE, id LIMIT ?";args+=limit+1
    val rows=queryEntities(SimpleSQLiteQuery(sql,args.toTypedArray()))
    val page=rows.take(limit)
    val next=if(rows.size>limit) {
        val last=page.last()
        val lastRank=if(curated.isNotEmpty()) curated.indexOf(last.id).takeIf { it>=0 } ?: curated.size
            else if(!hasQuery) 0 else if(queryEntities(SimpleSQLiteQuery(
            "SELECT e.* FROM entities e WHERE e.id=? AND e.entityKey IN (SELECT s.entityKey FROM search_fts f JOIN search s ON s.rowid=f.rowid WHERE f.search_fts MATCH ?)",
            arrayOf<Any>(last.id, match))).isNotEmpty()) 0 else 1
        SearchCursor(binding,generation,lastRank,last.id,last.title).encode()
    } else null
    val workIds=page.filter {it.kind=="work"}.map {it.id}
    val subtypes=workTypes(workIds).associate {it.id to it.workType}
    return CatalogueSearchPage(page,next,generation,subtypes,rowInfo(page.map {it.id}))
}

/** Owner decision: the suggestion panel shows at most three entries; the full catalogue stays searchable. */
internal const val SUGGESTION_LIMIT = 3

/** Lightweight prefix suggestions. FTS and LIMIT execute in SQLite; no full search is run. */
internal suspend fun CatalogueSearchStore.suggestions(text: String, limit: Int = SUGGESTION_LIMIT): List<CatalogueEntity> {
    require(limit in 1..12)
    val limit = minOf(limit, SUGGESTION_LIMIT)
    val normalized = SearchText.normalize(text)
    if (normalized.length < 2) return emptyList()
    val match = CatalogueValidation.query(normalized)
    if (match.isBlank()) return emptyList()
    val sql = """
        SELECT e.* FROM entities e
        JOIN search s ON s.entityKey=e.entityKey
        JOIN search_fts ON search_fts.rowid=s.rowid
        WHERE search_fts MATCH ? AND e.status='active'
          AND e.kind IN ('artist','work','arrangement')
          AND NOT EXISTS(SELECT 1 FROM redirect_revisions rr WHERE rr.sourceKey=e.entityKey AND rr.targetKey IS NOT NULL
              AND rr.revision=(SELECT MAX(latest.revision) FROM redirect_revisions latest WHERE latest.sourceKey=e.entityKey))
        GROUP BY e.id
        ORDER BY CASE WHEN e.kind='artist' THEN 0 ELSE 1 END, e.title COLLATE NOCASE, e.id
        LIMIT ?
    """.trimIndent()
    val rows = queryEntities(SimpleSQLiteQuery(sql, arrayOf<Any>(match, limit)))
    // If the query names a composer, also surface a few of their works.
    val extras = mutableListOf<CatalogueEntity>()
    if (rows.any { it.kind == "artist" }) {
        val composerIds = rows.filter { it.kind == "artist" }.map { it.id }
        val wsql = """
            SELECT e.* FROM entities e
            JOIN relationships r ON r.fromKey=e.entityKey
            JOIN entities a ON a.entityKey=r.toKey
            WHERE r.type='credit' AND a.id IN (${composerIds.joinToString(","){"?"}})
              AND e.status='active' AND e.kind IN ('work','arrangement')
            ORDER BY e.title COLLATE NOCASE, e.id LIMIT ?
        """.trimIndent()
        extras += queryEntities(SimpleSQLiteQuery(wsql, (composerIds + limit).toTypedArray<Any>()))
    }
    return (rows + extras).distinctBy { it.id }.take(limit)
}
