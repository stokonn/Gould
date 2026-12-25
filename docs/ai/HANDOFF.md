# Gould engineering handoff

Read [GOULD-CURRENT-STATUS.md](GOULD-CURRENT-STATUS.md), root
[AGENTS.md](../../AGENTS.md), [docs/VERIFICATION-MATRIX.md](../VERIFICATION-MATRIX.md)
and [docs/maintenance/LEGACY-CLEANUP.md](../maintenance/LEGACY-CLEANUP.md) first.

## Current state — December 25, 2026

- Latest official release: Gould **0.19.0**, GitHub pre-release (not Stable),
  versionCode 19 for `com.opus.piano`. Release notes are in
  [docs/releases/GOULD-0.19.md](../releases/GOULD-0.19.md).
- Current `main` contains the complete **unreleased 0.20.0 development source**,
  versionCode 20: separated Home/Profile/Activity statistics, a real seven-day
  Profile chart, floating-navigation clearance, Activity info popups and
  Additional Quest, card-token Library controls, compact Catalogue filter,
  visible cosmetics, factual composer profiles with honest empty states, and
  card-style About actions including Support on Ko-fi.
- Version 0.20.0 is under development and has not been officially released. Its
  GitHub release entry is a draft, and the `v0.20.0` tag and local development
  APK are preserved. Development notes are in
  [docs/releases/GOULD-0.20.md](../releases/GOULD-0.20.md).
- The 0.20 work is committed in logical commits. No history was rewritten and no
  user work was discarded.
- Host verification on 2026-12-24: `scripts/verify-release.sh` PASS; 507 app +
  63 activity-domain JVM tests; lint 0 errors; 105 Python tests and shared static
  checks PASS. Signed `Gould-0.20.0-release.apk` was verified statically with the
  trusted certificate.
- Not executed: APK install/launch on an emulator (the `gould020-verify` AVD
  exited during boot), Android instrumentation runtime, visual review, iOS
  Xcode build/tests, and owner physical-device acceptance on the Galaxy A55.

## Next steps

1. Owner physical-device acceptance and visual review of 0.20.0 on the Samsung Galaxy A55 before any future release decision.
2. Keep future tooling/CI free of release-specific paths; update only
   `app/build.gradle.kts` for version changes.
3. Plan removal or replacement of the obsolete `scripts/check_curated_apk.py`
   (0.18 `.dbz` bundle check) with a v3-aware APK gate if needed.
4. Owner-run physical-device acceptance and release signing/publication remain
   separate gates for future releases; never perform them automatically.

## Protected boundaries

- Preserve `app/schemas/`, historical backup fixtures, catalogue assets/audits and
  licensing/attribution files.
- Do not touch the owner's physical phone or production signing credentials.
- Do not reintroduce the retired backend/admin surface or remote infrastructure
  operations.
- Do not modify the independent PMP repository.

created by stokonn with love <3
