# Gould 0.20.0 — implementation checklist

Date: 2026-12-24 · Updated: 2026-12-31 · Version 0.20.0 · versionCode 20

Status: unreleased development version. Gould 0.19.0 is the latest official release.

## Completed

- [x] Shared info popup, card button and floating-navigation clearance components.
- [x] Activity: remove subtitle; goal, Additional Quest, freeze and heatmap info popups; reward row; Legend; freeze balance; streaks only.
- [x] Library: card-token search and category controls; compact icon-only Catalogue filter; retained filter state.
- [x] Settings: correct icons; even grouped-card spacing; Google panel; card-style About actions; Support on Ko-fi; bottom clearance.
- [x] Floating-navigation clearance on Library, Achievements, Badge detail, Cosmetics, Settings and Appearance only.
- [x] Statistics: Home current progress (Today + This week default), Profile long-term figures, real seven-day chart, Activity continuity.
- [x] Unified session + manual-entry calculations for Home and Profile chart.
- [x] Cosmetics: visible frame ring; full profile-card background; real previews; category labels; remove action; Graph chart accent (Avatar emblem category removed in the final 0.20.0 development update).
- [x] Composer profiles: factual birth/death/period fallback; honest no-biography and no-works states; hide empty collection sections.
- [x] EN/CZ resources, plurals and placeholders.
- [x] Unit tests updated/added; instrumentation tests updated and compiled.
- [x] Version 0.20.0 / 20; development notes, README, Wiki and handoff updated with the release-status correction that keeps 0.20.0 unreleased.

### 2026-12-31 final audit (0.20.0)

- [x] Studio action bar reserves the shared floating-navigation clearance so Continue/Start, Record audio and Finish/Evaluate are never covered by the floating panel; scroll content no longer reserves clearance a second time.
- [x] Avatar cosmetic category and symbols removed completely; legacy backups/profiles sanitized on restore and startup; retired grants keep valid history timestamps; regression tests added.
- [x] Version 0.20.0 / versionCode 20 kept unchanged.

### 2026-12-29 follow-up (remaining approved areas)

- [x] Unified customization destination with six sections; Home/Profile collage editor shares real production cards and preview; cards removable/restorable/reorderable with width and minimum height; layout and statistics use Save/Cancel draft with unsaved dialog; themes, card style, typography, cosmetics, profile details, favorite composers and badge showcase apply immediately; at most two statistics per screen.
- [x] Backup format 11 with explicit Home/Profile layouts and canonical statistics; formats 1–10 remain readable; earned themes stay permanent; existing backup fixtures and v10 compatibility preserved.
- [x] Exact work identity resolver (canonical CID, legacy curated id, identity-link evidence; never composer or title); Goldberg Variations, Chopin Op. 27 and Nocturne no. 20 covered by tests; composer links from work detail; single-unit works show whole-work wording, never "Part 1 of 1".
- [x] "Your practice" redesigned in `CompositionScreen`; movement-linked sessions join work history and the catalog history destination; `historyPage` includes movement links.
- [x] Artwork coverage: 22 hash-verified work-specific images + 302 hash-verified credited composer-portrait fallbacks = 324/324 curated works; credit dialog on work/composition/movement detail; 54 unresolved legacy assets retained but not shown; `check_artwork_coverage.py` added to shared checks; dated report in `docs/catalogue/GOULD-020-ARTWORK-COVERAGE.md`.
- [x] Catalogue filter square Surface frame removed; bare icon-only IconButton matches Repertoire.

## Verification — 2026-12-24

- FAST: initial new-test assertion failed; focused `RedesignTest` passed after correction.
- INTEGRATION: PASS in 144 s.
- RELEASE host gate: PASS in 149 s.
- JVM: 507 app tests / 68 classes; 63 activity-domain tests / 4 classes; 0 failures.
- Lint: 0 errors, 191 warnings.
- Signed APK: `Gould-0.20.0-release.apk`, 20,203,099 bytes,
  SHA-256 `e0e6875b6eaf949c04bfc2eaf900636a428ffaf4e0e1bd6f208ebed99adcde24`.
- Trusted V2 certificate SHA-256:
  `53eface4978f03dd7f0d7f1eb97ab94eed97055fe04a2a0fab9a7f280141d59e`.

## Verification — 2026-12-29

- RELEASE host gate: PASS in 173 s from clean commit `5c6aa90`; clean policy build, JVM suites, `:activity-domain:jvmTest`, instrumentation compilation, lint and all shared static checks.
- JVM: 517 app tests / 70 classes; 63 activity-domain tests / 4 classes; 0 failures, 0 errors, 0 skipped.
- Lint: 0 errors, 208 warnings.
- Static checks: PASS, including artwork coverage 324/324 (22 work-specific + 302 credited portrait fallbacks), 1,455 EN/CZ resources and 105 Python tests.
- Signed APK: `Gould-0.20.0-release.apk`, 20,252,575 bytes,
  SHA-256 `3623135c7b3c3b10f03d3e566d51730315840282416f10b8d3465d9e10005087`.
- APK metadata: package `com.opus.piano`, versionCode 20, versionName 0.20.0, minSdk 30, target/compile SDK 37, no `debuggable` or `testOnly`; V2 signature verified with trusted certificate `53eface4978f03dd7f0d7f1eb97ab94eed97055fe04a2a0fab9a7f280141d59e`; `unzip -t` clean.
- Offline release attempt failed only because `org.jetbrains.kotlin:compose-group-mapping:2.4.21` was not cached; the dependency-resolving build succeeded.

## Verification — 2026-12-31

- RELEASE host gate: PASS in 164 s from clean commit `daffeb3`; clean policy build, JVM suites, `:activity-domain:jvmTest`, instrumentation compilation, lint and all shared static checks.
- JVM: 520 app tests / 71 classes; 65 activity-domain tests / 5 classes; 0 failures, 0 errors, 0 skipped.
- Lint: 0 errors, 208 warnings.
- Static checks: PASS, including artwork coverage 324/324 (22 work-specific + 302 credited portrait fallbacks), 1,454 translatable EN/CZ resources and 105 Python tests.
- Signed APK: `Gould-0.20.0-final-audit.apk`, 20,252,127 bytes,
  SHA-256 `e8d890db5dc132ea68dcd372793e2f585fa94b6c3bc8b55d98290a5b6841abc4`.
- APK metadata: package `com.opus.piano`, versionCode 20, versionName 0.20.0, minSdk 30, target/compile SDK 37, no `debuggable` or `testOnly`; V2 signature verified with trusted certificate `53eface4978f03dd7f0d7f1eb97ab94eed97055fe04a2a0fab9a7f280141d59e`; `unzip -t` clean.
- Focused tests: `FloatingNavigationClearanceTest` and `ActivityBackupSanitizerTest` passed. One FAST script invocation with an unsupported comma test filter failed before running tests; the audit trail records that failure.

## Not executed

- APK install/launch: the 2026-12-24 `gould020-verify` AVD exited during guest boot; not attempted again on 2026-12-29.
- Android instrumentation runtime.
- Visual and accessibility review; no 0.20 screenshots captured; the 2026-12-29 UI changes were not visually inspected.
- iOS build/tests; no macOS/Xcode toolchain.
- Owner physical-device acceptance.

created by stokonn with love <3
