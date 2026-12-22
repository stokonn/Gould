# Gould Catalogue 2.0 — Phase 1 Final Audit & Technical Design

**Status:** Phase 1 design for owner review; no implementation performed
**Audit basis:** repository `main` at `34ecb59c7d55247052d2e1765f91b5c32e64f0dc`, inspected 2026-12-21
**Evidence labels:** **VERIFIED** = directly present in current source/assets/schema/history; **INFERRED** = follows from verified code/data but needs a runtime migration proof; **UNKNOWN** = must be settled or measured during Phase 2.

## Executive summary

The recommended system is one offline, normalized catalogue contract shared by Android and iOS, distributed as a versioned SQLite catalogue package and using Gould-owned `gould:<kind>:<UUID>` CIDs. A compact resolver table keeps every prior MBID, curated slug, Room identifier, and old collection/movement identifier as a typed alias. Search, profiles, collections, movements, structured editorial metadata, rights, and provenance all resolve to CIDs. Personal repertoire and practice remain in the existing personal stores; existing IDs and snapshots remain intact and resolve at the boundary.

Retire the 81,974-work automatically imported MusicBrainz work corpus, its production ingestion/update paths, and its broad provider-driven catalogue UI dependencies. Keep all 100 composer identities and valuable composer facts/references, the Bach and Chopin curated datasets (200/400/2 and 124/202/4), artwork/portrait/license data after CID rekeying, and the shared offline install safeguards where useful. Keep third-party online discovery only if it remains a separately consented product feature; it must not populate or be required by the canonical curated catalogue.

The largest risks are identity mapping errors, backup data loss, and unmeasured iOS parity. No entity merging may be inferred from names or titles. Phase 2 is **ready to start as implementation planning**, with schema/data mapping and dual-platform build verification as explicit gates; it is not ready to delete old data until a complete, reviewed alias map and fixture migration pass exist.

## 1. Verified current architecture

### Android catalogue

- **VERIFIED:** `app/src/main/java/com/opus/piano/data/catalogue/CatalogueModels.kt` and `CatalogueDatabase.kt` define Room `CatalogueDatabase` schema **2** (exports `app/schemas/com.opus.piano.data.catalogue.CatalogueDatabase/2.json`). `entities.id` is a unique text ID, documented in source as the public MusicBrainz identifier; `entityKey` is an internal integer key.
- **VERIFIED:** normalized tables include `entities`, `works`, `arrangements`, `artists`, `albums`, `releases`, `recordings`, `collections`, `relationships`, `external_identities`, `identity_revisions`, `redirect_revisions`, `aliases`, `search`, `search_fts`, `tokens`, `sources`, `rights`, `assertions`, `documents`, `media`, and `catalogue_state`. Main relations are generic keyed edges with `type`, `position`, `medium`, `role`, `creditedAs`, and optional source.
- **VERIFIED:** `search_fts` is FTS4 external-content over `search`. Room schema export lists BEFORE_UPDATE, BEFORE_DELETE, AFTER_UPDATE, and AFTER_INSERT content-sync triggers (schema JSON lines around 896–925). Therefore the prior “missing triggers” concern is not true of this schema export. **UNKNOWN:** whether every shipped generated database includes the triggers and correctly synchronized FTS rows; verify with packaged DB `sqlite_master`, FTS rebuild, and mutation tests. The offline shipped database is mostly immutable, but online ingestion mutates it.
- **VERIFIED:** `LocalCatalogueStore`, `CatalogueRepository`, `CatalogueIngestion`, `DiscoverRepository`, `CatalogueSearch`, `CatalogueStorage`, and `LegacyCatalogueImport` implement database install, query, ingestion, cache replay, and search. `OpusApplication.kt` wires them. `CatalogueRepository` and `DiscoverRepository` expose provider results to the same catalogue store.
- **VERIFIED:** the bundled asset is `app/src/main/assets/catalogue/musicbrainz-core-20261205/catalogue.dbz` with manifest `manifest.json`, schemaVersion 2 and a SHA-256 pin. `docs/catalogue/catalogue-quality-audit.json` reports 82,074 entities: 81,974 works and 100 artists; 82,027 composer credits; 110,125 aliases; 82,074 external identities; integrity `ok`. These are report/asset figures, not a fresh database extraction in this read-only audit.
- **VERIFIED:** `scripts/build_curated_bundle.py`, `package_musicbrainz_catalogue.py`, catalogue audit/check scripts, `scripts/curated-composer-mbids.json`, `scripts/curated-catalogue-pin.json`, and Bach/Chopin superseded manifests build and pin the snapshot. MusicBrainz is also a runtime online provider in `DiscoverRepository`; OpenOpus is used for legacy import/provider compatibility. The 81,974 count describes the **bundled core snapshot**, not the complete set of online results.
- **VERIFIED:** curated content remains separate JSON: `app/src/main/assets/bach/bach-catalogue.json` and `chopin/chopin-catalogue.json`. It is exposed through `ComposerCatalogue`, `CatalogueRepertoire`, `CatalogueWorkScreen`, `CatalogueCollectionScreen`, and composer/work screens. `Movements.kt` explicitly treats the curated movement list as read-only asset data while progress is personal Room data.
- **VERIFIED:** bundled portraits and artwork manifests/WEBP are keyed by existing composer/work IDs; any CID cutover must rekey manifests and references while retaining licensed bytes and attribution.

### Existing personal and practice data

- **VERIFIED:** `OpusDatabase` is `opus.db`, schema **16** (`app/schemas/com.opus.piano.data.OpusDatabase/16.json`). Relevant entities include `pieces.catalogWorkId`, `sessions.catalogWorkId`, `session_parts.catalogWorkId`, `session_piece_links.catalogWorkId`, `movement_progress(workId,movementId,status,updatedAt)`, `movement_session_links(sessionId,movementId,workId,durationMillis)`, `saved_recordings.workKey`, and favorite composer IDs in personal profile/preferences storage.
- **VERIFIED:** catalogue references in personal tables are plain strings, not foreign keys into the disposable catalogue database. Sessions and session parts carry title/composer/composerId/musical-era snapshots. Movement links have a session foreign key with cascade to the session, but no catalogue FK. `PracticeData`, `Movements`, `PracticeRepository`, achievement and activity repositories, `Continue Practice`, and widgets consume these records.
- **VERIFIED:** `PersonalCatalogueBridge` and personal catalogue anchor/identity code also handle identities outside `pieces`; trace their exact row population during Phase 2. `saved_recordings.workKey` is an application key and should not be assumed to be a catalogue CID without inspecting its producer/consumer path.
- **INFERRED:** converting old IDs in place is unnecessary for data safety. Keep stored strings as historical aliases, resolve them through the catalogue identity map, and write CIDs only for new canonical references. This avoids an `OpusDatabase` schema bump solely for ID text replacement. Add a personal DB migration only if a concrete new persisted field is needed; do not make a migration just to mirror catalogue tables.

### Android backup

- **VERIFIED:** `BackupRepository.kt` exports structured `goldberg-backup` version **10** with `journalSchema: 15`; its strict validator accepts structured versions 5–10 mapped respectively to journal schemas 10–15, and delegates older versions to `HistoricalBackup`. Version 10 sections include journal, identities, preferences, recovery, studio, activity, and movements.
- **VERIFIED:** checked-in Android fixture assets are format 1–3 (`app/src/androidTest/assets/backups/goldberg-...format1/2/3.json`) plus stage3a/stage3b historical fixtures. The version marker in the envelope is a **portable backup format**, not Room DB version. `journalSchema` describes the backup journal payload contract, not current Room schema. Current Room is 16. The v10/schema15 difference is not evidence of a mismatch: backup format and Room schema evolve independently.
- **UNKNOWN:** the user's “backups v1–v10” inventory is broader than fixture files; verify exact historical parser coverage in `HistoricalBackup.kt`, `BackupJson.kt` and fixture history before Phase 2 acceptance. Format 4 is supported only if code/history proves it; do not infer a fixture or support from the gap.

### iOS catalogue and personal data

- **VERIFIED:** `iosApp/iosApp/CatalogueStore.swift` uses a read-only `SQLite3` connection to a bundled `catalogue.db`, with model IDs explicitly documented as MusicBrainz MBIDs. It queries `entities`, `artists`, `works`, `relationships`, `search`, and composer periods. Search is accent-folded tokenized `LIKE`, not FTS. `CatalogueStore` and SwiftUI views under `CatalogueDetailViews.swift`, `CatalogueComponents.swift`, `LibraryView.swift`, and `HomeView.swift` depend on this narrower API.
- **VERIFIED:** `LibraryStore.swift` persists `gould-library.json` separately with payload version **1**, including repertoire and favorite composer IDs; `LibraryPiece` stores title/composer snapshots and optional composer/work ID, status, difficulty, notes, instrument, genre, era, and creation time. Its implementation currently has `addCustom` and `insert` paths; the confirmed product decision defers user-created works, so Phase 2 must remove/disable those creation paths without deleting any existing personal item.
- **VERIFIED:** iOS backup is independent: `GouldBackup.swift` uses `gould-ios-backup` version **1** and merges/splits activity and library payloads. iOS catalogue is bundled read-only, with separate portrait/artwork assets. It does not share Android repositories or Room implementation.
- **INFERRED:** the Xcode project/resource build must be checked to determine whether `catalogue.db` is a separately generated iOS copy or a target resource copied from Android assets. Current source expects a bundled resource named `catalogue.db`; packaging ownership is **UNKNOWN** pending direct project build-phase verification. Cross-platform content equality has not been demonstrated by this audit.

## 2. Target architecture

Use the same **logical data contract**, versioned catalogue content, CIDs, aliases, relationship semantics, and backup ID semantics on both platforms. Each platform may implement its own repository/UI layer. Canonical catalogue is curated, offline, versioned data; personal repertoire/practice is owned by current personal stores and may refer to a catalogue CID without a database FK.

Recommended entity types are `composer`, `work`, `collection`, and `movement`; every retained entity has one immutable CID. A composer identity can exist without curated works. Bach/Chopin editorial works, collections, and movements are first migration targets; the other 98 composer identities stay available with only verified useful profile facts and external references where evidence exists. Relationships are explicit and ordered. Catalogue prose is not stored as a single overloaded JSON document.

### Proposed normalized schema (logical contract)

| Table | Primary key and fields | Constraints / indexes |
|---|---|---|
| `catalogue_entity` | `cid TEXT PK`, `kind`, `status`, `created_catalogue_version`, `updated_catalogue_version` | Check CID kind equals row kind; unique CID; kind/status index. No physical delete on retirement; `status=retired`/`redirected` preserves identity. |
| `composer` | `cid PK/FK`, `sort_name`, `birth_text`, `birth_precision`, `death_text`, `death_precision`, `nationality_code?`, `period_id?` | One subtype per entity. Avoid false precision; nullable facts. |
| `composer_name` | `cid FK`, `language`, `name`, `name_type`, `sort_order` | PK `(cid,language,name,name_type)`; indexed normalized name. Primary display name is explicit. |
| `work` | `cid PK/FK`, `composer_cid FK`, `primary_title`, `composition_from?`, `composition_to?`, `date_precision?`, `genre_id?`, `form_id?`, `period_id?`, `difficulty_level?`, `difficulty_methodology_id?`, `editorial_status` | Composer and CID indexes. Difficulty nullable unless documented editorial rubric is approved. |
| `work_title` | `cid FK`, `language`, `title`, `title_type`, `sort_order` | Supports alternative/original titles; normalized title index. |
| `catalogue_number` | `id PK`, `work_cid FK`, `scheme`, `number`, `qualifier?`, `sort_order`, `source_id?` | Index `(scheme, normalized_number)` and work CID. Do not make scheme+number globally unique. |
| `work_instrument` | `(work_cid FK,instrument_code,role,sort_order)` | Composite PK; normalized vocabulary. |
| `collection` | `cid PK/FK`, `composer_cid? FK`, `title`, `description?`, `collection_type` | Composer index. |
| `collection_member` | `(collection_cid FK,work_cid FK)`, `position`, `membership_note?` | PK pair; unique `(collection_cid,position)` where one ordered item per slot; preserve source order. |
| `movement` | `cid PK/FK`, `work_cid FK`, `primary_title`, `position`, `movement_number?`, `duration?` | Unique `(work_cid,position)`; work index. Movement metadata can expand via normal columns/tables when evidenced. |
| `movement_title` | `movement_cid FK`, `language`, `title`, `title_type`, `sort_order` | Alternative titles without changing CID. |
| `editorial_text` | `id PK`, `entity_cid FK`, `field` (biography/description/context/characteristics/editorial_note), `language`, `text`, `editorial_status`, `sort_order` | Index `(entity_cid,field,language)`. Store each authored section separately; no mega-blob. |
| `source` | `source_id PK`, `publisher`, `title`, `url`, `accessed_at?`, `bibliographic_citation?` | Citation and stable URL fields. |
| `entity_source` | `(entity_cid FK,source_id FK,field,relationship,position)` | PK includes entity/source/field/relationship; supports bibliography and field-level evidence. |
| `rights` | `rights_id PK`, `license`, `license_url`, `attribution`, `adaptation_note?` | Reuse current rights semantics. |
| `editorial_assertion` | `assertion_id PK`, `entity_cid FK`, `field`, `value`, `source_id FK`, `rights_id? FK`, `verification_status`, `selected`, `review_note?` | Index `(entity_cid,field)`; assertions are atomic, typed by field contract. Suitable for sourced biographical facts and contested metadata. |
| `external_identity` | `(provider,entity_kind,external_id) PK`, `entity_cid FK`, `evidence`, `verification_status`, `source_id? FK` | Unique external identity per provider/kind; provider lookup index. External ID never becomes PK of canonical entity. |
| `legacy_identity` | `(namespace,entity_kind,legacy_id) PK`, `entity_cid? FK`, `resolution_status`, `evidence`, `source_id? FK`, `retained_payload?` | Index CID. `resolved`, `unresolved`, `ambiguous`, `retired`; unresolved rows preserve original bytes/text and never guess. Exactly one resolved target. |
| `catalogue_meta` | `key PK`, `value` | `catalogue_version`, `schema_version`, `content_hash`, build provenance. |

`period`, `genre`, `form`, and instrument can start as controlled text/code columns backed by code lists and validation rather than separate administration tables. Use SQLite foreign keys in catalogue DB; personal DB remains independent. Search index is derived, never source of truth.

### Editorial and attribution rules

Editorial prose (`editorial_text`) is sectioned and language-tagged. Facts use `editorial_assertion` for atomic value, source, status, and selection. Bibliography and sources are reusable normalized records. Rights and attribution apply to sourced content/media. Bach/Chopin current editorial fields and sources must be inventoried and mapped before transformation; never flatten or drop provenance. “Verified” is an editorial state with evidence, not a claim that the source is infallible.

## 3. Gould CID specification

### Recommendation

Use lowercase ASCII `gould:<kind>:<uuid>` with kind from `composer|work|collection|movement` and canonical UUID text in lowercase hyphenated form (example shape `gould:work:xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx`). Use UUIDv4 generated by platform standard libraries during a one-time migration and **persist the result in the reviewed mapping manifest/database**. Random v4 is preferable to UUIDv5 based on titles, slugs, MBIDs, or mutable metadata: it does not expose identity provenance or couple identity to another provider. UUIDv7 is not needed and may reduce older platform/tool compatibility. A local monotonic integer is not portable across independent installers and leaks insertion order.

### Normative rules

1. A CID is created once for a verified retained entity and written in the migration ledger before catalogue publishing. Generation must be collision-checked across **all** entity kinds. The CID is never regenerated on rebuild, renamed when text changes, or recycled after retirement.
2. Validate exact grammar, known kind, canonical lowercase UUID, UUID version/variant accepted by implementation (v4), and match to `catalogue_entity.kind`. Reject malformed values at import/backup boundaries; preserve unknown historical strings as legacy values rather than coercing.
3. Catalogue CID is the only identity used for new catalogue routes, search rows, new personal links, and newly exported canonical references. External IDs (including MusicBrainz MBID and OpenOpus numbers) are aliases with provider namespace and entity kind.
4. Resolution takes `(namespace,entity_kind,legacy_id)` or parses a syntactically valid CID. Return resolved CID, unresolved, or ambiguous; never silently pick from title/name similarity. Exact verified mapping only. Multiple old IDs may alias one CID only with evidence that they refer to that exact entity. A legacy ID cannot map to multiple live CIDs.
5. Unresolved old identifiers stay in `legacy_identity` with original value and provenance. UI may render stored personal snapshot and label fallback; no catalogue record is required.
6. Alias merges/redirects require review evidence and an append-only audit record. Never delete or repurpose the source identity.
7. Mapping export is deterministic and checked into source-controlled migration inputs; generated UUIDs are **not** regenerated from content during each build. Android/iOS consume the same mapping and data release.

Alternatives rejected: raw MBID (provider-owned and fails for curated-only entities); slugs (mutable/collision-prone); numeric autoincrement (cross-platform insertion-order mismatch); title-derived UUID (normalization collisions and mutable inputs); random UUID with no ledger (cannot reproduce platform datasets). UUIDv4 plus persisted reviewed mapping is stable and offline.

## 4. Bach and Chopin migration

### Verified counts and preservation

- **VERIFIED:** Bach JSON audit: 200 works, 400 movements, 2 collections (`BACH-CATALOGUE-AUDIT.md/.json`). Chopin JSON audit: 124 works, 202 movements, 4 collections (`CHOPIN-CATALOGUE-AUDIT.md/.json`). Counts are current audited files, not estimates.
- Every current slug/work ID, movement ID, collection ID, order, membership, catalogue number, confidence/dispute/editorial field, and citation/source relation must be enumerated from JSON before transformation. The current counts alone do not prove all current fields have a destination.
- Preserve existing MusicBrainz aliases only when the relevant existing high-confidence audit/mapping establishes the exact corresponding composition. A MusicBrainz ID is optional for migration success. Do not auto-match title strings, composer labels, BWV/Op numbers alone, artwork file names, or fuzzy metadata.

### Mapping manifest

Implementation must generate and review one checked-in mapping manifest with columns:

| Entity type | Old identifier | New CID | Mapping status |
|---|---|---|---|
| work | each Bach/Chopin slug | UUIDv4-backed work CID | pending until audited mapping is signed off |
| movement | each existing movement ID | UUIDv4-backed movement CID | pending; parent-work relationship verified |
| collection | each existing collection ID | UUIDv4-backed collection CID | pending; membership/order verified |

No concrete UUID belongs in this Phase 1 report. During implementation, one generated CID per row is persisted once and cross-checked; “pending” changes to `verified` only after exact source-to-target content and references are validated. Include composer slug/current MBID and Room IDs in the same resolver ledger, although the table above focuses on curated entity IDs.

Migration is additive and transactional at package generation: load all curated records, allocate/persist CIDs, create aliases, map parent/membership edges in original order, validate counts and content hashes, then emit the new SQLite and cross-platform fixture. Do not rewrite original JSON until comparison artifacts prove a lossless conversion; these files can be retained as source inputs or retired only after checked-in provenance/fixtures are updated in Phase 2.

## 5. Personal repertoire and practice compatibility

Catalogue and personal data remain separate. Existing personal schemas keep their current tables and snapshot columns. Resolution is a read-time service at all catalogue display/lookup boundaries:

`stored string -> recognize CID -> exact legacy_identity lookup -> no match (keep snapshot fallback)`.

Existing ID strings in `pieces.catalogWorkId`, session/session-part/session-piece links, composer favorites, saved recordings, `movement_progress`, movement session links, and personal catalogue anchors remain byte-for-byte unchanged on upgrade. Newly added canonical repertoire records store work CID; movement progress stores movement CID only after an exact alias exists. Sessions retain raw legacy ID plus historical title/composer/composerId/era snapshots. No catalogue cleanup cascades into `opus.db`, JSON library, activity data, widget state, or recording references.

Catalogue metadata must never overwrite per-piece status, notes, priority, target date, favorite state, difficulty, custom display title, or other user fields. Existing availability/favorite and duplicate detection should compare resolved CID when possible but preserve unresolved values. Missing or retired target shows snapshot title/composer, offers no fabricated profile, and retains practice/navigation by personal record.

Do not introduce a personal DB schema migration for a string-to-string identity change. Add `OpusDatabase` migration only if Phase 2 proves a necessary field or constraint change, with all historical exported schema fixtures and migration checks. Same for iOS library payload: keep payload v1 decode support and add fields only additively. Do not use archive restore to replace existing values silently; conflict/recovery semantics already in Android backup and iOS atomic library writes must be preserved.

### Dependency inventory to resolve in Phase 2

Audit all exact ID readers/writers in `OpusDatabase.kt`, `PersonalData.kt`, `PracticeData.kt`, `Movements.kt`, `ExperienceData.kt`, `PersonalCatalogueBridge.kt`, `CatalogRepository.kt`, `PracticeRepository.kt`, `AchievementStore.kt`, profile/favorites, `Continue Practice`, widgets, `BackupRepository.kt`, and media/recording link code. Check session composer/era snapshots for achievement and statistics calculations. For each caller, preserve current snapshot behavior and feed canonical IDs only to catalogue lookup.

## 6. Backup and restore design

Maintain backup format versioning independent from catalogue schema and Room schema. Android imports every currently supported historic format through `HistoricalBackup`/`BackupRepository`, preserves incoming raw IDs, and resolves only at display/reference use. New export may carry CIDs as strings in existing reference fields; envelope format increments only for actual structural changes. New export also includes optional identity-map/catalogue contract version metadata (non-authoritative hint); backup must remain restorable without the same catalogue release. Do not include an assumption that all backed-up CIDs still resolve.

iOS `gould-ios-backup` v1 remains importable. Add a versioned migration only when its JSON shape changes; do not conflate with Android version 10 or Room 16. Use the same ID interpretation rules and retain unknown IDs. For both platforms: resolve exact old slug/MBID/OpenOpus/Room aliases; keep unresolved references and all personal snapshots; preserve movement links and session history; round trip to same semantics and strings when no verified alias exists. Never silently rewrite imported identifiers.

Required compatibility proof: check every currently documented supported Android historical fixture (user requirement calls for versions 1–10; verify actual accepted parser support), iOS fixture/export, current export/import, missing entity, ambiguous ID, mapped ID, movement record, and recovery conflict. Store assertion on no data loss across favorites, personal fields, sessions, recording links, statistics and achievements. Old backup schema numbers are not a command to set Room `user_version`.

## 7. Search, discovery, UI

Search operates on retained entities and derived normalized documents containing primary/alternate titles, composer names, catalogue numbers, collection titles, movement titles, genre/form/instrument and sourced useful metadata. Search returns CID plus type/rank/matched field. SQLite FTS4 can be retained for Android initially because schema 2 already includes it; share the tokenization contract and validate accent folding/cross-platform parity. iOS may implement SQLite FTS4 if SQLite build supports it, or use indexed normalized prefix/token tables; it must not use a divergent result contract. Do not make iOS `LIKE` behavior the shared specification.

Generate FTS and token rows from normalized content in a deterministic build transaction, then verify FTS external-content synchronization and integrity. Search filtering by composer, period, genre/form, work type, and collection is constrained to present metadata and deterministic curated ordering (explicit editorial sort, then stable fallback). Unsupported/unreviewed filter values are not invented.

Discover becomes the local curated catalogue surface. Composer/search results always resolve to CID. Composer profiles expose available sourced fields; work profiles show catalogue numbers, alternative names, instrumentation, period/date, editorial prose, sources and movement/collection links; collection and movement screens preserve ordering. Personal repertoire, favorites, Studio, Activity, widgets, and Continue Practice stay personal-first and use snapshot fallback. Settings keeps catalogue version/offline state if helpful; do not offer remote catalogue ingestion as required. Existing online provider discovery can be retained as separate opt-in external search only if owner confirms the feature remains in scope; results are external candidates, not canonical catalogue rows or new CID allocations.

## 8. Distribution and installation

Use a checked-in/bundled SQLite file plus compact manifest. Keep schema version (reader structure), content/catalogue version (editorial dataset release), and bundle format version separate. Manifest includes bundle ID, content revision, schema compatibility bounds, bytes, SHA-256, source/build provenance, attribution/license summary, and deterministic entity counts. Versioned resource is offline and no remote update service is introduced.

Retain `LocalCatalogueStore`’s lock/atomic publish, staged validation, backup/rollback, and old-generation cleanup principles after adapting the schema. Retain `CatalogueBundleInstaller`/`BundleStore` only if they still serve necessary downloadable media or independently consented external bundles; remove generic whole-catalogue download/update/scheduler plumbing if no supported runtime bundle exists. For APK-bundled catalogue install, validate hash, SQLite integrity, schema, foreign keys, CID grammar/uniqueness, required all-100 composer set, curated exact counts, mapping uniqueness, source/license completeness, relationships/order, and search parity before atomic replacement. Keep previous valid generation until new is queryable; on failure leave prior active and report reason. Retain one known-good prior catalogue generation for rollback until successful launch validation.

No silent DB recreation or destructive migration. Build output is immutable; installed catalogue is disposable/rebuildable from signed-by-repository assets. Add a data manifest hash/pin update as part of reviewed Phase 2 source change. Cross-platform build consumes identical logical content and mapping and verifies canonical sorted export hashes.

## 9. Removal and dependency conclusions

The 81,974-work imported catalogue is removable only after the new retained dataset and alias map are proven. Its current database also contains all 100 artists, composer metadata and external IDs; therefore delete neither whole DB nor all associated tables before extracting/reviewing retained composer records, sources, verified external IDs, artwork references, and aliases. `external_identities` is valuable as an input to mapping, not by itself proof of a work match.

Detailed component-level RETAIN/REPLACE/REMOVE/MIGRATE/INVESTIGATE inventory is in [catalogue-2.0-migration-matrix.md](catalogue-2.0-migration-matrix.md). Removal proof must include Android and iOS resources, tests, scripts, docs, artwork and legal notices, in addition to production callers. Runtime provider code for media/artwork or explicitly consented external discovery is not automatically equivalent to the retired imported work database.

## 10. Android and iOS implementation scope

### Android expected changes

- `app/src/main/java/com/opus/piano/data/catalogue/CatalogueModels.kt`, `CatalogueDatabase.kt`, `CatalogueRepository.kt`, `LocalCatalogueStore.kt`, `CatalogueIngestion.kt`, `CatalogueSearch.kt`, `CatalogueValidation.kt`, `CatalogueStorage.kt`, `ComposerCatalogue.kt`, `CatalogueRepertoire.kt`, `CatalogueArtists.kt`, `CatalogueEdges.kt`, `LegacyCatalogueImport.kt`, `DiscoverRepository.kt`, `DiscoverSearch`/filter models and `OpusApplication.kt` wiring.
- Replace bundled `catalogue/musicbrainz-core-*/{catalogue.dbz,manifest.json}`, retain/update `classical-composers.json`, Bach/Chopin JSON, artwork/portrait manifests, and `scripts/` build/audit/pin fixtures. Keep existing schemas history; add schema 3 only if this separate catalogue DB needs it, with explicit asset migration/install path.
- UI: `DiscoverScreen.kt`, `DiscoverDetailScreen.kt`, `ComposerCatalogueScreens.kt`, `CatalogueWorkScreen.kt`, `CatalogueCollectionScreen.kt`, `CatalogViewModel.kt`, `RepertoireScreen.kt`, favorite screens, filters, `CompositionScreen.kt`, artwork/avatar resolution. Audit profile, studio, activity, widgets, continue-practice and achievement accessors for ID assumptions, but do not replace their personal storage.
- Remove provider/bundle code only after source-use and tests audit; `app/src/main/java/.../catalogue/providers/` and `data/offline/` also contain transports/rights/cache/installation code with possible independent consumers.
- Test ownership: catalogue JVM/instrumentation assets and fixtures, schema exports if changed, backup, personal data and feature UI tests. Preserve unrelated database backup/stage3b fixtures.

### iOS expected changes and minimum parity

- Make `CatalogueStore.swift` query the new shared contract and resolve aliases; extend models from composer/work-only to collection/movement/source/editorial metadata; add equivalent filters and structured profiles using existing SwiftUI screens/components.
- Repackage the exact shared catalogue dataset and CID mapping as one target resource; validate its hash and schema at load. Add one cross-platform canonical export/fixture comparison.
- `LibraryStore.swift`: keep JSON persistence and personal snapshots; switch new references to CIDs and resolve old IDs at read. Preserve v1 decoding; remove the UI/API routes that create custom works per confirmed scope without deleting already stored pieces. Add parity for target-date/priority/favorites only if current cross-platform contract actually includes them; current iOS `LibraryPiece` and Android `Piece` differ, so this is a product/data parity gap to inventory, not silently “fill” with defaults.
- `GouldBackup.swift`, `SettingsView.swift`, and activity backup merge/split must preserve CID/legacy strings, v1 imports, unknown refs, and session/movement history. Existing separate JSON library and activity stores remain separate unless owner separately requests consolidation.
- `CatalogueDetailViews.swift`, `CatalogueComponents.swift`, `LibraryView.swift`, `HomeView.swift`, `ProfileView.swift`, `ActivityView.swift`, and app dependency injection need collection/movement/search integration. iOS currently lacks proven equivalent of Android’s catalogue filters, movement progress/session view, and catalogue bundle installer; implement only capabilities required for functional parity with the confirmed contract.

## 11. Phase 2 migration sequence

1. Freeze read-only inventory into implementation fixtures: export counts, all entity IDs, JSON fields, all 100 composer facts, external IDs, references, asset hashes, personal backup fixture inventory, and Android/iOS content differences. Resolve UNKNOWNs without edits to user data.
2. Specify CID grammar and generate once into a reviewed deterministic mapping manifest; manually adjudicate ambiguous/absent mappings. Add duplicate/alias audit before any data conversion.
3. Implement schema/builder and pure conversion in temporary build output. Preserve original sources as inputs; compare all field-level data, relations/order, provenance, licenses and media maps.
4. Add exhaustive resolver and cross-platform shared fixtures. Prove personal code supports old strings and CIDs without personal schema migration. Add migration only if necessary and fixture-tested.
5. Build curated SQLite and FTS deterministically; run structural, content, integrity, search and hash validation before Android/iOS packaging.
6. Port Android repository/UI to CIDs and remove the bulk imported works/runtime catalogue ingestion path only once all dependencies are replaced. Keep opt-in external discovery separately scoped.
7. Port iOS data/query/UI and backup compatibility to same CID contract. Compare canonical logical export and search samples on both platforms.
8. Retire only enumerated obsolete assets/scripts/docs/tests after replacement evidence passes. Keep historical audit evidence and applicable backup fixtures.
9. Run verification matrix (FAST then INTEGRATION as appropriate), Android and iOS build/test where available, backup round trips, and manual UI/offline checks. Owner physical device checks remain owner-only.
10. Review acceptance criteria and risk register; preserve working tree/backup data and do not release without separate approval.

## 12. Required test specification

### Identity

- Grammar/kind/UUID validation; globally unique CID across kinds; generation/persisted-map stability across repeated build; old ID resolution for curated slugs, MBIDs, OpenOpus numeric IDs, old Room IDs, collection/movement IDs; unknown and ambiguous preservation; verified alias uniqueness; explicit test that title/composer/approximate metadata never merges entities.
- Cross-platform fixture proves identical CIDs, aliases, kinds, parents and relationships; collision and malformed backup tests.

### Content/search

- Exactly 100 composer identities; all Bach 200 works/400 movements/2 collections and Chopin 124/202/4, with field-level content/source/license checks, ordering, memberships, catalogue numbers and movement parent links. Verify additional verified composer data is retained.
- Search title, alternate title, composer, catalogue number and supported metadata; diacritic behavior, filters, stable ordering, paging/empty query; every result resolves to CID; online disabled/no network still fully works.
- FTS content sync insert/update/delete (where mutation exists), rebuild, index generation parity, query results and SQLite integrity/FK checks.

### Personal/practice/backup

- Migrate/read fixtures with statuses, notes, priorities/target dates where represented, favorites, personal title/composer snapshots, recording links, movement progress and session links; test no catalogue metadata overwrites user data.
- Missing catalogue entry preserves personal record and history; achievements, stats, Continue Practice, widgets and activity totals remain semantically identical before/after.
- Android every actually supported historical backup v1–v10 plus legacy fixtures; iOS supported v1; export/import round trip; resolved/unresolved IDs; missing/retired entities; malformed and conflict recovery; no loss and no silent ID rewrite.

### Install/platform

- New catalogue schema compatibility, hash mismatch, malformed manifest, wrong counts, corrupt SQLite, foreign-key violation, FTS mismatch, disk-full/staging interruption, atomic failure preserving previous generation, rollback, cold-start/offline behavior.
- Android build/unit/instrumentation as required; iOS build/tests when available; cross-platform canonical export/content hash and CID resolver suite. Manual: Discover/search, composer/work/collection/movement, repertoire/favorites, settings offline, session/continue/widget/activity flows with catalogue unavailable.

## 13. Risk register

| Risk | Severity / probability | Affected data/features | Mitigation | Validation |
|---|---|---|---|---|
| Incorrect legacy-to-CID mapping | Critical / Medium | Repertoire, favorites, progress, backups | Exact evidence-based mapping; unresolved by default; review manifest | Per-map evidence review, no fuzzy-merge tests, fixtures |
| Personal/practice history changes during ID cutover | Critical / Low–Medium | `opus.db`, sessions, achievements, widgets | Keep string values/snapshots and no personal FK; resolver at boundary | Before/after semantic snapshots and backup round trips |
| Bach/Chopin field/source/order loss | High / Medium | Curated editorial catalogue | Field-by-field mapping and source/rights completeness gates | Counts plus stable logical export and manual source review |
| iOS/Android contract drift | High / Medium | Search, identity, profiles, backup | Same content build input/mapping, shared fixtures | Cross-platform canonical export and parity tests |
| Removed generic works are used as artwork/provenance anchors | High / Medium | Artwork, citations, composer profile | Inventory references and preserve selected MB aliases/source rows before bulk removal | Asset/reference checks, rights audit, artwork tests |
| Backup versions mislabeled or unsupported | High / Medium | Restore and user data | Separate envelope/journal/Room/catalogue versioning; inspect historical support | Import every supported fixture and round trip |
| Search behavior regression or stale FTS | Medium / Medium | Discover and filters | Deterministic generated index; platform contract | mutation/index rebuild and fixed query corpus |
| Bundle install failure removes usable catalogue | High / Low | Offline use | Stage, validate, atomic swap, keep prior generation | Fault injection, disk-full and rollback tests |
| Unclear rights for retained text/media | High / Low–Medium | Editorial content/artwork | Preserve attribution/license per source; do not assume CC0 transfers to curated text | Rights manifest and legal-notice audit |
| Catalogue asset size/startup cost | Medium / Unknown | APK/iOS size and loading | Measure curated schema, indexes, startup after real dataset generated | Build-size and query benchmarks on supported devices |

## 14. Acceptance criteria

Phase 2 may be declared complete only when all are true:

1. Every retained catalogue entity has exactly one valid, stable Gould CID, with a collision-checked persisted map and unique typed aliases; unresolved legacy identities are retained and no title-only merge exists.
2. All 100 composer identities and verified useful profile data are present. Bach and Chopin meet exact audited counts, all current curated content/source/rights/relationships/order/catalogue numbers survive logical comparison.
3. New catalogue is normalized, versioned, offline, hashed, validated, and atomically installable. FTS and filters return canonical CIDs; no required dependency on MusicBrainz or online service exists.
4. Every personal field, favorite, snapshot, recording, practice session/part/link, movement progress, statistics, achievement, Continue Practice and widget behavior survives old-ID lookup and missing catalogue fallback.
5. Every currently supported Android backup and iOS backup fixture imports; new export/import round-trips; unknown IDs remain intact; no silent rewrite or data loss occurs.
6. Android and iOS use identical content and canonical IDs and meet agreed feature parity for search, composer/work/collection/movement profiles, personal links and backups.
7. Removed MusicBrainz tables/assets/importers/search/UI dependencies have a passing caller/reference inventory and all needed composer/external/source/artwork facts have retained replacements.
8. Integrity, migration, backup, cross-platform, platform build/test and manual offline acceptance pass. Instrumentation not executed is reported as not executed, not passed.
9. Working tree contains no unintended user-data changes. Owner reviews and approves the design and separate visual/accessibility sign-off before publication.

## Audit limits and status

This phase did not run builds/tests or extract/import the compressed database. Counts and schema were verified from current audit JSON, checked-in Room schema exports, curated audit reports, source, and manifests. The prior comprehensive audit mentioned by the request is not available as a separate in-thread artifact in this task context; repository audit files were used as the available baseline and checked against current code. **Phase 2 can begin after owner review**, but migration implementation must first close the explicit UNKNOWNs (backup parser coverage, iOS resource ownership/content parity, exact personal ID writer inventory, and shipped FTS triggers).

created by stokonn with love <3
