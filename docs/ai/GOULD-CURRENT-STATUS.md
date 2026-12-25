# Gould current status

## Repository state — December 25, 2026

- **Latest official release:** Gould **0.19.0**, GitHub pre-release (not Stable),
  application ID `com.opus.piano`, versionCode 19, versionName `0.19.0`.
  Release notes and asset details are in
  [docs/releases/GOULD-0.19.md](../releases/GOULD-0.19.md) and the README.
- **Unreleased development version:** Gould **0.20.0** is under development and
  has not been officially released. The current source defines versionCode 20
  and versionName `0.20.0` (or `0.20.0-dev` without `-PgoldbergStable=true`).
  The `v0.20.0` tag and local development APK are preserved, and the GitHub
  release entry is a draft. Development notes and asset details are in
  [docs/releases/GOULD-0.20.md](../releases/GOULD-0.20.md). The 0.20 work separates
  current progress, long-term history and continuity; clears floating navigation
  from long lists; moves dense Activity text into info popups; applies card
  tokens to Library controls and About actions; makes cosmetics and composer
  profiles show real effects and honest empty states; and adds Support on Ko-fi.
- **Architecture:** local-first Android Compose/Room app (`opus.db`, Room schema 16)
  with a separate disposable bundled catalogue (`gould-catalogue-v3` package:
  100 composers, 324 curated works, 602 movements, 6 collections), curated
  Bach/Chopin profiles built from that store, `:activity-domain` Kotlin
  Multiplatform rules (JVM + iOS targets) and the native SwiftUI `iosApp/`
  consuming the same v3 package. Backup format 10 (journal schema 15) remains
  current with readers for formats 1–9. Gould operates no product backend, BFF,
  admin API or community database.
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
- **Latest executed host verification (2026-12-24, 0.20.0 working tree):**
  `scripts/verify-release.sh` PASS in 149 s (clean policy build, JVM suites,
  `:activity-domain:jvmTest`, instrumentation compilation, lint and all shared
  static checks); 507 app JVM tests / 68 classes and 63 activity-domain tests /
  4 classes with 0 failures, 0 errors, 0 skipped; lint 0 errors / 191 warnings;
  105 Python tests and all shared static checks PASS (`check_gould_catalogue_v3`
  SHA-256 `65f21991e7595c42a3d3122aea8f3baaab7a14e9f05a54def3f5d24c674519d3`).
  Local development APK built with `goldbergStable=true` and the documented signing
  init script: `Gould-0.20.0-release.apk`, 20,203,099 bytes, SHA-256
  `e0e6875b6eaf949c04bfc2eaf900636a428ffaf4e0e1bd6f208ebed99adcde24`,
  versionCode 20 / versionName 0.20.0, not debuggable/testOnly, V2 certificate
  SHA-256 `53eface4978f03dd7f0d7f1eb97ab94eed97055fe04a2a0fab9a7f280141d59e`,
  ZIP integrity OK.
- **Verification boundaries:** Android instrumentation compiles in CI but execution
  requires an explicitly identified disposable emulator. The 0.20 host emulator
  (`gould020-verify`) exited during guest boot before boot completed, so APK
  installation, launch, instrumentation and visual review were **not executed**.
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
