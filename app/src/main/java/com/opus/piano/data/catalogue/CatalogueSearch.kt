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
    val workTypes:Set<String> = emptySet()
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
        workTypes.sorted().joinToString(",")
    ).joinToString("|")
    companion object { val WORK_TYPES = setOf("composition","movement","part","medley","mashup") }
}
/** Keyset position of the last delivered row. [lastTitle] is the COLLATE NOCASE sort title used by
 *  a query-less page (landing, category or artist list); without it the id-only keyset would skip
 *  rows whose title sorts before the previous one. */
data class SearchCursor(val queryHash:String,val generation:String,val lastRank:Int,val lastId:String,val lastTitle:String?=null) {
    fun encode()=Base64.getUrlEncoder().withoutPadding().encodeToString(listOf("3",queryHash,generation,"relevance-title-id-v4",lastRank.toString(),
        Base64.getUrlEncoder().withoutPadding().encodeToString(lastTitle.orEmpty().toByteArray()),lastId).joinToString("|").toByteArray())
    companion object {
        fun decode(value:String,hash:String,generation:String):SearchCursor {
            require(value.length<=1024)
            val parts=String(Base64.getUrlDecoder().decode(value),Charsets.UTF_8).split('|')
            require(parts.size==7 && parts[0]=="3" && parts[1]==hash && parts[2]==generation && parts[3]=="relevance-title-id-v4") {"Stale or incompatible search cursor"}
            CatalogueValidation.uuid(parts[6])
            val title=String(Base64.getUrlDecoder().decode(parts[5]),Charsets.UTF_8).takeIf {it.isNotEmpty()}
            return SearchCursor(hash,generation,parts[4].toInt().also {require(it in 0..3)},parts[6],title)
        }
    }
}
/** Work subtype (movement/part/medley/mashup/composition) travels with the page so rows can
 *  label results accurately without a per-row query. Disposable display data, not identity. */
data class CatalogueRowInfo(val artistType:String?=null,val composers:List<String> = emptyList(),val providers:List<String> = emptyList())
/**
 * The database primitives the search pipeline needs, and nothing else. Production binds this to
 * Room ([CatalogueRepository]); JVM tests bind it to an isolated SQLite database so the real
 * ranking, filtering, cursor and mapping code runs unchanged outside Android.
 */
internal interface CatalogueSearchStore {
    suspend fun generation(): String
    suspend fun queryEntities(query: androidx.sqlite.db.SupportSQLiteQuery): List<CatalogueEntity>
    fun postingCount(match: String): Long
    suspend fun workTypes(ids: List<String>): List<CatalogueWork>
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
    // Rank computed in SQLite; bounded aliases/FTS never materialize the catalogue in memory.
    val escaped=normalized.replace("\\","\\\\").replace("%","\\%").replace("_","\\_")
    // A person's complete surname token outranks unrelated prefix names such as
    // "Chopin University Press". Person typing comes from the provider, an explicit
    // composer credit or an OpenOpus period, never from a title identity merge.
    val person="e.kind='artist' AND (EXISTS(SELECT 1 FROM artists ar WHERE ar.id=e.id AND ar.artistType='person') OR EXISTS(SELECT 1 FROM relationships r WHERE r.toId=e.id AND r.type='credit' AND r.role='composer') OR EXISTS(SELECT 1 FROM assertions a JOIN sources s ON s.id=a.sourceId WHERE a.entityId=e.id AND a.field='epoch' AND s.provider='openopus'))"
    val rank="CASE WHEN EXISTS(SELECT 1 FROM aliases ax WHERE ax.entityId=e.id AND ax.normalized=?) THEN 0 WHEN ($person) AND EXISTS(SELECT 1 FROM aliases ax WHERE ax.entityId=e.id AND (' ' || ax.normalized || ' ') LIKE ? ESCAPE '\\') THEN 1 WHEN EXISTS(SELECT 1 FROM aliases ax WHERE ax.entityId=e.id AND ax.normalized LIKE ? ESCAPE '\\') THEN 2 ELSE 3 END"
    val rankArgs=listOf(normalized,"% $escaped %","$escaped%")
    args.addAll(rankArgs)
    var where="e.status='active' AND e.kind IN ($placeholders)"
    where+=" AND NOT EXISTS(SELECT 1 FROM redirect_revisions rr WHERE rr.sourceId=e.id AND rr.targetId IS NOT NULL AND rr.revision=(SELECT MAX(latest.revision) FROM redirect_revisions latest WHERE latest.sourceId=e.id))"
    args.addAll(filter.kinds)
    if(excluded.isNotEmpty()){where+=" AND e.id NOT IN (${excluded.joinToString(","){"?"}})";args.addAll(excluded.sorted())}
    if(normalized.isNotBlank()) {
        val matches=normalized.split(' ').filter {it.isNotBlank()}.take(8).map {token->
            val alternatives=if(token.length in 4..40)aliasPrefix(token.take(2)).flatMap {it.split(' ')}.distinct().filter {it!=token && SearchText.near(token,it)}.sorted().take(3) else emptyList()
            (listOf(token)+alternatives).joinToString(" OR "){CatalogueValidation.query(it)}
        }.distinct().map {it to postingCount(it)}.sortedBy {it.second}.map {it.first}
        for((index,match) in matches.withIndex()) {
            // Anchor on the smallest FTS postings list. Remaining terms intersect alias rowids
            // for that entity, preserving matches across different aliases and artist credits.
            where+=if(index==0)" AND e.id IN (SELECT a.entityId FROM alias_fts JOIN aliases a ON a.rowid=alias_fts.rowid WHERE alias_fts MATCH ?)"
                else " AND EXISTS(SELECT 1 FROM aliases a WHERE a.entityId=e.id AND a.rowid IN (SELECT rowid FROM alias_fts WHERE alias_fts MATCH ?))"
            args+=match
        }
    }
    val artists=filter.effectiveArtists
    if(artists.isNotEmpty()) {
        where+=" AND e.id IN (SELECT fromId FROM relationships WHERE type='credit' AND toId IN (${artists.joinToString(","){"?"}}))"
        args.addAll(artists.sorted())
    }
    val selectedPeriods=filter.effectivePeriods
    if(selectedPeriods.isNotEmpty()) {
        // Periods are resolved through the packaged curated composer attribution (MBID -> period).
        // This replaces the previous JSON substring scan over every epoch assertion: the composer
        // IDs are indexed by the credit relationship and no assertion text is read per candidate.
        val composers=composerIds(selectedPeriods)
        if(composers.isEmpty()) where+=" AND 0"
        else {
            val placeholders=composers.joinToString(","){"?"}
            where+=" AND (e.id IN ($placeholders) OR e.id IN (SELECT fromId FROM relationships WHERE type='credit' AND toId IN ($placeholders)))"
            args.addAll(composers);args.addAll(composers)
        }
    }
    if(filter.workTypes.isNotEmpty()) {
        where+=" AND e.id IN (SELECT id FROM works WHERE workType IN (${filter.workTypes.sorted().joinToString(","){"?"}}))"
        args.addAll(filter.workTypes.sorted())
    }
    // For a token query the anchor provides IDs; do not scan every entity of each broad kind.
    val index=if(normalized.isNotBlank())" INDEXED BY sqlite_autoindex_entities_1" else ""
    var sql="SELECT * FROM (SELECT e.*, $rank AS searchRank FROM entities e$index WHERE $where)"
    if(after!=null) {
        // The keyset must match the ORDER BY exactly; a query-less page sorts by title before id.
        if(normalized.isBlank()) {
            sql+=" WHERE searchRank > ? OR (searchRank=? AND (title COLLATE NOCASE > ? OR (title COLLATE NOCASE = ? AND id > ?)))"
            args+=after.lastRank;args+=after.lastRank;args+=after.lastTitle.orEmpty();args+=after.lastTitle.orEmpty();args+=after.lastId
        } else {
            sql+=" WHERE searchRank > ? OR (searchRank=? AND id>?)";args+=after.lastRank;args+=after.lastRank;args+=after.lastId
        }
    }
    sql+=" ORDER BY searchRank,"+(if(normalized.isBlank())"title COLLATE NOCASE," else "")+"id LIMIT ?";args+=limit+1
    val rows=queryEntities(SimpleSQLiteQuery(sql,args.toTypedArray()))
    val page=rows.take(limit)
    val next=if(rows.size>limit) {
        val last=page.last()
        // Same ranking predicate as SQL, queried only for the final item.
        val lastRank=(0..3).first {value->queryEntities(SimpleSQLiteQuery(
            "SELECT e.* FROM entities e WHERE e.id=? AND ($rank)=?",
            (listOf<Any>(last.id)+rankArgs+value).toTypedArray())).isNotEmpty()}
        SearchCursor(binding,generation,lastRank,last.id,last.title.takeIf {normalized.isBlank()}).encode()
    } else null
    val workIds=page.filter {it.kind=="work"}.map {it.id}
    val subtypes=workTypes(workIds).associate {it.id to it.workType}
    return CatalogueSearchPage(page,next,generation,subtypes,rowInfo(page.map {it.id}))
}

    /** Lightweight prefix suggestions. FTS and LIMIT execute in SQLite; no full search is run. */
    internal suspend fun CatalogueSearchStore.suggestions(text: String, limit: Int = 7): List<CatalogueEntity> {
        require(limit in 1..12)
        val normalized = SearchText.normalize(text)
        if (normalized.length < 2) return emptyList()
        val rows = directSuggestions(normalized, limit).toMutableList()
        val tokens = normalized.split(' ').filter { it.isNotBlank() }
        // A composer name and a work title live on different entities ("Bach Goldberg"). When
        // the direct alias query is sparse, try each two-token split as title + credited composer.
        if (tokens.size == 2 && rows.size < limit / 2) {
            rows += composerWorkSuggestions(tokens[0], tokens[1], limit)
            rows += composerWorkSuggestions(tokens[1], tokens[0], limit)
        }
        return rows.distinctBy { it.kind + ":" + SearchText.normalize(it.title) }.take(limit)
    }
    private suspend fun CatalogueSearchStore.directSuggestions(normalized: String, limit: Int): List<CatalogueEntity> {
        val match = CatalogueValidation.query(normalized)
        if (match.isBlank()) return emptyList()
        val escaped = normalized.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
        val sql = """
            SELECT e.* FROM entities e
            JOIN aliases a ON a.entityId = e.id
            JOIN alias_fts ON alias_fts.rowid = a.rowid
            WHERE alias_fts MATCH ? AND e.status='active'
              AND e.kind IN ('artist','work','arrangement')
              AND NOT EXISTS(SELECT 1 FROM redirect_revisions rr WHERE rr.sourceId=e.id AND rr.targetId IS NOT NULL
                  AND rr.revision=(SELECT MAX(latest.revision) FROM redirect_revisions latest WHERE latest.sourceId=e.id))
            GROUP BY e.id
            ORDER BY CASE
                WHEN EXISTS(SELECT 1 FROM aliases x WHERE x.entityId=e.id AND x.normalized=?) THEN 0
                WHEN e.kind='artist' AND EXISTS(SELECT 1 FROM aliases x WHERE x.entityId=e.id AND x.normalized LIKE ? ESCAPE '\') THEN 1
                WHEN e.kind='artist' THEN 2
                WHEN EXISTS(SELECT 1 FROM aliases x WHERE x.entityId=e.id AND x.normalized LIKE ? ESCAPE '\') THEN 3
                ELSE 4 END,
                e.title COLLATE NOCASE, e.id
            LIMIT ?
        """.trimIndent()
        return queryEntities(androidx.sqlite.db.SimpleSQLiteQuery(sql,
            arrayOf<Any>(match, normalized, "$escaped%", "$escaped%", limit)))
    }
    private suspend fun CatalogueSearchStore.composerWorkSuggestions(title: String, composer: String, limit: Int): List<CatalogueEntity> {
        val sql = """
            SELECT e.* FROM entities e
            WHERE e.status='active' AND e.kind IN ('work','arrangement')
              AND e.id IN (SELECT entityId FROM aliases a WHERE a.rowid IN (SELECT rowid FROM alias_fts WHERE alias_fts MATCH ?))
              AND EXISTS(SELECT 1 FROM relationships r WHERE r.fromId=e.id AND r.type='credit'
                  AND EXISTS(SELECT 1 FROM aliases ca WHERE ca.entityId=r.toId
                      AND ca.rowid IN (SELECT rowid FROM alias_fts WHERE alias_fts MATCH ?)))
            ORDER BY e.title COLLATE NOCASE, e.id LIMIT ?
        """.trimIndent()
        return queryEntities(androidx.sqlite.db.SimpleSQLiteQuery(sql,
            arrayOf<Any>(CatalogueValidation.query(title), CatalogueValidation.query(composer), limit)))
    }
