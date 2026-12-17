# Gould — permanent development policy

This is the canonical policy for every coding agent working on Gould (formerly Goldberg). Thin tool-specific instruction files (`CLAUDE.md`, `GEMINI.md`, `.cursor/rules/goldberg.mdc`, `.github/copilot-instructions.md`) reference this file; do not maintain competing copies. Newer explicit owner instructions and higher-priority system/security rules take precedence.

Current status and handoff entry points: [docs/ai/GOULD-CURRENT-STATUS.md](docs/ai/GOULD-CURRENT-STATUS.md) and [docs/ai/HANDOFF.md](docs/ai/HANDOFF.md). Historical release notes remain under [docs/releases](docs/releases/); the living maintenance record is [docs/maintenance/LEGACY-CLEANUP.md](docs/maintenance/LEGACY-CLEANUP.md). Preserve historical checkpoint, verification, release, signing and security records as evidence rather than rewriting them to look current; append dated findings and keep historical audit trails intact.

## Product and architecture

- Gould is an existing native **Kotlin / Jetpack Compose / Material 3 Android** application. Keep application ID/namespace `com.opus.piano` and database `opus.db`. `iosApp/` is a maintained native SwiftUI application sharing `activity-domain` and catalogue assets; do not remove it.
- Local-first architecture is an owner decision: the composer catalogue is bundled locally, music discovery uses third-party providers (MusicBrainz first) directly from the device under explicit default-off consent, Google sign-in uses Android Credential Manager with on-device profile sync, and practical application data stays local. Online Catalogue consent is explicit, default off, shows local results immediately, debounces online requests (~500 ms for queries of at least two characters), cancels obsolete work, respects mobile-data/rate limits, groups results without duplicating verified entity IDs, preserves ranking/paging/cache/provenance, and needs no per-query button. Gould has **no** product community backend, BFF, moderation system, admin API, community database or custom cloud backend. Never reintroduce that retired surface; `scripts/check_admin_retirement.py` fails the build if it reappears.
- Reuse the application-scoped `PracticeCoordinator`, `AppContainer`, established repositories and Compose Navigation. Do not introduce competing timers or unnecessary dependencies. Use monotonic time for practice and preserve exact per-piece/session reconciliation and idempotent completion. Persist startup before publishing running state or starting capture; recovery never restarts the microphone automatically.
- Keep all tooling, Gradle configuration, scripts, CI and developer documentation **version-independent**. Application version configuration lives only in `app/build.gradle.kts`. Preserve the existing `goldbergStable` release/signing mechanism and trusted signing identity.
- Data integrity outranks feature completeness and visual polish. Never create destructive Room migrations or database recreation. Add explicit tested migrations only when necessary. Preserve backup compatibility, `opus.db`, repertoire, favorites, sessions, recordings, drafts, practice progress, profile/avatar/nickname, settings, badge dates, showcase, catalogue databases, curated Bach/Chopin data, licensing/attribution and all historical backup fixtures. Never silently replace/delete an unfinished draft; recovery retry and unchanged-data export must remain possible; new-session consent alone is not consent to delete the original recovery data. Isolate disposable media from critical data.
- Preserve `app/schemas/`, `app/src/androidTest/assets/backups/` and `app/src/androidTest/assets/stage3b/` unless an additive migration explicitly requires a reviewed update.

## UI, design and localization

- Extend the central design system and reusable components. Use centralized semantic theme tokens, Cormorant Garamond/Inter, consistent spacing, responsive layouts, accessible touch targets and Android font scaling.
- Support Ivory/Nocturne, card styles and CZ/EN; use localized resources, proper plurals, application-locale dates/numbers and accessibility descriptions. Never automatically translate user-entered text or original catalogue work/composer names. Respect reduced motion.
- Obtain explicit owner visual/accessibility sign-off before publication unless the owner waives screenshot review for that release; passing automated tests is not visual sign-off.
- Keep network/storage/decoding work off the main thread. Metered media downloads require explicit permission; retain attribution/license metadata and safe offline fallbacks.
- The final card-style verification report and its 144 screenshots live under `docs/design/`; keep them as QA evidence.

## Verification

Use the smallest tier that genuinely covers a change; read [docs/VERIFICATION-MATRIX.md](docs/VERIFICATION-MATRIX.md).

- **FAST (everyday):** `scripts/verify-fast.sh [--tests <pattern>]` — affected module compile, app JVM tests, `:activity-domain:jvmTest`, and shared pure-Python checks (`scripts/check_static.sh`). No clean build or emulator.
- **INTEGRATION (feature boundary):** `scripts/verify-integration.sh` — full app and `activity-domain` JVM tests, shared static checks (`scripts/check_static.sh`), lint and instrumentation compilation; optional affected-class execution on exactly one identified disposable emulator (`ro.kernel.qemu=1` guard) when `INSTRUMENTATION_CLASSES` is set.
- **RELEASE (final freeze):** `scripts/verify-release.sh` — the mandatory host command `./gradlew clean assembleDebug testDebugUnitTest :activity-domain:jvmTest assembleDebugAndroidTest lintDebug --no-daemon --max-workers=1 --no-parallel` plus all shared static checks.

Rules: no blind retries of failed full suites; no repeating passing checks without a source/environment invalidation reason; diagnose failures at the smallest reproducing scope; compilation is never instrumentation execution. Every tier run appends a source-bound audit entry (application version, versionCode, commit, timestamp, tier, status, hashes) to `docs/verification/verification-audit.jsonl` through `scripts/verify-audit.py`. Never require editing script source for a new version.

**Owner physical-device acceptance:** the owner tests on a real Android device, primarily a Samsung Galaxy A55. Missing emulators/AVDs/`/dev/kvm` never block acceptance. Agents must never install, launch, test, wipe or run ADB/instrumentation against the owner's physical phone. Record owner-reported results with clear attribution; emulator screenshots are not physical-device evidence. Classify unavailable instrumentation as **not executed**, never as passed.

## Release policy

- During development, build debug APKs only for internal testing and owner review. Do not create new release candidates, prerelease tags or GitHub Releases for development APKs.
- Before version 1.0, publish Gould GitHub releases as pre-releases unless the owner explicitly decides otherwise. Release notes focus on verified user-visible changes, compatibility/safety warnings, and link to repository evidence.
- Merging into `main`, publishing a GitHub Release, and pushing require explicit owner approval; passing checks grants neither. Never create or commit anything without the authorization in effect for the current task.
- Only after full implementation, verification and explicit owner approval, perform a fresh clean release build: non-debuggable, signed with the trusted production certificate, passing artifact/version/signing/upgrade/security/privacy/licensing gates and supporting safe in-place upgrades. Trusted signing certificate SHA-256: `53eface4978f03dd7f0d7f1eb97ab94eed97055fe04a2a0fab9a7f280141d59e`. Never embed keystores or secrets; never uninstall to bypass signature mismatch; never overwrite conflicting tags/releases.
- Do not add coding agents or AI systems as Git commit co-authors, contributors, maintainers or authors. Never append `Co-authored-by` trailers for agents or AI. Preserve existing human authorship and `created by stokonn with love <3`; never rewrite history to remove attribution.

## Workflow and documentation

- Inspect the current branch, worktree status, remote and tags before work. Perform routine inspection, editing, safe builds and tests independently. Ask only for important product decisions, unavailable credentials or genuinely destructive/security-sensitive operations. Never force-push, reset unrelated work, commit secrets, rotate signing keys or overwrite release tags.
- History and engineering evidence: release notes in `docs/releases/`, catalogue provenance and audits in `docs/catalogue/`, verification matrix in `docs/VERIFICATION-MATRIX.md`, verification audit trail in `docs/verification/verification-audit.jsonl`, maintenance history in `docs/maintenance/LEGACY-CLEANUP.md`. Append dated findings; do not rewrite historical records to look current, and remove obsolete tooling/docs instead of keeping indefinite historical clutter.
- Every implementation stage maintains its detailed checklist at `docs/planning/<version>/STAGE-CHECKLIST.md` and its existing GitHub Issue checklist, synchronized with the GitHub Project; update checkpoints continuously, keep issue description as the authoritative dashboard and comments as history, never delete comments, and mark a task complete only after its verification passed.
- Significant work is tracked in the existing GitHub Project and Issues; update status truthfully and close only after verification with evidence. Maintain the English Wiki from `docs/wiki/` (Home, Getting Started, User Guide, Settings & Customization, Developer Guide, FAQ & Troubleshooting, Changelog & Roadmap, Credits & Licenses) and report permission/access blockers without claiming success. Include `created by stokonn with love <3`.
- Community/catalogue contributions are device-local only. Never claim to access, deploy or modify remote Cloudflare/Supabase or other remote infrastructure.

created by stokonn with love <3
