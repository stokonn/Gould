# Gould 1.0 — Confirmed UI/UX Fixes

## Stage purpose

Apply the owner-confirmed Settings, Studio, Library/Catalog and Home layout fixes
in English and Czech while preserving local practice, repertoire and backup data.

## Scope and tasks

- [x] Settings: rename Theme; remove theme/font previews; shorten Data & Storage copy; improve Google-account spacing.
- [x] Retire the Community drafts editor and page; add a separate safe archive export path without deleting local files.
- [x] Studio: center title, add confirmed discard action, show and rename session, and move existing tools to square shortcuts.
- [x] Library/Catalog: remove manual repertoire creation and Lists tab; load 25 local composers on All; fix candidate period filtering and inspect duplicates.
- [x] Home: compact weekly overview and remove Recent Practices.
- [x] Localize new/changed user-facing text in English and Czech; remove retired page strings.
- [x] Keep an unnamed completed session's title empty so history uses the existing locale-specific Free Practice label.
- [x] Run full JVM suite, lint, debug APK build, instrumentation compilation, and relevant static checks.
- [ ] Review Studio and Home at multiple runtime widths; screenshots/device acceptance remain pending.

## Follow-up — Home and Library layout review

- [x] Keep weekday labels on one line in compact layouts; reduce day-column gaps.
- [x] Move Library Sort to the heading's top-right and show it only for My Repertoire.
- [x] Remove the Library Previous action and its navigation callback.
- [x] Keep Catalog category buttons fixed above the vertically scrolling catalogue content; use equal-width buttons instead of a horizontal scroller.
- [x] Update the existing responsive Library header fixture to assert the Sort action.
- [ ] Runtime-check Home and Library at narrow and wide widths; no usable emulator/KVM was available in this environment.
- [x] Source-review current search flow and record next-task findings in the implementation report; search behavior was not rewritten.

The follow-up source compiles, the focused JVM lifecycle test and FAST static checks pass, and both debug APK and instrumentation APK compile. Instrumentation remains compile-only; no emulator runtime or screenshot evidence is available.

## Final build checkpoint — 2026-11-27

- [x] `./scripts/verify-release.sh` passed after the localized-title correction in 187 seconds. An earlier run hit transient Gradle test-result bookkeeping; the isolated `:app:testDebugUnitTest` rerun passed, followed by full RELEASE passes in 488 and 187 seconds.
- [x] `:app:assembleRelease` passed using the repository's documented signing init script and the existing Gould debug key. `apksigner verify` passed with the expected certificate SHA-256 `53eface4978f03dd7f0d7f1eb97ab94eed97055fe04a2a0fab9a7f280141d59e`; ZIP integrity passed.
- [x] APK metadata verified: package `com.opus.piano`, versionCode `17`, versionName `0.15.0-dev`; size `97,999,180` bytes; SHA-256 `fc15a0861c6f14b35cdc6e84383ec05afa7e46c63b16499fda21eb9936bfa087`.
- [ ] Runtime visual and interaction acceptance remains pending. No usable emulator/KVM was available; no physical device was accessed. Instrumentation was compiled, not executed.

## Gould 1.0 search, filters, duplicates and catalogue storage — 2026-11-27

- [x] Autocomplete now runs a lightweight SQLite FTS query with LIMIT 7 and ~150-200 ms debounce; composer/work labels are included; composer+work queries such as "Bach Goldberg" suggest works without running full search.
- [x] Filters are one horizontal row of compact multi-select categories: Period, Composer, Type; real values only; clearing is supported.
- [x] Periods come from the curated `classical-composers.json` asset (100 MBIDs) and filter through indexed credit relationships; no epoch assertions were invented.
- [x] Type filter uses actual `works.workType` values; Key is omitted because no key data exists.
- [x] Duplicate artists are canonicalised by display only (normalized name + birth + death + period), preferring the row with the most works; no rows are deleted.
- [x] `Sources & Study` and visible provider labels were removed from piece details/cards; provenance remains in data.
- [x] `Advanced catalogue tools` was removed from Catalog; user-facing maintenance remains in Settings.
- [x] `external_identities.evidence` is stored once as `shared:musicbrainz-core-20261114` and expanded at read time.
- [x] Host benchmark written to `docs/planning/gould-1.0/search-benchmark.json`.
- [x] Regression tests added in `Gould1SearchFilterTest.kt`.
- [x] Full JVM suite, lint, debug/instrumentation compilation and release build passed.

### Host verification

- `python3 scripts/check_musicbrainz_catalogue.py`: PASS.
- `python3 scripts/benchmark_catalogue_search.py ...`: PASS; ranking differential all `true`; period filter 0 -> 40 results; host period time 44.12 ms -> 19.55 ms; host allegro 86.96 ms -> 85.80 ms; evidence stored bytes 11,354,256 -> 3,364,224.
- `./gradlew :app:testDebugUnitTest`: PASS.
- `./gradlew :app:lintDebug`: PASS.
- `./gradlew :app:assembleDebugAndroidTest`: PASS.
- `./gradlew clean assembleRelease` with `docs/releases/goldberg-0.11-stable-signing.init.gradle`: PASS.
- `apksigner verify`: PASS, certificate SHA-256 `53eface4978f03dd7f0d7f1eb97ab94eed97055fe04a2a0fab9a7f280141d59e`.
- `unzip -t`: PASS.
- APK: `app/build/outputs/apk/release/app-release.apk`; package `com.opus.piano`; versionCode `17`; versionName `0.15.0-dev`; size `100,844,880` bytes; SHA-256 `c430a7c9b04251aab7e9a91e526085beb11df279bb4192cfc38f1152ee6519f7`.
- Bundled catalogue: installed DB `283,987,968` -> `273,281,024` bytes; asset gzip `89,123,721` -> `91,952,684` bytes; DB SHA-256 `9a712fecbc58c8e43901fdefd0c5306a524d005239d205142a7ddfa0e8475696`.
- Instrumentation was compiled only; no emulator or physical device was accessed.

## Progress and verification

- Implementation and verification completed on `patchofbugsbfr1.0` from source based on `4ecbf5c`; no merge or release publication was performed.
- FAST verification passed on current dirty source at `4ecbf5c`: `compileDebugKotlin`, focused `PracticeQueueTest`, resource parity, Room schema/migration checks v1–v14, historical backup fixtures, history paging, UI literal audit, and curated-catalogue validation. It passed again after removing two unused strings. Audit: `verification-audit.jsonl` in this directory.
- The first two FAST attempts exposed and corrected a JVM-vs-Android test placement issue, an empty fixture assertion, and the UI literal whitelist count. Their failed audit lines are retained.
- An initial compile caught and fixed unavailable Compose `TextAutoSize` usage and restored the independent backup/restore preview collection in Settings.
- Added Android instrumentation coverage for renamed session recovery, completion, portable export and restore; it has not yet executed.
- Bundled catalogue inspection was read-only: `PRAGMA integrity_check=ok`; 100 active composer records have distinct case-insensitive titles; all 100 curated MusicBrainz IDs resolve. No duplicate source records were found, so no catalogue data was changed.
- Session title uses additive Room migration 13→14 and portable backup v9/journal schema 14. Old backup imports default to an empty session title. Historical v4 export remains compatible and does not include this newer field.
- Saved Community draft files are retained. The old editor is removed; archive export is available in Data & Storage. No export/import screen remains for editing or submitting those drafts.
- RELEASE host gate passed in 154 seconds: clean `assembleDebug`, complete `testDebugUnitTest`, `assembleDebugAndroidTest`, `lintDebug`, and all seven mandatory policy scripts. Instrumentation was compile-only, not executed. After the final deletion of two unused string resources, FAST passed and `assembleDebug` succeeded again. `check_admin_retirement.py` and `git diff --check` also passed.
- The debug artifact is `app/build/outputs/apk/debug/app-debug.apk` (SHA-256 recorded in the final report). Responsive runtime screenshots and owner-device acceptance were not performed by the agent; the stage remains open for that visual check.

## Final search, catalogue, artist detail, duplicate picker and theme repair — 2026-11-28

### Stage purpose

Complete the Gould 1.0 repair work by testing the actual Kotlin search implementation, fixing the
defects that tier exposes, and supplying the Material 3 surface-container roles the app theme never
derived (dialogs, menus and selectors were falling back to the Material 3 baseline violet).

### Scope

`CatalogueSearch.kt`, `CatalogueRepository.kt`, `DiscoverRepository.kt`, `DiscoverScreen.kt`,
`Theme.kt`, new `ui/ThemeColors.kt`, new catalogue JVM tests, and a test-only `sqlite-jdbc`
dependency. No schema, migration, version or data change.

### Tasks

- [x] Add `CatalogueSearchStore` so the unmodified `searchPage`/`suggestions` pipeline executes on the JVM.
- [x] Run the production search against the bundled snapshot and an isolated synthetic fixture.
- [x] Fix confirmed defect: `suggestions()` raw SQL used `ESCAPE '\'` written as two characters, so every suggestion query threw `SQLiteException`.
- [x] Fix confirmed defect: a query-less page ordered by title but keyed only by id, so continuation skipped rows; the cursor now carries the sort title.
- [x] Fix duplicate composer picker labels (grouped by display name, every identity selected) and exclude redirected artists from the picker.
- [x] Derive all Material 3 surface-container roles for Ivory/Nocturne and for the admin surface.
- [x] Verify artist detail: works come from the artist's credit edges; an artist without imported works returns a genuine empty page.
- [x] Investigate legacy import visibility: imported entities are `active`, aliased and FTS-indexed; no invisibility defect exists.
- [ ] Runtime visual acceptance of the themed surfaces on a real device (not executed by an agent).

### Verification (executed 2026-11-28 on `patchofbugsbfr1.0`)

- `./gradlew :app:testDebugUnitTest`: PASS — 363 tests, 52 classes, 0 failures, 0 skipped. New coverage: `CatalogueSearchPipelineTest` 17, `CatalogueBundledSearchTest` 10, `ThemeSurfaceRolesTest` 8.
- `./gradlew :app:lintDebug`: PASS (2m09s).
- `./gradlew :app:assembleDebug`: PASS (31s); artifact `app/build/outputs/apk/debug/app-debug.apk`.
- `git diff --check`: PASS.
- `python3 scripts/check_curated_catalogue.py`: PASS.
- Emulator runtime: not executed (host emulator crashed with SIGSEGV in earlier attempts); no physical device was accessed. In particular, no runtime screenshot verifies the themed dialogs.

### Coverage corrections from verified data

- Chopin **is** in the bundled snapshot as `Fryderyk Chopin`; "Chopin" is one of his aliases. An
  exact-title check reports a false absence; alias search resolves him. Earlier notes listing Chopin
  as missing were an exact-title artefact, not a search defect.
- Scott Joplin is genuinely absent (`title LIKE '%Joplin%'` → 0 rows). His device entity comes from
  retained provider data, and the empty works list means missing credit edges, not a broken query.

### Catalogue bundle schema guard — follow-up hardening (2026-11-29)

Purpose: the curated catalogue asset once shipped the runtime-only `index_relationships_type_toId`
index (added by `CatalogueValidation.installEvidenceGuards` to a database a running app had opened).
Room rejected the packaged schema, nothing installed, and every search/autocomplete call returned
nothing. This follow-up makes that regression class impossible to ship silently.

- [x] `build_curated_catalogue.copy_room_objects` copies only schema-declared indices and only
  `room_fts_content_sync_*` triggers, reports every dropped object, and fails when a declared
  index is missing.
- [x] `check_curated_catalogue.py` rejects undeclared indices, non-FTS triggers and a mismatched
  Room identity hash.
- [x] Reviewed pin `scripts/curated-catalogue-pin.json` records tables, index definitions,
  triggers, identity hash, `user_version`, a logical content digest and the database/asset
  hashes; the check fails on any difference and only an explicit `--write-pin` re-pins.
- [x] `--rebuild-source <Core snapshot>` rebuilds the bundle and proves it still matches the pin.
- [x] Guarded by `scripts/test_curated_catalogue_pin.py` (10 tests) wired into `quality.yml`;
  `verify-fast.sh` and `verify-release.sh` already run the catalogue check.

Verification (executed 2026-11-29 on `patchofbugsbfr1.0`):

- `python3 scripts/check_curated_catalogue.py`: PASS against the shipped bundle (~6 s); a tampered
  pin fails with `indices: pinned object absent from the bundle: index_relationships_type_toId`,
  and the real leaked asset fails with `('undeclared indices', ['index_relationships_type_toId'], …)`.
- `python3 -m unittest discover -s scripts -p 'test_curated_catalogue_pin.py'`: PASS, 10 tests.
- Real-data rebuild from the shipped database: identical schema objects and content digest
  (`e472c75c…`); file bytes are not reproducible, which is why the pin compares logical content.
- Real-data contamination test: a source carrying the leaked index plus a runtime trigger rebuilt
  to a clean bundle (both dropped, schema parity PASS).
- Not executed: `--rebuild-source` against the provenance-pinned MusicBrainz Core snapshot (not
  present on this host) and any device run.

### Completion status

Implementation and JVM-tier verification complete; the stage remains open for owner device
acceptance of the themed popup surfaces and the picker.
