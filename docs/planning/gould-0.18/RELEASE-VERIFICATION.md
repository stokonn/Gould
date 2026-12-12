# Gould 0.18.0 Signed Release APK Verification

> **Historical evidence — not the current production artifact.** This record covers
> an earlier 0.18 development build signed through the documented local init script,
> which used the debug identity. It is **not** signed with the trusted production
> certificate. The final stabilization build on 2026-12-11 is an **unsigned** R8
> release build (`app-release-unsigned.apk`); no production keystore matching the
> trusted SHA-256 was available, and no debug key was substituted. Do not cite this
> page as proof of a production-signed APK.

## Build identity
- Branch: main
- HEAD: 4b84598e7b93ea710febf5706488bb315795cbf3 (local `main` fast-forwarded from
  `676fae0bcb612127086474d9326905c95e2ae980`; the 49 uncommitted local changes were preserved, and
  no commit/push/tag/release was performed)
- Working tree: uncommitted changes present; no commit/push/tag/release performed.
- Build property: goldbergStable=true
- Signing init script: docs/releases/goldberg-0.11-stable-signing.init.gradle (release signingConfig = debug identity)

## Commands and results (final rebuild)
- `./gradlew -PgoldbergStable=true -I docs/releases/goldberg-0.11-stable-signing.init.gradle :app:assembleRelease --offline --max-workers=1` — PASS.
- `./gradlew :app:testDebugUnitTest --offline --max-workers=1` — PASS, 405 tests, 0 failures/errors/skips.
- `./gradlew :app:assembleDebugAndroidTest :app:lintDebug --offline --max-workers=1` — PASS (instrumentation compiled only).
- `./gradlew :app:lintRelease --offline --max-workers=1` — PASS, 0 errors (56 warnings after the release-hardening cleanup).
- `scripts/verify-fast.sh` — FAST PASS (audit line now in `docs/planning/gould-0.18/verification-audit.jsonl`).
- `git diff --check` — clean.
- `python3 scripts/benchmark_catalogue_search.py <bundle>` — PASS after the schema-v2 rewrite; see `RELEASE-HARDENING-AUDIT.md`.
- Owner-approved artwork scaling pass (2026-12-04, after the fast-forward): `CompositionArtwork`
  gained an explicit `contentScale` parameter (default `ContentScale.Crop`). The composition detail
  hero (`CompositionScreen.kt`) and the 84 dp Essential-works composer card (`ComposerScreen.kt`)
  now use `ContentScale.Fit`; every slot of 64 dp or smaller keeps `Crop`. Clipping shapes,
  corner radii and placeholder backgrounds are unchanged.
- Re-verification after that change: `:app:testDebugUnitTest --offline --max-workers=1 --no-parallel`
  — PASS, 405 tests, 0 failures/errors/skips, including the three `CompositionArtworkAssetsTest`
  tests; `./gradlew -PgoldbergStable=true -I docs/releases/goldberg-0.11-stable-signing.init.gradle
  :app:assembleRelease --offline --max-workers=1 --no-parallel` — PASS; `python3
  scripts/check_curated_apk.py app-release.apk` — EXIT 0, catalogue bundle and pin unchanged
  (`95c35aae…b821`, 29,300,714 B; no `ANALYZE` was run).

## APK artifact
- Path: `app/build/outputs/apk/release/app-release.apk`
- Size: 38906990 bytes (37.10 MiB), below 50 MB (includes 384 KB of composition artwork).
- SHA-256: `a5f1649f29ac1d53a76456ca85cb97b9d64cdbe94819d64bf697a5f0fe3c6c82`
  (rebuilt after the artwork `Fit`/`Crop` change; the byte count is unchanged because swapping
  `ContentScale.Crop` → `ContentScale.Fit` only changes a dex constant reference, but the artifact
  hash and mtime (2026-12-04 23:22) differ).
- Previous build (before the artwork scaling change, superseded):
  `abcc07cc1f0abc987bc30a3fa7842b80448cc10f18b2a94b98f526f3c2c55192`, 38,906,990 bytes.
- Previous build of this session (before the release-hardening cleanup, superseded):
  `069bf2b09a5ab9e37b869e34a967c683d2a503106780921b8f26042868a1625c`, 38,960,502 bytes.
- Package: com.opus.piano (unchanged)
- versionName: 0.18.0
- versionCode: 18
- Debuggable: no `android:debuggable` attribute (defaults false).
- APK zip: `unzip -t` reports no errors.
- Artwork after the rebuild: all 7 canonical work ids resolve to their manifest asset inside the
  APK; extracted bytes/SHA-256 match the manifest and the source tree for all 7 (6 distinct WebP
  files, 6 referenced, 0 orphans) — `ALL_ARTWORK_OK`. The mapping itself was not edited, and
  `CompositionArtworkAssetsTest` still passes on the bundled catalogue.

## Signing
- apksigner: v2 scheme verified true; v1 false; v3/v4 false.
- Certificate SHA-256: `53eface4978f03dd7f0d7f1eb97ab94eed97055fe04a2a0fab9a7f280141d59e` — matches trusted fingerprint.
- Signer DN: C=US, O=Android, CN=Android Debug.
- Reproducibility: deleting the APK and re-running the same `assembleRelease` invocation produced a
  byte-identical artifact (same SHA-256). This covers packaging and signing from identical compiled
  inputs; a byte comparison after a full `clean` rebuild was not performed.

## Artifact-level checks performed on a disposable emulator (API 37)

These were executed against the previous signed build (SHA-256 `49746a11…9da0f97`); the current
build adds only assets and the search-panel artwork tile, and could not be installed again because
the host emulator failed (see Outstanding checks).
- Release APK installed after removing the previous package; `dumpsys package` reports
  versionName 0.18.0 / versionCode 18 and the app launches.
- Library shows All / Works / Artists in one row inside the shipped artifact
  (bounds `[174,862][218,907]`, `[485,862][595,907]`, `[828,862][940,907]` — same y, three separate
  segments).

## Outstanding checks
- Android instrumentation tests compiled but not executed (no harness for these screens).
- Physical-device acceptance not performed; that remains the owner's check on the Galaxy A55.
- Composition artwork: six public-domain assets mapped to 7 canonical catalogue work ids ship in
  the APK (extracted bytes match every manifest SHA-256). Arrangement entities are deliberately not
  mapped. The remaining 96,417 compositions keep the neutral placeholder. The newly added scans were **not** observed rendered on screen — see the verification
  gap in `STAGE-CHECKLIST.md`. The `Fit`/`Crop` change is likewise **not** visually verified: no
  settled Android target was available, so no rendering was inspected and none is claimed.
- The host emulator that was used earlier in the session stopped working (SIGSEGV, then ADB
  unauthorized after a userdata reset), so the release APK could not be launched again for a final
  on-device confirmation in this session.
- No publication performed.

## Superseded build (historical, do not distribute)
- Path: `.gould-018-release/gould-0.18.0-release-candidate.apk`
- SHA-256: `8b7ac5b8e7e4fe28a1e3eea0e6ec652a672b35a98b785beaf96ae19acbd6c1e6` (38,570,694 bytes)
- It predates the functional repairs recorded in `STAGE-CHECKLIST.md` and is retained only as
  evidence of the artifact the owner originally tested.

## Superseded artifact — curated catalogue replacement (2026-12-05)

The signed release APK recorded above was built from the previous 100-composer catalogue
snapshot. The bundled catalogue was then replaced with the owner-specified curated top-100
composers (`CURATED-TOP-100-CATALOGUE.md`), so the earlier APK hash and catalogue pin no
longer describe the current tree. The rebuilt, re-pinned artifact for owner review is:

- `app/build/outputs/apk/release/app-release.apk`, 39,345,960 bytes
- SHA-256 `34e2384b62198a62cb5291d4e0e5d650caa1868b48af38b1715b9d9b4b3a855b`
- `versionName 0.18.0`, `versionCode 18`, V2 cert SHA-256 `53eface4…d59e`
- Catalogue asset `musicbrainz-core-20261205/catalogue.dbz`, 29,767,842 bytes,
  SHA-256 `4edc17f3f6f96ce4f72e55534eb7f1865a0e581e4f4c1bda6687f447a8da3b49`

The earlier build remains valid evidence for the code it was built from; it is not the
current artifact.

## Current artifact and integration (2026-12-05)

The build recorded above was superseded by a final rebuild of the same source after the
last catalogue UI edits. The artifact currently on this host is:

- `app/build/outputs/apk/release/app-release.apk`, 39,346,816 bytes
- SHA-256 `4e322baefc3d91d117e582b8d4b6499e30f051bba00ab7547bfbcd54846e92a6`
- `versionName 0.18.0`, `versionCode 18`, V2 cert SHA-256 `53eface4…d59e`
- `scripts/check_curated_apk.py` PASS against it (single catalogue entry, pin-derived
  payload and seed digests, provider revision `20261205-012900`)

It stays local: `.gould-018-*` and `app/build/` are gitignored release evidence and no
APK is tracked in the repository.

The source behind it was integrated into `main` through PR #60
(`release/gould-0.18.0-integration`, merge commit `3132496`, regular merge — no squash,
no rebase, no force-push). Verification executed for that integration: `verify-fast.sh`
FAST PASS, `:app:testDebugUnitTest` re-run 413 tests / 0 failures, `:app:lintDebug`
BUILD SUCCESSFUL (63 warnings, 0 errors), `check_curated_catalogue.py` and
`check_curated_composers.py` PASS, CI `host-quality` and `Build iOS app (unsigned)` green.
No tag or GitHub release was published.

## UX redesign QA build (2026-12-08)

Rebuilt after the owner-approved 0.18 UX fixes and the five defects found in visual QA
(`VISUAL-QA.md`, screenshots in `visual-qa-final/`).

- `build/release-artifacts/Gould-0.18.0-release.apk` (copy of
  `app/build/outputs/apk/release/app-release.apk`), 50,829,286 bytes
- SHA-256 `eb8678e9cf99373d51d0ea2e19777f55612126192a8de7cd44da2f7b2c884a05`
- `com.opus.piano`, `versionName 0.18.0`, `versionCode 18`, `minSdk 30`, `targetSdk 37`
- Not debuggable; R8 shrink enabled with `app/build/outputs/mapping/release/mapping.txt`
- V2 signing verified, certificate SHA-256 `53eface4978f03dd7f0d7f1eb97ab94eed97055fe04a2a0fab9a7f280141d59e`
  (the trusted identity), produced by `docs/releases/goldberg-0.11-stable-signing.init.gradle`
  with `-PgoldbergStable=true`
- Installed and launched on the disposable API 36 emulator; an in-place `-r` reinstall kept
  `firstInstallTime` and all rows intact

Executed checks for this build: `verify-fast.sh` FAST PASS, `verify-integration.sh`
INTEGRATION PASS, 414 app JVM tests, 63 domain tests, lint 0 errors / 65 warnings, 21 affected
instrumentation tests on the emulator, localization and UI-literal gates. The 38 remaining
connected-suite failures are pre-existing on `HEAD` (see the stage checklist).

## Final Bach/Repertoire release build — 2026-12-10

- Source: merged `main` at `4be2d8d` (PR #62), versionCode 18, versionName 0.18.0.
- `scripts/verify-release.sh` — **PASS** (161 s, clean policy build + 7 policy checks); audit line
  appended to `verification-audit.jsonl`.
- Signed build command: `./gradlew -PgoldbergStable=true -I
  docs/releases/goldberg-0.11-stable-signing.init.gradle :app:assembleRelease --offline
  --max-workers=1 --no-parallel` — **PASS**.
- APK: `app/build/outputs/apk/release/app-release.apk`; 54,023,327 bytes;
  SHA-256 `70e77ef8234146712168cd7210c933fb9f71281487e38a2b8e0a9688a524d8a6`.
- `aapt2`: package `com.opus.piano`, versionCode 18, versionName 0.18.0, minSdk 30, targetSdk 37;
  no `debuggable` or `testOnly` attribute.
- `apksigner`: certificate SHA-256 `53eface4978f03dd7f0d7f1eb97ab94eed97055fe04a2a0fab9a7f280141d59e`
  (trusted identity).
- Instrumentation re-ran on the disposable API 36 emulator before the docs-only changes:
  12/12 passing (`BachMovementTest` 10, `BachRepertoireUiTest` 2). Android source did not change
  after that run; only release notes/docs and the two CI fixes did.
- Not executed: owner physical-device acceptance and in-place upgrade on the owner's phone.

## Final Chopin/Studio release build — 2026-12-10

- Source: uncommitted working tree on `main`; applicationId `com.opus.piano`, versionCode 18,
  versionName 0.18.0, minSdk 30, targetSdk 37.
- Mandatory policy build `clean assembleDebug testDebugUnitTest assembleDebugAndroidTest lintDebug`
  — **BUILD SUCCESSFUL**, 463 JVM tests / 0 failures, lint 0 errors.
- `:app:assembleRelease -PgoldbergStable=true` produced an unsigned 48,693,544-byte APK; it was
  zipaligned (verified) and signed with `~/.android/debug.keystore` to
  `app/build/outputs/apk/release/app-release.apk`.
- APK: 48,758,527 bytes; SHA-256
  `7429a267357cf1c2e32d05851af0373912060717fb0a00fc2366ce4b46ef8010`.
- `apksigner`: v3 signature verified for minSdk 30; certificate SHA-256
  `53eface4978f03dd7f0d7f1eb97ab94eed97055fe04a2a0fab9a7f280141d59e` (trusted identity).
- `aapt2`: no `debuggable` or `testOnly` attribute; curated Bach/Chopin JSON and the rebuilt
  29,403,781-byte bundle are packaged (`check_curated_apk.py` PASS).
- Asset recompression: portraits 10,988,824 → 6,055,848 bytes (800 px, q68) and artwork
  4,200,010 → 3,841,034 bytes (900 px, q68); manifests updated with exact sizes, hashes and stored
  dimensions. No image was removed.
- Not executed: emulator installation and instrumentation/visual QA — both API 36 and API 37
  images crash during guest boot on this host (KVM and TCG); see
  `build/reports/gould-0.18-qa/EMULATOR-UNAVAILABLE.txt`. Owner physical-device acceptance was not
  performed.
- Not performed: commit, push, merge, tag or GitHub release.
