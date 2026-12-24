# Verification status — Gould

## Published 0.19.0 pre-release

Gould 0.19.0 / versionCode 19 for `com.opus.piano` is published as a GitHub
pre-release (not Stable), signed with the trusted certificate
`53eface4978f03dd7f0d7f1eb97ab94eed97055fe04a2a0fab9a7f280141d59e`.

Host verification on 2026-12-24 at source commit `1fd10cd` (followed only by
documentation and release-metadata commits):

- `scripts/verify-release.sh` — **PASS** in 38 s (clean policy build, JVM suites,
  `:activity-domain:jvmTest`, instrumentation compilation, lint and all shared
  static checks).
- JVM suites — **506 app tests / 68 classes** and **63 activity-domain tests /
  4 classes**, 0 failures, 0 errors, 0 skipped.
- Lint — **0 errors**, 182 warnings; `assembleDebugAndroidTest` compiles.
- Static checks — all PASS: migrations v1→v16, historical backup fixtures,
  portable v5 fixtures, EN/CZ localization (1,382 resources), history paging, UI
  literals, agent policy, admin retirement, publication workflows, curated
  Bach/Chopin audits, `check_gould_catalogue_v3.py` (SHA-256
  `65f21991e7595c42a3d3122aea8f3baaab7a14e9f05a54def3f5d24c674519d3`) and 105
  Python tests.
- Signed release APK: `Gould-0.19.0-release.apk`, 20,156,391 bytes, SHA-256
  `7d9a329e97250329da9d6654b1dcf638b4f78ffd03df0088af8199c475c38420`.
  Package `com.opus.piano`, versionCode 19, versionName `0.19.0`, minSdk 30,
  targetSdk 37, no `debuggable` or `testOnly` attribute; APK Signature Scheme v2
  verified; ZIP integrity verified; packaged catalogue is
  `assets/catalogue/gould-catalogue-v3/catalogue.db`.

Not executed:

- **APK installation/launch on an emulator** — the host emulator crashed with
  SIGSEGV during guest boot on two attempts. The APK was not installed or
  launched by an agent.
- **Android instrumentation execution** — compiled only; no emulator runtime.
- **iOS build/tests** — no macOS/Xcode toolchain exists on this Linux host.
- **Owner physical-device acceptance** on a Samsung Galaxy A55 — performed only
  by the owner; pending for 0.19.0.

Host verification is recorded as version-independent, source-bound data in
[`docs/verification/verification-audit.jsonl`](https://github.com/stokonn/Gould/blob/main/docs/verification/verification-audit.jsonl).
Historical audit trails remain under `docs/planning/gould-0.18/` and
`docs/planning/gould-1.0/`. Each run records application version, versionCode,
Git commit/dirty state, timestamp, tier, status and source/tool fingerprints. The
verification decision matrix is
[`docs/VERIFICATION-MATRIX.md`](https://github.com/stokonn/Gould/blob/main/docs/VERIFICATION-MATRIX.md).

- **Automated host checks:** `scripts/verify-fast.sh`, `scripts/verify-integration.sh`
  and `scripts/verify-release.sh`. Static checks are shared through
  `scripts/check_static.sh` and cover migrations, backup fixtures, localization,
  history paging, UI literals, agent policy, backend retirement, publication
  workflows, catalogue audits and Python regression tests. The main JVM suite
  includes both `:app:testDebugUnitTest` and `:activity-domain:jvmTest`.
- **Instrumentation:** compilation is `assembleDebugAndroidTest`. Execution
  requires an explicitly identified disposable emulator and is never performed
  against the owner's physical device. Compiled-only is never reported as
  executed.
- **Visual QA:** 0.19 redesign development captures are under
  [`docs/redesign/`](https://github.com/stokonn/Gould/tree/main/docs/redesign)
  with provenance; the historical 0.18 card-style verification report and its 144
  inspected screenshots remain under `docs/design/`. Emulator captures are not
  physical-device evidence.
- **Known tool debt:** `scripts/check_curated_apk.py` still targets the removed
  0.18 MusicBrainz `.dbz` bundle and fails against v3; the current catalogue gate
  is `scripts/check_gould_catalogue_v3.py`.

created by stokonn with love <3
