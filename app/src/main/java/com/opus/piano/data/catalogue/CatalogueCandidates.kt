package com.opus.piano.data.catalogue

/**
 * A classification-pending external record. The v3 canonical catalogue does not ingest provider
 * responses, so no candidate rows are produced at runtime; the model remains for UI models that
 * display an empty candidate section.
 */
data class CatalogueCandidate(
    val id: String,
    val provider: String,
    val providerKind: String,
    val externalId: String,
    val kindHint: String,
    val title: String,
    val reason: String,
)
