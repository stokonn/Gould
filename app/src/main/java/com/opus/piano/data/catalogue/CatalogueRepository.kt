package com.opus.piano.data.catalogue

import androidx.room.withTransaction

/** Catalogue-only repository. No personal or practice writes. */
class CatalogueRepository(
    private val db: CatalogueDatabase,
    internal val periods: CataloguePeriods = CataloguePeriods.EMPTY
) {
    private val dao = db.dao()
    /** Search and suggestion primitives bound to the Room database (JVM tests bind SQLite). */
    private val searchStore: CatalogueSearchStore by lazy { RoomSearchStore() }
    private inner class RoomSearchStore : CatalogueSearchStore {
        override suspend fun generation() = this@CatalogueRepository.generation()
        override suspend fun queryEntities(query: androidx.sqlite.db.SupportSQLiteQuery) = dao.queryEntities(query)
        override fun postingCount(match: String) = this@CatalogueRepository.postingCount(match)
        override suspend fun workTypes(ids: List<String>) = this@CatalogueRepository.workTypes(ids)
        override fun rowInfo(ids: List<String>) = this@CatalogueRepository.rowInfo(ids)
        override suspend fun aliasPrefix(prefix: String) = this@CatalogueRepository.aliasPrefix(prefix)
        override fun composerIds(selected: Set<String>) = this@CatalogueRepository.periods.composerIds(selected)
    }
    internal suspend fun searchPage(query:String,filter:SearchFilter=SearchFilter(),cursor:String?=null,limit:Int=40,excluded:Set<String> = emptySet()) =
        searchStore.searchPage(query,filter,cursor,limit,excluded)
    internal suspend fun suggestions(text: String, limit: Int = 7) = searchStore.suggestions(text, limit)
    companion object {
        /** Evidence shared by an entire pinned source is stored once and referenced by this prefix. */
        const val SHARED_EVIDENCE_PREFIX = "shared:"
        const val SHARED_EVIDENCE_STATE_PREFIX = "evidence:"
    }
    /** Expand a compact shared-evidence reference for callers and for new revision writes. */
    private suspend fun expandedEvidence(value: String): String {
        if (!value.startsWith(SHARED_EVIDENCE_PREFIX)) return value
        val key = value.removePrefix(SHARED_EVIDENCE_PREFIX)
        return dao.state(SHARED_EVIDENCE_STATE_PREFIX + key)?.value ?: value
    }
    internal suspend fun quarantinePrivateIdentity(id:String) {
        db.openHelper.writableDatabase.execSQL("UPDATE entities SET status='quarantined' WHERE id=? AND status='active'",arrayOf(id))
    }
    internal suspend fun importLegacyResponse(marker:String,results:List<com.opus.piano.data.catalogue.providers.ProviderResult>)=db.withTransaction {
        if(dao.state(marker)==null){results.forEach {CatalogueIngestion(db).accept(it)};dao.state(CatalogueState(marker,"ready"))}
    }
    /** Retained metadata without its original response is not new licence evidence. */
    internal suspend fun importLegacySnapshot(kind:String,row:org.json.JSONObject)=db.withTransaction {
        require(kind in setOf("artist","work"))
        val external=row.getString("id");val title=row.getString(if(kind=="artist")"name" else "title")
        require(external.isNotBlank() && title.isNotBlank())
        val payload=row.toString();val digest=SearchText.hash(payload)
        val marker="legacy-snapshot-v1:$kind:$external:$digest"
        if(dao.state(marker)!=null)return@withTransaction
        val provider=if(external.matches(Regex("[0-9]+"))) "openopus" else "legacy"
        val providerKind=if(kind=="artist") "composer" else "work"
        val identity=dao.identity(provider,providerKind,external)
        if(identity?.reviewState=="reviewed"){dao.state(CatalogueState(marker,"ready"));return@withTransaction}
        val id=identity?.let { dao.entityByKey(it.entityKey)?.id } ?: java.util.UUID.randomUUID().toString()
        val entityKey = dao.keyOf(id)
        if(entityKey == null) {
            val entity=CatalogueEntity(id=id, kind=kind, title=title)
            if(kind=="artist") add(entity,CatalogueArtist(0, sortName=title)) else add(entity,CatalogueWork(0))
        } else if(!dao.hasAlias(entityKey,"und",title)) addAlias(CatalogueAlias(entityKey=entityKey, language="und", value=title))
        if(identity==null) map(CatalogueExternalIdentity(provider,providerKind,external,id,"retained-local-normalized-snapshot;rights-unreviewed","observed"))
        val source=CatalogueSource(java.util.UUID.randomUUID().toString(),"legacy-local","$kind:$external",digest,digest,
            java.time.Instant.now().toString(),"local:retained-catalogue-snapshot")
        addSource(source)
        val rights=CatalogueRights(java.util.UUID.randomUUID().toString(),"unknown","","Retained local metadata; original provider response unavailable","unknown")
        addRights(rights)
        val key = requireNotNull(dao.keyOf(id))
        row.keys().forEach {field->if(field!="id") addAssertion(CatalogueAssertion(java.util.UUID.randomUUID().toString(),key,field,
            org.json.JSONObject().put("value",row.get(field)).put("language","und").toString(),source.id,rights.id,false))}
        if(kind=="work") {
            val composer=row.optString("composerId")
            val author=dao.identity(if(composer.matches(Regex("[0-9]+"))) "openopus" else "legacy","composer",composer)
            val authorId = author?.let { dao.entityByKey(it.entityKey)?.id }
            if(authorId != null && !dao.hasEdge(key,requireNotNull(dao.keyOf(authorId)),"credit")) relate(CatalogueRelationship(java.util.UUID.randomUUID().toString(),"credit",id,"work",authorId,"artist",role="composer",creditedAs=dao.entity(authorId)?.title.orEmpty(),sourceId=source.id))
        }
        dao.state(CatalogueState(marker,"ready"))
    }
    internal suspend fun ingest(result:com.opus.piano.data.catalogue.providers.ProviderResult)=CatalogueIngestion(db).accept(result)
    internal suspend fun supplement(id:String,result:com.opus.piano.data.catalogue.providers.ProviderResult)=db.withTransaction {
        require(result.license=="CC-BY-SA-4.0" && result.request.provider=="wikipedia" && dao.entity(id)!=null)
        val record=result.records.single()
        val language=record.fields.single {it.field=="biography"}.language
        require(language in setOf("cs","en"))
        val recordId="$language:"+result.request.externalId.orEmpty()
        val revision=record.fields.first {it.field=="article_revision"}.value+"|sha256="+result.hash
        val key="document:"+id+":"+com.opus.piano.data.catalogue.SearchText.hash("$recordId|$revision|"+record.fields.toString())
        if(dao.state(key)!=null)return@withTransaction
        val source=dao.sourceObservation("wikipedia",recordId,revision) ?: CatalogueSource(java.util.UUID.randomUUID().toString(),"wikipedia",recordId,revision,result.hash,result.observedAt,result.request.url).also {addSource(it)}
        val rights=CatalogueRights(java.util.UUID.randomUUID().toString(),result.license,result.licenseUrl,"Wikipedia contributors — "+result.request.url,"approved","Plain-text excerpt, truncated")
        addRights(rights)
        val entityKey=requireNotNull(dao.keyOf(id))
        for(field in record.fields) {
            val payload=org.json.JSONObject().put("value",field.value).put("language",field.language).toString()
            if(!dao.hasAssertionValue(entityKey,field.field,source.id,payload)) addAssertion(CatalogueAssertion(java.util.UUID.randomUUID().toString(),entityKey,field.field,payload,source.id,rights.id,!dao.hasAssertion(entityKey,field.field)))
        }
        dao.state(CatalogueState(key,"ready"))
    }
    suspend fun states(prefix:String,limit:Int=200)=dao.states(prefix.replace("%","").replace("_","")+"%",limit.coerceIn(1,200))
    suspend fun removeState(key:String){dao.removeState(key);if(CatalogueObservationCache.prefixes.any {key.startsWith(it)})dao.removeState("access:$key")}
    internal suspend fun boundedState(prefix:String,key:String,value:String,maxEntries:Int=200)=CatalogueObservationCache(db).put(prefix,key,value,maxEntries=maxEntries)
    internal suspend fun touchObservation(key:String)=CatalogueObservationCache(db).touch(key)
    suspend fun generation():String=dao.state("generation")?.value ?: "initial"
    /** Searchable rows actually present. A generation that publishes the bundle pin but serves
     *  no active entities can never answer a query, so it must not count as installed. */
    internal suspend fun activeEntityCount():Int=dao.activeEntityCount()
    internal suspend fun workType(id:String)=dao.workType(requireNotNull(dao.keyOf(id)))
    /** Resolve a public MBID to its internal row key for persisted-row fixtures. */
    internal suspend fun keyOf(id:String)=requireNotNull(dao.keyOf(id))
    internal suspend fun workTypes(ids:List<String>)=if(ids.isEmpty())emptyList() else dao.workTypes(ids)
    suspend fun assertions(id:String)=dao.assertions(requireNotNull(dao.keyOf(id)))
    suspend fun providerIdentity(provider:String,kind:String,id:String)=dao.identity(provider,kind,id)
    internal suspend fun providerIdentityId(provider:String,kind:String,id:String)=dao.identity(provider,kind,id)?.let { dao.entityByKey(it.entityKey)?.id }
    suspend fun identities(id:String)=dao.identities(requireNotNull(dao.keyOf(id))).map {
        CatalogueExternalIdentity(it.provider,it.providerKind,it.externalId,it.entityId,it.evidence,it.reviewState,it.revision,it.sourceId)
            .also { x -> x.evidence = expandedEvidence(x.evidence) }
    }
    suspend fun source(id:String)=dao.source(id)
    suspend fun rights(id:String)=dao.rights(id)
    suspend fun linked(id:String)=dao.edgesWithIdentities(requireNotNull(dao.keyOf(id)),40).map { r ->
        CatalogueRelationship(r.id,r.type,r.fromId,r.fromKind,r.toId,r.toKind,r.position,r.medium,r.role,r.creditedAs,r.sourceId)
    }
    suspend fun state(key:String)=dao.state(key)?.value
    suspend fun state(key:String,value:String)=dao.state(CatalogueState(key,value))
    /** Three bounded page-wide reads, never per-row UI I/O. Display context is not identity. */
    internal fun rowInfo(ids:List<String>):Map<String,CatalogueRowInfo> {
        if(ids.isEmpty())return emptyMap()
        require(ids.size<=40)
        val placeholders=ids.joinToString(","){"?"};val args=ids.toTypedArray()
        val types=mutableMapOf<String,String>();val providers=mutableMapOf<String,MutableSet<String>>()
        val composers=mutableMapOf<String,MutableSet<String>>()
        val composerIds=mutableMapOf<String,MutableSet<String>>()
        val births=mutableMapOf<String,String>();val deaths=mutableMapOf<String,String>()
        db.openHelper.readableDatabase.query("SELECT e.id,a.artistType,a.birth,a.death FROM artists a JOIN entities e ON e.entityKey=a.entityKey WHERE e.id IN ($placeholders)",args).use {c->
            while(c.moveToNext()) {
                val id=c.getString(0);types[id]=c.getString(1)
                if(!c.isNull(2))births[id]=c.getString(2)
                if(!c.isNull(3))deaths[id]=c.getString(3)
            }
        }
        db.openHelper.readableDatabase.query("SELECT e.id,ei.provider,ei.providerKind FROM external_identities ei JOIN entities e ON e.entityKey=ei.entityKey WHERE ei.reviewState='reviewed' AND e.id IN ($placeholders) ORDER BY ei.provider",args).use {c->
            while(c.moveToNext()) {
                val id=c.getString(0);val provider=c.getString(1)
                providers.getOrPut(id){linkedSetOf()}.add(provider)
                if(provider=="openopus" && c.getString(2)=="composer")types[id]="composer"
            }
        }
        db.openHelper.readableDatabase.query("SELECT ef.id,et.title,et.id FROM relationships r JOIN entities ef ON ef.entityKey=r.fromKey JOIN entities et ON et.entityKey=r.toKey WHERE r.type='credit' AND r.role='composer' AND ef.id IN ($placeholders) ORDER BY r.position,et.id",args).use {c->
            while(c.moveToNext()) {
                composers.getOrPut(c.getString(0)){linkedSetOf()}.add(c.getString(1))
                composerIds.getOrPut(c.getString(0)){linkedSetOf()}.add(c.getString(2))
            }
        }
        // Era comes from the curated bundled selection, never inferred from life dates.
        return ids.associateWith {CatalogueRowInfo(types[it],composers[it]?.toList().orEmpty(),providers[it]?.toList().orEmpty(),composerIds[it]?.toList().orEmpty(),periods.byComposer[it],births[it],deaths[it])}
    }
    internal suspend fun aliasPrefix(prefix:String)=dao.tokenPrefix(prefix,prefix+"\uffff")
    /** Curated period labels, independent of the MusicBrainz core snapshot (which stores no epoch). */
    internal suspend fun availablePeriods(): List<String> {
        if (periods.periods.isEmpty() || dao.activeArtistCount() == 0) return emptyList()
        return periods.periods.filter { label -> periods.composerIds(setOf(label)).isNotEmpty() }
    }
    internal suspend fun availableWorkTypes(): List<String> = dao.availableWorkTypes()
    internal suspend fun queryEntities(query:androidx.sqlite.db.SupportSQLiteQuery)=dao.queryEntities(query)
    internal fun postingCount(match:String):Long=db.openHelper.readableDatabase.query("SELECT COUNT(*) FROM search_fts WHERE search_fts MATCH ?",arrayOf(match)).use {it.moveToFirst();it.getLong(0)}

    suspend fun entity(id: String): CatalogueEntity? { CatalogueValidation.uuid(id); return dao.entity(id) }
    suspend fun page(kind: String? = null, after: String = "", limit: Int = 40): List<CatalogueEntity> {
        bounds(kind, after, limit); return dao.page(kind, after, limit)
    }
    suspend fun search(text: String, kind: String? = null, after: String = "", limit: Int = 40): List<CatalogueEntity> {
        bounds(kind, after, limit)
        val query = CatalogueValidation.query(text)
        return if (query.isBlank()) emptyList() else dao.search(query, kind, after, limit)
    }
    private fun bounds(kind: String?, after: String, limit: Int) {
        require(kind == null || kind in CatalogueValidation.kinds); require(limit in 1..100)
        if (after.isNotEmpty()) CatalogueValidation.uuid(after)
    }
    suspend fun relationships(id: String, limit: Int = 40): List<CatalogueRelationship> {
        CatalogueValidation.uuid(id); require(limit in 1..100); return linked(id)
    }
    /** Root and subtype must commit together. Callers cannot insert a wrong-kind subtype. */
    suspend fun add(entity: CatalogueEntity, subtype: Any) = db.withTransaction {
        CatalogueValidation.uuid(entity.id); require(entity.kind in CatalogueValidation.kinds)
        val key = dao.insert(entity)
        when (subtype) {
            is CatalogueWork -> { require(entity.kind == "work"); dao.insert(CatalogueWork(key, subtype.workType)) }
            is CatalogueArrangement -> { require(entity.kind == "arrangement"); dao.insert(CatalogueArrangement(key, subtype.instrumentation)) }
            is CatalogueArtist -> { require(entity.kind == "artist"); dao.insert(CatalogueArtist(key, subtype.artistType, subtype.sortName, subtype.birth, subtype.birthPrecision, subtype.death, subtype.deathPrecision)) }
            is CatalogueAlbum -> { require(entity.kind == "album"); dao.insert(CatalogueAlbum(key, subtype.albumType)) }
            is CatalogueRelease -> { require(entity.kind == "release"); dao.insert(CatalogueRelease(key, subtype.edition, subtype.date, subtype.datePrecision)) }
            is CatalogueRecording -> { require(entity.kind == "recording"); dao.insert(CatalogueRecording(key, subtype.durationMillis)) }
            is CatalogueCollection -> { require(entity.kind == "collection"); dao.insert(CatalogueCollection(key, subtype.description)) }
            else -> error("Unknown catalogue subtype")
        }
        // Title is already in the search document; aliases carry only alternate names.
    }
    suspend fun addAlias(alias: CatalogueAlias) {
        require(alias.value.isNotBlank()); dao.insert(alias)
    }
    suspend fun relate(row: CatalogueRelationship) = db.withTransaction {
        CatalogueValidation.uuid(row.id)
        val from = requireNotNull(dao.entity(row.fromId)); val to = requireNotNull(dao.entity(row.toId))
        require(from.kind == row.fromKind && to.kind == row.toKind)
        val fromKey = requireNotNull(dao.keyOf(row.fromId))
        val toKey = requireNotNull(dao.keyOf(row.toId))
        if (row.type == "part") {
            val child = dao.workType(fromKey)
            require(child in setOf("movement", "part"))
        }
        if (row.type == "source") {
            val type = dao.workType(fromKey)
            require(type in setOf("medley", "mashup"))
        }
        dao.insert(CatalogueEdge(row.id,row.type,fromKey,toKey,row.position,row.medium,row.role,row.creditedAs,row.sourceId))
    }
    suspend fun map(row: CatalogueExternalIdentity) = db.withTransaction {
        val target = requireNotNull(dao.entity(row.entityId))
        val entityKey = requireNotNull(dao.keyOf(row.entityId))
        val previous = dao.identity(row.provider, row.providerKind, row.externalId)
        require(row.revision == (previous?.revision ?: 0) + 1)
        require(previous == null || dao.entityByKey(previous.entityKey)?.kind == target.kind)
        if (previous != null && dao.entityByKey(previous.entityKey)?.id != row.entityId) require(row.reviewState == "reviewed")
        val evidence=expandedEvidence(row.evidence)+(row.sourceId?.let {"; accepted source:$it"} ?: "")
        dao.insert(CatalogueIdentityRevision(row.provider,row.providerKind,row.externalId,row.revision,entityKey,evidence,row.reviewState))
        if(previous == null) dao.insert(CatalogueIdentity(row.provider,row.providerKind,row.externalId,entityKey,row.evidence,row.reviewState,row.revision,row.sourceId))
        else dao.updateIdentity(CatalogueIdentity(row.provider,row.providerKind,row.externalId,entityKey,row.evidence,row.reviewState,row.revision,row.sourceId))
    }
    suspend fun redirect(row: CatalogueRedirect) = db.withTransaction {
        // row uses internal keys; callers in ingestion pass keys via a separate path.
        val from = requireNotNull(dao.entityByKey(row.sourceKey))
        require(row.kind == from.kind && row.revision == (dao.redirect(row.sourceKey)?.revision ?: 0) + 1)
        require(row.reason.isNotBlank() && row.evidence.isNotBlank() && row.reviewer.isNotBlank())
        if (row.targetKey != null) {
            require(dao.entityByKey(row.targetKey)?.kind == row.kind)
            var current: Long? = row.targetKey
            val visited = mutableSetOf(row.sourceKey)
            var depth = 0
            while(current != null) {
                require(visited.add(current) && ++depth <= 64) { "Cyclic or excessive redirect chain" }
                current = dao.redirect(current)?.targetKey
            }
        }
        dao.insert(row)
        dao.state(CatalogueState("generation",java.util.UUID.randomUUID().toString()))
    }
    suspend fun resolve(id: String): CatalogueEntity? {
        CatalogueValidation.uuid(id)
        var current = id; val visited = mutableSetOf<String>()
        repeat(65) {
            check(visited.add(current))
            // redirect_revisions is keyed by internal key; resolve via entity.
            val key = dao.keyOf(current) ?: return dao.entity(current)
            val targetKey = dao.redirect(key)?.targetKey
            if (targetKey == null) return dao.entity(current)
            val target = dao.entityByKey(targetKey) ?: return null
            current = target.id
        }
        error("Redirect chain exceeds bound")
    }
    suspend fun addSource(row: CatalogueSource) { dao.insert(row) }
    suspend fun addRights(row: CatalogueRights) { dao.insert(row) }
    suspend fun addAssertion(row: CatalogueAssertion) { dao.insert(row) }
    suspend fun addDocument(row: CatalogueDocument) { dao.insert(row) }
    suspend fun addMedia(row: CatalogueMedia) { dao.insert(row) }
    suspend fun addSearchDoc(entityKey: Long, text: String) { dao.insert(CatalogueSearchDoc(entityKey, text)) }
    suspend fun addToken(token: String) { dao.insertToken(CatalogueToken(token)) }
}
