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

## Graphical search audit — reported "no results" investigation (2026-11-29)

Purpose: the owner reported that graphical music search still returns no results after installing
the newly built APK. This audit followed the production UI → repository → SQLite path end to end on
a disposable emulator before changing anything.

### Scope

`DiscoverScreen.kt`, `DiscoverRepository.kt`, `LocalCatalogueStore.kt`, EN/CZ strings, and
`CatalogueBundledSearchTest.kt`. No schema, migration, catalogue data, version or signing change.

### Method and executed evidence (emulator `sdk_gphone64_x86_64`, API 37, disposable AVD)

- Path traced: `EditorialSearchField` → `DiscoverSearchSession.query` → `LaunchedEffect` →
  `DiscoverSearchLifecycle` → `DiscoverRepository.automaticSearch` → `local()` →
  `LocalCatalogueStore.access` → `CatalogueSearchStore.searchPage` (FTS4 + keyset) → `rows` →
  `CatalogueRow`; autocomplete separately via `suggestions()`.
- Reproduced on a fresh install of the APK built from this tree: `Chopin` → 40 results
  (`Fryderyk Chopin`, `Ballades`, …); `Beeth`, `BEETHOVEN`, `Moonlight`, `Dvorak`, `nocturne` →
  40/40/30/2/40; `zzzzqqq` → 0 (`outcome=empty`); multi-word `Chopin Nocturne`, `Bach Goldberg`,
  `Symphony No. 5`, `Nocturne Op. 9`, `Clair de lune` → 40 each; Czech app locale → 40 results.
  Each run logged `phase=catalogue_local_result … outcome=ok result_count=N`.
- Also verified an upgrade from the previously installed generation (bundled sha marker `43f7248c…`),
  a from-scratch bundle install (decompress 1.8 s, install 6.5 s, landing 25 artists), and tapping a
  suggestion → work detail with the composer credit.
- **Not reproduced:** the reported "no results" could not be reproduced on this build in any of those
  states. The exact device failure therefore remains unattributed; the owner's `adb logcat -s
  GouldCataloguePerf:*` from the failing session is still required.
- Latent defects found while tracing (each converts an unexpected failure into an empty-looking
  screen, which is exactly the reported symptom shape):
  - `DiscoverScreen` rendered both the error line **and** `discover_empty` for a failed search.
  - Autocomplete swallowed every failure (`catch(_:Exception){emptyList()}` and
    `suggestions()` mapping `Unavailable`/`Rejected` to `emptyList()`), so an unreadable catalogue
    looked like "no suggestions".
  - Killing the app during a first-search install left a 246 MB orphan in `cache/`
    (`musicbrainz-core-catalogue.db`, measured on the emulator); cancellation during
    `installGeneratedDatabase` left the partially copied generation file too.

### Fixes

- [x] A failed local search no longer shows the "no matches" message; the catalogue-specific
  failure shows `discover_catalogue_unavailable` (EN/CZ) with Retry, other failures keep
  `discover_error`.
- [x] `suggestions()` throws `IllegalStateException`/`IllegalArgumentException` instead of returning
  an empty list; the panel shows `discover_suggestions_unavailable` (EN/CZ) rather than "no
  matching composers or works". Genuine zero-result queries are unchanged.
- [x] `installGeneratedDatabase` deletes its candidate file on any failure or cancellation, so
  aborted installs can no longer accumulate full-size generations until the storage reserve
  refuses every later install.
- [x] Regression test `typedQueriesAreCaseAndAccentInsensitive` on the bundled snapshot
  (`chopin` = `CHOPIN`, `chop` finds Chopin, `dvořák` = `dvorak`).

### Verification (executed 2026-11-29)

- `./gradlew :app:testDebugUnitTest`: PASS — 365 tests, 52 classes, 0 failures, 0 skipped.
- `./gradlew :app:lintDebug`: PASS.
- `./gradlew :app:assembleDebug :app:assembleDebugAndroidTest`: PASS; APK
  `app/build/outputs/apk/debug/app-debug.apk`, 175,625,205 bytes, SHA-256
  `a2fef8042aab2bddd73cd89a319f777b61eaa1cf9a290203092c8700e5ff0720`.
- Fresh emulator install of that APK + typed graphical search: results render (see method above).
- `python3 scripts/check_curated_catalogue.py`: PASS; `check_publication_workflows.py`: PASS.
- Not executed: instrumentation runtime (sources compiled only), physical Galaxy A55, and a visual
  check of the new failure message (the failure state could not be held long enough on the emulator
  because a missing/corrupt catalogue is repaired automatically).

### Completion status

Not complete as an end-to-end resolution of the owner's report: the current build searches correctly
in every state tested here, so the device-specific cause is still unknown. The silent-failure paths
found during the audit are fixed and covered by the JVM suite.

### Completion status

Implementation and JVM-tier verification complete; the stage remains open for owner device
acceptance of the themed popup surfaces and the picker.

## Data integrity, backup restore, catalogue upgrade and storage audit — 2026-11-29

Owner report: (A) weekly streak missing after export → clear data → import, (B) graphical search only
worked after clearing app data on an in-place upgrade, (C) Android reported ~15 GB of Gould storage.

### A — Weekly streak after restore

- [x] Traced the lifecycle: `activity_settings.firstUseDay` is the history origin, week rows are derived from it, and the streak is computed by `ActivityDomain.evaluateWeeks`, never stored as a counter.
- [x] Confirmed root cause: startup (`ActivityViewModel.init → refresh()`) inserts `activity_settings` with `firstUseDay = today` via `INSERT OR IGNORE`, so restoring a backup could never replace the destination origin; the imported origin was silently discarded, `evaluateWeeks` saw an empty history and reported 0/1.
- [x] Second defect: the destination week row kept `beta = 1` for the current week, so the restored week stayed neutral and never counted.
- [x] Restore now merges the origin to the **earliest** of destination and backup (`restoreActivityOrigin`), anchors pre-Activity backups to the earliest restored practice day (`anchorActivityOrigin`), and clears stale `beta` on every non-origin week (`settleBetaWeek`) without deleting destination rows.
- [x] User rows keep the existing `INSERT OR IGNORE` union semantics; destination data remains untouched (`previous = exportSnapshot()` unchanged).
- [x] COSMETIC grant validation now requires ownership only when `acknowledgedAt > 0`, so a legitimate grant in an older backup no longer aborts the restore.
- [x] New instrumentation suite `WeeklyStreakRestoreTest` covers: export → clear → import; multiple consecutive active weeks; interrupted streak; Monday boundary; backup without activity section; import into an installation with existing history; repeated import without duplicates.

### B — Catalogue upgrade and recovery

- [x] Confirmed root cause: `isBundledRevisionInstalled` accepted a generation from the pin alone. A generation that publishes `musicbrainz_core_sha256` but serves no active entities was treated as installed, so the app never replaced it with the bundled catalogue → empty graphical search until the user cleared data (which deleted the pin as well).
- [x] Second contributor: obsolete generations were never deleted, so `usage().databaseBytes` inflated toward the 8 GiB admission budget and could refuse the reinstall that would have repaired the state.
- [x] `isBundledRevisionInstalled` now requires the pin **and** `activeEntityCount() > 0` (`CatalogueDatabase`/`CatalogueRepository`).
- [x] Interruption safety: the staged `cache/musicbrainz-core-catalogue.db` is deleted at the start of every install pass, so a partial decompression can never be adopted or left behind.
- [x] `LocalCatalogueStore.open()` runs a once-per-process recovery prune, and publication/rebuild prune after a validated publish, always under the store lock.

### C — Storage

- [x] Measured the damaged upgrade state on emulator-5586: `databases` 566,296 KB holding two 273,305,600-byte generations (`42513fb2…` active, `eaa18d1f…` obsolete) and `cache` 59,136 KB holding a 59,768,832-byte partial staged copy.
- [x] Confirmed the code paths: `installGeneratedDatabase`/`rebuildGeneration` only republished the pointer; nothing removed the previous generation, so every reinstall added ~267 MB permanently.
- [x] `CatalogueGenerations.obsolete`/`prune` collects only `<base>.<uuid>` generation files (and their `-shm`/`-wal` sidecars) whose UUID is not the active one; the bare `<base>`, `.current`, `.current.bak`, `opus.db`, backups and media are never candidates.
- [x] Combined workflow measured (see below): cleanup removed the obsolete generation and the partial staged file, storage returned to a constant ~268 MB and stayed there across repeated launches.

### Verification executed

- [x] Fresh install (Scenario D): one generation, `databases` 268,248 KB, `cache` 80 KB; typed graphical search rendered 25 artist results.
- [x] In-place upgrade over existing data (Scenario A/B): reinstalled the APK over the initialised catalogue; 0 `bundle_decompress` events, search rendered 25 results in 528 ms, storage 268,260 KB.
- [x] Interrupted install (Scenario C): deleted the pin, killed the app ~1 s into the install (`cache` 60,500 KB, partial 61,865,984 bytes, previous generation intact); next launch removed the partial file, published a new generation, pruned the old one and searched successfully (25 results); `cache` 80 KB, `databases` 268,256 KB.
- [x] Repeated startup (Scenario E): three consecutive launches produced 0 `bundle_decompress` events and no storage change.
- [ ] Scenario A with the previous production-signed release APK was not run: that APK is signed by the production certificate and cannot be installed over a debug build on the same emulator. The in-place upgrade was exercised with successive debug builds instead.
- [ ] ~15 GB could not be reproduced: the emulator `/data` has ~7.9 GB free. The measured per-event growth is ~267 MB (obsolete generation) and up to ~267 MB (partial staged copy), i.e. 15 GB ≈ 55–59 leaked events; this is an arithmetic reconstruction, not an observed total.

See the final audit report for the complete measurement tables and the remaining unverified scenarios.

### Combined data-preservation check (emulator-5586)

Forced a full catalogue reinstall (deleted the pin, relaunched, opened Catalog) with a backup file
present in `files/personal-backups` and compared before/after:

- `databases/opus.db` SHA-256 `b5f41308…db0e` — identical.
- `files/personal-backups/keepme.json` SHA-256 `0ce0d72d…9216` — identical.
- `files/` tree and `opus.db-wal` size (399,672 bytes) — identical.
- Exactly one catalogue generation remained (`7d518f58…`); the previous one was pruned; `cache` held no staged copy.

Catalogue publication and pruning therefore never touch the journal database, its WAL, or user files.

### Verification executed (final artifact)

- `./gradlew clean assembleDebug testDebugUnitTest assembleDebugAndroidTest lintDebug --no-daemon --max-workers=1`: BUILD SUCCESSFUL (2 m 36 s), exit 0.
- JVM unit tests: 369 tests / 53 classes / 0 failures / 0 skipped. Lint: 0 errors, 211 warnings (no new error-severity issues).
- Static checks, all exit 0: `check_curated_catalogue`, `check_musicbrainz_catalogue`, `check_localization`, `check_migrations`, `check_admin_retirement`, `check_publication_workflows`, `check_backup_fixtures`, `check_history_paging`, `check_agent_policy`.
- Instrumentation on emulator-5586 with the final APKs: `WeeklyStreakRestoreTest` OK (7), `CatalogueBundleInstallerTest` OK (3), `Stage4StorageAdmissionTest` OK (1), `ActivityRepositoryTest` OK (16), `ActivityMigrationTest` OK (1), `Stage3aBackupTest` OK (2), `Stage7aCatalogueBootstrapTest` OK (1).
- Debug APK: `app/build/outputs/apk/debug/app-debug.apk`, 171,990,414 bytes, SHA-256 `3b249f8762be74e6cf739e59a5f02c2511d477bfd6ea23d754cc89cb119b6e5e`.
- Known pre-existing failure, not introduced here: `Stage3bBackupTest#fullV5PreservesIdentitiesJournalRawArchivesAndAllowlistedPreferences` fails at line 56 because the fixture stores journal JSON keys in a different order than the export produces; a field-by-field comparison showed identical values and lengths (e.g. `catalog_composers` 80 bytes both sides) and the export/serialisation path is untouched by this change.

### Completion status

A and C: root cause identified, fixed, and verified at JVM, instrumentation and emulator level. B: root
cause identified and fixed, with fresh install, in-place upgrade, interrupted install and repeated
startup all verified on the emulator. The exact 15 GB total was not reproduced (emulator storage
limit); per-event growth is measured at ~267 MB and the arithmetic reconstruction is documented.

## Gould 1.0 permanent theme ownership, shared Day streak and backup round-trip — 2026-11-30

### Stage purpose

Repair the two failing `ThemeUnlockBackupTest` cases, prove that earned theme ownership survives a
streak reset and a portable export → import into another installation, and close the Day-streak
threshold boundary coverage (11 / 31 / 51) that the owner-confirmed rules require.

### Scope

Test-only: `app/src/androidTest/java/com/opus/piano/ThemeUnlockBackupTest.kt` and
`activity-domain/src/commonTest/.../DayStreakAndThemesTest.kt`, plus this checklist and a preserved
instrumentation result under `docs/planning/gould-1.0/results/`. No production source, schema,
migration, version, signing or release change; nothing was committed, pushed, merged or tagged.

### Failures and root causes (both original failures)

- [x] **`portableBackupCarriesUnlockOwnershipIntoAnotherInstallation`** — `expected:<[Gold, Slate,
  Olive]> but was:<[Gold]>`. Root cause: the test helper built preference files as
  `"$prefix-<uuid>-goldberg-appearance"` while production resolves `namespace +
  "goldberg-appearance"`, i.e. `theme-src-<uuid>goldberg-appearance`. The snapshot therefore read a
  different, empty `SharedPreferences` file (default `Appearance`, Gold only) and wrote a target file
  the assertion never read. Fixed in the test by mirroring the production concatenation
  (`appearancePrefsFor(namespace)`) and adopting the trailing-dash namespace convention already used
  by every other portable-prefs suite (`stage3b-$id-`, `stage4-link-source-$key-`, …). Production
  naming and the assertions themselves were not weakened.
- [x] **`repositoryPublishesTheSharedDayStreakForThemeOwnership`** — `expected:<10> but was:<11>`.
  Root cause: the fixture records activity on 2026-11-07 … 2026-11-16 and evaluates on 2026-11-18, so
  2026-11-17 is an inactive day inside the still-open, still-achievable week 2026-11-16 … 2026-11-22
  (default goal 3 sessions, 1 session recorded, 6 days left → 7 ≥ 3). The owner-confirmed rule credits
  exactly that day: `DayStreakAndThemesTest.dayOffDoesNotInterruptAnAchievableOpenWeek` asserts 7
  completed days + 3 open-week idle days = 10, and `goalAchievedEarlyNeedsNoFurtherActivityThatWeek`
  asserts the run advances 3 → 4 → 5 → 6 across Day Off days. So 10 activity days + 1 credited Day Off
  = 11, with today (11-18) not credited because it carries no activity. The expectation and its
  inaccurate comment (it claimed "goal 7"; `initialize()` creates the default goal of 3) were corrected
  to 11; no domain logic, product rule or assertion was relaxed.

### Tasks

- [x] Inspect Git status and preserve every pre-existing modification; no restart or discard of prior work.
- [x] Fix the portable-backup preferences namespace mismatch in `ThemeUnlockBackupTest`.
- [x] Correct the shared-streak expectation to the owner-confirmed value of 11 with a trace comment.
- [x] Verify permanent ownership: earn at 10/30, drop the streak to 3, Gold/Slate/Olive stay owned, Rose stays locked.
- [x] Verify the portable round-trip: seeded `unlockedThemes` and `accent` land in the destination installation.
- [x] Add threshold boundary tests for 11 / 31 / 51 (9/10, 29/30, 49/50 were already asserted).
- [x] Rerun the affected instrumentation suites on the disposable emulator.
- [ ] Owner physical-device acceptance of theme selection and backup/restore (not performed by an agent).

### Verification (executed 2026-11-30 on `patchofbugsbfr1.0` @ `2770160-dirty`)

- `./gradlew :activity-domain:jvmTest`: PASS — `DayStreakAndThemesTest` 21 tests including the new
  `oneDayAboveEachThresholdKeepsEveryEarnedThemeUnlocked`; module total 52 tests / 4 classes / 0 failures.
- `./scripts/verify-fast.sh`: FAST PASS in 8 s (audit line appended to the script's default
  `docs/planning/gould-0.15/verification-audit.jsonl`).
- `./scripts/verify-release.sh`: RELEASE PASS in 63 s — mandatory policy command (clean
  `assembleDebug testDebugUnitTest assembleDebugAndroidTest lintDebug --no-daemon --max-workers=1`)
  plus all seven mandatory policy checks.
- JVM suite: **375 tests / 54 classes / 0 failures / 0 errors / 0 skipped**.
- Instrumentation on emulator-5586 (AVD `gould014-api37-gapi`, API 37), rerun against the APKs
  produced by the RELEASE gate: `ThemeUnlockBackupTest` 4/4, `WeeklyGoalBackupTest` 5/5,
  `WeeklyStreakRestoreTest` 7/7, `ActivityRepositoryTest` 16/16 — **32 tests, 0 failures, 0 errors,
  0 skipped**. Raw result: `docs/planning/gould-1.0/results/theme-unlock-instrumentation-2026-11-30.xml`.
- Debug APK after the RELEASE gate: `app/build/outputs/apk/debug/app-debug.apk`, 172,007,730 bytes,
  SHA-256 `c0be85cf79fb34f770165db4fa981346697ec472678e70615862a9522d08fed5`.
- `git diff --check`: PASS.
- Not executed: signing/artifact/upgrade release gates, physical Galaxy A55, and any visual acceptance.

### Completion status

Both original failures are fixed at their root causes and the affected suites pass on the emulator;
threshold boundary coverage for 11/31/51 is in place. Host verification (FAST, RELEASE, JVM,
instrumentation) is complete for this change; owner device acceptance remains open.
