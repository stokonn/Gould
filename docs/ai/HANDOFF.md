# Gould engineering handoff

Read [GOULD-CURRENT-STATUS.md](GOULD-CURRENT-STATUS.md), root
[AGENTS.md](../../AGENTS.md), [docs/VERIFICATION-MATRIX.md](../VERIFICATION-MATRIX.md)
and [docs/maintenance/LEGACY-CLEANUP.md](../maintenance/LEGACY-CLEANUP.md) first.

## Current state — December 24, 2026

- Latest published: Gould **0.19.0** GitHub pre-release (not Stable), versionCode
  19 for `com.opus.piano`. Release notes and APK details are in
  [docs/releases/GOULD-0.19.md](../releases/GOULD-0.19.md).
- Current `main` contains the complete 0.19 source: versioned onboarding,
  unified favorite composers (catalogue and custom), opt-in floating navigation,
  redesigned Settings/About/Profile, card-style appearance and layout/statistics
  customization, unified streak rules and expanded achievements, Gould Catalogue
  2.0 v3 on Android and iOS, per-movement practice links and backup fixes.
- The outstanding implementation work from the working tree was committed in
  logical commits (`feat(redesign)`, `test(redesign)`, `docs(redesign)`), followed
  by release documentation/metadata commits. No history was rewritten and no
  user work was discarded.
- Host verification on 2026-12-24: `scripts/verify-release.sh` PASS; 506 app +
  63 activity-domain JVM tests;
  lint 0 errors; 105 Python tests and shared static checks PASS. Signed
  `Gould-0.19.0-release.apk` was verified statically with the trusted certificate
  and published as a GitHub pre-release.
- Not executed: APK install/launch on an emulator (host emulator SIGSEGV during
  boot), Android instrumentation runtime, iOS Xcode build/tests, and owner
  physical-device acceptance on the Galaxy A55.

## Next steps

1. Owner physical-device acceptance of 0.19.0 on the Samsung Galaxy A55.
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
