# Gould 0.18 — Stage Checklist (living)

Single development stage, per the permanent two-phase Gould workflow. This file
is updated continuously as work progresses; unchecked boxes are never implied
done. Committed and merged into `main` under explicit owner authorization; no
tag or GitHub Release was created.

## Stage: Compact catalogue, corrected composer→works search, verified portraits, release size

**Purpose:** ship a compact schema-v2 catalogue with corrected composer→works
search, verified author portraits, and a release APK at or below 50 MB, without
silently removing functionality or corrupting data, and without touching
personal `opus.db`, backups or signing material.

**Scope:** catalogue schema v2 (`CatalogueModels.kt`, `CatalogueDatabase.kt`),
search (`CatalogueSearch.kt`), ingestion/edges/store/installer
(`CatalogueIngestion.kt`, `CatalogueEdges.kt`, `LocalCatalogueStore.kt`,
`CatalogueBundleInstaller.kt`), repository (`CatalogueRepository.kt`,
`DiscoverRepository.kt`), validation (`CatalogueValidation.kt`), portraits
(`BundledPortraits.kt`, `BundledComposerAvatar.kt`, `DiscoverScreen.kt`),
bundled asset `catalogue.dbz` + `manifest.json`, portrait assets + manifest,
instrumentation tests, and evidence document
`COMPACT-CATALOGUE-AND-PORTRAITS.md`. No `OpusDatabase`, practice, repertoire
or backup format change.

**Baseline:** Gould 0.17 development state on `main` (worktree
`gould-0.18/compact-catalogue-search-portraits`, uncommitted).

### Phase 0 — Preflight
- [x] Confirm canonical repository identity and active worktree/branch
  (`gould-0.18/compact-catalogue-search-portraits`).
- [x] Confirm starting commit and clean baseline state; preserve unrelated
  untracked `RELEASE_NOTES.md` and owner files.
- [x] Confirm no signing material is read or changed; only unsigned release
  build is produced.

### Phase 1 — Compact schema v2 and search
- [x] Define schema v2 entities, DAOs and repository; add
  `app/schemas/.../CatalogueDatabase/2.json`.
- [x] Add internal `entityKey` (integer) for joins; keep public MBIDs.
- [x] Split persisted rows (`CatalogueEdge`/`CatalogueIdentity`) from public
  models (`CatalogueRelationship`/`CatalogueExternalIdentity`).
- [x] One search document per entity plus token table.
- [x] Composer→works expansion in search SQL via credit relationships.
- [x] Fix composer→works pagination via title tie-break in cursor keyset.
- [x] Latin-script filter: keep any entity whose title or an alias contains
  Latin script; dedup duplicate works by (normalised title, credited composer).
- [x] Retire `goldberg-catalogue.db*` once on open (disposable catalogue only).
- [x] New catalogue file `gould-catalogue.db`, version 2.

### Phase 2 — Portraits
- [x] Source 100/100 verified Wikimedia Commons portraits (128×128 WebP).
- [x] Bundle outside the catalogue DB with manifest carrying attribution,
  source URL, license, license URL and SHA-256.
- [x] `BundledPortraits` loader: off-main-thread, SHA-256 checked before
  decode, `LruCache`, asset lookup; placeholder/offline fallback.
- [x] `BundledComposerAvatar` circular portrait composable.
- [x] Wire into discover search result rows for `artist` entities.

### Phase 3 — Release size
- [x] Enable existing minified/shrunk config (already enabled); measure.
- [x] Unsigned release APK built and measured ≤ 50 MB.
- [x] Embedded asset decompresses to manifest SHA-256; 100 portrait WebP
  assets present in APK.

### Phase 4 — Data integrity and install contract
- [x] Regenerate bundled asset: 96,524 entities (96,424 works + 100 artists),
  69,763,072 bytes, SHA-256
  `b9fc482cdac4a052f0344ba941e613f099a211e3ad71409b186987359f578e01`,
  `user_version=2`.
- [x] Integrity: `PRAGMA integrity_check` → `ok`; `foreign_key_check` → 0;
  `user_version` → 2.
- [x] Installer provenance/policy queries → all 0.
- [x] FTS object + 4 `room_fts_content_sync_search_*` triggers present.
- [x] Search index rows = entity rows = 96,524.
- [x] Sample searches verified (Mozart, Bach, Beethoven, Chopin, Dvořák,
  “moonlight sonata”, “goldberg variations”).
- [x] Install-contract JVM tests added (manifest + installer validation
  queries + `user_version`); `CatalogueGenerations` prune covered by existing
  tests.
- [x] Duplicate-removal accounting: 8,388 duplicate works + 220 non-Latin =
  8,608 removed; all 100 artists retained (min 129, max 6,319 credits).
- [x] Aliases 149,881 → 43,755; relationships 105,421 → 96,781.

### Phase 5 — Tests and build
- [x] Adapt `CatalogueValidation`, `CatalogueSearch`, `DiscoverRepository`,
  ingestion, edges, store, installer, presentation tests to schema v2.
- [x] `CatalogueJdbcStore.kt` rewritten to schema v2.
- [x] `CatalogueSearchPipelineTest` and `CatalogueBundledSearchTest` pass.
- [x] Instrumentation tests updated for schema v2; compiled successfully
  (`assembleDebugAndroidTest`).
- [x] Full unit suite: 377 tests, 0 failures, 0 errors, 0 skipped (app) plus
  52 (activity-domain), 0 failures.
- [x] Unsigned release APK built and measured.
- [x] RELEASE gate: `scripts/verify-release.sh` PASS after adapting
  `check_curated_catalogue.py` to schema v2 (manifest-driven Room schema,
  entity-key provenance/artist checks) and re-pinning the reviewed bundle with
  `--write-pin`; guard regression tests 10/10 PASS.

### Phase 6 — Documentation and evidence
- [x] Evidence written to
  `docs/planning/gould-0.18/COMPACT-CATALOGUE-AND-PORTRAITS.md`.
- [x] This stage checklist created.
- [x] Verification matrix created (`VERIFICATION-MATRIX.md`).
- [ ] GitHub Issue/Project synchronization (blocked: no device/owner action
  required for docs; GitHub state not modified per instruction).

### Verification actually run (executed commands)

- `./gradlew :app:compileDebugKotlin --offline` — success.
- `./gradlew :app:testDebugUnitTest --offline` — **377 tests, 0 failures,
  0 errors, 0 skipped** (54 test classes); activity-domain 52/52.
- `./gradlew :app:assembleDebugAndroidTest --offline` — success (compiled only;
  instrumentation not executed).
- `./gradlew :app:assembleRelease --offline` — success.
- `scripts/verify-release.sh` (RELEASE tier, clean policy gate + 7 mandatory
  checks) — **PASS** (first run FAILed at `check_curated_catalogue`; fixed, see
  below; second run PASS in 20 s). Both runs appended to
  `docs/planning/gould-0.18/verification-audit.jsonl`.
- `scripts/check_curated_catalogue.py` adapted to schema v2 (schema selected by
  manifest `schemaVersion`, provenance/artist checks moved to the schema-2
  tables) and the reviewed v2 bundle re-pinned with `--write-pin` per the
  script's re-review procedure — PASS. `scripts/test_curated_catalogue_pin.py`
  — 10/10 PASS.
- Catalogue/portrait checks (integrity, FK, provenance, policy, FTS, triggers,
  search, SHA-256) — all PASS (see evidence doc §3–§4).
- `git diff --check` — PASS (no whitespace errors).

### Artifacts

| Artifact | Size (bytes) | SHA-256 |
| --- | --- | --- |
| Bundled catalogue asset (compressed `.dbz`) | 29,300,714 | `95c35aaef9856e40faa392b7f7e64e651d364e8df8e2eed06c44b10bb561b821` |
| Bundled catalogue (decompressed) | 69,763,072 | `b9fc482cdac4a052f0344ba941e613f099a211e3ad71409b186987359f578e01` |
| Unsigned release APK | 38,541,598 | `a5edfe38acaece7d965072b428fffe8b991f247c08bf0ad8a151c3710c130dad` |
| Signed release APK (0.18.0, code 18) | 38,553,878 | `9118625520d6a66ba300b16b24bf284fd4788cb6e5b2cfcb9175fe9f4071375e` |
| Portraits total (100 WebP) | 302,130 | per-entry in `portraits/manifest.json` (all verified) |
| Portrait manifest | 78,523 | `1949e77b86c6328ff6fbfe0a9e2ac4dab4f1919647b6ac9047761be07532e5f3` |

The signed release APK is preserved at
`.gould-018-release/gould-0.18.0-release.apk` (gitignored evidence directory);
the RELEASE gate's `clean` removed the original `app/build/outputs/apk/release/`
copy. Generated APKs are not committed.

Signed release APK metadata: package `com.opus.piano`, versionName `0.18.0`, versionCode 18,
non-debuggable, minSdk 30, targetSdk 37. Signed with trusted cert
`53eface4978f03dd7f0d7f1eb97ab94eed97055fe04a2a0fab9a7f280141d59e` (v2 scheme,
apksigner verify PASS). Under 50 MB target (36.77 MB).

Prior unsigned build metadata: package `com.opus.piano`, versionName `0.15.0-dev`,
versionCode 17, debuggable, minSdk 30 (superseded).

### Remaining / owner-gated (NOT RUN / BLOCKED)

- [ ] BLOCKED — Fresh/upgrade/interrupted install on an Android device or
  emulator (no agent device/emulator access; instrumentation compiled only).
- [ ] BLOCKED — On-device backup/restore verification (no agent device access;
  no separate evidence).
- [x] PASS — Signed release APK built and verified: `app/build/outputs/apk/release/app-release.apk`,
  38,553,878 bytes (36.77 MB), SHA-256 `9118625520d6a66ba300b16b24bf284fd4788cb6e5b2cfcb9175fe9f4071375e`,
  cert `53eface4978f03dd7f0d7f1eb97ab94eed97055fe04a2a0fab9a7f280141d59e`, apksigner v2 PASS.
  (Trusted keystore `~/.android/debug.keystore` used via documented init script; no new key generated.
  Preserved at `.gould-018-release/gould-0.18.0-release.apk` after the RELEASE gate's `clean`.)
- [ ] BLOCKED — Agent visual review of circular portraits in both themes/font
  scales (no device/emulator; only asset integrity and code wiring verified).
- [x] PASS — Owner-run physical-device acceptance: the owner reported testing
  Gould 0.18.0 on the Samsung Galaxy A55 and confirmed it works (owner report,
  2026-12-01). Per-check evidence (install/upgrade, backup/restore, both-theme
  portrait QA) was not supplied and is not claimed individually.
- [x] PASS — `scripts/verify-release.sh` (clean source-freeze gate): PASS on
  the second run after adapting `check_curated_catalogue.py` to schema v2 and
  re-pinning the reviewed bundle; the first run's FAIL is preserved in
  `verification-audit.jsonl`.
- [ ] NOT RUN — CI dispatch on the frozen commit.

### Completion status

**COMPLETE (host scope) — implementation, host verification and the mandatory
RELEASE gate passed; owner confirmed 0.18.0 works on the Galaxy A55.**
Committed on `gould-0.18/compact-catalogue-search-portraits` and merged into
`main` under explicit owner authorization; no tag, GitHub Release or CI dispatch
was created. Device-level instrumentation, on-device backup/restore and agent
visual checks remain unexecuted and are recorded as such. Personal `opus.db`,
backups and signing material were not modified.

created by stokonn with love <3
