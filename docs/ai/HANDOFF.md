# Gould engineering handoff

Read [GOULD-CURRENT-STATUS.md](GOULD-CURRENT-STATUS.md), root
[AGENTS.md](../../AGENTS.md), [docs/VERIFICATION-MATRIX.md](../VERIFICATION-MATRIX.md)
and [docs/maintenance/LEGACY-CLEANUP.md](../maintenance/LEGACY-CLEANUP.md) first.

## Current state — December 24, 2026

- Latest published: Gould **0.20.0** GitHub pre-release (not Stable), versionCode
  20 for `com.opus.piano`. Release notes and APK details are in
  [docs/releases/GOULD-0.20.md](../releases/GOULD-0.20.md).
- Current `main` contains the complete 0.20 source: separated Home/Profile/
  Activity statistics, a real seven-day Profile chart, floating-navigation
  clearance, Activity info popups and Additional Quest, card-token Library
  controls, compact Catalogue filter, visible cosmetics, factual composer
  profiles with honest empty states, and card-style About actions including
  Support on Ko-fi.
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

1. Owner physical-device acceptance and visual review of 0.20.0 on the Samsung Galaxy A55.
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
