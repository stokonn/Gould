# Gould current status

## Repository state — December 17, 2026

- **Latest published release:** Gould **0.18.0**, GitHub pre-release (not Stable),
  application ID `com.opus.piano`, versionCode 18. Release notes and asset details
  are in [docs/releases/GOULD-0.18.md](../releases/GOULD-0.18.md) and the README.
- **Current source:** `app/build.gradle.kts` defines versionCode 19 and
  versionName `0.19.0-dev` (or `0.19.0` with `-PgoldbergStable=true`). It contains
  the unreleased card-style appearance redesign, layout/visibility/metrics
  customization, unified streak rules and expanded achievement registry. No 0.19
  release, tag or publication exists.
- **Architecture:** local-first Android Compose/Room app (`opus.db`, Room schema 16)
  with a separate disposable bundled catalogue (`catalogue.dbz`), curated Bach and
  Chopin JSON catalogues, `:activity-domain` Kotlin Multiplatform rules (JVM + iOS
  targets) and the native SwiftUI `iosApp/`. Gould operates no product backend,
  BFF, admin API or community database.
- **Repository infrastructure:** verification is version-independent. Run
  `scripts/verify-fast.sh`, `scripts/verify-integration.sh` or
  `scripts/verify-release.sh` (decision matrix: [docs/VERIFICATION-MATRIX.md](../VERIFICATION-MATRIX.md)).
  Shared static checks are in `scripts/check_static.sh`; every run appends an audit
  entry (application version, commit, timestamp, tier, status, hashes) to
  [docs/verification/verification-audit.jsonl](../verification/verification-audit.jsonl).
  Scripts are classified in [scripts/README.md](../../scripts/README.md).
- **Documentation:** catalogue provenance and audits are under
  [docs/catalogue/](../catalogue/); release notes under [docs/releases/](../releases/);
  historical checkpoints, verification/QA records and audit trails remain under
  `docs/ai/`, `docs/planning/`, `docs/verification/` and `docs/maintenance/`; the
  card-style verification report and its 144 screenshots remain under
  [docs/design/](../design/); maintenance history is in
  [docs/maintenance/LEGACY-CLEANUP.md](../maintenance/LEGACY-CLEANUP.md).
- **Latest executed host verification (2026-12-17 cleanup worktree, base `21d1ffa`):** `verify-fast.sh`, `verify-integration.sh` (now including shared static checks) and `verify-release.sh` PASS; 516 app JVM tests and 63 activity-domain tests, 0 failures; `assembleDebug`, `assembleDebugAndroidTest` and `assembleRelease` BUILD SUCCESSFUL; lint PASS; 100 Python tests and all shared static checks PASS. Instrumentation execution, signing and physical-device acceptance were not performed.
- **Verification boundaries:** Android instrumentation compiles in CI but execution
  requires an explicitly identified disposable emulator. Owner physical-device
  acceptance on the Samsung Galaxy A55 is performed only by the owner; agents must
  never access the phone. Signing/publication remain owner-approved gates.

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
