# Gould Catalogue 2.0 — Phase 2 implementation report

**Status (2026-12-24): Android integrated into production repositories and screens (commit `e317cf2`); iOS integrated the v3 package and Swift reads (commit `31ecbea`) but was not built here (no macOS/Xcode toolchain).** The earlier partial checkpoint and the 2026-12-22 status are retained below as history. The old `musicbrainz-core-20261205` bundle and ingestion paths were removed in the integration; `gould-catalogue-v3` is the bundled canonical catalogue for 0.19.0. Android verification on 2026-12-24 passed the full RELEASE gate and packaged `assets/catalogue/gould-catalogue-v3/catalogue.db`; emulator execution and the Swift/Xcode build were not executed on this host.

## Implemented

- Added `scripts/build_gould_catalogue_v3.py`, a deterministic builder using a checked-in identity manifest. Registered CIDs are persisted UUIDv4 values and are never generated during ordinary builds.
- Added `app/src/main/assets/catalogue/gould-catalogue-v3/identity-manifest.json`, its lock, generated normalized SQLite database, metadata, asset manifests and package manifest.
- The generated database contains 100 composers, 324 curated works, 602 movements and 6 collections. It includes typed legacy/external identity tables, editorial/source/rights structures, ordered relationships and derived FTS4.
- Added `scripts/check_gould_catalogue_v3.py` and `scripts/test_gould_catalogue_v3.py`. The checker verifies database integrity, foreign keys, entity counts, CIDs and alias invariants.
- Added an Android read-only catalogue store prototype at `app/src/main/java/com/opus/piano/data/catalogue/GouldCatalogueStore.kt` with hash validation, staged install, rollback, exact alias lookup and search/profile query surfaces. It is not wired into the application repositories or UI.
- Began adapting `iosApp/iosApp/CatalogueStore.swift` to the normalized schema and added exact typed legacy resolution. It is not integrated with the Xcode resource copy phase or the complete SwiftUI feature set.

## Validation run

- `python3 scripts/check_gould_catalogue_v3.py` — passed; 100 composers, 324 works, 602 movements, 6 collections and 2,024 aliases.
- `python3 -m unittest scripts.test_gould_catalogue_v3` — passed (5 tests).
- Android compile was attempted with `./gradlew :app:compileDebugKotlin --no-daemon --max-workers=1 --no-parallel`; it could not start because the configured Gradle wrapper cache under `/home/stokonn/.gradle` is read-only and the required distribution lock could not be created.
- Xcode/iOS build was not available in this environment (`xcodebuild` is absent).

## Data safety and discovered discrepancy

No personal Room schema or data was migrated, deleted or rewritten. `opus.db` remains untouched. `saved_recordings.workKey` is an application-local namespaced key (`piece:<id>` or `catalog:<id>`), not a bare catalogue ID; it must not be bulk-replaced during catalogue migration. This corrects the Phase 1 description and preserves recording ownership semantics.

The old MusicBrainz catalogue asset, ingestion paths, backup compatibility code and old iOS resource phase remain in place because replacement consumers have not passed platform validation. No irreversible corpus removal was performed.

## Remaining blockers and work

1. Integrate Android repositories, Discover/search, profiles, repertoire/favorites, artwork and widgets with the CID store; prove personal references continue to resolve.
2. Replace iOS database/resource packaging and complete composer/work/collection/movement, search, library and backup compatibility.
3. Run Android compile/test tiers and iOS build/tests in environments with the required toolchains.
4. Exercise every supported Android backup fixture and iOS v1 round trip, and verify statistics, movement history, recordings and snapshots.
5. Validate FTS behavior on Android/iOS SQLite builds, deterministic packaging, installation rollback and cross-platform search/content parity.
6. Only after these pass, remove obsolete MusicBrainz canonical corpus paths while retaining separately used provider/media functionality and historical backup readers.

## Git and release actions

No commit, push, merge, tag, release, version change, signing change or destructive Git operation was performed. The app remains at the existing version configuration.

## Continuation checklist (2026-12-21)

- [x] Inspect current Git state, diff, v3 package, builder, audit and migration matrix. Existing uncommitted identity foundation and prior report were preserved.
- [x] Re-run v3 content/identity validation and Python tests before changes.
- [x] Correct the Android asset-copy implementation to use an explicit output stream copy.
- [x] Integrate Android production repository, UI, personal links and artwork consumers.
- [x] Integrate iOS consumers and point the Xcode resource phase at the v3 package.
- [ ] Verify runtime FTS/search on both platforms and backup/personal-data regression paths (JVM contract tests pass; device/emulator execution not performed).
- [x] Run Android builds and applicable host tests.
- [ ] Run iOS builds and tests (no `xcodebuild`/Swift toolchain in this environment).
- [x] Retire the old MusicBrainz core catalogue asset and production ingestion/repository paths after replacement integration.

## Continuation verification

- Re-ran `scripts/check_gould_catalogue_v3.py` and `python3 -m unittest scripts.test_gould_catalogue_v3`: passed before the continuation edit. The edit only changes Android asset stream copying; the Android compile was retried with `GRADLE_USER_HOME=/tmp/gould-gradle-home`, but the wrapper distribution download failed with `java.net.SocketException: Operation not permitted` because network access is blocked.
- `xcodebuild` remains unavailable. No iOS runtime or device verification was performed.
- The full Git diff and changed-file summary remain uncommitted; no reset, clean, checkout, commit, push, merge, tag or release occurred.

## Final implementation checkpoint (2026-12-22)

### Android runtime integration

- `GouldCatalogueStore` is the production read-only runtime store. It stages the bundled v3 package, verifies SHA-256, schema, integrity, foreign keys, exact entity counts, CID grammar, verified aliases and FTS, publishes atomically with a previous-generation rollback copy, and serves the full immutable snapshot.
- `DiscoverRepository` is fully v3-backed (landing, library, filters, paging, search, suggestions, detail). Search uses SQLite FTS4 with accent folding, quoted prefix tokens joined by implicit AND, and composer→work expansion; `SearchFilter` validates the 57 curated work forms.
- `ComposerCatalogues` builds curated UI models from the v3 snapshot. Work/collection/detail screens, home, widget snapshot and widgets accept CIDs or exact legacy IDs at the boundary.
- `MovementRepository`, `CatalogueRepertoire`, `CatalogRepository` readers, profile favorite lookup and saved-recording boundaries resolve legacy identifiers through v3 aliases while writing CIDs for new rows. Unknown IDs remain unchanged. `opus.db` schema and `saved_recordings.workKey` are untouched.
- `BundledPortraits` and `BundledCompositionArtwork` read the CID-keyed v3 manifests with legacy alias fallback; artwork files and attribution remain bundled.
- Retired: `musicbrainz-core-20261205` asset, `CatalogueDatabase`, `LocalCatalogueStore`, old `CatalogueRepository`, `CatalogueIngestion`, `CatalogueEdges`, `CatalogueObservationCache`, `CatalogueCandidates` repository helpers, `LegacyCatalogueImport`, `DiscoverPaging`, `CataloguePeriods` and `CatalogueBundleInstaller`. Provider/media/backup infrastructure and historical backup fixtures remain.

### iOS runtime integration

- `CatalogueStore.swift` now reads the v3 schema with CID models for composers (names, facts, biography, editorial fields), works (titles, numbers, form/genre/key/publication, instrumentation, external MBID), movements, collections with ordered entries and verified legacy aliases. The database digest/counts are validated against `manifest.json` before opening; reads stay on the background queue.
- Search uses the same FTS4 accent-folded multi-token query shape, covers composers/alternate names, works, catalogue numbers, collections and movements, and expands composer hits to works.
- `CatalogueAssets` reads v3 portrait/artwork manifests keyed by CID with legacy alias fallback and resolves the bundled asset paths. `LibraryStore` writes CIDs for new pieces/favorites and resolves legacy IDs through v3 aliases at view boundaries; unknown IDs are preserved, and `gould-ios-backup` v1 remains unchanged.
- SwiftUI adds collection detail navigation, movement lists on work detail, composer biography/essentials/collections, alias-aware favorites/repertoire checks, and localized EN/CZ labels.
- Xcode `Copy Gould Catalogue v3` build phase replaces `Decompress Catalogue` and copies the v3 database and manifests into the app bundle under `gould-catalogue-v3/`.

### Verification actually performed

- `bash scripts/check_static.sh` — PASS (all host Python checks, 105 unit tests, `check_gould_catalogue_v3.py` PASS: 100 composers, 324 works, 602 movements, 6 collections, 2,024 aliases, SHA-256 `65f21991e7595c42a3d3122aea8f3baaab7a14e9f05a54def3f5d24c674519d3`).
- `./gradlew :app:testDebugUnitTest` — PASS (497 tests), including the new `GouldCatalogueV3ContractTest` and updated artwork contract test.
- `./gradlew :app:compileDebugAndroidTestKotlin` — PASS; new `GouldCatalogueStoreTest` compiles. Instrumentation tests were not executed (no emulator, owner physical device only).
- `./gradlew :app:compileDebugKotlin`, `:activity-domain:jvmTest`, `:app:assembleDebug` — PASS. Debug APK contains `assets/catalogue/gould-catalogue-v3/` and no old `musicbrainz-core` catalogue asset.
- iOS: no `xcodebuild`, `swiftc` or macOS runtime exists here, so iOS build, Swift review and tests were **not executed**. The new iOS code and Xcode project edit are unverified at compile/runtime level.

### Remaining blockers

1. Build and run the iOS target and `LibraryStoreTests` on macOS/Xcode; verify v3 manifest validation, FTS search, alias resolution, artwork paths and collection/movement UI.
2. Execute Android instrumentation tests (including `GouldCatalogueStoreTest`, personal-data and backup fixture suites) on an identified emulator or owner device; none were executed here.
3. Owner visual/accessibility review of the migrated catalogue screens remains required before publication.

No commit, push, merge, tag, release, version, signing or application-ID change was made. All changes remain uncommitted.
