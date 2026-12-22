# Gould Catalogue 2.0 — Phase 1 Migration Matrix

**Baseline:** `main` at `34ecb59c7d55247052d2e1765f91b5c32e64f0dc`, audited 2026-12-21.
**Labels:** VERIFIED / INFERRED / UNKNOWN describe repository evidence. Status is the requested implementation disposition, not a change already performed. See [final audit](catalogue-2.0-phase-1-final-audit.md) for target schema and migration rules.

## Catalogue components

| Current component / exact location | Evidence and dependency | Decision | Target / required action |
|---|---|---|---|
| `CatalogueDatabase` schema 2; `CatalogueModels.kt`, `CatalogueDatabase.kt`; exported `app/schemas/...CatalogueDatabase/2.json` | **VERIFIED** normalized Room entities, relationships, provenance, rights, aliases, FTS | REPLACE | New normalized curated schema with CID PKs and structured editorial tables. Keep logical strengths (typed entities, source/rights, atomic assertions) and SQLite install/validation concepts; do not reuse MBID-as-PK contract. |
| `entities.id`, internal `entityKey` | **VERIFIED** ID documented as public MBID; integer key internal | REPLACE | `catalogue_entity.cid` canonical; ordinary SQLite row PK may remain internal only if CIDs remain unique public keys and never leak internal values. |
| `works`, `artists`, `collections`, generic entity subtype tables | **VERIFIED** schema includes works/artists/collections plus arrangements/albums/releases/recordings | REPLACE | Composer/work/collection/movement normalized subtype tables. Remove release/recording/album catalogue scope unless separately evidenced UI/product dependency remains. |
| `relationships` | **VERIFIED** generic ordered relationship edge | REPLACE | Explicit FK tables for composer→work, collection membership, work→movement, plus retained needed editorial relations; simpler and typed. |
| `external_identities`, `identity_revisions`, `redirect_revisions` | **VERIFIED** provider aliases, revision history and redirects exist | MIGRATE | Carry verified MBIDs/OpenOpus IDs as typed aliases, add old Room/slugs. Keep evidence/review state and audit; no provider-owned canonical IDs. |
| `aliases`, `search`, `search_fts`, `tokens` | **VERIFIED** alias rows, normalized search docs, FTS4 and tokens | REPLACE | Derived canonical CID search index spanning retained metadata. FTS4 is reusable candidate, but regenerate and prove trigger/index parity. |
| FTS Room trigger DDL in schema JSON | **VERIFIED** four content sync triggers exported | RETAIN | Preserve equivalent trigger or deterministic immutable build index. **UNKNOWN** current asset trigger presence/synchronization; verify packaged DB, not just export. |
| `sources`, `rights`, `assertions`, `documents`, `media` | **VERIFIED** structured source/license/assertion/document/media tables | MIGRATE | Preserve useful citations, editorial source chain, attribution/license, composition artwork and portraits. Map source/media owner IDs to CIDs; remove only unused provider payloads. |
| `catalogue_state` | **VERIFIED** repository/install state persisted in catalogue DB | REPLACE | Keep minimal schema/content version and integrity metadata; remove candidate cache/state tied only to ingestion. |
| `app/src/main/assets/catalogue/musicbrainz-core-20261205/catalogue.dbz` | **VERIFIED** compressed 81,974-work core snapshot; sole asset is a complete DB bundle | REMOVE | Only after retained composers/references/artwork mapping and new package pass. Do not delete the whole catalogue content before extraction and proof. |
| `.../manifest.json`, `scripts/curated-catalogue-pin.json` | **VERIFIED** schemaVersion 2, hash, counts, MusicBrainz attribution/pin | REPLACE | New content/schema manifest and hash pin; preserve build provenance, license/attribution, compatibility and atomic validation fields. |
| `app/src/main/assets/catalogue/classical-composers.json` | **VERIFIED** composer period input/lookup used by Android/iOS | MIGRATE | Integrate verified identities/period data into shared composer content or keep as a generated code-list only if it avoids duplicate source of truth. |
| `app/src/main/assets/catalogue/artwork/*`, `portraits/*`, manifests | **VERIFIED** hash/licensing and ID keyed; UI resolves via repositories/loaders | MIGRATE | Preserve files and rights; rekey manifest entries to CIDs only for verified entity map. Keep neutral fallback for unresolved/retired IDs. |
| `ComposerCatalogue.kt`, `CatalogueRepertoire.kt`, `CatalogueArtists.kt`, `CatalogueEdges.kt` | **VERIFIED** curated and generic data bridging/relationship access | REPLACE | Unified CID repository APIs; remove duplicated source access after all UI callers migrate. |
| `CatalogueRepository.kt`, `LocalCatalogueStore.kt`, `CatalogueStorage.kt` | **VERIFIED** Room data access, database generation install, storage accounting | REPLACE | Keep only necessary query, validation, atomic generation and size safeguards; implement new schema. |
| `CatalogueValidation.kt`, `CataloguePerformance.kt`, `CataloguePeriods.kt`, observation cache/paging | **VERIFIED** catalogue validation/perf/search supporting code | MIGRATE | Reuse principles and tests; remove provider-specific/paging complexity when curated local data does not need it. Preserve benchmarks for representative new dataset. |
| `CatalogueIngestion.kt`, candidate/review/observation cache (`CatalogueCandidates.kt`, `CatalogueObservationCache.kt`) | **VERIFIED** ingests provider records and review candidates into catalogue | REMOVE | Retire ingestion of online MusicBrainz/provider results to canonical DB. Preserve audit concepts in static build validation; no mutable review service unless explicitly requested. |
| `DiscoverRepository.kt`, `CatalogueIntake.kt`, candidate APIs | **VERIFIED** online provider results flow to local catalogue and interact with DB | REPLACE | Local-first curated repository. **INVESTIGATE** whether opt-in online external discovery remains product requirement; if retained, isolate results and never assign canonical CID/import them implicitly. |
| `providers/MusicBrainzAdapter.kt` | **VERIFIED** used by `DiscoverRepository` lookup/search and ingester | REMOVE | Remove only canonical-catalogue import/lookup callers. Retain only if separate user-authorized online search specifically remains. Preserve source/attribution records already migrated. |
| `providers/OpenOpusAdapter.kt` | **VERIFIED** provider adapter and `LegacyCatalogueImport` consumer | MIGRATE | Preserve OpenOpus IDs as aliases; remove adapter/network fetch if legacy import is one-time/unneeded. Never drop old personal references. |
| `LegacyCatalogueImport.kt`, `data/CatalogRepository.kt` | **VERIFIED** replays legacy Room catalogue/cache entries to new catalogue store | MIGRATE | Replace one-off importer with exact alias-map generation from old Room catalogue IDs. Remove runtime replay once compatibility window and migration tests prove it unnecessary. |
| `ProviderClient`, transport/cache, Commons/Wikipedia/Wikidata adapters | **VERIFIED** provider infrastructure exists; adapter uses vary | INVESTIGATE | Trace users by adapter and separately scoped media/profile/online features. Retire only unused pieces; do not equate all provider code with the 81,974-work DB. |
| `scripts/build_curated_bundle.py`, `package_musicbrainz_catalogue.py`, snapshot inputs | **VERIFIED** build and package generic MusicBrainz snapshot | REMOVE | Replace with curated CID catalogue builder. Preserve useful validation, deterministic packaging, checksum and source/licensing checks. |
| `audit_bach_catalogue.py`, `audit_chopin_catalogue.py`, superseded JSON | **VERIFIED** protect high-confidence dedup rules, artwork and uncertain works | MIGRATE | Convert to CID migration/source preservation tests and retain audit evidence. Remove obsolete generic duplicate-removal lists only after equivalent mapping/provenance checks exist. |
| `audit_canonical_catalogue.py`, `check_curated_catalogue.py`, `check_curated_composers.py`, `check_curated_apk.py` | **VERIFIED** validate current bundle/pin/100 composers | REPLACE | Add target CID, count, alias, license, relationship, shared-platform and install validation. Reuse useful existing gates. |
| `scripts/curated-composer-mbids.json` | **VERIFIED** reviewed composer MBIDs | MIGRATE | Retain verified composer MBIDs as external identities; do not use as composer CID. |

## Curated content and public UI

| Current component / exact location | Evidence and dependency | Decision | Target / required action |
|---|---|---|---|
| `assets/bach/bach-catalogue.json` | **VERIFIED** 200 works, 400 movements, 2 collections; sources and audits present | MIGRATE | Convert all rows, fields, links and ordering to CID tables; preserve original evidence and content. |
| `assets/chopin/chopin-catalogue.json` | **VERIFIED** 124 works, 202 movements, 4 collections; confidence/status metadata present | MIGRATE | Same lossless conversion; preserve confidence/disputed editorial states and all source fields. |
| `ComposerCatalogue`, `CatalogueWorkScreen.kt`, `CatalogueCollectionScreen.kt`, `ComposerCatalogueScreens.kt` | **VERIFIED** curated composer/work/collection UI | REPLACE | Read unified CID repository with normalized editorial fields and relationships. |
| `DiscoverScreen.kt`, `DiscoverDetailScreen.kt`, `CatalogViewModel.kt`, `DiscoverSearch.kt`, filters | **VERIFIED** current discovery/search and provider paths | REPLACE | Offline curated search/profile/filter. Remove generic provider totals/pagination/online ingestion dependencies. |
| `RepertoireScreen.kt`, favorite composer/work UI, personal bridges | **VERIFIED** link catalogue and personal pieces by current IDs | MIGRATE | Resolve old strings via aliases; new links use CIDs; keep user edits and snapshots independent. |
| `CompositionScreen.kt`, artwork loaders, composer portraits | **VERIFIED** use entity IDs for presentation and licensed assets | MIGRATE | CID asset lookup plus legacy alias fallback during transition; preserve attribution and visual fallback. |
| Studio, Activity, achievements, Continue Practice, widgets | **VERIFIED** practice consumes IDs/snapshots through personal DB/services | RETAIN | Preserve personal behavior; update catalogue lookup boundary only. Test missing catalogue fallback and snapshot rendering. |

## Personal data and practice storage

| Current component / exact location | Evidence and dependency | Decision | Target / required action |
|---|---|---|---|
| `OpusDatabase` `opus.db` schema 16 | **VERIFIED** personal Room schema; separate catalogue DB | RETAIN | Keep separate. No rebuild or table deletion. New references accept CIDs in existing TEXT fields. |
| `pieces.catalogWorkId` (`OpusDatabase.kt`) | **VERIFIED** unique optional string link | MIGRATE | Retain old value; resolve exact alias. New inserts use CID. Preserve local piece fields. |
| `sessions.catalogWorkId`, `session_parts.catalogWorkId`, `session_piece_links.catalogWorkId` | **VERIFIED** historical stored work refs and snapshots | MIGRATE | Never rewrite snapshots/delete history. Resolve for UI only. |
| `movement_progress`, `movement_session_links` (`Movements.kt`) | **VERIFIED** separate personal status/time links and session FK | MIGRATE | Preserve all rows and relationship keys; alias old movement/work IDs. Keep historical timing/aggregation. |
| favorites, personal catalogue identities/anchors | **VERIFIED** referenced in profile bridge and personal storage | MIGRATE | Inventory each field/producer, preserve values, add resolver at boundaries. Composer old MBIDs map only when exact. |
| `saved_recordings.workKey` (`ExperienceData.kt`) | **VERIFIED** work-related index field | INVESTIGATE | Determine whether it is an application-local key, work ID or snapshot reference before mapping. Never bulk replace by name. |
| statistics, achievement calculations and widgets | **VERIFIED** rely on session/piece/composer/era snapshots | RETAIN | No catalogue FK. Verify unchanged results with before/after fixture comparisons. |
| personal DB migration version | **VERIFIED** schema 16; target CID fits existing text fields | RETAIN | No schema increment for boundary resolution alone. Add only for necessary persisted structure after proof and tests. |

## Backups

| Current component / exact location | Evidence and dependency | Decision | Target / required action |
|---|---|---|---|
| Android `BackupRepository.kt`, `HistoricalBackup.kt`, `BackupJson.kt` | **VERIFIED** structured versions 5–10, legacy path; current exported v10 / journalSchema 15 | MIGRATE | Preserve supported import semantics; IDs remain strings; CIDs are additive values. Version envelope only on structural change. |
| `app/src/androidTest/assets/backups/*` format 1–3 and `stage3b/*` | **VERIFIED** checked-in historical restore fixtures | RETAIN | Keep; add migration assertions without rewriting original bytes. Establish exact complete support set first. |
| iOS `GouldBackup.swift` format `gould-ios-backup` v1 | **VERIFIED** separate library/activity archive | MIGRATE | Keep v1 read support and same legacy/CID semantics. Do not force Android envelope. |
| Android v1–v10 support claim | **UNKNOWN** v4 and historical coverage are not established by named fixtures | INVESTIGATE | Trace parser/history and document every accepted version; add all supported fixtures in Phase 2. |

## Offline distribution and bundle installation

| Current component / exact location | Evidence and dependency | Decision | Target / required action |
|---|---|---|---|
| `CatalogueBundleInstaller.kt` | **VERIFIED** checks manifest/type/schema/hash and installs APK bundled core | MIGRATE | Keep integrity checks and no duplicate copy where applicable; update accepted schema/content contract. |
| `LocalCatalogueStore.installGeneratedDatabase` and atomic generation swap | **VERIFIED** staged validation and atomic DB publish described in source/docs | RETAIN | Retain atomic safety, validation-before-publish and previous generation rollback; adapt schema/CID checks. |
| `BundleStore`, `BundleScheduler`, `BundleDownloadWorker`, `BundleTransferEngine`, `BundleJob*`, `OfflineBundle`, `BundleNetwork` | **VERIFIED** generic offline downloaded bundle infrastructure; may serve catalogue/media | INVESTIGATE | Trace live feature/job callers and user-visible download requirement. Remove scheduler/catalogue update path if unused; preserve media bundle installation if required. |
| remote catalogue updates | **VERIFIED** manifest/bundle mechanics exist; no confirmed target requirement | REMOVE | No new remote update service. If existing update path is fully catalogue-specific, remove after inventory; do not remove reusable license/transport safeguards from unrelated media. |

## iOS

| Current component / exact location | Evidence and dependency | Decision | Target / required action |
|---|---|---|---|
| `CatalogueStore.swift`, `CatalogueDatabase` | **VERIFIED** read-only SQLite model/query layer keyed by MBID; `LIKE` token search | REPLACE | Same canonical CID schema and resolution contract. Query collections, movement and editorial data. Keep platform-native storage API. |
| iOS bundled `catalogue.db` resource | **VERIFIED** runtime expects resource; **UNKNOWN** project generation/copy ownership | INVESTIGATE | Identify Xcode build phase/source and ensure same logical generated content as Android. |
| `LibraryStore.swift`, `gould-library.json` payload v1 | **VERIFIED** local JSON store, favorites and personal snapshots; custom creation routes exist | MIGRATE | Preserve all stored items and v1 decoding; CID for new links, alias resolution, remove custom creation affordance per confirmed scope without data deletion. |
| `GouldBackup.swift`, `SettingsView.swift`, activity/library split-merge | **VERIFIED** distinct iOS backup semantics | MIGRATE | Preserve historical v1 and legacy strings, adapt shared CID contract and round trips. |
| `CatalogueDetailViews.swift`, `CatalogueComponents.swift`, `LibraryView.swift`, `HomeView.swift` | **VERIFIED** catalogue and library UI consumes narrow store API | REPLACE | Add parity for local search/filter, composer/work/collection/movement; preserve platform-native UI structure. |
| iOS filters, movement tracking/session links, bundle validation | **INFERRED** no equivalent found in inspected implementation | INVESTIGATE | Confirm full current surface, then implement minimum functional parity for agreed shared contract. |

## Verification artifacts and docs

| Current component / exact location | Evidence and dependency | Decision | Target / required action |
|---|---|---|---|
| Catalogue tests under `app/src/test`, `app/src/androidTest`, `iosApp/iosAppTests` | **VERIFIED** existing provider/catalogue, search, backup, UI and persistence tests | REPLACE | Keep relevant tests, replace corpus assumptions, add CID, migration, full backup and cross-platform tests; do not delete fixtures before replacement passes. |
| `docs/catalogue/*`, `docs/wiki/Developer-Guide.md`, release/planning documentation | **VERIFIED** documents current MBID/schema-2/bundle contract and historical audits | MIGRATE | Update living architecture/Wiki only after implementation; preserve dated audit history and legal evidence. Remove obsolete operational build steps after replacement. |
| `scripts/check_*catalogue*`, `scripts/check_curated_apk.py` | **VERIFIED** static gates enforce current assets and counts | REPLACE | Gate new CID/content/pin and no-runtime-MusicBrainz catalogue dependencies. Keep unrelated historical audit evidence. |

## Data disposition summary

| Data | Disposition | Safety condition |
|---|---|---|
| 100 composer identities | RETAIN / MIGRATE | Build complete list from current input; preserved IDs become CID plus old composer MBID aliases. |
| 81,974 bundled MusicBrainz works | REMOVE from catalogue scope | First extract verified external identities/provenance/artwork dependencies and map curated retained works. Generic personal history stays untouched. |
| Bach 200 works, 400 movements, 2 collections | MIGRATE | Field-level lossless validation, CID map and ordered relationship checks. |
| Chopin 124 works, 202 movements, 4 collections | MIGRATE | Same, preserving uncertainty/dispute/editorial/source details. |
| Existing personal repertoire and practice | RETAIN | No catalogue FK/cascade or blind ID rewrite; alias-aware reads and snapshot fallback. |
| Existing backup formats | MIGRATE | Keep accepted old formats; preserve original ID strings and all personal data. |
| External MBIDs/OpenOpus IDs | MIGRATE | Exact typed aliases only; no provider identity used as Gould primary key. |
| Bundled portraits/artwork and rights | MIGRATE | Preserve assets and provenance; rekey only on verified identity mapping. |

created by stokonn with love <3
