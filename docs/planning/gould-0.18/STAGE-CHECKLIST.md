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
  `docs/catalogue/COMPACT-CATALOGUE-AND-PORTRAITS.md`.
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

## Pre-release improvement — Weekly Bonus cosmetics audit and reward `LOCKED` state

**Purpose:** audit the existing Weekly Bonus (weekly cosmetic reward) system and
fix the reward card that never returned to `LOCKED` after the first claim. No
release, tag, version bump or GitHub operation is part of this work.

**Scope:** `activity-domain` catalog review (read-only), Android
`ActivityUiState.cosmeticRewardState`, iOS parity reward card, JVM regression
tests, and the audit document
`docs/planning/gould-0.18/WEEKLY-BONUS-COSMETICS-AUDIT.md`. No database, backup,
preference, asset or signing change.

- [x] Inspect the 16-item catalog, reward selection, claim, ownership, loadout,
  collection and Profile rendering.
- [x] Identify the root cause: `claimedReward` is the latest claim ever, so any
  historical claim mapped to `Claimed` and suppressed `LOCKED` permanently.
- [x] Scope `Claimed` to the reward slot current for the rendered week (previous
  Monday, or this Monday during a Beta Week); older claims fall through to
  `Locked` in `ActivityViewModel.kt`.
- [x] Mirror the same rule in the iOS parity card (`ActivityStore.swift`).
- [x] Add JVM regression tests for locked, claimed, Beta-claimed and
  pending-precedence transitions.
- [x] Write the prioritized cosmetics audit and recommendations.
- [ ] NOT RUN — iOS compilation/execution (no Swift toolchain in this
  environment).
- [ ] NOT RUN — device/emulator visual review of the reward card and cosmetics
  (agent device access is unavailable and prohibited).
- [ ] PENDING — GitHub Issue/Project synchronization (not performed; no GitHub
  operation was authorized for this bounded change).

**Verification actually run:** `./gradlew :app:testDebugUnitTest --tests
"com.opus.piano.WeeklyCosmeticRewardStateTest" --max-workers=1 --no-parallel
--offline` — 8 tests, 0 failures, 0 errors, 0 skipped. FAST tier
(`scripts/verify-fast.sh --tests com.opus.piano.WeeklyCosmeticRewardStateTest`)
PASS in 7 s; the script recorded it as `FAST PASS 7s @676fae0-dirty` in
`docs/planning/gould-0.15/verification-audit.jsonl` (the script's configured
audit path). Instrumentation was neither
required nor executed; the Android UI test that asserts the locked label exists
was not rerun because no emulator/device is available.

## Post-release functional repair — owner-reported five outstanding issues

**Purpose:** the owner tested the installed application and reported that none of five requested
behaviours worked. This entry records the independent diagnosis, the implemented repairs and what
was actually verified. No version, application ID, commit, tag or release was created by this work.
No personal `opus.db`, backup or signing material was touched.

**Baseline evidence (why the earlier report did not describe the device):** the APK installed on
the test emulator has SHA-256 `8b7ac5b8…c1e6`, i.e. the 20:52 release candidate. The later
source tree and the 21:24 `app-release.apk` (`15c093ba…92ec`) were never installed, and the
installed build still showed the catalogue categories as a single **dropdown** ("Catalogue · All").
The previous PASS report therefore described an artifact the owner never ran; it was not treated
as evidence here.

**Scope:** `ui/ActivityViewModel.kt`, `ui/ActivityScreen.kt`, `ui/ProfileScreen.kt`,
`ui/ComposerPortrait.kt`, `ui/RepertoireScreen.kt`, `ui/DiscoverScreen.kt`,
`ui/CompositionArtwork.kt`, `ui/CompositionScreen.kt`, `ui/CompositionArtwork.kt`,
`data/catalogue/CatalogueArtists.kt` (new), `data/catalogue/CatalogueSearch.kt`,
`data/catalogue/CatalogueRepository.kt`, `widgets/WidgetProjection.kt`, `widgets/WidgetRenderer.kt`,
`widgets/PracticeWidgets.kt`, `res/xml/weekly_activity_widget.xml`,
`res/layout/widget_annual_activity_wide.xml`, EN/CS strings, iOS reward-state parity, JVM tests.

### 1. Weekly Bonus

- **Expected:** the card and week panel always describe the actual current week; an old claim never
  keeps its "For week starting …" label on screen or unlocks the new week's slot; eligibility stays
  Active Days **AND** Minutes.
- **Actual:** after claiming, the following week still showed "Reward claimed — For week starting
  <previous Monday>" because the previous fix scoped `Claimed` to *last* week's Monday.
- **Root cause:** the reward slot was deliberately set to `currentMonday − 1 week`, which is exactly
  the stale label the owner reported; the snapshot was also rendered whenever it existed, never
  gated on the current week.
- **Fix:** `cosmeticRewardState(today)` maps `Claimed` only when the grant's `weekMonday` equals the
  current Monday (a Beta Week can grant this Monday, so Beta keeps working). Pending grants stay
  claimable because dropping them would lose a real award. `ActivityUiState.currentWeekSnapshot(today)`
  returns the summary only for the current Monday; the ViewModel drops a finished week's summary on
  refresh even if that refresh fails, and the screen renders the gated snapshot with an explicit
  "Week of …" label. Eligibility rules in `activity-domain` were not changed.
- **Tests:** `WeeklyCosmeticRewardStateTest` — 11 tests, including rollover after a claim, an older
  claim, a future claim, Beta Week, stale-snapshot hiding and a year-boundary week.

### 2. Library layout and filtering

- **Expected:** All / Works / Artists as three separate primary categories side by side; compact
  filters and sorting separate from that navigation.
- **Actual (installed build):** a single dropdown labelled "Catalogue · All"; the last source edit
  had replaced it with chips but was never installed, and the filter controls claimed a full row
  each (`fillMaxWidth` inside a `FlowRow`), so they stacked full-width instead of reading as a
  compact strip.
- **Fix:** one full-width row of three equal-height, equal-weight segments with Tab semantics and
  the selected state exposed to accessibility; a separate right-aligned `FlowRow` strip above it
  holding Sort, Period, Composer and Type, whose controls now wrap their own content. Category
  selection, filtering and sorting remain independent state; the category row cannot wrap or stack.
- **Verified:** on the API 37 emulator the three categories are visible in one row, selecting Works
  shows only works, selecting Artists shows only artists, and filters/sort stay at the top-right.

### 3. Annual Activity widget

- **Expected:** genuine launcher resize, content adapting to the real dimensions, balanced
  (non-stretched) calendar cells and readable labels.
- **Actual:** resizing changed the widget frame but the content stayed at the initial layout; the
  fixed `RemoteViews` size table was never selected for larger sizes.
- **Root cause:** the launcher picks the largest supplied `SizeF` entry that still fits the real
  widget, so a fixed table of 120×80 / 140×160 / 280×160 / 280×220 always resolved to the small
  compact entry. Additionally, the calendar geometry capped cell height arbitrarily and could
  disagrees with the bitmap height.
- **Fix:** the size map is now generated from the instance's own reported sizes
  (`OPTION_APPWIDGET_SIZES`) plus small fallbacks, so the annual layout is chosen at ≥250×150 dp and
  the rendered bitmap matches the real size; `onAppWidgetOptionsChanged` re-renders that instance at
  the exact post-resize size. The provider declares a real resize range (110×70 to 500×400 dp,
  horizontal|vertical). Calendar geometry uses square cells that fit the available box, month and
  weekday labels only where legible, `fitCenter` (no stretching), and a snapshot from another
  calendar year is never presented as "this year".
- **Tests:** `WidgetProjectionTest` — 31 tests, including square cells and fit across nine widget
  sizes at three font scales, label thresholds, leap/normal years, year-boundary and current-year
  guards.
- **Verified on emulator (API 37, Pixel launcher):** placed the widget, resized 2×2 → 4×3 → annual
  calendar with month/weekday labels, resized back → weekly compact layout; the weekly view showed
  the correct current week (Nov 30 – Dec 6).

### 4. Favorite Artist portrait

- **Expected:** the card shows the portrait of the artist it names, resolved through catalogue
  identity and the bundled asset, never an unrelated image.
- **Actual:** the card resolved the stored name against the legacy personal catalogue
  (`catalog_composers`), which is empty on a bundled-catalogue installation, so no identity and no
  portrait; the artist picker was empty for the same reason.
- **Fix:** `resolveCatalogueArtist` resolves the stored display name against the bundled catalogue's
  canonical artist rows (exact normalized name only, deterministic catalogue order for genuinely
  duplicated names, no partial matches); `ArtistPortrait` loads the bundled SHA-256 verified portrait
  by that artist id with the shared provenance dialog; the profile picker now suggests real
  catalogue artists. No database or backup format changed.
- **Tests:** `CatalogueArtistTest` — 5 tests covering accents, partial names, shared names, work rows
  and local suggestions.
- **Verified on emulator:** picking "Fryderyk Chopin" from the picker and saving shows Chopin's
  bundled portrait in the Favorite Artist card.

### 5. Composition artwork

- **Expected:** every composition shows its own artwork in list and detail views, keyed to the work.
- **Actual:** work rows showed only a category icon; the existing `CompositionArtwork` component was
  used only by the dead legacy catalogue screen, and the personal composition screen keyed its
  artwork on a legacy row that does not exist in the bundled catalogue.
- **Fix:** the manifest-driven, SHA-256 checked `BundledCompositionArtwork` pipeline is wired into
  the live catalogue rows (key = entity id), the catalogue work detail hero, the personal
  composition detail (key = `catalogWorkId`) and the repertoire rows (artwork first, composer
  portrait only as an identified fallback there). Work rows and work detail never substitute a
  composer portrait for cover art, and an empty slot is a compact neutral music placeholder.
- **Assets (added 2026-12-04):** six public-domain images now ship in
  `app/src/main/assets/catalogue/artwork/` with `manifest.json` (`assetVersion` 1) in the documented
  format. They are first editions and autographs of Beethoven (Für Elise WoO 59; Sonata op. 27 no. 2
  title page, 1802), Debussy (Clair de lune, 1905), Chopin (Nocturne op. 9 no. 2), Satie (Gymnopédie
  no. 1 autograph) and Bach (WTC I Prelude BWV 846 autograph), all from Wikimedia Commons with the
  file page, author and public-domain statement recorded per asset in
  [the provenance record](../../catalogue/COMPOSITION-ARTWORK-PROVENANCE.md). They map to **7 canonical** catalogue
  work entities (duplicate MusicBrainz entities of the same composition); the other **96,417**
  compositions keep the neutral placeholder because no verified per-work image exists. Nothing was
  fabricated and no composer portrait is used as a cover. Eight earlier ids that MusicBrainz stores
  as *arrangements* (e.g. "for guitar, Tárrega", "orch. Stokowski", "catch-all for arrangements")
  were removed during the release-hardening audit; `CompositionArtworkAssetsTest` now fails if an
  arrangement entity is ever mapped again.
- **Assets are optimised** to WebP (quality 72, longest side ≤ 1024 px, metadata stripped):
  384 KB in total for six images; the signed release APK is 38,906,990 bytes.
- **Tests:** `CompositionArtworkAssetsTest` (3 tests) verifies every manifest entry's file, byte
  count, SHA-256, dimensions, licence, source page and credit, that every mapped id is a real
  `composition` work entity in the bundled catalogue and not an arrangement, and that no artwork
  file ships unreferenced. The assets extracted from the signed APK were also hashed against the
  manifest (7/7 identical).
- **Scaling (owner-approved, 2026-12-04):** `CompositionArtwork` now takes an explicit
  `contentScale` (default `Crop`). The composition detail hero and the 84 dp Essential-works card
  use `ContentScale.Fit` so the whole scanned page is visible; every slot of 64 dp or smaller
  (catalogue rows 56×44, search panel 40 dp, `WorkCard` 64×48, repertoire 44×54) keeps `Crop` so a
  small tile stays filled. Clipping shapes, corner radii and the neutral placeholder background are
  unchanged, and the work-id → asset mapping code was not touched (mapping re-verified 7/7 in the
  rebuilt APK). Not visually inspected — no working Android target.

### Release-hardening audit (2026-12-04)

The post-build audit is recorded in [RELEASE-HARDENING-AUDIT.md](RELEASE-HARDENING-AUDIT.md). It
fixed the stale audit-trail path, removed eight arrangement-entity artwork mappings (15 → 7 ids),
fixed three hardcoded widget strings, removed 155 dead resources and one unused layout, repaired the
stale schema-v2 search benchmark and the pin-driven APK catalogue guard, and added the missing
repertoire/history/piece-link/favourite backup test. It also records the measured catalogue search
cost and the two decisions left to the owner (bundle SQLite statistics; artwork crop).

### Verification actually executed

- `./gradlew :app:compileDebugKotlin --offline --max-workers=1` — success.
- `./gradlew :app:testDebugUnitTest --offline --max-workers=1 --no-parallel` — re-run after the
  artwork `Fit`/`Crop` change (results dir cleared first so the suite genuinely executed):
  **405 tests, 0 failures, 0 errors, 0 skipped** across 57 suites, including the three
  `CompositionArtworkAssetsTest` tests.
- `./gradlew :app:testDebugUnitTest --offline --max-workers=1` — **405 tests, 0 failures,
  0 errors, 0 skipped** across the JVM suite (includes the three artwork-asset tests).
- `./gradlew :app:assembleDebugAndroidTest --offline` — success (compiled only; instrumentation not
  executed because there is no instrumentation harness for these screens).
- `./gradlew :app:lintDebug` and `:app:lintRelease` — success, 0 errors. Warnings fell from 214 to
  56 in the release-hardening audit (1 hardcoded widget placeholder fixed, 155 dead resources
  removed); the remainder are advisory (`UseKtx`, `UsableSpace`, API-level attributes, Compose
  `ModifierParameter`, launcher-icon shape).
- `bash scripts/verify-fast.sh` — **FAST PASS**, audit line written to
  `docs/planning/gould-0.18/verification-audit.jsonl` (the default path had been stale at
  `gould-0.15`; fixed).
- `git diff --check` — clean.
- Emulator (API 37, disposable AVD, never the owner's phone): visual checks of the Library layout,
  Works and Artists categories, work detail, Favorite Artist card, Activity week/reward state and
  launcher widget resize. Screenshots were inspected, not merely captured.
- **Not executed:** physical-device acceptance (prohibited for agents), iOS compilation/execution
  (no Swift toolchain), instrumentation execution, and on-device install/upgrade of the signed
  artifact by the owner.

### Composition artwork — current counts (2026-12-08)

The counts in this section date from 2026-12-04. The artwork manifest has since been expanded by
the coverage workstream below; the current totals are **75 assets mapped to 76 canonical works**
(coverage 76/82,890 = 0.0917%) as recorded in
[COMPOSITION-ARTWORK-PROVENANCE.md](../../catalogue/COMPOSITION-ARTWORK-PROVENANCE.md) and
[artwork-coverage-report.json](../../catalogue/artwork-coverage-report.json). Everything else in this section
(mapping rules, optimisation, tests, scaling, the emulator rendering gap) still applies.

### Composition artwork — verification gap (reported, not waived)

The artwork manifest and assets are verified structurally (above), and the same `CompositionArtwork`
call sites were exercised on the emulator earlier in this session with the neutral placeholder
(catalogue rows and search panel, work detail hero, personal composition detail). **The six new
scans were not seen rendered on screen.** After that point the emulator on this host stopped working:
repeated `SIGSEGV` with the SwiftShader/`swiftshader_indirect` and `-gpu off` backends, then — after
a `-wipe-data` reset — a device that boots with `-gpu host`/`-gpu swangle` but stays `unauthorized`
because its ADB keys were lost with the wiped image and there is no display to accept the prompt.
Seeding `/data/misc/adb/adb_keys` directly into the userdata image did not restore authorization.
Emulator visual verification is therefore **not** claimed for the new artwork; the owner's device
check remains the acceptance step for how the images look.


## Catalogue replacement — curated top-100 composers (2026-12-05)

**Purpose.** Replace the bundled default composer set with the owner-specified 100 composers,
with verified MusicBrainz identities, their credited works, search aliases and portraits
(see `CURATED-TOP-100-CATALOGUE.md`).

**Scope.** Bundled catalogue asset (`musicbrainz-core-20261205`), composer selection JSON,
portrait manifest and images, acquisition/build/check scripts, bundled-catalogue JVM tests,
`quality.yml`/`verify-fast.sh` static gates, `docs/LICENSES.md`.

- [x] Acquisition script with per-request cache, UA and rate limiting
  (`scripts/fetch_curated_catalogue.py`).
- [x] All 100 names resolved to one MusicBrainz `Person` each, verified on name/alias tokens
  plus lifespan/area; reviewed MBIDs committed (`scripts/curated-composer-mbids.json`).
- [x] Composer-typed artist-work relationships only (91,222 credits) imported with work titles,
  types, disambiguations and aliases; no recordings/releases used as works.
- [x] 97 verified Wikidata/Commons portraits with full provenance; 3 gaps documented, no
  fabricated images, no orphaned files (53 retired-portrait files deleted).
- [x] Bundle rebuilt to the exact Room v2 compact schema: 100 artists, 82,896 works, 82,949
  credits, FTS4 search, tokens, CC0 provenance, `user_version` 2.
- [x] Retired the previous snapshot asset and updated every hardcoded bundle path.
- [x] Re-pinned the reviewed bundle (`scripts/curated-catalogue-pin.json`).
- [x] New static gate `scripts/check_curated_composers.py` wired into `quality.yml` and FAST.

**Verification (executed).**

- `check_curated_catalogue.py --write-pin` — PASS; `check_curated_composers.py` — PASS,
  0 problems.
- `:app:testDebugUnitTest` — **405 tests, 0 failures/errors/skips**, including the new
  "bundled artists are exactly the curated composers with their MBID" test.
- Signed release APK — 39,345,960 B, `0.18.0`/18, trusted V2 cert, single catalogue entry;
  `check_curated_apk.py` PASS; database 82,952,192 B (< 100 MB).
- `PRAGMA integrity_check` `ok`, `foreign_key_check` clean, `user_version` 2.

**Not executed.** On-device/emulator install, upgrade, backup/restore and visual review of the
new portraits/search; instrumentation has no disposable target here and the owner's phone was
not accessed. Historical personal data was untouched (no personal database or backup opened).

## 0.18.0 UX redesign and QA — 2026-12-08

**Scope.** The owner-specified UX fixes and visual identity work across Home, Activity,
Library, Studio and Profile, the shared KMP activity domain, plus composition artwork and the
verification that followed.

- [x] Rewards unlock immediately when the weekly goal is met, in the still-open week
  (`ActivityRewards.goalReached`; `eligible` kept as a source-compatible iOS shim).
- [x] Home: Continue-practicing hero with direct practice navigation, empty state, explicit
  streak units, one weekly summary, Settings reachable from Home.
- [x] Activity: single goal-rule sentence, EN/CS plurals, minutes-based heatmap intensity,
  48 dp targets, locked-reward preview, distinct unlocked/claimed states.
- [x] Library: real composition artwork with a neutral placeholder (never a composer portrait),
  `Stage n of 4 · label` progress, `Composer · era · years` metadata.
- [x] Studio: labelled tool columns, selected composition, single status indicator.
- [x] Profile: badges above two secondary statistics, localized labels and default name.
- [x] 11 additional public-domain composition artwork assets with hash-pinned provenance.
- [x] Five defects found in visual QA and fixed (preview/grant week key, hero artwork
  resolution, unlabelled weekly streak, Studio label casing, claim-dialog button wrap).

**Verification (executed).**

- `scripts/verify-fast.sh` — **FAST PASS** (20 s); `scripts/verify-integration.sh` —
  **INTEGRATION PASS** (120 s).
- `:app:testDebugUnitTest` — **414 tests, 0 failures**; `:activity-domain:jvmTest` —
  **63 tests, 0 failures**; `:app:lintDebug` — **0 errors, 65 warnings**;
  `:app:assembleDebug` / `:app:assembleDebugAndroidTest` — BUILD SUCCESSFUL.
- `check_localization.py` (1,140 resources), `check_ui_literals.py` (5 audited literals),
  migrations, backup fixtures, history paging and both curated-catalogue checks — PASS.
- Disposable emulator instrumentation (`gould018-verify`, API 36, `ro.kernel.qemu=1`):
  affected classes `ActivityRepositoryTest`, `ActivityGoalEditorUiTest`, `AppLanguageTest` —
  **21 tests, 0 failures**. Full connected suite — **321 tests, 38 failures, 13 skipped**;
  the identical failures reproduce on a pristine `HEAD` worktree (**320 / 39 / 13**, all in
  the Stage 3/4 catalogue and Studio backup suites), so no failure is introduced here and one
  previously failing test now passes.
- Reward end-to-end on the real UI: locked preview → immediate unlock at 3/3 without waiting
  for Monday → claim → persisted after restart → no second claim; preview and grant name the
  same cosmetic. See `VISUAL-QA.md` and `visual-qa-final/`.
- Signed release APK rebuilt with the publication init script:
  `build/release-artifacts/Gould-0.18.0-release.apk`, 50,829,286 bytes, SHA-256
  `eb8678e9cf99373d51d0ea2e19777f55612126192a8de7cd44da2f7b2c884a05`, `com.opus.piano`,
  `0.18.0`/18, not debuggable, R8 mapping present, V2 cert `53eface4…d59e`; it installs,
  launches and preserves data on an in-place `-r` update.

**Not executed.** iOS build/tests (no macOS host, outside this task); owner physical-device
acceptance (agent device access is prohibited); a minutes-gated goal driven through the UI
(new minutes goals only take effect the following Monday — covered by domain/repository tests
and `ActivityRepositoryTest` instead).

## Composition artwork coverage + catalogue quality audit — 2026-12-08 (Workstreams B & C)

**Purpose.** (B) expand verified, work-specific composition artwork toward the 75%-of-valid-canonical-works
target, without ever padding coverage with portraits, placeholders or unrelated art; (C) audit the
canonical catalogue for duplicates/placeholders and apply only high-confidence safe cleanup.

**Scope.** Catalogue source data (`build/curated-018/dataset.json`, bundled
`musicbrainz-core-20261205/{catalogue.dbz,manifest.json}`), artwork assets + manifest, provenance
docs, and their scripts (`fetch_composition_artwork.py`, `build_curated_bundle.py`,
`audit_canonical_catalogue.py`, `check_curated_catalogue.py`, `verify-fast.sh`,
`quality.yml`). No Compose/UI/theme, app-id, version or signing changes; personal `opus.db`,
backups, repertoire/favorites/history/user compositions untouched.

### Workstream C — catalogue quality audit and cleanup

- [x] Structured audit script `scripts/audit_canonical_catalogue.py` producing
  KEEP/MERGE/EXCLUDE decisions with evidence and High/Medium/Low confidence; report at
  `docs/catalogue/catalogue-quality-audit.json`.
- [x] High-confidence exclusions applied only: **6 MusicBrainz placeholder works** excluded
  (`scripts/catalogue-exclusions.json`); bundle rebuilt offline from the cached snapshot
  (`--snapshot 20261205-012900 --retrieved-at 2026-12-05T01:29:00Z`) and re-pinned
  (`curated-catalogue-pin.json`). Entities 82,996 → **82,890 canonical works** (bundle 82,890).
- [x] Medium/low candidates **not** auto-applied: 22 medium + 13 low kept for review; 2 MERGE
  groups kept as review items; the Bartók *Allegro barbaro* pair kept as legitimate duplicates;
  the 444 "catch-all for arrangements" works never excluded.
- [x] `audit_canonical_catalogue.py --check` gate added to `scripts/verify-fast.sh` and
  `.github/workflows/quality.yml`.

### Workstream B — composition artwork coverage

- [x] `fetch_composition_artwork.py` extended: live PD verification through the Commons
  `extmetadata`, portrait guards, required provenance fields (work id, asset, source URL, title,
  creator, licence, attribution, SHA-256, notes), coverage reporting, `--add` flow, and
  backfill of the missing provenance fields on the legacy entries.
- [x] **58 new verified assets** added across six hand-reviewed search passes (~400 candidate
  files listed): manifest now **75 assets / 76 canonical works**, `--report` → `ok: true`,
  0 problems. Every accepted image is a public-domain document of the *exact* work (first-edition
  title page/cover, autograph manuscript, or score page); every candidate was checked by hand
  against its Commons file page, and `--add` re-verifies licence, author and portrait guards live
  before download. WebP (quality 72, ≤1024 px, metadata stripped); no verified asset downgraded;
  the legacy manifest entries were backfilled with their missing provenance fields.
- [x] Coverage **18/82,890 = 0.0217% → 76/82,890 = 0.0917%**. The 75% target (62,168 works) is
  **not attainable**: the catalogue is dominated by still-in-copyright twentieth-century works and
  Commons holds no work-specific image for most pieces. Gap reported honestly (62,092 works) in
  [artwork-coverage-report.json](../../catalogue/artwork-coverage-report.json); no coverage was faked.
- [x] Full provenance chain re-verified end-to-end: **76/76 shipped assets match a fresh
  download + re-encode of their recorded Commons file, 0 failed**.
- [x] Regression tests added: `scripts/test_audit_canonical_catalogue.py` +
  `scripts/test_composition_artwork.py` — **25 tests, all pass**, wired into `quality.yml`;
  `verify-fast.sh` detail string now includes `canonical-audit`.
- [x] Docs: [COMPOSITION-ARTWORK-PROVENANCE.md](../../catalogue/COMPOSITION-ARTWORK-PROVENANCE.md) rewritten with
  all 75 asset rows (stale 96,424-work baseline corrected to 82,890) and the selection/rejection
  rules; this checklist and the coverage report updated.

**Verification (executed 2026-12-08).**

- `scripts/verify-fast.sh` — **FAST PASS 23 s**, audit line written to
  `docs/planning/gould-0.18/verification-audit.jsonl`, `@99ca9f0-dirty` (all changes uncommitted,
  as required).
- `audit_canonical_catalogue.py --check` — PASS: 0 high / 22 medium / 13 low candidates.
- `fetch_composition_artwork.py --report` — `ok: true`, 0 problems, 76 works / 75 assets,
  coverage 0.0917%.
- Provenance chain script — **76 verified / 0 failed**.
- Python regression tests — **25/25 pass**.

**Not executed.** Instrumentation/emulator rendering of the new scans (no working Android target
on this host — see the verification gap above; the owner's device check remains the visual
acceptance step), physical-device acceptance (prohibited for agents), iOS build. **No commit,
push, merge, tag or publish was performed** — all changes remain uncommitted in the worktree
branch `gould-0.18/composition-artwork-catalogue-cleanup`.

### Interface refinements — composer profile, catalogue tools, independent Catalogue filter

Purpose: finish the owner-reviewed interface polish on top of the merged
`gould-0.18-ui-fixes` branch (B+C catalogue/artwork merge at `5ec3051`).

- [x] **Composer profile cleanup** — the Discover artist detail no longer shows the internal
  `Source type: Person` row (the `type` field is excluded from artist essentials) and no longer
  shows the `Sources & credits` disclosure; `ComposerScreen` likewise drops `ProfileCredits` and
  its Overview button. Metadata, provenance and the catalogue/tooling records are unchanged.
- [x] **Advanced Catalogue Tools removed from the UI** — the correction/advanced disclosure block
  in `DiscoverScreen` (the only user-facing entry point) is deleted. `CataloguePresentation`
  correction data, strings and audit scripts are retained for review tooling only.
- [x] **Independent Catalogue filter** — `CatalogueFilterSelection` (with a custom saver) is owned
  by `RepertoireScreen`, rendered as a header `Filter` button in the Catalogue tab only, and passed
  into the embedded `DiscoverScreen`; Repertoire keeps its combined `Filter & Sort`. Filter
  selections count as an active query (`effectiveActive`) so filtering works on blank-query
  browsing, together with search, category tabs and paging. State is per tab and does not leak.
- [x] `DiscoverRepository.filters(context)` calls `prepareLocalOnce(context)` so the Catalogue
  filter is usable immediately after first install instead of staying disabled.
- [x] Tests: `CatalogueFilterSelectionTest` (5 JVM tests) and `LibraryCatalogueFilterUiTest`
  (3 instrumentation tests: header visibility per tab, independent state, search + filter, paging).

**Verification (executed 2026-12-09, merged branch `gould-0.18-ui-fixes`).**

- `scripts/verify-fast.sh` — **FAST PASS 25 s** (canonical audit: 82,990 external identities,
  integrity ok, 0 high / 22 medium / 13 low).
- `scripts/verify-integration.sh` — **INTEGRATION PASS 103 s**; full JVM suite **436 tests, 0
  failures**; lint **0 errors / 72 warnings**; instrumentation APK compiled.
- Instrumentation on a disposable API 36 emulator (`ro.kernel.qemu=1`): `LibraryCatalogueFilterUiTest`
  **3/3 pass**, `LibraryHomeNavigationUiTest` **3/3 pass**, `Stage7aCatalogueBootstrapTest` **1/1 pass**.
- **Pre-existing failures, not caused by this work** (reproduced at merge commit `5ec3051` with the
  refinements stashed): `DatabaseSimplifierUiTest.sharedLibraryRowOpensTheSameCanonicalDetailInBothThemesAndLargeType`
  ("Missing visible shared catalogue title") and `DiscoverEditorialAcceptanceTest` (asserts an
  "Advanced catalogue tools" control that the search screen never exposed). Both are left unfixed
  and reported as pre-existing.
- Visual QA on the emulator (screenshots in `build/reports/gould-0.18-qa/final/`): Gold, Olive, Rose
  and Slate, light and dark; Home, Activity heatmap (day numbers, low/medium/high, amber day-off,
  red miss, neutral future), Library Repertoire `Filter & Sort`, Library Catalogue with the new
  independent `Filter` menu, composer profile, Studio, Profile and Settings. Gold/Olive/Slate show
  no unintended pink accents. Two works with new artwork were opened in-app (`Bolero in A minor,
  op. 19`, `12 New Etudes: Book 2, no. 3. Nocturne`) to check aspect, cropping and correct work.
- Signed release APK built locally: `app/build/outputs/apk/release/app-release.apk`, 53,963,298
  bytes, SHA-256 `609f5d32b04ad8fe15139247466ac9fb8405fc22c5981a8751532f9d105ac35c`, certificate
  SHA-256 `53eface4978f03dd7f0d7f1eb97ab94eed97055fe04a2a0fab9a7f280141d59e`, `versionName 0.18.0
  / versionCode 18`, non-debuggable, R8 mapping written; installed with `adb install -r` over the
  debug build (same certificate) and launched with practice data, repertoire and heatmap intact.
- **Not executed.** Owner physical-device acceptance (agents must not touch the owner's phone);
  no push, merge to `main`, tag, GitHub Release or publication was performed.

## Bach catalogue, composer profiles and work movements — 2026-12-09

Purpose: implement the owner-requested Bach catalogue and composer-profile
experience, with a reusable Work → Movement hierarchy and per-movement learning
state, from the references in `docs/bachprofile/`. Details and provenance are in
[BACH-CATALOGUE.md](../../catalogue/BACH-CATALOGUE.md).

- [x] Curated manifest with 200 works, 400 movements, Notebook 1722 and 1725 as
  separate collections and 53 collection entries; generator, checker and 12 data
  tests; unique ids/BWV, set coverage, arrangement and doubtful flags validated.
- [x] Composer profile content below the unchanged Bach header: bio, essentials,
  collection cards with public-domain scans, two-column work grid.
- [x] Work detail and movement popup with four user-set states, independent time
  and history, state counts and grid position preserved on close.
- [x] Additive Room migration 14 → 15 (`movement_progress`,
  `movement_session_links`), exported schema 15, backup format 10 with a
  `movements` section; versions 5–9 still import.
- [x] English and Czech strings; action state changes and added sessions appear in
  the journal through the existing repository path.
- [x] Tests: `BachCatalogueTest` 10/10 JVM, `BachMovementTest` 6/6 instrumentation,
  `scripts/verify-fast.sh` FAST PASS.

**Verification.** FAST PASS 25 s; instrumentation on one disposable API 36
emulator (6/6); emulator visual QA of profile, collection, 2- and 31-movement work
detail, movement popup, state change and added session in light and dark palettes.
Pre-existing failures reproduced at `f6102f9` are unchanged: four
`StudioBackupTest` media-archive tests and the v5 journal-hash assertion in
`Stage3bBackupTest`. Not executed: owner physical-device acceptance.

**Status.** Implementation and local verification complete. Changes remain
uncommitted on `gould-0.18-ui-fixes`; no push, merge or release was performed.

## Bach catalogue audit — removal of superseded bundled duplicates (2026-12-09)

**Purpose.** The curated Bach catalogue replaced the generic MusicBrainz Bach
works on the composer profile, but the shipped bundle still listed 6,318 Bach
works, including a generic duplicate of almost every curated work. Audit the two
datasets and remove only the superseded duplicates.

**Scope.** `scripts/audit_bach_catalogue.py` (new), `scripts/bach-superseded.json`
(new reviewed list), `scripts/build_curated_bundle.py`,
`scripts/audit_canonical_catalogue.py`, `scripts/curated-catalogue-pin.json`,
the rebuilt `musicbrainz-core-20261205/{catalogue.dbz,manifest.json}`, and
`docs/catalogue/BACH-CATALOGUE-AUDIT.md`. No app source, Room schema, migration, backup format
or user database change.

- [x] Comparison of all 6,318 bundled Bach works with the canonical 200: 899 share
  a BWV, 5 are artwork sources, 894 are superseded duplicates, 5,419 are
  out-of-scope works (cantatas, organ, vocal, appendix) and 49 Notebook/appendix
  works stay.
- [x] Reviewed removal list with per-record evidence; the builder validates
  action, confidence, BWV match, artwork protection and dataset presence, and
  drops the whole normalised-title group so a MusicBrainz sibling cannot return.
- [x] Bundle rebuilt from the pinned snapshot: 82,890 → 81,996 works, 82,943 →
  82,049 credits; asset 29,764,550 → 29,407,338 bytes; pin re-recorded.
- [x] Curated catalogue checked for duplicate ids/BWV/titles/collections/
  movements and broken or mismatched collection links: none.
- [x] No Notebook or other-composer work removed; 5 artwork-source rows kept so
  curated artwork still resolves.
- [x] User practice history, pieces, sessions, favourites, journal, movement
  progress and backups untouched (bundle-only change).

**Verification.** `audit_bach_catalogue.py --check` PASS (0 superseded left, 5
artwork and 49 notebook records retained); `audit_canonical_catalogue.py --check`
PASS; `check_curated_catalogue.py` PASS against the new pin;
`check_curated_composers.py` PASS; `check_gould_bach_catalogue.py` PASS and its
data tests **12/12**; `check_migrations.py` **v1 → v15 PASS** (legacy rows kept,
new tables empty, Room export matches); `check_backup_fixtures.py` PASS.
Focused JVM catalogue/database tests (`com.opus.piano.catalogue.*`,
`com.opus.piano.data.catalogue.*`, `com.opus.piano.Catalogue*`) — **102 tests,
0 failures** after replacing the pagination test's Goldberg query (its ten
"results" were the removed duplicates) with `sonata`, which still asserts 20
distinct results across two pages. `scripts/verify-fast.sh` — **FAST PASS 25 s**,
full JVM suite green. Not executed: owner physical-device acceptance; no
APK/emulator run for this data-only change.

**Status.** Local changes only on `gould-0.18-ui-fixes`; no commit, push, merge,
tag or release.

## Repertoire work integration — 2026-12-10

**Purpose.** Make the canonical Bach Work the Repertoire unit, so a user adds and opens a whole
work and reaches exactly the same Work detail (artwork, composer, movement grid, states and
popup) as from the composer profile.

**Scope.** `BachCatalogue.kt`, `Movements.kt`, `BachScreens.kt`, `RepertoireScreen.kt`,
`OpusApp.kt`, two instrumentation test classes and planning/QA documentation. No Room schema,
migration, backup format or user data change.

- [x] Add an entire work from the Work screen; show **In repertoire** once saved.
- [x] Canonical work identity and duplicate guard via the unique `pieces.catalogWorkId` index;
  repeat adds return the existing entry.
- [x] Repertoire rows resolve title/composer/BWV/artwork from the curated work and derive the
  four-state overall state from movements (`overallWorkState`).
- [x] Movement practice time and recency in the row come from `movement_session_links`.
- [x] Both entry points navigate to the shared `Routes.BACH_WORK` / `BachWorkScreen`; no second
  detail screen. Renaming a canonical work entry is disabled; delete remains available.
- [x] Single-movement works (BWV 772) are one stable practice unit, so they have the same state,
  detail grid and popup.
- [x] Existing pieces, sessions, favourites, journal, movement rows and backups preserved.

**Verification.** `verify-fast.sh` **PASS 25 s**; `verify-integration.sh` **PASS 129 s**;
full JVM suite **448 tests, 0 failures**; instrumentation on the disposable API 36 emulator
**12/12** (`BachMovementTest` 10, `BachRepertoireUiTest` 2); Bach catalogue audit
`--check` PASS; migrations v1→v15 and backup fixtures PASS. Visual QA captured Gold, Olive,
Rose and Slate in light and dark; row and work detail inspected in Gold light/dark plus all
eight rows. Not executed: owner physical-device acceptance (owner-only).

**Status.** Complete in source on `gould-0.18-ui-fixes`, pending commit/merge and the
prerelease build described in `docs/catalogue/REPERTOIRE-WORK-INTEGRATION.md`.

created by stokonn with love <3

## Chopin composer profile and curated catalogue — 2026-12-10

**Purpose.** Give Chopin the same curated profile, Work detail and Movement components as Bach,
with Chopin as data rather than a parallel UI, without changing Bach's design.

**Scope.** `data/catalogue/ComposerCatalogue.kt` (generalised from `BachCatalogue.kt`),
`ui/ComposerCatalogueScreens.kt` (generalised from `BachScreens.kt`), `DiscoverScreen.kt`,
`RepertoireScreen.kt`, `OpusApp.kt`, `assets/chopin/chopin-catalogue.json`, the Chopin
builder/checker/tests, `ChopinCatalogueUiTest`, and five localized/UI strings. No Room schema,
migration, backup format or user data change; no Bach content change.

- [x] One data-driven catalogue pipeline serves Bach and Chopin; `ComposerCatalogues` resolves
  composer, Work and collection by id.
- [x] Chopin profile reuses the unchanged portrait hero, biography, essentials, collection cards,
  Works grid and the shared Work detail / movement grid / popup / four states.
- [x] Curated Chopin catalogue: 124 works, 202 movements, 18 categories; Op. 28 = 24 preludes;
  Opp. 10/25 = 12 études each; four separate Ballades; three four-movement sonatas.
- [x] Explicit publication state (64 lifetime, 12 posthumous, 48 without opus) and attribution
  (111 confirmed, 1 probable, 8 uncertain, 3 doubtful, 1 disputed).
- [x] 17 works use bundled, provenance-checked Chopin artwork with an opus match check; the rest
  use the neutral placeholder. Four documented collections.
- [x] Repertoire resolves curated Chopin Works through the same row and shared Work route as Bach.
- [x] Manual movement practice accepts a user-chosen duration (1–1440 minutes), not a fixed one.
- [x] Catalogue composer rows no longer prefix the redundant "Composer" label; period and life
  years remain, and the composer page header keeps its label.
- [x] Checks added to `quality.yml` and `verify-fast.sh`; Chopin build, check and 16 Python tests
  pass; Kotlin catalogue tests (including the shared registry) pass.
- [x] Movement → Studio from the shared Work detail for Bach and Chopin; canonical ids are kept
  in the draft, queue select/remove/undo works, and completion writes per-movement links.
- [x] Room v15 → v16 additive movement-link migration; old links keep their session duration and
  old backups normalize to the same credited time. No session, journal, Repertoire or user row is
  rewritten.
- [x] Generic bundle cleanup: 22 superseded Chopin records removed (563 → 541 credited works),
  73 artwork/movement/arrangement/uncertain records protected, and the regression audit wired into
  `verify-fast.sh` and `quality.yml`.
- [x] Release asset recompression kept every portrait and artwork but reduced the release APK from
  54.0 MB to 48.76 MB, below the 50 MB target.

**Verification.** `scripts/verify-fast.sh` FAST PASS; mandatory release command
`clean assembleDebug testDebugUnitTest assembleDebugAndroidTest lintDebug` BUILD SUCCESSFUL with
463 JVM tests and 0 failures; Chopin/Bach/canonical audits PASS; migration, backup-fixture,
localization and curated-catalogue checks PASS. `ChopinCatalogueUiTest` and `ChopinVisualQaTest`
compiled but were **not executed**: the API 36 and API 37 emulator images crash during guest boot
on this host with KVM and TCG (evidence in `build/reports/gould-0.18-qa/`). No visual or
responsiveness conclusion is claimed. Owner physical-device acceptance was not performed.

**Status (2026-12-11 final stabilization).** Source, debug APK and an **unsigned** R8 release
APK are complete on the working tree; not committed, merged, tagged or published. A review of
all 269 entries found and fixed one defect: manual per-movement sessions linked with 0 credited
duration, so movement history and Work totals ignored them. New JVM regressions cover Work-state
derivation and Movement remove/re-add. Final executed checks: FAST PASS (463 JVM tests, 0
failures), 112 Python tests PASS, lint 0 errors / 156 warnings, debug plus unsigned release build
successful, instrumentation compiled only. Production signing is unavailable (the configured
keystore certificate does not match the trusted fingerprint); owner physical-device QA was not
performed. Details in [the cleanup record](../../maintenance/LEGACY-CLEANUP.md).

created by stokonn with love <3
