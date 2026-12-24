# Gould 0.19.0 — stage checklist

## Stage purpose

Ship Gould 0.19.0 as a pre-release with the completed 0.19 redesign work:
versioned onboarding, unified favorite composers, opt-in floating navigation,
the redesigned Settings/About/Profile surfaces, Gould Catalogue 2.0 v3 and the
0.19 achievement/practice fixes, with complete documentation and GitHub
synchronization.

## Tasks

- [x] Audit the working tree, branches, version configuration (`versionCode 19`,
  `versionName 0.19.0` with `-PgoldbergStable=true`) and release history.
- [x] Preserve and commit all existing implementation and UI changes.
- [x] Add JVM and instrumentation coverage for the redesign changes.
- [x] Update the Repertoire UI test for the removed favorite composer section.
- [x] Run FAST verification (`scripts/verify-fast.sh`).
- [x] Run the RELEASE verification gate (`scripts/verify-release.sh`) on the
  committed source: clean policy build, JVM suites, lint, instrumentation
  compilation and all shared static checks PASS.
- [x] Build the signed release APK with `goldbergStable=true` and the documented
  `goldberg-0.11-stable-signing.init.gradle` init script.
- [x] Verify APK signature, certificate fingerprint, package metadata, version,
  non-debuggable/non-testOnly flags and ZIP integrity.
- [ ] Install and launch the release APK on a disposable emulator or owner device.
  Blocked: the host emulator exited with SIGSEGV during guest boot on two
  attempts; agents must never target the owner's phone.
- [ ] Owner physical-device acceptance on the Samsung Galaxy A55.
- [x] Update README, CHANGELOG, release notes, wiki, privacy/backup notes,
  architecture/status/handoff docs and planning records.
- [x] Commit the work in logical commits without squashing or rewriting history.
- [x] Push `main` and create the `v0.19.0` GitHub pre-release with the signed
  APK.
- [x] Update and push the separate GitHub Wiki repository.

## Verification record — 2026-12-24

- Source commit for code/tests/redesign evidence: `1fd10cd` (followed only by
  documentation and release-metadata commits).
- `scripts/verify-release.sh`: PASS in 38 s (audit line in
  `docs/verification/verification-audit.jsonl`).
- JVM: 506 app tests / 68 classes; 63 `:activity-domain` tests / 4 classes;
  0 failures, 0 errors, 0 skipped.
- Lint: 0 errors, 182 warnings.
- Static checks: all PASS, including 105 Python tests.
- Release APK: 20,156,391 bytes; SHA-256
  `7d9a329e97250329da9d6654b1dcf638b4f78ffd03df0088af8199c475c38420`.
- Certificate SHA-256:
  `53eface4978f03dd7f0d7f1eb97ab94eed97055fe04a2a0fab9a7f280141d59e`.
- Package `com.opus.piano`, versionCode 19, versionName 0.19.0, minSdk 30,
  targetSdk 37, not debuggable, not testOnly; APK Signature Scheme v2 verified;
  ZIP integrity verified.
- APK installation/launch on emulator: **not executed** (emulator SIGSEGV during
  boot). Instrumentation: compiled, not executed. iOS build/tests: not executed
  (no Xcode on this host). Owner physical-device acceptance: pending.

created by stokonn with love <3
