package com.opus.piano.data.catalogue

/**
 * Lightweight display models shared by the catalogue UI and the v3 repository.
 *
 * Canonical identity is the Gould CID (`gould:<kind>:<uuid>`) from the v3 package. These classes
 * carry no Room annotations and no persistence: the bundled catalogue database is the source of
 * truth, and personal data stays in `opus.db` with its own existing schema.
 */
data class CatalogueEntity(
    val entityKey: Long = 0,
    val id: String,
    val kind: String,
    val title: String,
    val revision: Long = 1,
    val status: String = "active",
    val disambiguation: String? = null,
)

data class CatalogueRelationship(
    val id: String,
    val type: String,
    val fromId: String,
    val fromKind: String,
    val toId: String,
    val toKind: String,
    val position: Int = 0,
    val medium: Int = 1,
    val role: String = "",
    val creditedAs: String = "",
    val sourceId: String? = null,
)

data class CatalogueExternalIdentity(
    val provider: String,
    val providerKind: String,
    val externalId: String,
    val entityId: String,
    var evidence: String,
    val reviewState: String,
    val revision: Long = 1,
    val sourceId: String? = null,
)

data class CatalogueSource(
    val id: String,
    val provider: String,
    val recordId: String,
    val revision: String,
    val payloadSha256: String,
    val retrievedAt: String,
    val sourceUrl: String,
)

data class CatalogueRights(
    val id: String,
    val license: String,
    val licenseUrl: String,
    val attribution: String,
    val reviewState: String,
    val adaptation: String = "",
)

data class CatalogueAssertion(
    val id: String,
    val entityKey: Long,
    val field: String,
    val valueJson: String,
    val sourceId: String,
    val rightsId: String,
    val selected: Boolean = false,
)
