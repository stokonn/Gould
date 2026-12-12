package com.opus.piano.data.drafts

enum class DraftProblem { DISABLED, OFFLINE, UNAVAILABLE, VALIDATION, UNAUTHENTICATED, FORBIDDEN, NOT_FOUND, CONFLICT, IDEMPOTENCY_MISMATCH, RATE_LIMITED, SERVER, STORAGE, FROZEN, OWNERSHIP }
data class DraftFailure(val problem: DraftProblem, val retryAtMillis: Long?=null)
object DraftErrors {
    fun map(status: Int, retryAfter: String?, now: Long): DraftFailure {
        val kind=when(status) {400->DraftProblem.VALIDATION;401->DraftProblem.UNAUTHENTICATED;403->DraftProblem.FORBIDDEN;404->DraftProblem.NOT_FOUND;409->DraftProblem.CONFLICT;422->DraftProblem.IDEMPOTENCY_MISMATCH;429->DraftProblem.RATE_LIMITED;503->DraftProblem.UNAVAILABLE;else->DraftProblem.SERVER}
        val retry=if(status==429) {
            val seconds=retryAfter?.toLongOrNull()?.takeIf {it>=0}
            if(seconds!=null) runCatching {Math.addExact(now,Math.multiplyExact(seconds,1000))}.getOrNull()
            else runCatching {java.time.ZonedDateTime.parse(retryAfter,java.time.format.DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli().coerceAtLeast(now)}.getOrNull()
        } else null
        return DraftFailure(kind,retry)
    }
}
