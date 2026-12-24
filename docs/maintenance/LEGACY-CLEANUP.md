# Legacy Cleanup & Repository Maintenance

Current portability continuation: October 27 handoff (archived; historical reference removed) and Linux transfer instructions (archived; historical reference removed). The owner authorized this continuation after the historical stop checkpoint.

This is Goldberg's living, version-independent maintenance record. Read it with root AGENTS.md before development or maintenance. Append dated findings and verification; do not create a competing cleanup policy or a fresh version-specific ledger for every release.

## Maintenance policy

- Finish mandatory release verification and publication before substantial cleanup. Routine verified-safe maintenance is autonomous within owner-authorized scope.
- Prove disuse across Kotlin/Compose calls, resources, manifests, navigation, reflection/dynamic lookup, tests, Gradle, CI, scripts and current documentation. Age or a lint warning alone is insufficient.
- Remove only conclusively unnecessary items. Preserve uncertainty as technical debt. No blanket reset/clean operations, force pushes or history rewriting.
- Preserve user data, drafts, history, repertoire, notes, profile/avatar, preferences, badge dates/showcase, migrations, schema exports, backup formats/fixtures, regression tests, legal notices, signing identity, release tags and published assets.
- Keep com.opus.piano, opus.db, manifest component names and compatibility-sensitive stored keys. Cosmetic naming must not break installed upgrades.
- Use automated checks and explicitly targeted emulators; never use the owner's physical device or require owner acceptance testing.
- Never rename the active checkout while Codex, Gradle, shells or tmux use it. Preserve external personal backups. See the deferred path procedure in NAMING-AUDIT-0.10.1.md.
- Branch deletion requires exact reachability/unique-commit checks, no protected/active worktree or open-PR dependency, and a fresh remote-head check. Use ordinary safe deletion; retain uncertain/unmerged work and all tags.
- Record paths, evidence, compatibility, measured storage and actual verification. Keep historical evidence distinct from current-source manifests.

## Cleanup history

### 2026-10-18 — after the published Goldberg 0.10.1 checkpoint

Release first: v0.10.1 points to `b19b77b81e76feef6baf83e6c4bfa935e7c10bea`; implementation is `56851cb5da30d9e823f6374562f7773e96a35e46`. The normal GitHub Release, downloaded APK/changelog/checksums and remote CI were verified before any cleanup. See release checkpoint `RELEASE-CHECKPOINT-0.10.1.md` (removed in the 2026-11-25 obsolete-document cleanup; retained in Git history). Maintenance is independently committed under `maintenance/legacy-cleanup-2026-10-18`; locate its commit by subject `chore: establish permanent Goldberg maintenance and remove verified legacy code`.

| Affected path | Change and evidence | Compatibility |
|---|---|---|
| app/src/main/java/com/opus/piano/ui/CustomizePanel.kt | Removed private SectionEditor and its sectionLabel helper. Repository-wide symbol search found only these definitions/their mutual references; no caller or registered entry point exists. | Active Appearance controls, reset, preview and saved preference keys retained. |
| app/src/main/java/com/opus/piano/ui/ProfileScreen.kt | Removed private ActivityChart and imports used only by it. Symbol search found its definition only; active Home activity rendering is elsewhere. | Current Profile statistics/showcase/editor and all journal calculations retained. |
| app/src/main/res/drawable/ic_goldberg_foreground.xml | Removed unused old foreground vector. No Kotlin/XML/manifest/test/script reference or dynamic resource lookup exists; lint also marks it unused. | Current adaptive icon uses ic_goldberg_classic_foreground PNG. |
| app/src/main/res/drawable-night/ic_goldberg_foreground.xml | Removed the identical unused night-qualified copy of that vector. | Current classic light/dark/monochrome artwork is retained and package-verified. |
| scripts/__pycache__/ | Removed only regenerable .pyc files created by verification; ignored by Git. | No source or test removed. |
| .gradle/goldberg101-avds/ | Removed only the inactive, failed disposable AVD created during this session. Actual QEMU processes were checked first. | Active Goldberg092 test AVD, verified release artifacts, Gradle caches and external backups retained. |
| README.md; docs/wiki/User-Guide.md; docs/wiki/Settings-and-Customization.md | Replaced stale current-guide release labels with accurate version-independent descriptions. Historical release evidence remains in its original ledgers. | No feature or provider result invented. |
| AGENTS.md; this file; docs/wiki/Developer-Guide.md | Added the permanent maintenance entry point and workflow. | Existing canonical policy and thin tool-specific references preserved. |

No standalone Kotlin implementation file, migration, schema, backup fixture, legal text, signing material or valuable historical test was deleted. Historical modified-file lists and source hashes may still name removed vectors because they describe old commits; those records must not be rewritten.

## Preserved legacy components

- `app/src/main/res/drawable/ic_goldberg_monochrome.xml` is still used by SmartPracticeService and ReminderScheduler notifications. It is deliberately retained despite its older appearance.
- `app/schemas/` and androidTest schema/backup copies support migration and import regression checks. Their duplication is intentional.
- Internal OpusApplication, OpusDatabase, OpusViewModel and package/resource/storage identities support current code and upgrades. Open Opus is a third-party source name, not obsolete Goldberg branding.
- `docs/icon-0.9.1/`, licensed fonts/notices, old release/verification documents and logs preserve provenance and reproducibility.
- `docs/TESTED-SOURCE-0.10.1.json` describes the immutable release source at its tag. Later maintenance intentionally changes two UI files/removes two resources; do not overwrite release hashes with current-head values.
- Untracked RELEASE_NOTES.md is owner work. `/home/stokonn/Projects/Opus-backup-0101` is external protected backup data and was never changed.

## Repository organization

| Directory/file | Responsibility |
|---|---|
| app/src/main/ | Native Kotlin/Compose application, Android manifest and resources. |
| app/src/test/ | JVM regression tests. |
| app/src/androidTest/ | Emulator instrumentation and compatibility fixtures. |
| app/schemas/ | Historical Room schema exports; preserve permanently. |
| scripts/ | Build, data/localization/policy checks and explicit-emulator helpers. |
| docs/design/ | Approved written specifications; private references stay ignored. |
| docs/wiki/ | Maintainable English official Wiki sources and inspected public captures. |
| docs/maintenance/ | Permanent maintenance policy, dated history and debt. |
| docs/*RELEASE*, docs/*VERIFICATION*, docs/*TESTED-SOURCE* | Release-specific immutable evidence and compatibility reports. |
| .github/ | CI and thin agent integration; root AGENTS.md remains canonical. |
| .gradle/release-artifacts/ | Ignored local preserved published APK/checksums; do not confuse with later build outputs. |

## Branch maintenance

Audit date: 2026-10-18, after publication. Every deleted remote head below was reachable from main with **zero unique commits**, unprotected, absent from open PR heads and unused by all worktrees. Local heads, where present, matched remote heads. Eight remote deletions were pushed atomically; seven matching local branches used `git branch -d`. No force deletion/push, tag deletion or history rewriting occurred.

| Branch | Audited head | Outcome |
|---|---|---|
| feature/goldberg-0.6 | `20cf5eb86711c9126915f682e50311c54b892d90` | Deleted remote; deleted local |
| feature/goldberg-0.6.1 | `29d7d7a764a1a33d9d8d7c7d5e5552c5169ad86c` | Deleted remote; deleted local |
| feature/goldberg-0.7 | `5d85749ac52ed01f44d755a0eacc1ccfc3765844` | Deleted remote; no local branch existed |
| feature/goldberg-0.8 | `5b22fba2fdfd2dd4f4dc3f5f68293f3e7d5e7654` | Deleted remote; deleted local |
| feature/goldberg-0.9 | `4618b50c67e223d7f1b5bf9ee0951f3a79ecfac7` | Deleted remote; deleted local |
| feature/goldberg-0.9.1 | `9eeabd798dcf8c70766a530f32835e499d68da3b` | Deleted remote; deleted local |
| feature/goldberg-0.9.2 | `78fd88fbf4ead8772b87d2b986807a381241b7dd` | Deleted remote; deleted local |
| feature/goldberg-0.10 | `7b5874e8ffd2d01eec8de9ad58cf64e195cf0a5b` | Deleted remote; deleted local |

Preserved: `main` (default/release history), `feature/goldberg-0.10.1` (recent implementation checkpoint), and `maintenance/legacy-cleanup-2026-10-18` (this maintenance/audit branch). No unmerged branch was deleted. No 0.11 development branch was created; issue #31 and milestone 4 remain planning-only. Older branch heads remain reachable through main/release history. Recheck current PRs/worktrees/protection before future deletion; this table is historical evidence, not blanket authorization for a later head.

The earlier docs/BRANCH-CLEANUP-0.10.1.md is the pre-release audit snapshot. Future branch maintenance belongs here.

## Technical debt and retained uncertainties

- Remaining unused-resource warnings need focused reference/provenance checks; do not bulk-delete all lint findings. Preserve localized key parity and dynamic i18n mappings.
- CI reports Node 20/setup-java v4 deprecation and a forthcoming ubuntu-latest image change. Existing pinned actions pass. Upgrade pins/tooling in a separately verified change rather than silently moving dependencies during cleanup.
- AppearanceRules retains older section-order/hide keys for stored-preference compatibility even though the former private SectionEditor had no caller. Do not erase stored values for cosmetic cleanup.
- Historical docs and verified logs retain the old physical checkout path. Current scripts are repo-relative and Gradle display naming is Goldberg; no mass rename is justified. Defer physical directory migration until every dependent session is closed.
- Provider/controller/audience questions remain external legal follow-ups in LEGAL-AUDIT-0.10.1.md. No speculative compliance infrastructure or 0.11 implementation was added.

## Verification

Post-cleanup Gradle build, 75 JVM tests, instrumentation compilation and lint passed using:

```sh
GRADLE_USER_HOME=/tmp/goldberg-gradle-home ./gradlew --offline assembleDebug testDebugUnitTest assembleDebugAndroidTest lintDebug --no-daemon --max-workers=1
```

Log: /tmp/goldberg-maintenance-checks.log. Post-cleanup instrumentation was separately executed on emulator-5582: **36 passed** (18.198s). Profile and Appearance renders in /tmp/goldberg-maintenance-ui were captured and inspected; active layouts remain intact. APK package/version, trusted signer and canonical icon ZIP/resource checks pass. Local maintenance APK hash: `a4bd2192bae315bae317eb68b6c4ef7533de4af581087033e351a92d51593dfb`; this APK is not uploaded as the release. Lint reports zero errors / 83 warnings, with additional now-unused chart strings retained for a focused future audit. Localization (804 resources), canonical policy/Wiki links, git diff whitespace, unrelated RELEASE_NOTES.md digest and immutable published-APK digest checks pass. The previously published APK and release tag are not replaced by the maintenance build.

## Storage optimization

- Tracked source/resource bytes removed: **6,719 bytes**, measured before/after across the four changed/deleted source paths, before adding maintenance documentation. This is not a claim of net Git-history savings.
- Local regenerable Python bytecode removed: **18,580 bytes**.
- Inactive session-created failed AVD removed: **986,587,136 allocated file bytes** (st_blocks × 512); sparse logical size was not treated as physical savings.

No Git garbage collection, backup deletion or published-artifact removal was performed. Branch deletion does not imply object storage savings because release/main history retains those commits.

## Future maintenance guidance

Read this ledger and AGENTS.md first. Use rg and Git reachability to narrow investigation; consult the preserved-component list before repeating migration/icon/signing audits. Append only new findings, evidence and actual checks. Keep release work and maintenance commits separate, retain uncertain items, and record explicit deferred work. Do not publish a new application release solely for maintenance without authorization.

## 2026-10-27 — pre-0.12 Phase 3 cleanup and consolidation

Purpose: remove only independently verified obsolete development artifacts, retain unique work and make retained commits/evidence discoverable from the primary Opus repository. The owner requested no additional backups and no broad rebranding.

- [x] Rechecked all candidate heads/status/ignored files, current GitHub heads and draft PRs #39/#40; neither PR nor GitHub was modified.
- [x] Removed the clean Stage 1 detached review, CI-only, and Stage 6 docs worktrees with normal `git worktree remove`. All three had zero untracked/ignored files, zero commits outside Stable and no observed process use; their commits remain reachable from `v0.11`.
- [x] Removed 71 source-equivalent Python bytecode files. Unchanged tracked source was checked against each worktree HEAD, regenerated code objects compared without executing modules, and current file-use checks performed. Five unmatched candidates were retained.
- [x] Removed six merged, unused local branches with `git branch -d`: Stage 6 planning, Stage 1/2 planning and Stage 3A/3B/4. All original heads remain reachable. Git refused normal deletion of `ci/stage5-emulator-verification`; it remains untouched. No force deletion, remote deletion, tag change or history rewrite occurred.
- [x] Verified `git fsck --full` (exit 0), original owner-file hashes/current source HEAD, exact unchanged tag/remaining-ref identities, Stable APK hash and existing Phase 2 backup checksums. Seventeen worktrees and 27 local branches remain.
- [x] Added the retained-work consolidation index (archived; historical reference removed). Committed content is already accessible through the shared `Opus/.git`; no unfinished code or private evidence was copied into Stable.
- [ ] Switching/updating the active primary checkout is deferred: shells, tmux and agents still use its older Stage 5 state. Catalogue, Stage 7A, Stage 7B, Stage 8, Cloud and C2 also have live process dependencies.
- [ ] Remaining untracked/ignored/private evidence, large AVDs, dumps and dependency caches stay in place where unique-data or recovery questions remain. No extra backup was created and no signing material, user data or standalone PianoApp Opus was touched.

Removed allocated-file footprint: **91,348,992 bytes (87.1 MiB)** across `/home` and tmpfs `/tmp`; this is not a guaranteed Btrfs physical-space delta. No Android build/test, emulator, ADB or physical-device verification was performed for this source-preserving cleanup. No application source, package ID/namespace `com.opus.piano`, database/schema, preferences or release artifact changed. `v0.11` remains `ab7d66ddafe0bcf2f23270682116ee2e02f828eb`; remote main remains the recorded publication receipt `1c943dc925231a3725a0e9d9aa6b3e34d19e445a`. Phase 3 documentation is left reviewable; no commit, push, release or Gould 0.12 implementation occurred.

### 2026-10-27 — Phase 3 continuation, duplicate-dependency verification

This checkpoint supersedes the initial Phase 3 counts above while preserving that earlier audit trail.

- [x] Compared complete dependency trees under `/tmp/goldberg-stage6-handlers`, `/tmp/goldberg-stage6-public-admin-abuse` and `/tmp/goldberg-stage6-security-local` against retained Cloud copies. Relative paths, every regular-file hash/executable mode and symlink targets matched. Rechecked process use and both copies immediately before removing only the six redundant `spikes/stage6-auth-local/node_modules` / `spikes/stage6-schema-pg/node_modules` directories.
- [x] Removed the handlers worktree with ordinary `git worktree remove` once status/untracked/ignored checks were empty and its original HEAD `262847e` was confirmed reachable from Stable.
- [x] Removed local `ci/stage5-emulator-verification` (`67d9cca`) and `spike/goldberg-0.11-stage-6-handlers-local` (`262847e`) using ordinary `git branch -d` from the existing Cloud checkout at current main. The CI branch was merged into that HEAD, resolving the earlier refusal from old Stage 5 without any force flag, history rewrite or source checkout switch. Fresh GitHub branch/PR checks found no PR dependency; no GitHub branch was deleted.
- [x] Preserved eight publication-record files under the public/admin and security temporary worktrees' ignored `.gradle` directories; before/after hashes match. Those worktrees remain because the records may be unique. No cache-name assumption was used to delete them.
- [x] `git fsck --full` passed again; source HEADs/status and all refs other than the two explicitly removed local branches remained unchanged. Sixteen worktrees and 25 local branches remain, with all 33 remote branches and all 14 tags retained.
- [ ] The primary source checkout transition remains deferred: a fresh host check still found 16 live processes with working directories under Opus, including shells, tmux and other agents. No sessions were terminated or modified.

Second-batch removed allocated footprint: **42,057,728 bytes**, entirely under tmpfs `/tmp`; cumulative Phase 3 footprint: **133,406,720 bytes (127.2 MiB)**. These are allocated-file accounting figures, not guaranteed physical-space deltas. No extra backup, package installation, build/test, ADB action, release, rebranding, source implementation, commit or push occurred. Existing backups, primary owner files, standalone PianoApp Opus, `com.opus.piano`, signing and persistent-data identifiers remain protected.

created by stokonn with love <3

### 2026-11-14 — Gould 0.15 owner-device screenshot quarantine

Five accidentally tracked owner-device screenshots were copied to the private
mode-0700 directory `/tmp/gould-015-owner-screenshots`, SHA-256 compared
byte-for-byte, then removed from the repository tree. Backup files remain
present; no image content was opened or republished. Hashes:

- `Screenshot_20261113_181702_One UI Home.png` — `3bc143c410a43ab6d444c34bcc998fa01a809de3c64b61bed0f309eac256f1fc`
- `Screenshot_20261113_183842_Gould.png` — `bad51dfb99d82d884b757321c2bf87e669ca8392e77df72b1269d84566bcaabb`
- `Screenshot_20261113_183856_Gould.png` — `732ca3c91eaeed1ae08590e115fec52fdb574e0387e1a86f645bcae13c34c0a1`
- `Screenshot_20261113_183903_Gould.png` — `1e3d9a05e248edbab4a0a3b0ceef0eba73aec2be8fcb972824afbd1d688b9ae9`
- `Screenshot_20261113_183906_Gould.png` — `2e6e3ccb28cb8e1e6ed8781e4b0f963a6ccf7d8a63e9b56de53b2179c7c8c946`

This is custody evidence only; it is not emulator or physical-device QA. The
private `/tmp` copy is session-local and must be dispositioned by the owner
before that temporary filesystem is cleared.

### 2026-10-23 — local API M2 disposable resource cleanup

No application/legacy components removed. Scoped API M2 rootless PostgreSQL runner
now records its anonymous volume identities, removes only its UUID-named container
with --volumes, and verifies both container and volume absence. Four initial M2
anonymous volumes were attributed through saved container receipts and adjacent
Podman create events (<20ms, no intervening creates), checked unused, removed
individually and absence-verified; unrelated volumes retained. Evidence is in
`spikes/stage6-api-v1-local/results/m2/volume-recovery-{attribution,cleanup}.json`.
Final source-bound `pg-lg7ei69p` passed19 actual PostgreSQL tests and all focused
regressions; container/volume cleanup verified. No system services, shared/hosted
DBs, user data, migrations, backup formats, assets or signing identity changed.

### 2026-10-24 — private cloud readiness preparation

No cleanup or legacy component removal. New isolated readiness packet only;
historical001–004 SQL,prototype source/evidence,Android/Room/backups/signing and
all existing worktrees preserved. Disposable runner uses network=none/no ports,
immutable cached PG17 image and UUID-owned container/volume removal plus absence
verification.20 SQL checks passed in final source-bound run; no hosted mutations.
See Stage6 PRIVATE-CLOUD-READINESS.md.

### 2026-10-25 — private probe preparation

No application/legacy cleanup. Only new UUID-owned,network=none rootless PG
fixtures were removed with their volumes and absence verified (18 new role/
restore checks). Local workerd instances were loopback-only and disposed.
Existing migrations/ACL/readiness shell/evidence and other worktrees retained.
Accepted suites not rerun. See PRIVATE-DEPLOYMENT-PHASE1-2.md;no hosted mutation.

Initial local workerd generated only .wrangler/cache/cf.json outside the intended
build folder. Audited as new session-generated cache (absent at recovery),copied
byte-identically to private/tmp custody and hash-verified before removing only
that generated file and its now-empty directories. No metadata contents published.
Final runner cf:false/telemetry:false prevents another lookup.

### 2026-10-25 — bounded Stage 8 Discover repair

The isolated `fix/goldberg-0.11-discover-ux` branch consolidates Library/Discover metadata rendering into the shared responsive `EditorialMetadata` component. Only the duplicated active layout is replaced; no historical source evidence, schema, migration, backup format, release artifact or unrelated asset is removed. This is part of the authorized UX repair, not substantial legacy cleanup or release publication. Source-bound verification is maintained in the Stage 8 Discover checkpoint (archived; historical reference removed); do not infer native execution from host compilation.

## October 27, 2026 — host-accepted final consolidation retirement

The owner completed the aggregate host gate: 19/19 checks passed at 0ffebeb, 348 JVM tests/zero failures/errors/skips, Android/lint/artifact and synthetic backend/security/encrypted-backup acceptance passed; every one of 9,574 recorded source hashes was independently matched. After the owner confirmed historical sessions/services were saved and closed or relocated, nine worktrees were retired with ordinary Git commands, original commits/owner files/private records preserved by hash. No force, reset, clean, feature implementation or release publication occurred. One obsolete five-tab screenshot workflow was removed; essential quality/backend/emulator gates and byte-exact historical quality pins remain. See executed record (archived; historical reference removed). Seven external worktrees remain for unresolved private/historical artifact disposition; GitHub administrative mutations remain blocked by this executor’s network/capabilities, not by the cleared host test gate.

### 2026-10-27 — bounded administration safety review

The owner-provided independent OpenCode source review identified four controller guard defects and missing CI execution. ADMIN-SAFETY-REVIEW.md (archived; historical reference removed) preserves provenance, applicability, dispositions and re-review instructions. Corrections on `maintenance/admin-safety-review` disable unsafe branch retirement, bind the actual Git push destination, block ambiguous workflows before mutations, preserve unique per-run receipts and add independent regression CI. No cleanup operation, source/backend feature, release, identifier or signing change was performed. Maintenance remains incomplete pending independent re-review, approval and historical private-data custody.

Second independent review confirmed the four original controller fixes at `2c6eb18`; a further required-active-registration preflight correction and missing/disabled regressions pass 26 local administration tests. The post-operation check and all workflow definitions remain unchanged. Third read-only host review is required with the owner-specified model; no main merge or cleanup operation is authorized by this checkpoint.

Third independent review at `85b237f` passed its defined source scope with no unresolved findings. Exact receipt, commit/hash validation, limitations and preservation are recorded in ADMIN-SAFETY-REVIEW.md. The separate administration CI executed 26 passing tests. Acceptance handoff changes are documentation only; no main merge or destructive cleanup occurred. Owner merge approval and protected private-data custody remain outstanding.


## 2026-11-11 — documentation and repository-state maintenance

Scope: reconcile the current maintenance entry points with the live GitHub repository after Gould 0.13 publication. This is a documentation/inventory pass, not application cleanup.

- [x] Read root `AGENTS.md`, this permanent maintenance policy, current status/handoff, the final branch and Actions/RC audits, and the 0.13 release documentation.
- [x] Verify the canonical `main` SHA, merged PR #48, published `v0.13` pre-release, and exact-base CI at `c8980539`.
- [x] Confirm the GitHub repository reports Wiki enabled; keep `docs/wiki/` as the maintained source. Separate Wiki repository/API returned 404 in this audit, so public Wiki synchronization remains **unverified**.
- [x] Confirm no open PRs or Issues at the start of this audit.
- [x] Record that GitHub reports `main` unprotected; no repository settings were changed.
- [x] Preserve the existing branch/worktree classifications and private-data custody blockers. No branch, tag, release, worktree, application/backend source, workflow, asset or user data was changed.
- [ ] Review/merge the documentation-only maintenance PR after its exact-commit CI passes and the owner approves.
- [ ] Verify/synchronize the public Wiki through an authorized, non-destructive path.
- [ ] Resolve seven protected historical-worktree custody blockers and six blocked historical branches only through their existing separately reviewed procedures.

Verification: GitHub API readback confirmed `main=c8980539bb76408d6f1284e4b3a885cdb71af6fc`; required checks `host-quality`, `synthetic-postgres` and `administration-safety` all completed successfully at that exact base commit. These are **base-commit** results, not results for the maintenance branch. No Gradle build, Android test, emulator, ADB, application test or physical-device operation was performed for this docs-only pass.

The repository is **not declared fully maintained** while protected custody, Wiki synchronization and branch-protection configuration remain unresolved. Do not start Gould 0.14 implementation from this record; use the separate Phase 1 workflow.

created by stokonn with love <3

### 2026-11-13 — Fedora API 37 emulator crash recovery

No application runtime workaround or Fedora security-policy relaxation was
introduced. The repeated API 37 exit 139 was traced from two retained QEMU core
dumps to `RenderThread` SIGSEGV/`SEGV_ACCERR`; Fedora audit records an SELinux
`execheap` denial immediately before each fault while running
`swiftshader_indirect`. The affected API 37 Play Store AVD also had bad metadata
(`target=android-0`) despite pointing at the API 37 system image. Recovery uses
the existing correctly generated API 37 Google APIs AVD and headless `swangle`;
no AVD was deleted, no package installed, and host KVM/SELinux configuration was
not changed. Host `/dev/kvm` is readable/writable and `emulator -accel-check`
passes; sandbox-hidden KVM/ADB access was not misattributed to the Fedora host.
The repeatable start/readiness/instrumentation/shutdown gate and evidence are in
`run-gould014-emulator-verification.sh` (archived; historical reference removed).
The focused API 37 runtime batch passed 21 instrumentation tests after correcting
three test-fixture expectations and adding cosmetic Apply persistence coverage;
the batch also passed responsive navigation/accessibility checks across 32
configurations.
Full suite, launcher-host widget placement, signed build and upgrade gates remain
tracked as pending in the Gould 0.14 checklist. No release, GitHub, or Git
integration action occurred.

## 2026-11-26 — toolchain modernization stabilization (in progress)

Purpose: resume the existing `maintenance/toolchain-modernization` worktree
without losing its uncommitted API-37, schema-13, catalogue, backup and upgrade
acceptance fixes. No release, commit, push, merge, or `main` modification is
authorized.

### Checklist and current progress

- [x] Verify branch `maintenance/toolchain-modernization`, expected HEAD
  `53aca8b6456e22ac02ebc6f6666c84f9d6260650`, status, full existing diff,
  untracked-file inventory, recent commits, remote, tags, GitHub releases/issues,
  and milestones. The expected branch/HEAD match; 22 tracked files were already
  modified and no untracked files were present at takeover.
- [x] Inspect existing Actions at that exact committed HEAD without triggering
  CI. Quality checks (run 45721973195) and iOS build (45725114680) passed;
  optional Android emulator run 45721980526 failed API-36 acceptance because
  the old upgrade verifier required exact row equality for `local_app_state`
  across the schema-12→13 additive tour-column migration. The API-37 job was
  skipped. The working-tree verifier change now compares common columns and
  validates added columns against Room-declared defaults; local unit coverage
  passes 20/20. These are historical HEAD results, not current dirty-tree CI.
- [x] Inspect host Gradle/instrumentation processes, API-37 ADB/emulator state,
  Gradle lock, old log, report path and per-test logs. No Gradle process or lock
  holder remained; `emulator-5554` was booted, API 37, `ro.kernel.qemu=1`.
- [x] Classify the old test run conservatively. Device logcat says `290 tests, 3
  failed, 0 ignored`, but the Gradle log ends at
  `:app:connectedDebugAndroidTest`, with no Gradle final status or report XML.
  The old task is therefore **interrupted/incomplete**, not a pass. A residual
  `com.opus.piano.test` package was stopped on the disposable emulator after its
  captured test log showed no continuing execution.
- [x] Attempt the fresh full API-37 run through `scripts/gradle-lock.sh`. The
  first recovery attempt exceeded the shell tool's 120-second limit and was
  terminated (exit 143); it is incomplete and is not test evidence. Partial
  logcats/output and the timeout reason are preserved under
  `stage5-ci-results/interrupted-at-shell-timeout-20261126T/`. The isolated
  schema-preservation helper suite passed 20/20 via
  `python3 scripts/test_upgrade_table_expectations.py`.
- [x] Recheck that no Gradle lock holder remained, preserve the residual device
  logs, and stop only the stale instrumentation and app packages on the
  disposable emulator before retrying.
- [x] Complete a full API-37 diagnostic run through the lock: **290 tests, 1
  failure, 0 errors, 13 skipped**, 7m05s, Gradle exit 1. Its only failure was
  `DiscoverEditorialAcceptanceTest.automaticSearchAndEditorialJourneysWithPreservedEvidence`
  at `Missing primary action`; the semantics tree showed “Open existing repertoire
  entry” instead of the expected Add action. All Stage8c UI tests passed in this
  run. The app package was retained from the manually interrupted prior run, so
  this action mismatch is stale test data, not evidence that the product action
  is wrong. Gradle uninstalled the package at this diagnostic task's completion.
- [x] Re-run the affected editorial test on the clean install: **1/1 passed,
  0 failures/errors/skips**, exit 0. This supports stale app-data contamination as
  the only failure in the 290-case diagnostic run.
- [x] Make the editorial fixture robust to test ordering: after its catalogue
  installation/landing step, explicitly call the idempotent
  `LegacyCatalogueImport.synchronize()` so a legacy cache row seeded after a
  prior app-scoped one-shot `prepareLocal` is still imported.
- [x] Verify the explicit-import change on API 37: focused
  `DiscoverEditorialAcceptanceTest` **1/1 passed, 0 failures/errors/skips**, exit
  0 in 2m11s. Gradle uninstalled the package afterwards.
- [x] Rerun the full API-37 suite from the clean package after the explicit
  import fix: **290 tests across 66 classes, 0 failures, 0 errors, 13 skipped**,
  Gradle exit 0 in 7m04s. Source identity is HEAD
  `53aca8b6456e22ac02ebc6f6666c84f9d6260650` plus patch SHA-256
  `10caa06e213eae2e290fa4be39f2ed0e7f67768b47a2e8a2147abef98010cb67`.
  All 13 skips are explicit assumption-gated Samsung, external metadata/provider,
  synthetic Stage 8 rehearsal, or real-launcher checks. XML SHA-256
  `65a7b6047ed1cec0ccb2a61da6aa2a26e527fae0dda90fc12a1fa008d6409719`; full
  output and per-test logcats are preserved in
  `stage5-ci-results/api37-full-after-import-fix/`. XML class breakdown:
  migration **13/13**, backup **31/31**, catalogue **26/26**, and local
  community **5/5**; each had zero failures, errors, or skips.
- [x] Run `scripts/ci_android_acceptance.sh` on the existing disposable
  `stage5-api36` AVD: **PASS, exit 0**. The emulator was API 36 with
  `ro.kernel.qemu=1`; its preexisting 0.14.0-dev package data was cleared only on
  that disposable AVD to seed schema 8. The published v0.10.1 APK was verified
  as debuggable (so `run-as` works), package `com.opus.piano`, code 11, SHA-256
  `854bbfebf617ec920df60d181a12e0dcbd2fed10052f2479903a78a290cef312`, trusted
  cert `53eface4978f03dd7f0d7f1eb97ab94eed97055fe04a2a0fab9a7f280141d59e`; no
  signing key was used. The initial concern that the APK was non-debuggable was
  incorrect; observed `application-debuggable` and the real script passed.
  Upgrade v0.10.1/schema 8 → 0.15.0-dev/schema 13 retained original rows and
  preferences, 37 sessions, recovery archive, unfinished draft and badges;
  17 expected additive tables were present, foreign-key and integrity checks
  passed. Offline state, Wi-Fi→mobile default-network change, Data Saver
  enable/disable readbacks, and cold starts passed. Startup samples were small
  emulator samples only (baseline median 1449 ms; candidate median 1490 ms), not
  a device-performance claim. Full evidence is archived at
  `stage5-ci-results/api36-acceptance-20261126T192405Z/`.
- [x] Run `python3 scripts/check_admin_retirement.py`: PASS; retired admin,
  contract, backend-workflow and Gradle integration surfaces remain absent.
- [x] Run `scripts/verify-release.sh`: **PASS**, 137s, audit row appended to
  `docs/planning/gould-0.15/verification-audit.jsonl` at `53aca8b-dirty`.
  Clean `assembleDebug`, `testDebugUnitTest` (**320 tests, 0 failures/errors/
  skips**), `assembleDebugAndroidTest` compilation, and `lintDebug` passed. Lint:
  0 errors, 188 warnings, 1 hint. All seven policy checks passed, including
  migration DDL v1–v13, backup fixtures formats 1–3, localization (1242 EN/CZ
  resources), history paging, UI literals, curated catalogue, and agent policy.
  Android-test assembly is compilation only; runtime evidence is the separate
  API-37 full suite above. The debug APK used the existing default debug
  keystore (certificate matches the trusted fingerprint); this was a debuggable
  internal test build, not a release signing invocation.
- [x] Run the separate `:activity-domain:jvmTest`: **31 tests, 0 failures,
  0 errors, 0 skipped**, exit 0 in 17s.
- [x] Run `:app:assembleRelease`: **PASS**, unsigned APK
  `app/build/outputs/apk/release/app-release-unsigned.apk`, 98,025,132 bytes,
  SHA-256 `9d16f8e725eeef3e106792d8cb8deba63a50a4e19d4b3cdafc8236d0b1573679`.
  Package `com.opus.piano`, version `0.15.0-dev`, code 17, minSdk 30, targetSdk
  37. ZIP integrity passed; `apksigner` correctly reports it unsigned. No
  release signing configuration or production release-signing command was used.
  `scripts/check_admin_retirement.py` passed separately.
- [x] Append the verification results and review the complete diff; final
  `git diff --check` passed, no nonignored untracked files remain, high-confidence
  secret-pattern scan found no matches, no AI co-author metadata was added, Git
  author remains `stokonn <stokonn@gmail.com>`, and `main`/`origin/main` are still
  `850669df3dfe549238096806540595cc10081a87`.
- [ ] Exact-working-tree GitHub Actions CI was not triggered (no commit/push or
  workflow dispatch without approval). Physical Galaxy A55 acceptance remains
  owner-only and pending; no physical-device testing was performed.

Root causes: API-36 upgrade verification compared positional full rows for
`local_app_state` and rejected legitimate additive schema 12→13 tour columns;
the verifier now checks common-column data preservation and Room-declared
migration defaults, with 20 passing Python regressions. The Discover test could
miss a newly seeded legacy cache row because app-scoped `prepareLocal` is
one-shot; it now explicitly runs idempotent `LegacyCatalogueImport.synchronize()`
after catalogue installation. A separate diagnostic run's “Open existing”
action was caused by the target app package surviving the earlier interrupted
instrumentation run; after Gradle uninstalled it, the focused test and clean
full suite passed. The two historical Stage8c accessibility failures did not
recur in either completed full run; no source fix is claimed for them.

The standard Gradle connected-test output directory is fixed, so the first fresh
task replaced the old per-test logcat set. Its full Gradle log and captured
device-error trace were preserved; the later interrupted-at-timeout output and
complete diagnostic/final reports were also saved to distinct ignored evidence
directories. The final API-37 run was complete and passed; the earlier interrupted
runs remain incomplete and are not counted as passes. No physical-device testing,
commit, push, CI dispatch, or publication occurred.

### 2026-12-11 — repository cleanup and architecture audit (Gould 0.18 source)

Owner-requested cleanup of the whole Gould development environment. No feature,
UI, database, backup, catalogue, signing or release change was intended; the
working tree already contained the unreleased Chopin catalogue and Movement →
Studio work, which was preserved untouched.

**Environments found.** One Git worktree (`~/Projects/Gould`, branch `main` at
`b1ff3e08`), one additional clean clone (`~/Gould` at `44884706`, one publishing
commit behind `origin/main`), nine local branches (seven fully merged), three
remote branches and 18 tags. `stage5-ci-results/` and the `.gould-018-*`
directories hold the only copies of local 0.18 verification logs/APKs and were
preserved.

**Removed (regenerable artifacts only).** Repository size fell from 6.0 GB to
2.5 GB:

| Path | Size | Why safe |
|---|---|---|
| `build/tmp-catalogue/` | 2.5 GB | Intermediate benchmark databases rebuilt from `build/curated-018/dataset.json`; referenced only by a dated Gould 1.0 benchmark record. |
| `app/build/{intermediates,kotlin,kspCaches,generated,tmp}` | ~0.5 GB | Gradle/KSP build outputs regenerated by the next build. |
| `.gould-015-release-final-verification/app/{intermediates,tmp,kspCaches,kotlin}` | ~0.64 GB | 0.15 build snapshot; its APKs, reports and fixtures were kept. |
| `scripts/__pycache__/` | 20 files | Regenerable bytecode. |
| `.kotlin/`, empty `.gould-018-ui/` | 0 bytes | Empty tool directories. |
| `/tmp/goldberg-community-*`, `/tmp/community-archive-rollback-*`, `/tmp/gould-*/` | 159 dirs | Stale test fixtures from 2026-10-10 runs; no live process used them. |

**Removed dead Kotlin declarations** (each had no reference in `app/src`,
manifest, resources, scripts, CI or navigation; confirmed by repository-wide
symbol search and the R8 release mapping, then compiled):

- `ui/Theme.kt`: `AdminTheme`, `JournalLightSemantics` (admin surface retired; `adminColors` retained because a theme test covers it).
- `ui/JournalComponents.kt`: `JournalEmpty`.
- `ui/OpusApp.kt`: `PieceProgress`, `PracticeDial`.
- `ui/ActivityScreen.kt`: `activityColor`.
- `ui/CompositionScreen.kt`: `MetadataLine`.
- `ui/RecordingsScreen.kt`: `ListenAndStudy`.
- `ui/BalancedHome.kt`: `MetricTile`, `WeeklyJournalChart`, `metricLabel`.
- `ui/ComposerCatalogueScreens.kt`: `BachCollectionScreen`, `rememberBachCatalogue`; `BachWorkScreen` retained because an instrumentation test imports it.
- `data/MusicMetadata.kt`: `pieceEra`, `pieceGenre`, `learningProgress`.
- `data/catalogue/CatalogueModels.kt`: unused `CataloguePortrait` projection.

**Local branch consolidation.** Deleted seven local branches whose commits are
all reachable from `main` (0 unique commits, verified with `git rev-list --count
main..<branch>`): `docs/gould-0.18-integration-record`, `gould-0.18-ui-fixes`,
`gould-0.18/compact-catalogue-search-portraits`,
`gould-0.18/composition-artwork-catalogue-cleanup`,
`maintenance/toolchain-modernization`, `patchofbugsbfr1.0` and
`release/gould-0.18.0-integration`. `ios/gould-native-app` (one unique commit) and
all tags/remotes were preserved.

**Documentation.** Added `scripts/README.md` classifying authoritative,
catalogue-pipeline, optional-emulator and historical tools. Updated
`docs/wiki/Developer-Guide.md` with the actual current architecture, data flow,
build tiers, generated-versus-authoritative file rules and the known dual
catalogue surface. `GOULD-CURRENT-STATUS.md` carries a dated publication note.

**Deliberately preserved.** The second clone `~/Gould` (clean, fully recoverable
from the remote, but deleting a working copy needs owner confirmation), all
tracked verification logs under `docs/planning` (including the 379 MB historical
stage evidence), `stage5-ci-results/`, `.gould-018-release/`,
`.gould-018-emulator-evidence/`, `build/curated-018/` (source dataset and cache),
`build/release-artifacts/`, `scripts/stage8*`, `scripts/community-local` and the
one-off provenance scripts. The unreleased Chopin/Studio changes, all artwork,
uncommitted drafts, `app/schemas/`, signing material and user data were untouched.

**Remaining debt.** The legacy `CatalogRepository`/`CatalogScreen` path and the
bundled `data/catalogue/` store both remain reachable; merging them needs a
separate, verified navigation/data migration. `data/community/` is device-local
draft storage whose name still suggests the retired backend. Several historical
Android-test helper classes are unreferenced but kept as evidence. Emulator QA
remains unavailable on this host (guest boot crashes); no visual check is claimed.

## Phase 2 — architecture consolidation, 2026-12-11

Second owner-requested cleanup pass: resolve remaining architectural debt rather
than re-audit. No commit, push, merge, tag or release was performed; the
pre-existing unreleased Chopin/Movement work was preserved and every change was
made on top of it.

**Catalogue consolidation (one architecture).** The retired Open Opus browsing
surface was removed from the application while the canonical bundled catalogue
was kept:

- Deleted `ui/CatalogScreens.kt` (`CatalogScreen`), `ui/ComposerScreen.kt` and
  `ui/Connectivity.kt`; their still-shared helpers moved to
  `ui/CatalogComponents.kt`.
- Removed the `catalog`, `catalog/composer`, `catalog/work` and `DISCOVER`
  navigation destinations. `selectedTab` still maps persisted legacy route
  strings to their owning tab, so an old back stack restores correctly.
- `CompositionScreen` is now the general saved-piece detail: it reads catalogue
  label, original title and composer identity from the canonical
  `ComposerCatalogues`, and no longer fetches or adds Open Opus works.
- `CatalogViewModel` exposes only the persisted `CatalogSnapshot`;
  `CatalogRepository` keeps the snapshot, cache sizing/clearing, restore
  serialization and the legacy table projection. Its Open Opus HTTP client,
  search/detail/profile methods, portrait downloading and `WikimediaProfile`
  were deleted.
- The Room `catalog_composers` / `catalog_works` / `catalog_cache` tables are
  deliberately retained: `LegacyCatalogueImport` replays them into the bundled
  catalogue and saved repertoire entries still resolve labels from them. No
  migration, table drop or data rewrite was performed.
- Obsolete tests of the removed surface were deleted or reduced
  (`SmartCachePersistenceTest`, `Stage7aCatalogueBootstrapTest`,
  `ComposerFavoritesUiTest`, `RepertoireSearchPrivacyTest`, the legacy `add`
  case in `CatalogDatabaseTest`, the media-portrait case in
  `Quality092PersistenceTest`, and two legacy route assertions in
  `CatalogueNavigationTest`). Behaviour still covered by the canonical
  catalogue keeps its tests.

**`data/community` → `data/drafts`.** The package and the types that implied a
remote community were renamed (`LocalDraftRepository`, `DraftStore`,
`DraftArchive`, `DraftRepository`, `DraftSession`, `LocalDraftCredentials`,
`ContributionCodec`, `DraftTransport`, `OverlayCache`, `DraftProblem`, …).
Persisted identifiers were kept unchanged for compatibility: the
`noBackupFilesDir/community-v1` root, `community-credentials.v1`, the Android
Keystore alias, the `application/vnd.gould.community-drafts+json` MIME type and
the `gould-community-drafts` archive format. The production transport remains
disabled and no networking was introduced. The stale privacy text that still
claimed a Cloudflare/Supabase catalogue backend was corrected in EN and CZ.

**Second clone.** `~/Gould` was re-verified as clean, on `main` at `44884706`
(strictly behind and an ancestor of the active checkout), with no stash, no
untracked or ignored files, no extra worktree, and every local/remote ref
identical to the active repository. It contained no unique commit, artifact or
configuration and was removed, recovering 1012 MB. The active
`~/Projects/Gould` checkout was untouched.

**Release artifact.** `app/build/outputs/apk/release/app-release-unsigned.apk`
is intentionally unsigned: no production keystore or CI signing secret exists in
this environment, and the published 0.18.0 asset (54,023,327 bytes, SHA-256
`70e77ef8234146712168cd7210c933fb9f71281487e38a2b8e0a9688a524d8a6`) is not
present locally, so a correctly signed artifact cannot be restored or
reproduced. `.gould-018-release/` and `build/release-artifacts/` were preserved
as evidence; the two APKs there verify as debug-signed (`CN=Android Debug`), not
with the trusted production certificate. Nothing was re-signed or overwritten.

**Evidence and scripts.** No historical evidence was deleted:
`docs/planning/` (379 MB), `stage5-ci-results/`, `.gould-018-release/`,
`.gould-018-emulator-evidence/`, `.gould-018-release-final-verification/`,
`build/release-artifacts/` and `build/curated-018/` (live catalogue-pipeline
workspace) were retained. Only `scripts/__pycache__/` was removed. All scripts
and `scripts/README.md` were reviewed; no script was deleted because each
remaining one is either authoritative, part of the catalogue pipeline, an
optional emulator helper or dated provenance. The README gained a common-commands
section and notes the historical `community-local/` name.

**Verification (executed on the working tree at `b1ff3e0` + dirty changes).**

| Check | Result |
|---|---|
| `scripts/verify-fast.sh` | PASS, 26 s; 460 JVM tests, 0 failures (plus the 14 static checks) |
| `python3 -m unittest discover -s scripts -p 'test_*.py'` | PASS, 112 tests |
| Bach/Chopin catalogue validation and audits | PASS (Bach included in fast static checks; Chopin 124 works / 111 confirmed / 202 movements / 4 collections / 14 entries) |
| `lintDebug assembleDebug assembleDebugAndroidTest assembleRelease -PgoldbergStable=true` | BUILD SUCCESSFUL, 3 m 37 s |
| Lint | 0 errors, 158 warnings |
| Release artifact | `app-release-unsigned.apk`, 48,583,872 bytes, `com.opus.piano` 0.18.0 (code 18), unsigned; SHA-256 `57ab5dc80e7582f8b5ac2737c380dbb7b78e6d0330cb415cdf1dddddc2fb9021` |
| Instrumentation execution | NOT EXECUTED — a bounded boot attempt of the disposable `gould018-verify` API 36 x86_64 AVD exited during startup before ADB registered a device (the existing host KVM/guest limitation); the instrumentation APK compiled only. No emulator state or process was left behind. |

**Remaining debt.** Room `catalog_*` tables stay as migration/label input until
`LegacyCatalogueImport` and saved-entry labels have a verified replacement; that
needs a versioned migration with real fixtures. The `data/drafts` package keeps
the retired contribution wire/session model (production transport disabled) and
historical on-disk names. `build/curated-018/` remains a large, gitignored
pipeline workspace. Correctly signed release artifacts still cannot be produced
without the production signing material.

## Final stabilization review — 2026-12-11

Independent review of all 269 working-tree entries (227 modified, 20 deleted,
22 untracked), including the pre-existing Chopin/Movement work. Nothing was
committed, pushed, merged, tagged or published.

**Defect found and fixed.** The new per-movement session link stores each
movement's own credited time, but `MovementRepository.addSession` created its
link with the default `durationMillis = 0`. Manual "Add practice session"
entries therefore appeared in a movement's history with 0 minutes and did not
contribute to the Work practice total. The link now records the session
duration. A regression assertion was added to `BachMovementTest`, and the
existing Work-total test now covers the corrected value.

**Coverage added.** JVM regressions now cover Work-state derivation
(`overallWorkState`/`WorkProgressSummary`), stable distinct negative movement
queue ids, and removing then re-adding the same Movement while reusing its part
and ledger id. Queued-movement draft encoding, multi-movement Studio linking,
idempotent Work→Repertoire and derived Work state remain covered by the compiled
instrumentation tests.

**Architecture verification.** Library/Discover search, browsing and add all go
through `DiscoverRepository`/`LocalCatalogueStore` and `CatalogueRepertoire`;
the retired `CatalogScreen`/`ComposerScreen` and their routes are gone.
`CatalogRepository` now only projects the persisted legacy snapshot and clears
disposable cache. Bach and Chopin share `ComposerCatalogue`,
`ComposerCatalogues`, `CatalogueWorkScreen` and `CatalogueCollectionScreen`;
composer differences are asset data only. A Work is one `pieces` row with a
unique `catalogWorkId`; movements are progress rows and session links; Work state
is derived, never stored twice. Studio movement parts are draft state until
completion and never create a Piece. Practice still runs through
`PracticeCoordinator`.

**Compatibility.** Room schema 16 matches `MIGRATION_15_16` exactly (composite
`(sessionId, movementId)` key, per-link duration, preserved old links with the
session duration). `check_migrations.py` and the real-fixture
`check_backup_fixtures.py` (fixtures 11→16) pass. Backup validation accepts old
links without a duration column and backfills it from the session; exports
include the new column. No `catalog_*` table was dropped and no backup format
version changed.

**Lint.** 0 errors, 156 warnings: 88 `UnusedResources` (mostly retired string
resources plus pre-existing unused assets), 19 `UseKtx`, 10 `UsableSpace`, and
small counts of attribute/icon/version notices. Two stale unused Open Opus UI
strings were removed from both English and Czech; no active UI text or database
path references the retired provider. Only one warning is in a file
changed in this cycle: `ConfigurationScreenWidthHeight` in
`ComposerCatalogueScreens.kt` (dialog-vs-sheet breakpoint uses
`Configuration.screenWidthDp`). It is a style/compat notice, not a functional
defect; no suppression or broad cleanup was added.

**Signing.** Release signing is **not available**. A keystore and credentials
are present in the configured environment, but its certificate SHA-256 is
`5a3fda3ccc7b23a87b02dca1abc5c63aa226b75f7b26950799457ff53282dd94`, which does
**not** match the trusted production fingerprint. It was not used, no debug key
was substituted, and no new identity was generated.

**Device/emulator.** Physical-device QA was not performed: agents must not
install, launch or test on the owner's phone. The earlier bounded disposable
API 36 AVD boot in this session exited during startup before ADB registered;
no emulator state was left behind. Instrumentation compiled only.

**Final artifacts (executed commands).**

| Check | Result |
|---|---|
| `scripts/verify-fast.sh` | PASS, 26 s; 463 JVM tests, 0 failures, 14 static checks |
| `python3 -m unittest discover -s scripts -p 'test_*.py'` | PASS, 112 tests |
| Bach/Chopin validation and audits | PASS (Chopin: 124 works / 111 confirmed / 202 movements / 4 collections / 14 entries) |
| `lintDebug assembleDebug assembleDebugAndroidTest assembleRelease -PgoldbergStable=true` | BUILD SUCCESSFUL, 3 m 55 s |
| Debug APK | `app/build/outputs/apk/debug/app-debug.apk`, 121,861,031 bytes, SHA-256 `d047b128a21c6a8d9a3531c297365938dc5ce9178ab83128e267568841a4834c` |
| Release APK (unsigned) | `app/build/outputs/apk/release/app-release-unsigned.apk`, 48,583,176 bytes, SHA-256 `1c683df45a37befa8e223217f30d3abd8d71d4c23606a869dfc318b8a2fec46a`, `com.opus.piano` 0.18.0 (code 18), no `debuggable`/`testOnly` attributes |
| Instrumentation execution | NOT EXECUTED (no usable emulator; APK compiled) |
| `git diff --check` | clean |

## 2026-12-17 — repository cleanup and version-independent tooling

Purpose: remove obsolete development harnesses and historical clutter, make
verification/CI tooling version-independent, and restore clean documentation
references without touching user data, schemas, backup fixtures, catalogue
assets, application ID, signing identity or iOS app code.

- Removed obsolete Stage 8 harness scripts (`scripts/stage8/`, `scripts/stage8c/`,
  `scripts/community-local/`), the `Stage8bAssessmentProbe` runner switch and its
  synthetic recorder class; kept the active `Stage8cUiRegressionTest` (current UI
  tests use its navigation/theme helpers) and restored the
  `Stage8IndependentPreservationTest` and `Stage8RestoreRetryTest` preservation
  probes. Removed old catalogue generators (`catalogue_generator.py`,
  `generate_musicbrainz_catalogue.py`, `check_musicbrainz_catalogue.py`),
  version-specific icon/emulator scripts and the tracked `.gould-015` Gradle
  init script and obsolete `.gitattributes` rules (all referenced deleted docs).
- Consolidated shared pure-Python checks into `scripts/check_static.sh`, used by
  `quality.yml` and all verification tiers (`verify-fast.sh`,
  `verify-integration.sh`, `verify-release.sh`); added
  `:activity-domain:jvmTest` to CI and all JVM verification commands; renamed
  the optional emulator workflow/output to `emulator-verification.yml` /
  `emulator-ci-results`.
- Reimplemented the deleted Stage 3B fixture validation as the maintained,
  version-independent `scripts/check_portable_v5_fixtures.py` (same checksum,
  schema, foreign-key, payload-hash and UUID guarantees). Verified it passes on
  the three committed fixtures.
- Redesigned `scripts/verify-audit.py`: no `ACTIVE_VERSION`; records app
  version/versionCode parsed from `app/build.gradle.kts`, commit, timestamp,
  tier, status, detail and source/tool fingerprints (including androidTest and
  static-check scripts) in the stable `docs/verification/verification-audit.jsonl`.
  Stable-mode detection accepts Gradle/environment property injection and local
  `gradle.properties`. Catalogue audits and provenance now use `docs/catalogue/`
  with repo-root-relative paths; catalogue working output is generically
  `build/curated-catalogue/`; verification matrix moved to
  `docs/VERIFICATION-MATRIX.md`.
- Preserved historical checkpoint, verification, audit and security records under
  `docs/ai`, `docs/planning`, `docs/verification` and `docs/maintenance` rather
  than deleting them; removed stale design-iteration screenshots/logs, old wiki
  version pages and obsolete generated clutter; rewrote the current Wiki pages
  and Developer Guide to describe the current architecture and published 0.18.0 /
  unreleased 0.19-dev state; preserved the final card-style verification report
  and all 144 screenshots, release notes, legal/licensing records, schemas,
  backup fixtures and catalogue assets.
- Phase 2 corrections: restored historical evidence and deleted preservation
  tests, repaired AGENTS policy wording, broken/stale documentation references,
  workflow/audit helpers and the integration-tier static-check gap; verified
  all workflow script references exist, schemas/backups/main source/iOS and
  signing configuration are unchanged, and repaired 117 pre-existing archived
  links to historical paths absent from the repository by rendering them as
  plain code references (zero broken local Markdown links remain).

Verification (executed in the isolated cleanup worktree, dirty base `21d1ffa`):

| Check | Result |
|---|---|
| `scripts/verify-fast.sh` | PASS, 15 s; compile, app and activity-domain JVM tests, static checks |
| `scripts/verify-integration.sh` | PASS, 36 s; full JVM suites, shared static checks, lint, `assembleDebugAndroidTest` |
| `scripts/verify-release.sh` | PASS, 28 s clean policy gate + all static checks |
| App JVM tests | 516 tests, 0 failures/errors/skipped (parsed XML) |
| Activity-domain JVM tests | 63 tests, 0 failures/errors/skipped (parsed XML) |
| Python checks/tests | `check_static.sh` PASS; 100 Python tests PASS; migrations, historical and portable v5 backup fixtures, localization, history, UI literals, policy/admin/publication guards, curated/canonical/Bach/Chopin audits PASS |
| Lint | PASS (`lintDebug`; no errors) |
| Debug and unsigned release assemblies | `assembleDebug`, `assembleDebugAndroidTest` and `assembleRelease` BUILD SUCCESSFUL |
| Instrumentation execution | NOT EXECUTED (not required for acceptance; compilation only) |
| Signing/publication | NOT PERFORMED; owner gates remain unchanged |

## P0 maintenance branch — December 18, 2026

Branch `fix/p0-product-maintenance` (base `f3ab0e2`) applies the verified P0 audit fixes:
movement-aware Home Continue/recent practice through one shared `PracticeInsights` resolver,
widget observation of `movement_session_links` and `movement_progress`, localized Studio
status/review labels, complete removal of the obsolete Wrapped route/UI/strings, and a small
rename of four hash-suffixed Studio resource keys. No Room schema, backup format, catalogue
asset, version, signing or iOS change was made.

Offline bundle subsystem (`app/src/main/java/com/opus/piano/data/offline/`) — investigated and
intentionally preserved:

- Production dependency: startup installs the APK-bundled MusicBrainz catalogue through
  `BundleStore`, `BundleManifestCodec` and `CatalogueBundleInstaller`
  (`OpusApplication.installBundledCatalogue`). `BundleStore` is therefore live catalogue
  infrastructure, not abandoned code.
- Unreleased download/job surface: `BundleJobStore`, `BundleScheduler`, `BundleJobRunner`,
  `BundleDownloadWorker`, `BundlePolicy` and `BundleNetwork` have no user-facing entry point.
  Only `OpusApplication` startup reconciliation and Stage 5 instrumentation/JVM tests reach
  them. `DiscoverScreen` explicitly ships no bundle management UI.
- Decision: preserve the subsystem because its store/codec/installer are required by the
  bundled catalogue and the download lifecycle is already covered by tests. Follow-up debt:
  either add an owner-approved consented management UI or remove only the unused download/job
  layer in a separate reviewed change. Do not delete it as dead code.

## Phase 2 product maintenance — December 18, 2026

Branch `fix/p0-product-maintenance` (base `f3ab0e2`), continuing after the Phase 1 work above.
No commit, merge, tag, push, publication, Room schema change, backup-format change, catalogue
asset change, version bump or signing change was made.

- **Widget 2.0:** kept the existing provider class names for launch compatibility.
  `QuickPracticeWidget` is now the Continue widget: while practice is active, draft, review or
  recovery it opens Studio unchanged; in the ready state it targets the latest valid piece or
  curated movement and selects/queues it without starting capture. A draft token or Review
  blocks target selection with the existing pending-session notice. `TodayPracticeWidget` is
  a new provider showing today's credited practice and current-week goal progress; its tap
  opens Activity. `WeeklyActivityWidget` keeps the weekly heatmap and annual view and adds
  current-week goal progress. Snapshot schema is version 3 with backward-compatible version 2
  reads; the cache remains disposable display data. No new dependency was added.
- **Manual update checker:** pure semver parser/comparator and release selector under
  `app/src/main/java/com/opus/piano/update/`, with an injectable HTTPS transport and one fixed
  official endpoint (`https://api.github.com/repos/stokonn/Gould/releases?per_page=20`). It
  ignores drafts, validates official `github.com/stokonn/Gould/releases/tag/...` URLs and
  semantic tags, treats installed `-dev` below ordinary pre-releases of the same base, allows
  pre-releases for installed 0.x stable builds per the pre-1.0 policy, excludes pre-releases
  for stable 1.0+, and reports only newer versions. Settings → About has a manual-only
  button with Loading/UpToDate/Available/Offline/Error states; there is no background check,
  no cache, no APK download or installation, and the About GitHub link now points to
  `https://github.com/stokonn/Gould`.
- **Discover:** curated composer detection now waits for the bundled catalogue state before
  choosing between the curated page and the generic composer page, so a curated composer no
  longer flashes the generic works section or issues a redundant generic works request.
  Curated works route to the shared `CatalogueWorkScreen`; generic works stay on
  `DiscoverDetailScreen`. Curated composers no longer show duplicate generic biography or
  metadata, and their generic encyclopedia action is hidden. Catalogue labels now consistently
  say Composer/Composers in EN and CZ (including the Composers tab and generic works heading).
- **Localization debt:** renamed a group of 11 hash-suffixed Settings resource keys to semantic
  names across EN/CZ strings, Kotlin references and one instrumentation reference. 348
  hash-suffixed keys remain as tracked follow-up debt.
- **Offline bundles:** preserved the existing Store/codec/installer and download/job layer and
  its startup reconciliation exactly as decided above; this phase added no management UI and
  deleted no subsystem code.

## Gould 0.19.0 release synchronization — December 24, 2026

- Audited and committed the remaining 0.19 working-tree implementation (onboarding,
  unified favorite composers and custom entries, floating navigation, Settings/About
  redesign, profile statistics/daily streak, layout customization, backup preference
  support and tests) in logical commits without rewriting history. Added the 0.19
  redesign screenshots and quotation verification record as documentation evidence.
- Ran the RELEASE gate on the committed source: PASS in 38 s (506 app JVM tests /
  68 classes, 63 activity-domain tests / 4 classes, lint 0 errors / 182 warnings,
  all shared static checks and 105 Python tests). Built and statically verified the
  signed 0.19.0 release APK with the documented init script; trusted certificate
  SHA-256 matched. The host emulator crashed with SIGSEGV during guest boot on two
  attempts, so APK installation and instrumentation execution are recorded as **not
  executed**; owner physical-device acceptance remains pending.
- Updated current documentation (README, CHANGELOG, release notes, wiki, privacy,
  backup, architecture/status/handoff, iOS status and scripts README) for 0.19.0 and
  Gould Catalogue 2.0 v3. Preserved historical release, verification, catalogue and
  maintenance records rather than rewriting them.
- Known tool debt: `scripts/check_curated_apk.py` still targets the removed 0.18
  MusicBrainz `.dbz` bundle and fails against v3; the active catalogue gate is
  `scripts/check_gould_catalogue_v3.py` (shared by `scripts/check_static.sh`).

## Codebase simplification — December 21, 2026

Branch `main` (base `8b3d8af`). No commit, push, merge, tag, publication, Room schema change,
backup-format change, catalogue-id change, version bump or signing change was made.

- Split the four large UI files by responsibility: `DiscoverScreen.kt` → `DiscoverScreen.kt`,
  `DiscoverSearch.kt`, `DiscoverFilters.kt`, `DiscoverComponents.kt`, `DiscoverDetailScreen.kt`,
  `DiscoverLabels.kt`; `ComposerCatalogueScreens.kt` → `ComposerCatalogueScreens.kt`,
  `CatalogueCollectionScreen.kt`, `CatalogueWorkScreen.kt`, `MovementPopup.kt`;
  `ActivityScreen.kt` → `ActivityScreen.kt`, `ActivityCalendar.kt`, `ActivityDialogs.kt`,
  `ActivityCosmetics.kt`; shared app-shell helpers moved from `OpusApp.kt` to
  `OpusComponents.kt`. Package names, exported screens and navigation routes are unchanged.
- Consolidated logic: one Activity statistic-row builder for the cards and detail dialog, one
  catalogue outcome formatter, one shared catalogue filter mapping, and one SHA-256/SHA-1
  helper (`data/Hashing.kt`) instead of local digest implementations. Removed the unused
  private `relationLabel` and `sourceKindLabel` helpers from Discover. Updated the audited
  legacy `SHA-256: ` UI literal entry in `scripts/check_ui_literals.py` to its new file
  `DiscoverDetailScreen.kt`.
