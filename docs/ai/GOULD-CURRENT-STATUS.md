# Gould current status

## Repository state — December 31, 2026

- **Latest official release:** Gould **0.19.0**, GitHub pre-release (not Stable),
  application ID `com.opus.piano`, versionCode 19, versionName `0.19.0`.
  Release notes and asset details are in
  [docs/releases/GOULD-0.19.md](../releases/GOULD-0.19.md) and the README.
- **Unreleased development version:** Gould **0.20.0** is under development and
  has not been officially released. The current source keeps versionCode 20
  and versionName `0.20.0` (or `0.20.0-dev` without `-PgoldbergStable=true`).
  The final 2026-12-31 audit fixes Studio action-bar clearance above the floating
  navigation panel, removes duplicate scroll clearance, and removes the Avatar
  cosmetic category and symbols completely, including legacy backup/local-data
  sanitization.
  The `v0.20.0` tag and local development APK are preserved, and the GitHub
  release entry is a draft. Development notes and asset details are in
  [docs/releases/GOULD-0.20.md](../releases/GOULD-0.20.md). The 0.20 work separates
  current progress, long-term history and continuity; clears floating navigation
  from long lists; moves dense Activity text into info popups; applies card
  tokens to Library controls and About actions; makes cosmetics and composer
  profiles show real effects and honest empty states; adds Support on Ko-fi; and
  (2026-12-29) unifies customization in a six-section collage editor, resolves
  exact work identity and movement-linked history, shows credible artwork for all
  324 curated works (22 work-specific + 302 credited portrait fallbacks), removes
  the square catalogue filter frame, and writes additive backup format 11 while
  still reading formats 1–10.
- **Architecture:** local-first Android Compose/Room app (`opus.db`, Room schema 16)
  with a separate disposable bundled catalogue (`gould-catalogue-v3` package:
  100 composers, 324 curated works, 602 movements, 6 collections), curated
  Bach/Chopin profiles built from that store, `:activity-domain` Kotlin
  Multiplatform rules (JVM + iOS targets) and the native SwiftUI `iosApp/`
  consuming the same v3 package. Backup format 11 (journal schema 15) is current
  with readers for formats 1–10; the additive layout/statistics change is
  non-destructive and earned themes remain permanent. Gould operates no product
  backend, BFF, admin API or community database.
- **Repository infrastructure:** verification is version-independent. Run
  `scripts/verify-fast.sh`, `scripts/verify-integration.sh` or
  `scripts/verify-release.sh` (decision matrix: [docs/VERIFICATION-MATRIX.md](../VERIFICATION-MATRIX.md)).
  Shared static checks are in `scripts/check_static.sh`; every run appends an audit
  entry (application version, commit, timestamp, tier, status, hashes) to
  [docs/verification/verification-audit.jsonl](../verification/verification-audit.jsonl).
  Scripts are classified in [scripts/README.md](../../scripts/README.md).
- **Documentation:** catalogue provenance and audits are under
  [docs/catalogue/](../catalogue/); release notes under [docs/releases/](../releases/);
  0.20 planning is in [docs/planning/gould-0.20/STAGE-CHECKLIST.md](../planning/gould-0.20/STAGE-CHECKLIST.md);
  redesign captures and provenance are under [docs/redesign/](../redesign/).
  Historical checkpoints, verification/QA records and audit trails remain under
  `docs/ai/`, `docs/planning/`, `docs/verification/` and `docs/maintenance/`; the
  card-style verification report and its 144 screenshots remain under
  [docs/design/](../design/); maintenance history is in
  [docs/maintenance/LEGACY-CLEANUP.md](../maintenance/LEGACY-CLEANUP.md).
- **Latest executed host verification (2026-12-31 final audit, clean commit `daffeb3`):**
  `scripts/verify-release.sh` PASS in 164 s (clean policy build, JVM suites,
  `:activity-domain:jvmTest`, instrumentation compilation, lint and all shared
  static checks); 520 app JVM tests / 71 classes and 65 activity-domain tests /
  5 classes with 0 failures, 0 errors, 0 skipped; lint 0 errors / 208 warnings;
  artwork coverage check PASS (324/324 curated works); 105 Python tests and all
  shared static checks PASS. Signed development APK `Gould-0.20.0-final-audit.apk`,
  20,252,127 bytes, SHA-256
  `e8d890db5dc132ea68dcd372793e2f585fa94b6c3bc8b55d98290a5b6841abc4`,
  versionCode 20 / versionName 0.20.0, not debuggable/testOnly, V2 certificate
  SHA-256 `53eface4978f03dd7f0d7f1eb97ab94eed97055fe04a2a0fab9a7f280141d59e`,
  ZIP integrity OK. Kept locally in `.gould-020-release/`; not published, tagged
  or attached to any GitHub release. An earlier 0.20.1 development verification run
  remains in the audit trail; its version identity was superseded by this audit.
- **Previous executed host verification (2026-12-29, clean commit `5c6aa90`):**
  `scripts/verify-release.sh` PASS in 173 s (clean policy build, JVM suites,
  `:activity-domain:jvmTest`, instrumentation compilation, lint and all shared
  static checks); 517 app JVM tests / 70 classes and 63 activity-domain tests /
  4 classes with 0 failures, 0 errors, 0 skipped; lint 0 errors / 208 warnings;
  artwork coverage check PASS (22 work-specific + 302 credited portrait fallbacks
  = 324/324 curated works); 105 Python tests and all shared static checks PASS
  (`check_gould_catalogue_v3` SHA-256
  `65f21991e7595c42a3d3122aea8f3baaab7a14e9f05a54def3f5d24c674519d3`).
  Local development APK built with `goldbergStable=true` and the documented signing
  init script (normal dependency resolution; an `--offline` attempt missed the
  uncached `compose-group-mapping:2.4.21` artifact):
  `Gould-0.20.0-release.apk`, 20,252,575 bytes, SHA-256
  `3623135c7b3c3b10f03d3e566d51730315840282416f10b8d3465d9e10005087`,
  versionCode 20 / versionName 0.20.0, not debuggable/testOnly, V2 certificate
  SHA-256 `53eface4978f03dd7f0d7f1eb97ab94eed97055fe04a2a0fab9a7f280141d59e`,
  ZIP integrity OK. The 2026-12-24 run remains in the verification audit trail.
- **Verification boundaries:** Android instrumentation compiles in CI but execution
  requires an explicitly identified disposable emulator.   The 2026-12-24 0.20 host emulator
  (`gould020-verify`) exited during guest boot before boot completed; the
  2026-12-29 run did not retry install/launch.   APK installation, launch,
  instrumentation runtime and visual review remain **not executed** for this 0.20.0 final audit.
  Owner physical-device acceptance on the Samsung Galaxy A55 is performed only by
  the owner; agents must never access the phone. The Swift/iOS build was not
  executed on this Linux host.
- **Legacy tool note:** `scripts/check_curated_apk.py` still targets the removed
  0.18 MusicBrainz `.dbz` bundle and is not part of the current gate; the v3 gate
  is `scripts/check_gould_catalogue_v3.py`.

## Active product constraints

- Keep application ID/namespace `com.opus.piano`, `opus.db`, `app/schemas/`,
  backup formats/fixtures, test fixtures, catalogue data/licensing and signing
  identity untouched unless an approved additive change requires otherwise.
- No destructive Room migrations or database recreation; no backup format change
  without explicit tested migration/compatibility work.
- Keep general tooling free of release-specific directories and hardcoded versions.
  Application version configuration lives only in `app/build.gradle.kts`.
- Never add coding agents as Git authors/co-authors; preserve human attribution and
  `created by stokonn with love <3`.

created by stokonn with love <3
