package com.opus.piano.data

/** One explicit launcher-widget request to select a saved piece or curated movement in Studio. */
data class PracticeLaunchTarget(
    val pieceId: Long? = null,
    val workId: String? = null,
    val movementId: String? = null,
) {
    val isMovement: Boolean get() = !workId.isNullOrBlank() && !movementId.isNullOrBlank()
}

/**
 * Accept only one well-formed saved piece id or one curated work/movement pair from a widget
 * intent. Malformed or conflicting extras are ignored so a tap can never select an arbitrary item.
 */
fun widgetLaunchTarget(pieceId: Long?, workId: String?, movementId: String?): PracticeLaunchTarget? = when {
    pieceId != null && pieceId > 0 -> PracticeLaunchTarget(pieceId = pieceId)
    !workId.isNullOrBlank() && !movementId.isNullOrBlank() && workId.length <= 200 && movementId.length <= 200 ->
        PracticeLaunchTarget(workId = workId, movementId = movementId)
    else -> null
}
