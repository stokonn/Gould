package com.opus.piano.data.catalogue

import androidx.room.*

/**
 * Catalogue schema 2 — compact storage.
 *
 * Design rules (Gould 0.18):
 * - [CatalogueEntity.id] is the stable public MusicBrainz identifier. It is the only identifier
 *   that may appear in UI state, search cursors, personal repertoire links or backups.
 * - [CatalogueEntity.entityKey] is an internal row key. It never leaves the catalogue database;
 *   relationships, subtype tables and search rows join on it so a 36-character UUID is not
 *   repeated across every table and index.
 * - A single [CatalogueSearchDoc] row per entity carries the normalised title plus its aliases,
 *   so the bundled catalogue does not need a duplicate alias row for every title.
 *
 * Personal data has no foreign key to any of these tables.
 */
@Entity(
    tableName = "entities",
    indices = [Index(value = ["id"], unique = true), Index(value = ["kind", "title"])]
)
data class CatalogueEntity(
    @PrimaryKey(autoGenerate = true) val entityKey: Long = 0,
    val id: String,
    val kind: String,
    val title: String,
    val revision: Long = 1,
    val status: String = "active",
    /** MusicBrainz disambiguation comment; replaces the duplicated `disambiguation` assertion. */
    val disambiguation: String? = null
)

@Entity(tableName = "works", foreignKeys = [ForeignKey(entity = CatalogueEntity::class, parentColumns = ["entityKey"], childColumns = ["entityKey"])])
data class CatalogueWork(
    @PrimaryKey val entityKey: Long,
    val workType: String = "composition"
)

@Entity(tableName = "arrangements", foreignKeys = [ForeignKey(entity = CatalogueEntity::class, parentColumns = ["entityKey"], childColumns = ["entityKey"])])
data class CatalogueArrangement(
    @PrimaryKey val entityKey: Long,
    val instrumentation: String = ""
)

@Entity(tableName = "artists", foreignKeys = [ForeignKey(entity = CatalogueEntity::class, parentColumns = ["entityKey"], childColumns = ["entityKey"])])
data class CatalogueArtist(
    @PrimaryKey val entityKey: Long,
    val artistType: String = "person",
    val sortName: String = "",
    val birth: String? = null,
    val birthPrecision: String? = null,
    val death: String? = null,
    val deathPrecision: String? = null
)

@Entity(tableName = "albums", foreignKeys = [ForeignKey(entity = CatalogueEntity::class, parentColumns = ["entityKey"], childColumns = ["entityKey"])])
data class CatalogueAlbum(
    @PrimaryKey val entityKey: Long,
    val albumType: String = "unknown"
)

@Entity(tableName = "releases", foreignKeys = [ForeignKey(entity = CatalogueEntity::class, parentColumns = ["entityKey"], childColumns = ["entityKey"])])
data class CatalogueRelease(
    @PrimaryKey val entityKey: Long,
    val edition: String = "",
    val date: String? = null,
    val datePrecision: String? = null
)

@Entity(tableName = "recordings", foreignKeys = [ForeignKey(entity = CatalogueEntity::class, parentColumns = ["entityKey"], childColumns = ["entityKey"])])
data class CatalogueRecording(
    @PrimaryKey val entityKey: Long,
    val durationMillis: Long? = null
)

@Entity(tableName = "collections", foreignKeys = [ForeignKey(entity = CatalogueEntity::class, parentColumns = ["entityKey"], childColumns = ["entityKey"])])
data class CatalogueCollection(
    @PrimaryKey val entityKey: Long,
    val description: String = ""
)

/** Persisted typed edge. Public callers use [CatalogueRelationship], which carries MBIDs. */
@Entity(
    tableName = "relationships",
    indices = [Index(value = ["fromKey"]), Index(value = ["toKey"]), Index(value = ["type", "fromKey", "position"])],
    foreignKeys = [
        ForeignKey(entity = CatalogueEntity::class, parentColumns = ["entityKey"], childColumns = ["fromKey"]),
        ForeignKey(entity = CatalogueEntity::class, parentColumns = ["entityKey"], childColumns = ["toKey"]),
        ForeignKey(entity = CatalogueSource::class, parentColumns = ["id"], childColumns = ["sourceId"])
    ]
)
data class CatalogueEdge(
    @PrimaryKey val id: String,
    val type: String,
    val fromKey: Long,
    val toKey: Long,
    val position: Int = 0,
    val medium: Int = 1,
    val role: String = "",
    val creditedAs: String = "",
    val sourceId: String? = null
)

/** Public typed edge carrying MusicBrainz identifiers, exactly as the UI and tests expect. */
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
    val sourceId: String? = null
)

/** Persisted identity mapping. The bundled catalogue needs none (MBID == public id). */
@Entity(
    tableName = "external_identities",
    primaryKeys = ["provider", "providerKind", "externalId"],
    indices = [Index("entityKey"), Index("sourceId")],
    foreignKeys = [
        ForeignKey(entity = CatalogueEntity::class, parentColumns = ["entityKey"], childColumns = ["entityKey"]),
        ForeignKey(entity = CatalogueSource::class, parentColumns = ["id"], childColumns = ["sourceId"])
    ]
)
data class CatalogueIdentity(
    val provider: String,
    val providerKind: String,
    val externalId: String,
    val entityKey: Long,
    val evidence: String,
    val reviewState: String,
    val revision: Long = 1,
    val sourceId: String? = null
)

/** Public identity mapping carrying the entity's MusicBrainz identifier. */
data class CatalogueExternalIdentity(
    val provider: String,
    val providerKind: String,
    val externalId: String,
    val entityId: String,
    var evidence: String,
    val reviewState: String,
    val revision: Long = 1,
    val sourceId: String? = null
)

data class CatalogueIdentityRow(
    val provider: String,
    val providerKind: String,
    val externalId: String,
    val entityId: String,
    val evidence: String,
    val reviewState: String,
    val revision: Long,
    val sourceId: String?
)

@Entity(
    tableName = "identity_revisions",
    primaryKeys = ["provider", "providerKind", "externalId", "revision"],
    indices = [Index("entityKey")],
    foreignKeys = [ForeignKey(entity = CatalogueEntity::class, parentColumns = ["entityKey"], childColumns = ["entityKey"])]
)
data class CatalogueIdentityRevision(
    val provider: String,
    val providerKind: String,
    val externalId: String,
    val revision: Long,
    val entityKey: Long,
    val evidence: String,
    val reviewState: String
)

@Entity(
    tableName = "redirect_revisions",
    primaryKeys = ["sourceKey", "revision"],
    indices = [Index(value = ["sourceKey", "kind"]), Index(value = ["targetKey", "kind"])],
    foreignKeys = [
        ForeignKey(entity = CatalogueEntity::class, parentColumns = ["entityKey"], childColumns = ["sourceKey"]),
        ForeignKey(entity = CatalogueEntity::class, parentColumns = ["entityKey"], childColumns = ["targetKey"])
    ]
)
data class CatalogueRedirect(
    val sourceKey: Long,
    val revision: Long,
    val targetKey: Long?,
    val kind: String,
    val reason: String,
    val evidence: String,
    val reviewer: String
)

/** Alternate names only. The primary title is not duplicated here; it lives in [CatalogueSearchDoc]. */
@Entity(
    tableName = "aliases",
    indices = [Index(value = ["entityKey"])],
    foreignKeys = [ForeignKey(entity = CatalogueEntity::class, parentColumns = ["entityKey"], childColumns = ["entityKey"])]
)
data class CatalogueAlias(
    @PrimaryKey(autoGenerate = true) val rowid: Int = 0,
    val entityKey: Long,
    val language: String,
    val value: String,
    val aliasType: String = "name"
)

/** One normalised search document per entity: title plus every retained alias. */
@Entity(
    tableName = "search",
    foreignKeys = [ForeignKey(entity = CatalogueEntity::class, parentColumns = ["entityKey"], childColumns = ["entityKey"])]
)
data class CatalogueSearchDoc(
    @PrimaryKey val entityKey: Long,
    val text: String
)

@Fts4(contentEntity = CatalogueSearchDoc::class, tokenizer = FtsOptions.TOKENIZER_UNICODE61)
@Entity(tableName = "search_fts")
data class CatalogueSearchFts(val text: String)

/** Distinct normalised tokens; powers bounded prefix and single-edit suggestions. */
@Entity(tableName = "tokens")
data class CatalogueToken(@PrimaryKey val token: String)

@Entity(tableName = "sources", indices = [Index(value = ["provider", "recordId", "revision"], unique = true)])
data class CatalogueSource(
    @PrimaryKey val id: String,
    val provider: String,
    val recordId: String,
    val revision: String,
    val payloadSha256: String,
    val retrievedAt: String,
    val sourceUrl: String
)

@Entity(tableName = "rights")
data class CatalogueRights(
    @PrimaryKey val id: String,
    val license: String,
    val licenseUrl: String,
    val attribution: String,
    val reviewState: String,
    val adaptation: String = ""
)

@Entity(
    tableName = "assertions",
    indices = [Index(value = ["entityKey", "field"]), Index("sourceId"), Index("rightsId")],
    foreignKeys = [
        ForeignKey(entity = CatalogueEntity::class, parentColumns = ["entityKey"], childColumns = ["entityKey"]),
        ForeignKey(entity = CatalogueSource::class, parentColumns = ["id"], childColumns = ["sourceId"]),
        ForeignKey(entity = CatalogueRights::class, parentColumns = ["id"], childColumns = ["rightsId"])
    ]
)
data class CatalogueAssertion(
    @PrimaryKey val id: String,
    val entityKey: Long,
    val field: String,
    val valueJson: String,
    val sourceId: String,
    val rightsId: String,
    val selected: Boolean = false
)

@Entity(
    tableName = "documents",
    indices = [Index(value = ["entityKey", "language", "sourceId", "revision"], unique = true), Index("sourceId"), Index("rightsId")],
    foreignKeys = [
        ForeignKey(entity = CatalogueEntity::class, parentColumns = ["entityKey"], childColumns = ["entityKey"]),
        ForeignKey(entity = CatalogueSource::class, parentColumns = ["id"], childColumns = ["sourceId"]),
        ForeignKey(entity = CatalogueRights::class, parentColumns = ["id"], childColumns = ["rightsId"])
    ]
)
data class CatalogueDocument(
    @PrimaryKey val id: String,
    val entityKey: Long,
    val language: String,
    val revision: String,
    val contentSha256: String,
    val rightsId: String,
    val sourceId: String,
    val relativePath: String,
    val revisionUrl: String,
    val historyUrl: String,
    val fallbackReason: String = ""
)

@Entity(
    tableName = "media",
    indices = [Index("sourceId"), Index("rightsId"), Index("contentSha256")],
    foreignKeys = [
        ForeignKey(entity = CatalogueSource::class, parentColumns = ["id"], childColumns = ["sourceId"]),
        ForeignKey(entity = CatalogueRights::class, parentColumns = ["id"], childColumns = ["rightsId"])
    ]
)
data class CatalogueMedia(
    @PrimaryKey val id: String,
    val contentSha256: String,
    val bytes: Long,
    val rightsId: String,
    val sourceId: String,
    val relativePath: String
)

@Entity(tableName = "catalogue_state")
data class CatalogueState(@PrimaryKey val key: String, val value: String)

/** Lightweight projection for page-wide work-type lookups (no entity row copy). */
data class CatalogueWorkTypeRow(val id: String, val workType: String)

/** Composer portrait metadata; images are separate cached assets, never rows in this database. */
data class CataloguePortrait(
    val composerId: String,
    val assetPath: String,
    val sourcePage: String,
    val imageUrl: String,
    val author: String,
    val license: String,
    val licenseUrl: String,
    val sha256: String,
    val bytes: Long,
    val width: Int,
    val height: Int
)
