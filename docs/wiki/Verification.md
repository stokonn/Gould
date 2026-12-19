# Verification status — Gould

## Published 0.18.0 pre-release

Gould 0.18.0 / versionCode 18 for `com.opus.piano` is published as a GitHub
pre-release (not Stable), signed with the trusted certificate
`53eface4…1d59e`. The current source additionally contains unreleased 0.19-dev
changes (card-style appearance redesign, expanded achievements and compact expandable
Achievement Cards). The Achievement Cards add JVM tests for earned dates, locked
progress, state/unlock preservation and English/Czech text, plus Compose UI tests for
collapsed/expanded content, card height consistency and Czech rendering. The
instrumentation APK compiles, but the Compose UI tests were not executed at runtime
because the disposable emulator crashed during boot.

Host verification for the current source is recorded as version-independent,
source-bound data in
[`docs/verification/verification-audit.jsonl`](../verification/verification-audit.jsonl).
Historical audit trails remain under `docs/planning/gould-0.18/` and
`docs/planning/gould-1.0/`. Each run records application version, versionCode, Git commit/dirty state,
timestamp, tier, status and source/tool fingerprints. The verification decision
matrix is [`docs/VERIFICATION-MATRIX.md`](../VERIFICATION-MATRIX.md).

- **Automated host checks:** `scripts/verify-fast.sh`, `scripts/verify-integration.sh`
  and `scripts/verify-release.sh`. Static checks are shared through
  `scripts/check_static.sh` and cover migrations, backup fixtures (including
  portable v5 fixtures), localization, history paging, UI literals, agent policy,
  backend retirement, publication workflows, catalogue audits and Python
  regression tests. The main JVM suite includes both `:app:testDebugUnitTest` and
  `:activity-domain:jvmTest`.
- **Instrumentation:** compilation is `assembleDebugAndroidTest`. Execution requires
  an explicitly identified disposable emulator and is never performed against the
  owner's physical device. Compiled-only is never reported as executed.
- **Visual QA:** the final card-style verification report and its 144 inspected
  screenshots are preserved under
  [`docs/design/`](../design/GOULD-CARD-STYLES-FINAL-VERIFICATION.md).
  Emulator captures are not physical-device evidence.
- **Not executed by agents:** owner physical-device acceptance on a Samsung Galaxy
  A55, production signing and publication. Those are separate owner-run gates.

created by stokonn with love <3
