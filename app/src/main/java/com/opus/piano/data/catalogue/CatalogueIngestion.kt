package com.opus.piano.data.catalogue

import androidx.room.withTransaction
import com.opus.piano.data.catalogue.providers.*
import org.json.JSONObject
import java.util.UUID

/** Append-only accepted assertions. A provider identity does not prove a cross-provider match. */
internal class CatalogueIngestion(private val db:CatalogueDatabase) {
    private val dao=db.dao()
    private fun sourceUrl(provider:String,kind:String,id:String):String=when(provider){
        "musicbrainz"->"https://musicbrainz.org/$kind/$id"
        "wikidata"->"https://www.wikidata.org/wiki/$id"
        "openopus"->"https://api.openopus.org/"+(if(kind=="composer")"composer/list/ids/$id.json" else "work/detail/$id.json")
        else->error("Unsupported accepted source")
    }
    private fun uuid()=UUID.randomUUID().toString()
    suspend fun accept(result:ProviderResult):List<String> = db.withTransaction {
        if(result.state!=SourceState.FRESH)return@withTransaction emptyList()
        require(result.license=="CC0-1.0")
        val repo=CatalogueRepository(db)
        val recordSources=mutableMapOf<Pair<String,String>,CatalogueSource>()
        var acceptedRights:CatalogueRights?=null
        suspend fun rights():CatalogueRights=acceptedRights ?: CatalogueRights(uuid(),result.license,result.licenseUrl,result.request.provider+" metadata","approved").also {repo.addRights(it);acceptedRights=it}
        val ids=mutableListOf<String>()
        for(record in result.records.take(100)) {
            val musicIdentity=record.fields.singleOrNull {it.field=="verified_musicbrainz_identity"}?.value?.split('/')
            if(record.classificationPending || result.request.provider=="wikidata" && record.kind=="work" && musicIdentity?.size==2 && dao.identity("musicbrainz",musicIdentity[0],musicIdentity[1])==null && dao.identity("wikidata",record.providerKind,record.externalId)==null) {
                repo.observeCandidate(result,record);continue
            }
            val source=CatalogueSource(uuid(),result.request.provider,record.providerKind+":"+record.externalId,
                result.revision+"|sha256="+result.hash,result.hash,result.observedAt,sourceUrl(result.request.provider,record.providerKind,record.externalId))
            // Same provider revision with different bytes remains a separate auditable observation.
            val prior=dao.sourceObservation(source.provider,source.recordId,source.revision)
            if(prior==null)repo.addSource(source)
            val observed=prior ?: source
            recordSources[record.providerKind to record.externalId]=observed
            require(record.kind in CatalogueValidation.kinds && record.externalId.isNotBlank() && record.title.isNotBlank())
            val identity=dao.identity(result.request.provider,record.providerKind,record.externalId)
            val cross=record.fields.singleOrNull {it.field=="verified_musicbrainz_identity"}?.value?.split('/')
            val verifiedCross=if(result.request.provider=="wikidata" && cross?.size==2)dao.identity("musicbrainz",cross[0],cross[1]) else null
            val originalClaim=identity?.let {dao.assertions(it.entityKey,"verified_musicbrainz_identity").firstOrNull {a->a.selected}?.valueJson?.let {raw->JSONObject(raw).optString("value")}}
            val crossConflict=identity!=null && result.request.provider=="wikidata" && cross?.size==2 && (
                originalClaim!=null && originalClaim!=cross.joinToString("/") ||
                verifiedCross!=null && repo.resolve(dao.entityByKey(identity.entityKey)!!.id)?.id!=repo.resolve(dao.entityByKey(verifiedCross.entityKey)!!.id)?.id)
            if(crossConflict) {
                // Preserve the contradictory claim as accepted evidence, without retargeting either
                // identity or applying its labels/credits to the previously accepted entity.
                val payload=JSONObject().put("value",cross!!.joinToString("/")).put("language","und")
                    .put("reason","contradictory_cross_identity").put("providerRevision",result.revision)
                    .put("projectedRecord",JsonProjection.write(mapOf("title" to record.title,"kind" to record.kind,"subtype" to record.subtype,
                        "fields" to record.fields.map {mapOf("field" to it.field,"value" to it.value,"language" to it.language)},
                        "aliases" to record.aliases.map {mapOf("language" to it.first,"value" to it.second)},
                        "credits" to record.credits.map {mapOf("id" to it.id,"name" to it.name,"role" to it.role)},
                        "relationships" to record.relationships.map {mapOf("type" to it.type,"fromKind" to it.from.providerKind,"fromId" to it.from.externalId,"toKind" to it.to.providerKind,"toId" to it.to.externalId,"position" to it.position,"medium" to it.medium,"role" to it.role)}))).toString()
                if(!dao.hasAssertionValue(identity!!.entityKey,"identity_conflict",observed.id,payload))
                    repo.addAssertion(CatalogueAssertion(uuid(),identity.entityKey,"identity_conflict",payload,observed.id,rights().id,false))
                repo.observeCandidate(result,record,"contradictory_cross_identity")
                recordSources.remove(record.providerKind to record.externalId)
                continue
            }
            if(verifiedCross!=null && dao.entityByKey(verifiedCross.entityKey)?.kind!=record.kind) {
                repo.observeCandidate(result,record,"typed_identity_conflict");recordSources.remove(record.providerKind to record.externalId);continue
            }
            val id=identity?.let { dao.entityByKey(it.entityKey)?.id } ?: verifiedCross?.let { dao.entityByKey(it.entityKey)?.id }?.takeIf { dao.entity(it)?.kind==record.kind }
                ?: repo.candidateId(result.request.provider,record.providerKind,record.externalId) ?: uuid()
            if(dao.entity(id)==null) {
                val root=CatalogueEntity(id=id,kind=record.kind,title=record.title)
                val subtype:Any=when(record.kind){
                    "artist"->CatalogueArtist(0,artistType=record.subtype.takeIf {it in setOf("person","group","other")} ?: "other",sortName=record.title)
                    "album"->CatalogueAlbum(0,albumType=record.subtype.takeIf {it in setOf("album","ep","single","soundtrack")} ?: "unknown")
                    "release"->CatalogueRelease(0)
                    "recording"->CatalogueRecording(0)
                    "arrangement"->CatalogueArrangement(0)
                    "collection"->CatalogueCollection(0)
                    else->CatalogueWork(0,workType=record.subtype.takeIf {it in setOf("composition","movement","part","medley","mashup")} ?: "composition")
                }
                repo.add(root,subtype)
            } else if(dao.entity(id)?.kind!=record.kind) {
                repo.observeCandidate(result,record,"typed_identity_conflict");recordSources.remove(record.providerKind to record.externalId);continue
            }
            if(identity!=null && identity.reviewState!="reviewed")repo.map(CatalogueExternalIdentity(identity.provider,identity.providerKind,identity.externalId,dao.entityByKey(identity.entityKey)!!.id,"provider typed primary identifier confirmed","reviewed",identity.revision+1,observed.id))
            if(identity==null)repo.map(CatalogueExternalIdentity(result.request.provider,record.providerKind,record.externalId,id,if(verifiedCross!=null)"explicit Wikidata typed MusicBrainz claim: ${cross!!.joinToString("/")}" else "provider typed primary identifier; no cross-provider equivalence","reviewed",sourceId=observed.id))
            if(result.request.provider=="wikidata" && cross?.size==2 && verifiedCross==null && record.kind!="work")repo.map(CatalogueExternalIdentity("musicbrainz",cross[0],cross[1],id,"explicit Wikidata typed MusicBrainz claim: ${cross.joinToString("/")}","reviewed",sourceId=observed.id))
            repo.removeState(candidateKey(result.request.provider,record.providerKind,record.externalId))
            if(record.kind=="work" && record.subtype in setOf("movement","part","medley","mashup"))
                db.openHelper.writableDatabase.execSQL("UPDATE works SET workType=? WHERE entityKey=? AND workType='composition'",arrayOf<Any?>(record.subtype,requireNotNull(dao.keyOf(id))))
            val fields=(listOf(FieldValue("title",record.title))+record.fields+record.aliases.map {FieldValue("alias",it.second,it.first)}).distinct()
            for(field in fields) {
                val payload=JSONObject().put("value",field.value).put("language",field.language).put("confidence","provider_assertion").put("reviewState","source_verified").put("providerRevision",result.revision).toString()
                // First accepted value remains selected; contradictions are retained and visible.
                val selected=!dao.hasAssertion(requireNotNull(dao.keyOf(id)),field.field)
                if(!dao.hasAssertionValue(requireNotNull(dao.keyOf(id)),field.field,observed.id,payload))repo.addAssertion(CatalogueAssertion(uuid(),requireNotNull(dao.keyOf(id)),field.field,payload,observed.id,rights().id,selected))
            }
            val aliases=record.aliases+listOf("und" to (record.title+" "+record.credits.joinToString(" "){it.name}+" "+record.fields.filter {it.field in setOf("catalogue","catalogue_number","searchterms","subtitle")}.joinToString(" "){it.value}))
            for((language,value) in aliases.distinct())if(value.isNotBlank() && !dao.hasAlias(requireNotNull(dao.keyOf(id)),language,value))repo.addAlias(CatalogueAlias(entityKey=requireNotNull(dao.keyOf(id)),language=language,value=value))
            ids+=id
        }
        // Credits with provider IDs are explicit evidence, independently typed. Never title-match.
        for(record in result.records) {
            val observed=recordSources[record.providerKind to record.externalId] ?: continue
            val from=dao.identity(result.request.provider,record.providerKind,record.externalId)?.let { dao.entityByKey(it.entityKey)?.id } ?: continue
            for((position,credit) in record.credits.withIndex()) {
                val providerKind=if(result.request.provider=="openopus")"composer" else "artist"
                var target=dao.identity(result.request.provider,providerKind,credit.id)?.let { dao.entityByKey(it.entityKey)?.id }
                if(target==null) {
                    target=uuid();repo.add(CatalogueEntity(id=target,kind="artist",title=credit.name),CatalogueArtist(0,artistType="other"))
                    repo.map(CatalogueExternalIdentity(result.request.provider,providerKind,credit.id,target,"explicit provider artist credit","reviewed",sourceId=observed.id))
                }
                if(!dao.hasEdge(requireNotNull(dao.keyOf(from)),requireNotNull(dao.keyOf(target)),"credit"))repo.relate(CatalogueRelationship(uuid(),"credit",from,record.kind,target,"artist",position,role=credit.role,creditedAs=credit.name,sourceId=observed.id))
            }
        }
        CatalogueEdges(db).ingest(result.copy(records=result.records.filter {recordSources.containsKey(it.providerKind to it.externalId)}))
        dao.state(CatalogueState("generation",uuid()))
        ids
    }
}
