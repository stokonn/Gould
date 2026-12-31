# Gould engineering handoff

Read [GOULD-CURRENT-STATUS.md](GOULD-CURRENT-STATUS.md), root
[AGENTS.md](../../AGENTS.md), [docs/VERIFICATION-MATRIX.md](../VERIFICATION-MATRIX.md)
and [docs/maintenance/LEGACY-CLEANUP.md](../maintenance/LEGACY-CLEANUP.md) first.

## Current state — December 31, 2026

- Latest official release: Gould **0.19.0**, GitHub pre-release (not Stable),
  versionCode 19 for `com.opus.piano`. Release notes are in
  [docs/releases/GOULD-0.19.md](../releases/GOULD-0.19.md).
- Current `main` contains the complete **unreleased 0.20.0 development source**,
  versionCode 20, including the final 2026-12-31 audit: Studio action buttons now
  reserve the floating-navigation clearance and scroll content avoids duplicate
  clearance, and the Avatar cosmetic category and symbols are removed with legacy
  backup/local-data sanitization. 0.20.0 details: separated Home/Profile/Activity statistics, a real seven-day
  Profile chart, floating-navigation clearance, Activity info popups and
  Additional Quest, card-token Library controls, frame-free compact Catalogue
  filter, visible cosmetics, factual composer profiles with honest empty states,
  card-style About actions including Support on Ko-fi, unified six-section
  customization with a real collage editor, exact work identity and
  movement-linked history, whole-work wording for single-unit works, and
  credited artwork coverage for all 324 curated works (22 work-specific + 302
  credited portrait fallbacks). Backup format is now 11 and remains readable
  for formats 1–10.
- Version 0.20.0 is under development and has not been officially released:
  its GitHub release entry is a draft, and the `v0.20.0` tag and local development
  APK are preserved. The final audit created no tag or GitHub release. Development
  notes are in [docs/releases/GOULD-0.20.md](../releases/GOULD-0.20.md).
- The 0.20 work is committed in logical commits. No history was rewritten and no
  user work was discarded.
- Host verification on 2026-12-31 from clean commit `daffeb3`: `scripts/verify-release.sh` PASS in 164 s; 520 app + 65 activity-domain JVM tests; lint 0 errors / 208 warnings; artwork coverage 324/324; 105 Python tests and shared static checks PASS. Signed `Gould-0.20.0-final-audit.apk` (20,252,127 bytes, SHA-256 `e8d890db5dc132ea68dcd372793e2f585fa94b6c3bc8b55d98290a5b6841abc4`) is kept in `.gould-020-release/` and was verified statically with the trusted certificate. The 2026-12-29 run and the earlier 0.20.1 development run remain in the verification audit trail.
- Not executed: APK install/launch on an emulator, Android instrumentation
  runtime (including the new `AvatarRemovalRegressionTest`), visual review, iOS
  Xcode build/tests, and owner physical-device acceptance on the Galaxy A55. The
  Studio layout change was not visually inspected on a device or emulator.

## Next steps

1. Owner physical-device acceptance and visual review of the final 0.20.0 audit build on the Samsung Galaxy A55 before any future release decision.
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
