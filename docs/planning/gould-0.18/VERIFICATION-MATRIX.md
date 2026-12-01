# Gould 0.18 — verification decision matrix

Three tiers, defined in `AGENTS.md`. Read this matrix to decide what a change
invalidates; do not rerun tiers wholesale without an invalidation reason. Every
executed tier run should be recorded in `docs/planning/gould-0.18/` evidence.
Older versions' matrices and audit trails remain untouched as historical
evidence.

| Change area | FAST (everyday) | INTEGRATION (feature boundary) | RELEASE (source freeze, additive) |
| --- | --- | --- | --- |
| Kotlin logic, no UI/DB contract | `compileDebugKotlin` + focused JVM tests | full JVM suite | full clean policy gate |
| Compose UI / layout / theme | compile + affected JVM tests | full JVM + androidTest compilation | owner-run Galaxy A55 visual/accessibility checklist; no emulator prerequisite |
| Room entity / DAO / migration (catalogue schema v2) | + `check_migrations`, `check_backup_fixtures`, `check_history_paging` | host checks + androidTest compilation; native migration instrumentation optional | genuine published-version in-place upgrade on seeded emulator; backup/restore; FK/integrity |
| Catalogue search / FTS / tokens | + `CatalogueSearchPipelineTest`, `CatalogueBundledSearchTest` | full JVM + affected native classes | owner-run search/pagination/FTS acceptance on device |
| Bundled catalogue asset / installer / provenance | + installer validation queries, manifest checks, `user_version` | host checks + androidTest compilation | owner-run fresh/upgrade/interrupted install + recovery on device |
| Portraits / bundled media | + manifest SHA-256 verification, portrait loader tests | full JVM + androidTest compilation | owner-run visual portrait QA in both themes/font scales |
| Backup / restore / serialization (personal data) | + `check_backup_fixtures` | host fixtures + androidTest compilation | owner-run backup export/restore; catalogue is disposable and reinstalled |
| Localization (EN/CZ) | + `check_localization` | androidTest compilation | owner-run locale/plural/date rendering QA |
| Dependencies / Gradle / build config | compile + full JVM | full JVM + lint + instrumentation **compilation** | full clean gate + APK composition + signing + upgrade + CI |
| `minifyEnabled` / R8 / resource shrinking | compile + full JVM | full JVM + instrumentation compile + emulator smoke/core journeys | full native execution + upgrade + every artifact gate; **never ship on compile evidence alone** |
| Release size / APK composition | size + entry inspection | full JVM + instrumentation compile | owner-run install + size verification on device |
| Docs / planning only | static checks (`check_agent_policy`, `check_localization`) | not applicable | not applicable |
| No change (re-verification) | reuse source-bound evidence | reuse | never rerun without invalidation reason |

## Invalidation rules

- **Source invalidation:** any edit to files under `app/src/main` invalidates all
  tiers that compile or test those files; docs-only edits invalidate nothing.
- **Environment invalidation:** SDK/AGP/Kotlin/Gradle/JDK change, new AVD, or
  dependency refresh invalidates INTEGRATION and RELEASE even if source is unchanged.
- **Evidence identity:** retain the exact run commit and dirty-state annotation.
  Reuse across docs/tooling commits requires matching relevant app/build hashes,
  unchanged environment and an explicit reuse reason.
- **Failed-gate rule:** a failed mandatory RELEASE gate blocks publication until
  resolved at the smallest reproducing scope; no blind full-suite retries.

## Tier commands

```bash
scripts/verify-fast.sh                     # FAST: compile + JVM + static checks (daemon, incremental)
scripts/verify-fast.sh --tests 'Pattern*'  # FAST: focused
scripts/verify-integration.sh              # INTEGRATION: full JVM + lint + androidTest compile
INSTRUMENTATION_CLASSES=com.opus.piano.DatabaseTest scripts/verify-integration.sh   # + native
scripts/verify-release.sh                  # RELEASE: exact policy clean gate (mandatory host command)
```

RELEASE-only artifact/signing/upgrade/security gates keep their existing
documented scripts (`verify_quality_apk.py`, `verify-upgrade-signing.sh`,
`verify_emulator_upgrade.py`) and are executed by the release runbook, not
duplicated here. The emulator upgrade script is an optional CI/engineering
tool, not the owner's acceptance path. The owner performs real-device checks;
agents do not access the owner's phone.

## Physical-device acceptance policy

The owner tests on a real device, primarily Samsung Galaxy A55. Missing emulator
binaries, AVDs or `/dev/kvm` never block Gould acceptance. When native
instrumentation is unavailable, record it as **not executed**; do not claim a
pass from APK/test compilation. The Stage 2 test APK uses the release variant
and the existing trusted signer. Verify its actual metadata, signature and
debuggable flag before owner testing; it is a testing build, not a public
release. Never uninstall or clear the published installation to work around any
install error.

## Host resource discipline

All tier scripts hold one shared host lock via `scripts/gradle-lock.sh`; Gradle
calls use `--max-workers=1 --no-parallel`. Never start another heavyweight
Gradle operation while one runs. Finish the build before any optional emulator
run.

## Current evidence status (2026-12-01)

- FAST: PASS — `:app:compileDebugKotlin` + `:app:testDebugUnitTest` 377 tests,
  0 failures/errors/skipped; activity-domain 52/52; static catalogue/portrait
  checks PASS. Source committed on `gould-0.18/compact-catalogue-search-portraits`.
- INTEGRATION: PARTIAL — `:app:assembleDebugAndroidTest` compiled successfully
  (instrumentation NOT executed).
- RELEASE: PASS — `scripts/verify-release.sh` PASS (clean policy gate + all 7
  mandatory checks) after the first run caught a stale schema-1
  `check_curated_catalogue` guard; the check was adapted to schema v2 and the
  reviewed bundle re-pinned per its documented procedure. Signed artifact:
  38,553,878 B, SHA-256 `91186255…375e`, apksigner v2 PASS, cert
  `53eface4…1d59e`. Audit: `docs/planning/gould-0.18/verification-audit.jsonl`.
- Device/upgrade/visual: owner reported Gould 0.18.0 tested and working on the
  Samsung Galaxy A55 (2026-12-01). Instrumentation, on-device backup/restore and
  agent visual checks: NOT EXECUTED — not claimed.

created by stokonn with love <3
