# Gould current status

## Repository state — December 11, 2026

Gould 0.18.0 remains the latest published GitHub pre-release (not Stable); the
release links, asset name and SHA-256 in `README.md` were verified in December.
The current `main` source additionally contains the shared Bach/Chopin catalogue
and Movement → Studio work, which is not part of the published 0.18.0 APK. A
repository cleanup removed only regenerable build artifacts, unreferenced dead
code and fully merged local branches. A second phase then consolidated the
catalogue on the bundled `data/catalogue/` architecture (retired Open Opus
browsing screens/routes removed; Room `catalog_*` tables retained only as
migration/label input), renamed the device-local `data/community/` package to
`data/drafts/` while preserving persisted identifiers, and removed the redundant
`~/Gould` clone. See the dated Phase 2 entry in
[`docs/maintenance/LEGACY-CLEANUP.md`](../maintenance/LEGACY-CLEANUP.md).

Final stabilization (same date) fixed one movement-history defect: manual
movement sessions linked with zero credited duration, so Work totals and
movement history showed 0 minutes; the link now records the session duration.
Final executed checks: FAST tier PASS (463 JVM tests, 0 failures, 14 static
checks), 112 Python tests PASS, Bach/Chopin validation PASS, lint 0 errors / 156
warnings, debug and unsigned R8 release builds successful, instrumentation
compiled only. Room schema 16 and backup fixtures 11→16 validate. Physical-device
QA is unexecuted by policy; release signing is unavailable because the configured
keystore certificate does not match the trusted fingerprint. No commit or push
was made.

## Achievement audit — December 13, 2026

The full achievement audit and its evidence are in
[`docs/maintenance/ACHIEVEMENT-AUDIT.md`](../maintenance/ACHIEVEMENT-AUDIT.md). The 7-day and
30-day badges were measuring a different streak than Activity and theme unlocks: they required a
valid session on every calendar day and ignored qualifying Day Off days. Both now use the canonical
`longestDayStreak` rule (weekly goals, Day Off, manual activity, Beta weeks), and badge progress is
reactive to goal/manual/event changes. Manual-activity and goal changes, playback evidence and
backup restore now persist evaluations; the discovery badge queues its missing notice. No schema,
backup-format, application-id, version or signing change was made.

The top 10 expansion proposals were then implemented, bringing the registry to 33 achievements:
First Movement Ready, Work Complete, Work Cycle, Repertoire Trio, Repertoire Gardener, Rest Well,
Gentle Return, One Hundred Sessions, Bach's Path and Chopin's Path. They read existing movement,
repertoire, session and activity data only; Work Complete/Work Cycle use curated movement totals
injected from the bundled catalogue. The legacy `currentPracticeStreak` helper was removed and
`PracticeInsights` now uses the canonical Day streak.

Executed: FAST PASS (34 s), 497 JVM tests / 0 failures, 112 Python tests, lint 0 errors / 157
warnings, debug + instrumentation compilation + unsigned R8 release build success. The two new
device persistence tests were compiled only. The remaining 20 proposals stay documented but
unimplemented. Changes are uncommitted working-tree edits on `main` at `e4b3e64` plus this audit.

## Backend retirement — November 25, 2026

The owner decided that Gould is an **Android-first, local-first application**:
the composer catalogue is bundled locally, music discovery uses MusicBrainz and
other third-party providers directly from the device, Google sign-in uses
Android Credential Manager with on-device Google profile name/avatar
synchronization, and practical application data stays local. There is **no**
product community backend, BFF, moderation system, admin API, community
database or custom cloud backend. The retired surface (BFF sources, Stage 6
backend spikes, admin contracts, canonical in-app admin client, backend
workflows and one-off backend stage documentation) has been removed from the
working tree; see [docs/architecture/BACKEND-RETIRED-2026-11-25.md](../architecture/BACKEND-RETIRED-2026-11-25.md).
No remote Cloudflare/Supabase or other remote resource was accessed or changed.

Consequently the former `synthetic-postgres` and `administration-safety`
required checks (owned by the deleted `community-bff.yml` and
`maintenance-admin.yml` workflows) no longer exist. Repository required-check
settings must be updated by the owner; `host-quality` and the optional
`stage5-emulator` workflow remain the Android CI surface.

## Current publication status — November 14, 2026

Gould 0.14.0 is published as the latest GitHub pre-release (not Stable):
[`v0.14.0`](https://github.com/stokonn/Gould/releases/tag/v0.14.0). Tag
`v0.14.0` points to the Gould 0.14.0 PR merge commit
`b507aaeb47187ac2280ecce2873bdf05cf2b40ee`. The signed APK asset is
`gould-0.14.0.apk`, SHA-256
`62c83ddef804a83b71bd05f3f0b09cec29a0784902ad79b0b16ec8bae75b1f2c`.
Package `com.opus.piano`, version 0.14.0, versionCode 16, non-debuggable, and
the trusted signing certificate were verified. Signed in-place upgrade and
visual emulator/screenshot review remain unexecuted; owner phone review is
separate from automated evidence.

The November 11 maintenance snapshot below remains historical evidence for its
date. Its release and next-work statements are superseded by this update; its
unrelated maintenance findings remain open where still applicable.

## Maintenance snapshot — November 11, 2026

**Snapshot branch:** `main` at `c8980539bb76408d6f1284e4b3a885cdb71af6fc`
**Published release at snapshot:** [`v0.13`](https://github.com/stokonn/Gould/releases/tag/v0.13), Gould 0.13 — Project Renaissance, GitHub pre-release (not Stable).

## Current verified repository state

- The latest verified `main` commit at this snapshot is `c8980539` (November 2, 2026), a documentation-only merge of [PR #48](https://github.com/stokonn/Gould/pull/48), updating the canonical Wiki sidebar source for Gould 0.13.
- PR #48 is merged. At the maintenance inventory on November 11, there were no open pull requests and no open Issues.
- Exact-commit CI at `c8980539` passed all three required checks at that time: `host-quality` ([run 41500959420](https://github.com/stokonn/Gould/actions/runs/41500959420)), `synthetic-postgres` ([run 41500959252](https://github.com/stokonn/Gould/actions/runs/41500959252)) and `administration-safety` ([run 41500959177](https://github.com/stokonn/Gould/actions/runs/41500959177)). The latter two checks belonged to backend workflows retired on 2026-11-25; their historical runs are preserved but the checks no longer exist.
- The repository has GitHub Wiki enabled and `docs/wiki/` is the canonical maintained source. PR #48 explicitly requires a separate Wiki synchronization. The Wiki repository/API could not be read during this audit (the expected `Gould.wiki` API endpoint returned 404); **public Wiki synchronization is therefore unverified**, not claimed complete.
- GitHub reports `main` as unprotected. This audit did not change repository settings; configure branch protection/rulesets separately and verify required checks before relying on them as an enforced merge gate.

## Current product and data boundaries

- At this snapshot, Gould 0.13 was the latest published pre-release; it was not Stable.
- Gould remains local-first. Practice data, recordings, repertoire and backups remain on the device unless the user deliberately exports them.
- The composer catalogue is bundled locally and online search goes directly to third-party providers under default-off consent. There is no community backend, BFF, admin API or custom cloud catalogue service; community submissions, backend OAuth and practice-data uploads do not exist.
- Application ID/namespace `com.opus.piano`, database `opus.db`, signing compatibility, stored identifiers, migrations, backup formats, legal notices and historical release assets remain protected.

## Maintenance outcome and remaining blockers

The November 11 maintenance pass is documentation/inventory only. It does not declare repository maintenance complete.

1. Seven historical worktrees still contain protected private/ignored originals whose independent custody is not established. Preserve them.
2. Six historical remote branches remain classified BLOCKED / NEEDS OWNER DECISION. Do not delete or merge them based on age or reachability alone.
3. The maintenance handoff and older audit records contain historical checkpoints. Their dated evidence remains intact; this status is the current entry point.
4. The public Wiki synchronization remains unverified as described above.
5. Branch protection is disabled on `main`; no settings mutation was performed.

No application source, backend source, CI workflow, release asset, tag, branch, worktree, signing material or user data was changed by this documentation maintenance pass. No build or application test is claimed; the exact-base CI results above predate this maintenance branch.

## Next work

- Review and merge the documentation-only maintenance PR after its own checks pass and owner approval.
- Resolve Wiki repository access/synchronization without overwriting existing pages or history.
- Resolve protected historical-data custody only through a separately reviewed, backed-up procedure.
- The Gould 0.14 publication status is recorded at the top of this document. No unrelated maintenance authorization is changed by that release.

## Instructions versus history

`AGENTS.md`, this status document and `docs/ai/HANDOFF.md` describe current operating instructions. `docs/planning/gould-0.13/CHECKPOINT.md`, `RELEASE-READINESS.md`, historical verification files and older Stage 6/7 documentation preserve prior state and evidence. Do not rewrite historical records to make them appear current.

created by stokonn with love <3
