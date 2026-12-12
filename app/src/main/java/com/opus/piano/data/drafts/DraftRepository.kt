package com.opus.piano.data.drafts

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import java.util.UUID

/** Sensitive credential is deliberately not a data class and has no diagnostic representation. */
class DraftSession(val principalId: String, internal val credential: String, val expiresAt: Long, val canSubmit: Boolean) {
    init {require(UUID.fromString(principalId).toString()==principalId);require(credential.isNotBlank())}
    override fun toString()="DraftSession(redacted)"
}
interface DraftCredentials { fun current(): DraftSession?;fun clear() }
data class OverlaySnapshot(val page: OverlayPage, val synchronizedAt: Long, val stale: Boolean, val synthetic: Boolean)
sealed interface DraftAttempt {
    data class Failed(val failure: DraftFailure): DraftAttempt
    data class SyntheticReceipt(val submissionId: String, val status: String): DraftAttempt
}
/**
 * Device-local draft repository.
 *
 * Drafts, exports and imports are local file operations; the production transport is disabled, so
 * no contribution can leave the device. Names describe the local purpose, while stored keys,
 * archive identifiers and the historical on-disk root remain unchanged for compatibility.
 */
interface DraftRepository {
    val availability: DraftAvailability
    suspend fun drafts(): List<Draft>
    suspend fun exportDraftArchive(): ByteArray
    suspend fun importDraftArchive(bytes: ByteArray): Int
    suspend fun create(payload: ContributionPayload): Draft
    suspend fun edit(id: String, expectedVersion: Long, payload: ContributionPayload): Draft
    suspend fun copyForNewRequest(id: String): Draft
    suspend fun preview(id: String, command: ContributionCommand=ContributionCommand(ContributionOperation.CREATE)): String
    suspend fun submit(id: String, command: ContributionCommand=ContributionCommand(ContributionOperation.CREATE)): DraftAttempt
    suspend fun overlay(): OverlaySnapshot?
    suspend fun changes(cursor: String?=null): ChangePage?
    suspend fun signOut()
}
class LocalDraftRepository(
    private val store: DraftStore,
    private val credentials: DraftCredentials,
    private val transport: DraftTransport=DisabledDraftTransport,
    private val cache: OverlayCache,
    private val clock: ()->Long=System::currentTimeMillis,
    private val requestTimeoutMillis: Long=10000
): DraftRepository {
    init {require(requestTimeoutMillis in 1..60000)}
    private val mutex=Mutex()
    override val availability get()=transport.availability
    private fun session()=credentials.current()?.takeIf {it.expiresAt>clock()}
    private fun owner()=session()?.let {DraftOwner("principal:"+it.principalId)}?:store.guest()
    private fun get(id: String)=requireNotNull(store.get(owner(),id)) {"Draft unavailable for this account"}
    override suspend fun drafts()=withContext(Dispatchers.IO) {mutex.withLock {store.list(owner())}}
    override suspend fun exportDraftArchive()=withContext(Dispatchers.IO) {mutex.withLock {
        val currentOwner=owner()
        DraftArchive.encode(currentOwner,store.list(currentOwner))
    }}
    override suspend fun importDraftArchive(bytes: ByteArray)=withContext(Dispatchers.IO) {mutex.withLock {
        val auth=session()
        val contents=DraftArchive.decode(bytes,auth?.principalId)
        if(contents.drafts.isEmpty()) return@withLock 0
        val currentOwner=auth?.let {DraftOwner("principal:${it.principalId}")} ?: store.guest()
        store.importAll(contents.drafts.map {it.copy(owner=currentOwner)})
    }}
    override suspend fun create(payload: ContributionPayload)=withContext(Dispatchers.IO) {mutex.withLock {store.save(Draft(UUID.randomUUID().toString(),owner(),0,payload),0)}}
    override suspend fun edit(id: String,expectedVersion: Long,payload: ContributionPayload)=withContext(Dispatchers.IO) {mutex.withLock {
        val d=get(id);check(d.pending==null&&d.receipt==null) {"Request frozen; keep original and explicitly copy after review"};store.save(d.copy(payload=payload),expectedVersion)
    }}
    override suspend fun copyForNewRequest(id: String)=withContext(Dispatchers.IO) {mutex.withLock {
        val d=get(id);store.save(Draft(UUID.randomUUID().toString(),d.owner,0,d.payload),0)
    }}
    override suspend fun preview(id: String,command: ContributionCommand)=withContext(Dispatchers.IO) {mutex.withLock {
        val d=get(id);d.pending?.body?:ContributionCodec.request(d.payload,command,d.id)
    }}
    override suspend fun signOut()=withContext(Dispatchers.IO) {credentials.clear()} // Does not touch any draft or personal database.
    override suspend fun submit(id: String,command: ContributionCommand): DraftAttempt=withContext(Dispatchers.IO) {mutex.withLock {
        fun failed(p: DraftProblem)=DraftAttempt.Failed(DraftFailure(p))
        if(availability==DraftAvailability.DISABLED)return@withLock failed(DraftProblem.DISABLED)
        val auth=session()?:return@withLock failed(DraftProblem.UNAUTHENTICATED)
        if(!auth.canSubmit)return@withLock failed(DraftProblem.FORBIDDEN)
        var draft=store.get(DraftOwner("principal:"+auth.principalId),id)?:return@withLock failed(DraftProblem.OWNERSHIP)
        if(draft.receipt!=null)return@withLock failed(DraftProblem.FROZEN)
        val existing=draft.pending
        if(existing?.outcome in setOf(DraftProblem.VALIDATION,DraftProblem.CONFLICT,DraftProblem.IDEMPOTENCY_MISMATCH,DraftProblem.NOT_FOUND))return@withLock failed(existing!!.outcome!!)
        if(existing?.outcome==DraftProblem.RATE_LIMITED && existing.retryAtMillis==null)return@withLock failed(DraftProblem.RATE_LIMITED)
        if(existing?.retryAtMillis!=null && clock()<existing.retryAtMillis)return@withLock DraftAttempt.Failed(DraftFailure(DraftProblem.RATE_LIMITED,existing.retryAtMillis))
        val key=existing?.key?:draft.id
        val body=try {ContributionCodec.request(draft.payload,command,key)} catch(_: IllegalArgumentException) {return@withLock failed(DraftProblem.VALIDATION)}
        if(existing!=null&&(existing.body!=body||existing.operation!=command.operation))return@withLock failed(DraftProblem.FROZEN)
        // Persist exact immutable wire body/key BEFORE any attempt, including uncertain failures.
        try {draft=store.save(draft.copy(pending=existing?:PendingContribution(command.operation,body,key)),draft.version)}catch(_: Exception){return@withLock failed(DraftProblem.STORAGE)}
        val result=try {withTimeout(requestTimeoutMillis) {transport.invoke(command.operation.wire,body,auth.credential)}}catch(_: TimeoutCancellationException){TransportResult.Unreachable}catch(e: CancellationException){throw e}catch(_: Exception){TransportResult.Unreachable}
        // Account change/sign-out while suspended transport was in flight cannot apply a receipt.
        if(session()!==auth)return@withLock failed(DraftProblem.UNAUTHENTICATED)
        val response=result as? TransportResult.Response
        if(response!=null&&response.status in 200..299) {
            val receipt=runCatching {val o=JSONObject(response.body);val rid=o.getString("id");require(UUID.fromString(rid).toString()==rid);rid to o.getString("status").also {require(it in setOf("submitted","in_review","withdrawn"))}}.getOrNull()
            if(receipt!=null) {
                try {store.save(draft.copy(receipt=receipt.first),draft.version)}catch(_: Exception){return@withLock failed(DraftProblem.STORAGE)}
                return@withLock DraftAttempt.SyntheticReceipt(receipt.first,receipt.second)
            }
        }
        val error=if(response==null)DraftFailure(DraftProblem.OFFLINE) else DraftErrors.map(response.status,response.retryAfter,clock())
        try {store.save(draft.copy(pending=draft.pending!!.copy(outcome=error.problem,retryAtMillis=error.retryAtMillis)),draft.version)}catch(_: Exception){return@withLock failed(DraftProblem.STORAGE)}
        DraftAttempt.Failed(error)
    }}
    override suspend fun overlay(): OverlaySnapshot?=withContext(Dispatchers.IO) {
        if(availability==DraftAvailability.DISABLED)return@withContext cache.read()?.copy(stale=true)
        val r=try {withTimeout(requestTimeoutMillis) {transport.invoke("catalogue.overlay","{\"schemaVersion\":1}",null)}}catch(_: TimeoutCancellationException){TransportResult.Unreachable}catch(e: CancellationException){throw e}catch(_: Exception){TransportResult.Unreachable}
        val page=(r as? TransportResult.Response)?.takeIf {it.status==200}?.let {runCatching {ContributionCodec.overlay(it.body)}.getOrNull()}
        if(page==null)cache.read()?.copy(stale=true) else OverlaySnapshot(page,clock(),false,true).also {cache.write(it)}
    }
    override suspend fun changes(cursor: String?): ChangePage?=withContext(Dispatchers.IO) {
        if(availability==DraftAvailability.DISABLED)return@withContext null
        val request=JSONObject().put("schemaVersion",1).apply {cursor?.let {put("cursor",it)}}
        val r=try {withTimeout(requestTimeoutMillis) {transport.invoke("catalogue.changes",request.toString(),null)}}catch(_: TimeoutCancellationException){TransportResult.Unreachable}catch(e: CancellationException){throw e}catch(_: Exception){TransportResult.Unreachable}
        (r as? TransportResult.Response)?.takeIf {it.status==200}?.let {runCatching {ContributionCodec.changes(it.body)}.getOrNull()}
    }
}
