# Verification status — Gould

## Latest official release: 0.19.0

Gould 0.19.0 / versionCode 19 for `com.opus.piano` is the latest official release.
GitHub marks it as a pre-release, not Stable. It is signed with the trusted
certificate `53eface4978f03dd7f0d7f1eb97ab94eed97055fe04a2a0fab9a7f280141d59e`.

Host verification on 2026-12-24:

- `scripts/verify-release.sh` — **PASS** in 38 s (clean policy build, JVM suites,
  `:activity-domain:jvmTest`, instrumentation compilation, lint and all shared
  static checks).
- JVM suites — **506 app tests / 68 classes** and **63 activity-domain tests /
  4 classes**, 0 failures, 0 errors, 0 skipped.
- Lint — **0 errors**, 182 warnings; `assembleDebugAndroidTest` compiles.
- Static checks — all PASS: migrations v1→v16, historical backup fixtures,
  portable v5 fixtures, EN/CZ localization (1,382 resources), history paging, UI
  literals, agent policy, admin retirement, publication workflows, curated
  Bach/Chopin audits, `check_gould_catalogue_v3.py` and 105 Python tests.
- Signed release APK: `Gould-0.19.0-release.apk`, 20,156,391 bytes, SHA-256
  `7d9a329e97250329da9d6654b1dcf638b4f78ffd03df0088af8199c475c38420`.
  Package `com.opus.piano`, versionCode 19, versionName `0.19.0`, minSdk 30,
  targetSdk 37, no `debuggable` or `testOnly` attribute; APK Signature Scheme v2
  verified; ZIP integrity verified.
- Not executed for 0.19.0: APK installation/launch on an emulator (the host
  emulator crashed during boot), Android instrumentation runtime, visual review,
  iOS build/tests (no macOS/Xcode toolchain), and owner physical-device
  acceptance on a Samsung Galaxy A55.

## Unreleased development version: 0.20.0

Version 0.20.0 is under development and has not been officially released. The
GitHub release entry is a draft. The `v0.20.0` tag and local development APK are
preserved. The unreleased source is versionCode 20 for `com.opus.piano` and is
signed with the same trusted certificate
`53eface4978f03dd7f0d7f1eb97ab94eed97055fe04a2a0fab9a7f280141d59e`.

Host verification on 2026-12-29 from clean commit `5c6aa90`:

- `scripts/verify-release.sh` — **PASS** in 173 s (clean policy build, JVM suites,
  `:activity-domain:jvmTest`, instrumentation compilation, lint and all shared
  static checks).
- JVM suites — **517 app tests / 70 classes** and **63 activity-domain tests /
  4 classes**, 0 failures, 0 errors, 0 skipped.
- Lint — **0 errors**, 208 warnings; `assembleDebugAndroidTest` compiles.
- Static checks — all PASS: migrations v1→v16, historical backup fixtures,
  portable v5 fixtures, EN/CZ localization (1,455 resources), history paging, UI
  literals, agent policy, admin retirement, publication workflows, curated
  Bach/Chopin audits, artwork coverage (22 work-specific + 302 credited portrait
  fallbacks = 324/324 curated works), `check_gould_catalogue_v3.py` (SHA-256
  `65f21991e7595c42a3d3122aea8f3baaab7a14e9f05a54def3f5d24c674519d3`) and 105
  Python tests.
- Local development APK: `Gould-0.20.0-release.apk`, 20,252,575 bytes, SHA-256
  `3623135c7b3c3b10f03d3e566d51730315840282416f10b8d3465d9e10005087`.
  Package `com.opus.piano`, versionCode 20, versionName `0.20.0`, minSdk 30,
  targetSdk 37, no `debuggable` or `testOnly` attribute; APK Signature Scheme v2
  verified with trusted certificate
  `53eface4978f03dd7f0d7f1eb97ab94eed97055fe04a2a0fab9a7f280141d59e`; ZIP
  integrity verified. It is not a public download or an official release. The
  2026-12-24 verification run remains in the audit trail.

Not executed for 0.20.0:

- **APK installation/launch on an emulator** — the 2026-12-24 disposable
  `gould020-verify` AVD exited during guest boot before `sys.boot_completed`
  became 1. The APK was not installed or launched by an agent; not retried on
  2026-12-29.
- **Android instrumentation execution** — compiled only; no emulator runtime.
- **Visual/accessibility review** — no 0.20.0 screenshots were captured, so the
  visual changes are not visually verified; the 2026-12-29 UI changes were not
  visually inspected.
- **iOS build/tests** — no macOS/Xcode toolchain exists on this Linux host.
- **Owner physical-device acceptance** on a Samsung Galaxy A55 — performed only
  by the owner; pending for 0.20.0 before any future release decision.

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
- **Visual QA:** 0.20.0 has no captures. The preserved 0.19 development captures are under
  [`docs/redesign/`](https://github.com/stokonn/Gould/tree/main/docs/redesign)
  with provenance; the historical 0.18 card-style verification report and its 144
  inspected screenshots remain under `docs/design/`. Emulator captures are not
  physical-device evidence.
- **Known tool debt:** `scripts/check_curated_apk.py` still targets the removed
  0.18 MusicBrainz `.dbz` bundle and fails against v3; the current catalogue gate
  is `scripts/check_gould_catalogue_v3.py`.

created by stokonn with love <3
