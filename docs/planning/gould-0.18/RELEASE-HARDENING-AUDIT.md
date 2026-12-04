# Gould 0.18.0 — release-hardening audit (2026-12-04)

Scope: quality hardening of the already-built 0.18.0 tree. No feature scope was added, and
`versionName`, `versionCode`, application id, database identity and signing key are unchanged.
Nothing was committed, pushed, tagged or published.

## 1. Issues fixed

- **Verification audit trail filed under the wrong version.** `scripts/verify-audit.py` defaulted to
  `docs/planning/gould-0.15/verification-audit.jsonl`, so every 0.18 FAST/RELEASE run was recorded
  as 0.15 evidence. The default now names the active version explicitly (`gould-0.18`) and remains
  overridable with `GOULD_AUDIT_FILE`.
- **Artwork mapped onto arrangement entities.** The manifest attached first-edition scans of the
  original works to eight MusicBrainz entities that represent arrangements or covers, identified by
  their disambiguation: Chopin "for guitar, Tárrega" and "arr. R. Pontinen & M. Frost", Debussy
  "for cello and piano", "orch. Stokowski" and "catch-all for arrangements", Beethoven
  "Arr: Steve Gray", Satie "simplified piano arrangement by Hans-Günther Heumann" and Bach "for piano
  left hand, Wittgenstein". Those ids are removed (15 → 7 canonical ids, all six assets still used)
  and `CompositionArtworkAssetsTest` now rejects a manifest entry whose entity is not a
  `composition` or whose disambiguation names an arrangement.
- **Unreferenced artwork could ship silently.** A new asset test asserts that every file under
  `assets/catalogue/artwork/` is referenced by the manifest and vice versa.
- **Hardcoded widget placeholder text.** `widget_annual_activity_wide.xml` carried literal
  "This year", "—" and "2026" strings. The title now uses `@string/widget_year_title`; the two
  runtime-populated slots start empty, so nothing unlocalised can ever be shown.
- **Dead resources.** 153 unused strings, one unused plural and the unused
  `layout/widget_weekly_activity_wide.xml` were removed (lint `UnusedResources`: 155 → 0). There are
  no `getIdentifier`/reflection lookups, so the compiler proves none of them was reachable.
- **Stale search benchmark.** `scripts/benchmark_catalogue_search.py` queried the v1
  `aliases.normalized`/`alias_fts` schema and failed with `no such table: alias_fts` against the
  shipped schema-v2 bundle, so its documented PASS could not be reproduced. It now mirrors the
  production `searchPage`/`suggestions` SQL (`search` + `search_fts`), asserts a page-level ranking
  invariant, and reports a cost breakdown.
- **APK catalogue guard could not validate the shipped bundle.** `scripts/check_curated_apk.py`
  hardcoded the 0.15 payload (89,123,721 bytes, 283,987,968-byte seed) and failed against the 0.18
  schema-v2 bundle. It now reads the reviewed `scripts/curated-catalogue-pin.json` and the bundle
  manifest, and passes against the rebuilt APK (payload `95c35aae…`, seed `b9fc482c…`).
- **Missing backup regression coverage.** No test round-tripped repertoire pieces, practice sessions,
  untimed `session_piece_links` or `favorite_composers`. `StudioBackupTest` gained
  `journalRestoresRepertoireHistoryPieceLinksAndFavourites`.

## 2. Issues requiring owner acceptance

- **The catalogue bundle has no SQLite statistics.** The packaged database contains no
  `sqlite_stat1`, so SQLite cannot see that `type='credit'` matches 96,781 of 96,781 relationship
  rows. The composer→work expansion in `suggestions()` therefore scans the whole credit index on
  every keystroke that matches a composer. Host measurement on the shipped bundle: **143 ms**; after
  `ANALYZE` the same query plans through `index_relationships_toKey` and takes **5.7 ms**
  (`ANALYZE` itself takes 45 ms). Applying this means regenerating `catalogue.dbz`, re-pinning the
  curated bundle and rebuilding the artifact, so it needs an explicit decision.
- **Artwork crop.** Scans are drawn with `ContentScale.Crop`. A portrait title page in the wide
  detail hero and a wide strip in a square row tile will show a centre slice. Whether that is
  acceptable, or whether `ContentScale.Fit`/letterboxing is preferred, is a visual judgement on the
  owner's device.
- **Gallery on screen.** The six new scans have still not been observed rendered (host emulator
  unusable, physical device out of bounds for agents). Only structural verification is claimed.

## 3. Issues intentionally deferred

- **19 `UseKtx`, 10 `UsableSpace`, 9 API-level `UnusedAttribute`, 6 `ModifierParameter`,
  5 `IconLauncherShape`, 3 `ConfigurationScreenWidthHeight`, 1 `ApplySharedPref`, 1 `InlinedApi`,
  1 `IconXmlAndPng`, 1 `IconDuplicatesConfig` lint warnings.** All advisory; the `ApplySharedPref`
  report is a false positive (the code deliberately uses `commit()` for durable writes), and
  `OPTION_APPWIDGET_SIZES` is a compile-time-inlined API-31 constant read through a nullable
  `Bundle` accessor, so API 30 falls back safely.
- **`BundledCompositionArtwork` cache granularity.** The decode cache is keyed by work id and bounded
  at 24 entries, so duplicate ids of one composition decode the same bytes separately. With six
  assets the reachable set is at most six bitmaps (~14 MB), so no change was made.
- **Search `searchPage` cost.** A first page costs ~110–150 ms on the host even for a zero-hit query,
  because the plan walks `index_entities_kind_title` to satisfy the ranking `ORDER BY`. It runs on the
  submitted search (not per keystroke), so it is documented rather than restructured.

## 4. Tests executed

- `./gradlew :app:compileDebugKotlin :app:assembleDebugAndroidTest :app:lintDebug` — PASS;
  instrumentation APK compiled (not executed).
- `./gradlew -PgoldbergStable=true -I docs/releases/goldberg-0.11-stable-signing.init.gradle
  :app:assembleRelease` — PASS, twice, byte-identical artifact.
- `bash scripts/verify-fast.sh` — **FAST PASS in 18s**; full JVM suite **405 tests, 0 failures,
  0 errors, 0 skipped**; audit line written to `docs/planning/gould-0.18/verification-audit.jsonl`.
- `python3 scripts/check_localization.py`, `check_ui_literals.py`, `check_agent_policy.py`,
  `check_admin_retirement.py`, `check_curated_apk.py` — PASS.
- `python3 scripts/benchmark_catalogue_search.py <extracted bundle>` — PASS, all ranking invariants
  true.
- `apksigner`/`aapt2`/ZIP inspection of the rebuilt APK — package, version, certificate, artwork
  digests verified.
- Not executed: instrumentation tests (no harness/emulator on this host), cold-start and memory
  measurement (`measure-startup.sh` requires a disposable emulator), and physical-device acceptance.

## 5. Remaining release blockers

None identified that are fixable inside this audit's rules. The two open decisions above (bundle
statistics, artwork crop) are quality items, not functional blockers, and the on-screen artwork check
remains an acceptance step for the owner's Galaxy A55.
