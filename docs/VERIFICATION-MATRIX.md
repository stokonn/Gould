# Gould — verification decision matrix

Three tiers, defined in `AGENTS.md`. Read this matrix to decide what a change
invalidates; do not rerun tiers wholesale without an invalidation reason. Every
executed tier run is recorded as version-independent, source-bound data in
[`docs/verification/verification-audit.jsonl`](verification/verification-audit.jsonl)
by `scripts/verify-audit.py` (application version, versionCode, Git commit/dirty
state, timestamp, tier, status, detail and source/tool fingerprints). Do not
hardcode a release directory in verification tooling.

| Change area | FAST (everyday) | INTEGRATION (feature boundary) | RELEASE (source freeze, additive) |
| --- | --- | --- | --- |
| Kotlin logic, no UI/DB contract | `compileDebugKotlin` + focused JVM tests | full JVM suites (`:app:testDebugUnitTest`, `:activity-domain:jvmTest`) | full clean policy gate |
| Compose UI / layout / theme | compile + affected JVM tests | full JVM suites + androidTest compilation | owner-run Galaxy A55 visual/accessibility checklist; no emulator prerequisite |
| Room entity / DAO / migration (catalogue schema v2) | + `check_migrations`, `check_backup_fixtures`, `check_history_paging` | host checks + androidTest compilation; native migration instrumentation optional | genuine published-version in-place upgrade on seeded emulator; backup/restore; FK/integrity |
| Catalogue search / FTS / tokens | + `CatalogueSearchPipelineTest`, `CatalogueBundledSearchTest` | full JVM + affected native classes | owner-run search/pagination/FTS acceptance on device |
| Bundled catalogue asset / installer / provenance | + installer validation queries, manifest checks, `user_version` | host checks + androidTest compilation | owner-run fresh/upgrade/interrupted install + recovery on device |
| Portraits / bundled media | + manifest SHA-256 verification, portrait loader tests | full JVM + androidTest compilation | owner-run visual portrait QA in both themes/font scales |
| Backup / restore / serialization (personal data) | + `check_backup_fixtures`, `check_portable_v5_fixtures` | host fixtures + androidTest compilation | owner-run backup export/restore; catalogue is disposable and reinstalled |
| Localization (EN/CZ) | + `check_localization` | androidTest compilation | owner-run locale/plural/date rendering QA |
| Dependencies / Gradle / build config | compile + full JVM | full JVM suites + lint + instrumentation **compilation** | full clean gate + APK composition + signing + upgrade + CI |
| `minifyEnabled` / R8 / resource shrinking | compile + full JVM | full JVM suites + instrumentation compile + emulator smoke/core journeys | full native execution + upgrade + every artifact gate; **never ship on compile evidence alone** |
| Release size / APK composition | size + entry inspection | full JVM + instrumentation compile | owner-run install + size verification on device |
| Docs / planning only | static checks (`check_static.sh`) | not applicable | not applicable |
| No change (re-verification) | reuse source-bound evidence | reuse | never rerun without invalidation reason |

## Invalidation rules

- **Source invalidation:** any edit to files under `app/src/main` or
  `activity-domain/src` invalidates all tiers that compile or test those files;
  docs-only edits invalidate nothing.
- **Environment invalidation:** SDK/AGP/Kotlin/Gradle/JDK change, new AVD, or
  dependency refresh invalidates INTEGRATION and RELEASE even if source is unchanged.
- **Evidence identity:** retain the exact run commit and dirty-state annotation.
  Reuse across docs/tooling commits requires matching relevant app/build hashes,
  unchanged environment and an explicit reuse reason.
- **Failed-gate rule:** a failed mandatory RELEASE gate blocks publication until
  resolved at the smallest reproducing scope; no blind full-suite retries.

## Tier commands

```bash
scripts/verify-fast.sh                     # FAST: compile + JVM suites + static checks (daemon, incremental)
scripts/verify-fast.sh --tests 'Pattern*'  # FAST: focused app JVM tests (+ compile)
scripts/verify-integration.sh              # INTEGRATION: full JVM suites + lint + androidTest compile
INSTRUMENTATION_CLASSES=com.opus.piano.DatabaseTest scripts/verify-integration.sh   # + native execution
scripts/verify-release.sh                  # RELEASE: clean policy gate + all shared static checks
scripts/check_static.sh                    # shared pure-Python checks used by CI and tiers
```

RELEASE-only artifact/signing/upgrade/security gates keep their documented
scripts (`verify_quality_apk.py`, `verify-upgrade-signing.sh`,
`verify_emulator_upgrade.py`, `check_gould_catalogue_v3.py`) and are executed by the
release runbook, not duplicated here. `check_gould_catalogue_v3.py` validates the
bundled Gould Catalogue 2.0 v3 package and is also run by `check_static.sh`;
the legacy `check_curated_apk.py` targets the removed 0.18 `.dbz` bundle and is
not part of the current gate. The emulator upgrade script is an optional
CI/engineering tool, not the owner's acceptance path.

## Physical-device acceptance policy

The owner tests on a real device, primarily Samsung Galaxy A55. Missing emulator
binaries, AVDs or `/dev/kvm` never block Gould acceptance. When native
instrumentation is unavailable, record it as **not executed**; do not claim a
pass from APK/test compilation. Verify actual package/version/signature and
debuggable flag before owner testing. Never uninstall or clear the published
installation to work around an install error.

## Host resource discipline

All tier scripts hold one shared host lock via `scripts/gradle-lock.sh`; Gradle
calls use `--max-workers=1 --no-parallel`. Never start another heavyweight
Gradle operation while one runs. Finish the build before any optional emulator
run. `scripts/build-optimized-local.sh` is for an invalidated local unsigned R8
build with no emulator running.

created by stokonn with love <3
