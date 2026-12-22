package com.opus.piano.data.catalogue

/** Result wrapper for catalogue reads: available, invalid request, or unavailable catalogue. */
sealed interface CatalogueAccess<out T> {
    data class Available<T>(val value: T) : CatalogueAccess<T>
    data class Rejected(val reason: String = "invalid_catalogue_request") : CatalogueAccess<Nothing>
    data class Unavailable(val reason: String = "local_catalogue_unavailable", val cause: Throwable? = null) : CatalogueAccess<Nothing>
}
