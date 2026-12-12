# Developer Guide — Gould

> Gould 0.18.0 is the latest published pre-release, not Stable. The current
> source also contains the shared Bach/Chopin catalogue and Movement → Studio
> work described in the [Chopin catalogue notes](../planning/gould-0.18/CHOPIN-CATALOGUE.md),
> which is not in the published 0.18.0 APK. Historical sections below retain their
> original dated evidence.

## Current architecture (December 2026)

Gould is a local-first Android piano-practice companion: Kotlin, Jetpack Compose,
Material 3 and Room, application ID/namespace `com.opus.piano`, personal database
`opus.db` (Room schema 16), minimum Android 11 (API 30), compile/target API 37.
The `:activity-domain` Kotlin Multiplatform module holds platform-free calendar
and weekly-projection rules with a JVM target. There is no first-party backend.

| Area | Where it lives | Responsibility |
|---|---|---|
| App wiring | `OpusApplication.kt`, `AppContainer.kt`, `MainActivity.kt` | Single application-scoped container; repositories, databases, practice coordinator and schedulers are created once. |
| Navigation/UI | `ui/` (`OpusApp.kt`, `AppNavigation.kt`, screens, `Theme.kt`, `ThemeColors.kt`) | Four destinations plus detail routes; one semantic theme system for Ivory/Nocturne. |
| Practice | `practice/` (`PracticeCoordinator.kt`, `PracticeEngine.kt`) | Serialized commands and monotonic accounting. UI and services never own a competing timer. |
| Personal data | `data/` (`OpusDatabase.kt`, repositories, `BackupRepository.kt`) | Room entities/DAOs, CSV export, journal backups and media archives. |
| Bundled catalogue | `data/catalogue/` | Canonical catalogue: schema-2 entity store (`LocalCatalogueStore`, `DiscoverRepository`), curated composer catalogues (`ComposerCatalogue`), Work/Movement screens, portraits/artwork, provider adapters. |
| Offline bundles | `data/offline/` | Consented, resumable catalogue-bundle downloads and installation. |
| Identity, reminders, widgets | `identity/`, `reminders/`, `widgets/`, `service/`, `audio/` | Credential Manager profile, notification rescheduling, launcher widgets, foreground capture, playback. |
| Local contribution drafts | `data/drafts/` | Device-local draft storage and archive export/import. Nothing leaves the device; the production transport is disabled. |

**Data flow.** Compose screens observe ViewModels; ViewModels call repositories;
repositories own Room access. Practice commands go through the application-scoped
`PracticeCoordinator`, which persists a draft before publishing running state and
reconciles completion idempotently. The bundled catalogue is installed from
`app/src/main/assets/catalogue/musicbrainz-core-*/catalogue.dbz` into the separate,
disposable catalogue database; personal `opus.db` is never replaced.

## Canonical catalogue architecture

There is one catalogue architecture, with three deliberately separate layers:

1. **Personal data — `opus.db`.** Repertoire (`pieces`), practice sessions and parts,
   movement progress, movement-to-session links, favorites, recordings and settings.
   Room is authoritative here and migrations are additive and committed under `app/schemas/`.
2. **Bundled entity catalogue — separate disposable database.**
   `app/src/main/assets/catalogue/musicbrainz-core-*/catalogue.dbz` is installed through
   `LocalCatalogueStore` and queried by `CatalogueRepository` / `DiscoverRepository` for
   artists, works, arrangements and their relationships. Search, paging, provenance and
   optional provider refresh live here. Reinstalling it never touches `opus.db`.
3. **Curated composer catalogues — read-only JSON assets.**
   `app/src/main/assets/bach/bach-catalogue.json` and `chopin/chopin-catalogue.json` are
   parsed by `ComposerCatalogue` into composer profiles, sets, `CuratedWork` and
   `CuratedMovement` rows. `ComposerCatalogues` resolves a work or collection id across all
   curated catalogues, so Bach and Chopin share the same models, screens and navigation.

**Work and Movement model.** A curated `CuratedWork` is the Repertoire unit: adding it creates
one saved `Piece` whose `catalogWorkId` is the work id. Each `CuratedMovement` is a practice
unit; `overallWorkState` derives the work's four-state status from its movement states, and
`PracticeInsights`/`CatalogueRepertoire` resolve practice history and movement-to-session
links. `CuratedWork.practiceMovements` guarantees works without a parsed movement list still
behave as one stable practice unit.

**Where the UI sits.** Library → Catalogue embeds `DiscoverScreen` (the bundled entity
catalogue). Curated composers open `CatalogueWorkScreen` / `CatalogueCollectionScreen` from
`ComposerCatalogueScreens.kt`; a saved piece without a curated work opens the general
`CompositionScreen`. Practice selection always flows through the application-scoped
`PracticeCoordinator`.

**Adding a composer or work.** Add the asset JSON under `app/src/main/assets/<composer>/`,
register its asset path in `ComposerCatalogue.loadAll`, and let the audits
(`scripts/check_gould_*_catalogue.py`, `scripts/audit_*_catalogue.py`) validate ids,
collections, duplicate catalogue identifiers and artwork references. No Bach-specific
behavior belongs in the generic models, screens or navigation.

**Legacy `catalog_*` Room tables.** These are retained as migration input only. They hold
metadata that older installations cached from the retired Open Opus online catalogue;
`LegacyCatalogueImport` replays them into the bundled store, and saved repertoire entries
still read their catalogue label/composer name from them. Gould no longer browses, searches
or downloads that catalogue; `CatalogViewModel` now exposes only the read-only snapshot and
`CatalogRepository` only cache maintenance. Do not add features to that path, and do not drop
the tables until the import and saved-entry labels have a verified replacement.

## Build, test and release

Use JDK 17+ and the committed Gradle wrapper. Verify at the smallest tier that
covers the change (see [`VERIFICATION-MATRIX.md`](../planning/gould-0.13/VERIFICATION-MATRIX.md)):

```
scripts/verify-fast.sh          # compile + JVM tests + fast checks
scripts/verify-integration.sh   # full JVM, lint, instrumentation compile
scripts/verify-release.sh       # mandatory frozen-source gate
```

[`scripts/README.md`](../../scripts/README.md) classifies every script as
authoritative, catalogue-pipeline, optional-emulator or historical. Compiling an
instrumentation APK is not execution, and no agent may target the owner's phone.
Publication additionally requires the artifact, version, certificate and upgrade
gates plus explicit owner approval; see [AGENTS.md](../../AGENTS.md).

## Generated versus authoritative files

- `app/src/main/assets/catalogue/*/catalogue.dbz` — **generated** by
  `scripts/build_curated_bundle.py` from the audited dataset and **pinned** in
  `scripts/curated-catalogue-pin.json`; the pin and audits, not the binary, are authoritative.
- `app/schemas/` — generated by Room, committed and authoritative for migrations.
- `app/src/main/assets/*.json`, artwork and portraits — committed data assets;
  regenerate only through the documented catalogue pipeline.
- `build/`, `app/build/`, `.gradle/` — disposable outputs. `build/curated-018/`
  holds the cached source dataset and can be regenerated online.
- `docs/planning/`, `docs/releases/`, `docs/verification/` — dated evidence;
  preserve them rather than rewriting them to look current.

## Gould 0.15.0 release implementation

Gould 0.15.0 bundles the curated MusicBrainz Core catalogue (snapshot `20261114-002230`; 100 composers, 105,032 works, 105,421 relationships, CC0 data) as an app asset installed into the existing offline store through additive Room migration 12→13 (schema 13); opt-in online search uses the rate-limited MusicBrainz client with the existing debounce/cancellation behaviour. The `:activity-domain` module, Room and the existing repositories remain in place; versionCode is 17 and the owner-tested build carries versionName `0.15.0-dev`. The published APK is the exact artifact the owner tested on a Samsung Galaxy A55 (SHA-256 `f3df006e36aa55fb940b5a938cc36737156c3ff77a5c960a9c5da10b53ade8ea`), signed with the trusted certificate `53eface4978f03dd7f0d7f1eb97ab94eed97055fe04a2a0fab9a7f280141d59e`. Host verification, lint, instrumentation compilation (not executed) and catalogue checks are recorded in [`docs/releases/GOULD-0.15.md`](../releases/GOULD-0.15.md). The Google dependency licensing question remains unresolved; see the [licensing audit](../planning/gould-0.15/GOOGLE-DEPENDENCY-LICENSING-AUDIT.md) and the owner's explicit release authorization in [`docs/LICENSES.md`](../LICENSES.md).

## Gould 0.14.0 release implementation

The branch adds `:activity-domain`, a Kotlin Multiplatform module with `commonMain` rules and a JVM target. Calendar identity and deterministic weekly projections are platform-free; Room, Android date pickers, Compose, ViewModels and lifecycle remain in `:app`. This prepares a possible later KMP boundary but does not create an iOS app. Rust was not introduced: current progression logic is small deterministic Kotlin and no measured CPU-bound hotspot justifies JNI/ABI/build maintenance.

The personal database remains `opus.db`, Room schema 12, with additive migration 11→12. Backup format 7 uses journal schema 12, retains readers for prior formats 1–6, validates through isolated Room, and merges Activity ownership/records without replacing the personal journal. Manual Activity is a separate source from `PracticeSession`; do not infer microphone verification or rewrite historic practice dates. Activity progression is recalculated chronologically; cosmetic ownership and per-week grant records are durable and idempotent.

Release toolchain: AGP 9.1.1, Gradle wrapper 9.3.1, Kotlin 2.2.10, JVM 17, minSdk 30, compile/target SDK 37, versionCode 16 and `0.14.0`. Focused API 37 repository instrumentation and a trusted-signed non-debuggable APK passed package, version and certificate checks. Signed in-place upgrade verification remains unexecuted. Read [`docs/releases/GOULD-0.14.md`](../releases/GOULD-0.14.md) and [`docs/planning/gould-0.14/STAGE-CHECKLIST.md`](../planning/gould-0.14/STAGE-CHECKLIST.md) for verified scope and limitations.

Focused API 37 instrumentation executed repository/reward tests and a populated v11 migration test; the final Beta eligibility follow-up separately passed all 15 `ActivityRepositoryTest` cases. The full instrumentation suite and signed upgrade from the published baseline remain unexecuted. Instrumentation compilation must not be reported as execution. Never target the owner's phone.

> **Latest release:** [Gould 0.15.0 (pre-release)](https://github.com/stokonn/Gould/releases/tag/v0.15.0). This is not Stable.


The application remains native Kotlin/Compose/Material3 with application ID com.opus.piano. Personal Room schema13 in opus.db was authoritative for 0.15; the current source is schema 16 after the additive movement-session-link migration. The catalogue database is separate and disposable. Additive migration12→13 adds guided-tour state. Backup format8 retains readers1–7; optional media archives validate byte hashes and paths separately. Database Simplifier changes catalogue reads and idempotent local compatibility import, without destructive migration or personal-row replacement.

Library and Discover use the existing DiscoverRepository/LocalCatalogueStore and canonical detail route. Legacy provider response replay preserves source hashes/licences; normalized-only snapshots retain unknown rights. Online search talks to third-party providers (MusicBrainz, Wikidata, Wikipedia, Commons, Open Opus) directly from the device under the default-off consent toggle; Gould operates no first-party Worker, catalogue API or BFF, and there is no OAuth or community write path.

[Release evidence](https://github.com/stokonn/Gould/blob/main/docs/releases/GOLDBERG-0.11.md) distinguishes full baseline, focused follow-up, compiled-only and unexecuted checks. The secret-free signing init is documented in docs/releases; keystores and credentials are never committed. Keep AGENTS.md and the living stage checklist authoritative. No new development RCs. The former catalogue service runtime role has been retired together with the backend; no administrator-based renewal or automatic reminder service is installed.

created by stokonn with love <3

<details>
<summary>Preserved earlier documentation and dated development history</summary>

## Current owner decision — October 24, 2026

**Stage7B ACCEPTED WITH DOCUMENTED LIMITATIONS; Stage7 Android client/synthetic acceptance scope COMPLETED.** Stage7A was already accepted. [Explicit owner decision](https://github.com/stokonn/Gould/issues/31#issuecomment-6388393525). Existing CI25 and emulator evidence is unchanged; no tests were rerun for this documentation-only decision.

Duplicate Settings TalkBack focus stops, large-font bottom-tab truncation and scaffold contrast findings are deferred to Stage8 for explicit release-readiness assessment, **NOT FIXED**. Speech quality, subjective motion, exhaustive accessibility coverage and real three-hour/reboot notification delivery remain UNVERIFIED. Stage6 G1–G9/G11, C4, 6.0f, Android/backend live integration and all production authorization gates remain OPEN. Stage8 remains PENDING; no main merge, production activation or release is authorized. Issue31 remains OPEN and its umbrella Project item In Progress. Prior entries below are historical.

created by stokonn with love <3

# Developer Guide

Goldberg is the existing Kotlin/Jetpack Compose/Material 3 app in the stokonn/Goldberg repository. Legacy stokonn/Opus links redirect. The Android app module is app/, package/namespace com.opus.piano, database opus.db. The Compose plugin uses Kotlin 2.2.10, AGP 9.1.0, KSP 2.3.12 and Gradle wrapper 9.3.1; compile/target SDK 36, min SDK 26, JVM target 17. Use a compatible installed JDK and Android SDK.

PracticeCoordinator is the application-scoped serialized practice owner. PracticeEngine handles monotonic accounting; Room repositories persist checkpoints and complete sessions idempotently. UI/service must not own independent timers. Preserve the initial durable-start gate and no-auto-capture recovery policy. Schema 8 adds local composer favorites and untimed links for historical session-piece edits through an additive 7→8 migration; prior profile personalization and recovery archives were added in schema 7. Migrations and historical Room schemas remain under app/schemas. Backup format 4 serializes the new data and retains readers for formats 1–3; do not change these contracts silently.

CatalogRepository uses bounded, allowlisted HTTPS responses and separate disposable media. MediaPreferences supplies metered consent. DailyQuotes bundles exactly ten sourced public-domain excerpts and uses stable local-day selection plus a once-daily bounded verification/cache request. No speculative catalogue expansion or new cloud data model is introduced.

Build and check:

```
./gradlew clean assembleDebug testDebugUnitTest assembleDebugAndroidTest lintDebug --no-daemon --max-workers=1
python3 scripts/check_migrations.py
python3 scripts/check_backup_fixtures.py
python3 scripts/check_localization.py
python3 scripts/check_history_paging.py
python3 scripts/check_agent_policy.py
```

JVM tests and host SQLite checks are distinct from Android instrumentation. Compiling an instrumentation APK is not test execution. UI acceptance includes actual emulator rendering across size/theme/font scales, relevant network scenarios and seeded in-place upgrade. Never target the owner's physical phone. Every ADB invocation must name an emulator serial explicitly.

## Google local identity

`identity/GoogleIdentity.kt` owns optional Credential Manager requests and device-local identity selection. The public Web client ID is a non-secret string resource. Credentials 1.5.0 and Google ID 1.1.1 are selected for the existing Kotlin compiler; Google ID 1.2.1 requires incompatible Kotlin metadata and is not used. Tokens are never persisted. `IdentityPolicy` protects legacy/manual nicknames; local avatars and media consent remain authoritative. This is not backend authorization or journal synchronization. Read docs/GOOGLE-IDENTITY-SETUP.md before changing signing or identity configuration.

## AI coding agents

AGENTS.md is the canonical permanent policy for Codex, Claude Code, Gemini CLI, Cursor and GitHub Copilot. Claude's CLAUDE.md imports @AGENTS.md; GEMINI.md imports @./AGENTS.md; Cursor uses .cursor/rules/goldberg.mdc with alwaysApply: true and an explicit read requirement; Copilot uses .github/copilot-instructions.md pointing to the canonical file. Update policy only in AGENTS.md, and keep tool adapters thin.

Official syntax references: [Codex](https://developers.openai.com/codex/guides/agents-md/), [Claude](https://code.claude.com/docs/en/memory), [Gemini](https://geminicli.com/docs/cli/gemini-md/), [Cursor](https://cursor.com/docs/rules), [Copilot](https://docs.github.com/en/copilot/how-tos/configure-custom-instructions/add-repository-instructions). File references do not universally inline content; agents must explicitly read the canonical [AGENTS.md](https://github.com/stokonn/Gould/blob/main/AGENTS.md) if necessary. Gemini/Claude/Cursor executables were not installed in this environment; no runtime compatibility test is claimed. Copilot loading depends on its client settings and remains unverified. Codex is the active development agent.

## Permanent GitHub workflow

Reuse the [Goldberg Development Project](https://github.com/users/stokonn/projects/2) across versions and organize Issues by milestone. Its Board view is grouped by Status; it remains private to authorized accounts. Update statuses truthfully and close only verified tasks. Maintain the English Wiki from the repository's `docs/wiki` sources and keep navigation/screenshot evidence current. The canonical [AGENTS.md](https://github.com/stokonn/Gould/blob/main/AGENTS.md) authorizes automatic commit/push/release only after all mandatory acceptance gates pass, including source/artifact/version/signing checks. These instruction files are behavioral policy, not a GitHub branch-protection enforcement mechanism. Missing permissions or an uninitialized Wiki remain reported blockers; never claim remote operations succeeded without checking the API.

Do not invoke old release scripts blindly. A successful compile alone cannot authorize publication. Keep the current compatible signing key, compare actual APK certificates, publish only a new nonconflicting annotated version tag and verify the uploaded asset digest.

[Home](Home) · [Credits](Credits-and-Licenses)

## Goldberg 0.10 development

Goldberg 0.10 is released. The owner waived personal screenshot review and reports the six Google identity scenarios as manual PASS; these results are not Codex physical-device tests. The repository's [implementation plan](https://github.com/stokonn/Gould/blob/main/docs/PLAN-0.10.md) and [verification ledger](https://github.com/stokonn/Gould/blob/main/docs/VERIFICATION-0.10.md) retain the detailed evidence. Future work belongs in approved milestones and is not inferred from this release.

## Permanent repository maintenance

Before development or cleanup, read root AGENTS.md and the [permanent maintenance ledger](https://github.com/stokonn/Gould/blob/main/docs/maintenance/LEGACY-CLEANUP.md). It records proven unused components, protected compatibility files, branch decisions, measured storage and verification. Finish release verification before substantial cleanup; preserve historical schemas, fixtures, attribution and upgrade identities.

## Goldberg 0.11 Stage 3A development checkpoint

The published application remains Goldberg 0.10.1. On the dedicated [Stage 3A branch](https://github.com/stokonn/Gould/tree/feature/goldberg-0.11-stage-3a), the verified persistence implementation adds personal Room schema 9 and a separate catalogue Room schema 1. This is unreleased development work; no Library redesign, new provider integration, downloads or backend is implied.

`opus.db` remains authoritative. Explicit migration 8→9 retains all legacy tables and adds a durable UUID registry, original personal snapshots and journal scope. Original Piece IDs, numeric Open Opus keys, session timing/tokens, notes, recovery bytes, profile, favorite dates and recording links remain intact. The optional `goldberg-catalogue.db` has typed entities/relationships, aliases/FTS4, provenance/rights and reversible mapping evidence. Catalogue opening and bounded local reconstruction are lazy and independent of practice startup; failed generations are preserved and rebuilt through a validated generation pointer.

Actual API 26 and API 37 emulator suites cover historical migrations 1–8, rollback, catalogue corruption/deletion/rebuild, FTS4, timing/recovery and legacy backup compatibility. A seeded signed upgrade from 0.10.1 preserved 37 sessions and critical data offline. See the [verification ledger](https://github.com/stokonn/Gould/blob/feature/goldberg-0.11-stage-3a/docs/planning/goldberg-0.11/stage-3a/VERIFICATION.md) for exact results, source/APK identity, performance and limitations.

Portable exports still use format 4/schema 8 with readers 1–4. They do not yet carry the new UUID registry, portable settings or active drafts across installations. An unfinished destination draft blocks replacement before deletion. Stage 3B must separately implement backup v5 and tested multi-store recovery. Never open a newer personal schema with an old APK or uninstall to bypass incompatibility. Keep all historical schemas and fixtures.


## Goldberg 0.11 Stage 3B development checkpoint

Published production remains0.10.1. The separately verified [Stage3B branch](https://github.com/stokonn/Gould/tree/feature/goldberg-0.11-stage-3b) adds an explicit personal Room9→10 migration and portable backup format5. The independent catalogue stays schema1 and is unnecessary for restore. This is unreleased branch functionality, with no provider/cloud/auth/download/UI redesign or public version change.

V5 includes the complete personal journal/profile/badges/favorites, durable UUID registry/anchors/snapshots, allowlisted settings and exact raw drafts/recovery archives/completion evidence. Historical readers1–4 remain. Validate hashes/types/references in isolated Room staging, save a complete destination snapshot, then replace the journal in one Room transaction while retaining destination recovery/completion evidence. Fresh restored SQLite allocation must not reuse deleted anchored owner IDs. Preferences use a durable pending generation/hash with idempotent startup/retry application; do not claim a transaction spanning SQLite/preferences/filesystems. Valid recovery is paused with a fresh execution identity, including zero-credit preparatory notes; unknown/malformed bytes stay exportable. Duplicate token handling never removes another draft or revives completed credit.

Never export authentication secrets/accounts/admin roles/platform permission grants. Cellular consent is inactive after import; desired reminders respect actual permissions. Private snapshot publication uses AtomicFile; external document providers cannot promise atomic replacement. Backups remain plaintext with32MiB and complexity limits; original data is never truncated. Recovery/source/snapshot copies deliberately have no automatic GC. Keep all schemas, historical fixtures and recovery evidence; never open a newer database with an older APK.

Executed:78 JVM tests; lint0 errors/89 warnings;75 suite entries on each API26/API37, plus four real crash/restart cases per API; both signed seeded0.10.1 upgrades preserved37 sessions and critical data. Actual offline Android picker import/export verified live Czech/appearance settings, raw drafts, original destination snapshot and inactive microphone/cellular grants. [Complete verification](https://github.com/stokonn/Gould/blob/feature/goldberg-0.11-stage-3b/docs/planning/goldberg-0.11/stage-3b/VERIFICATION.md) distinguishes host checks, actual Android execution, deliberate process termination, resolved failures, measurements and limits. No physical phone was used. Stage4 requires a separate owner instruction; do not merge or release automatically.

created by stokonn with love <3

## Goldberg 0.11 Stage 4 — implementation in progress

Published production remains **0.10.1**. The [Stage 4 feature branch](https://github.com/stokonn/Gould/tree/feature/goldberg-0.11-stage-4) is unreleased work, with acceptance gates still open. It retains personal Room schema10, optional catalogue schema1 and portable backup5/readers1–4; no destructive migration, application-version bump, cloud service or account setup is introduced.

The development branch adds native local-first Discover, explicit bounded provider actions, typed identities/relationships, immutable accepted evidence, isolated disposable observations and strictly licensed optional portraits. Repertoire filtering uses saved content only, independently from explicit online catalogue search. Accepted contradictions remain evidence and never merge identities by title. Same-journal catalogue rebuilding retains readable accepted provenance and regenerates FTS; explicit corruption recovery retains the unreadable generation and its bytes. Failure must leave the personal journal, backups and recovery available.

Verification is incremental: [the recovery ledger](https://github.com/stokonn/Gould/blob/feature/goldberg-0.11-stage-4/docs/planning/goldberg-0.11/stage-4/RESUME-CHECKPOINT.md) records exact source/artifact scopes, executed emulator matrices, deliberate failure/fix evidence, bounded provider observations and measured synthetic search vectors. Earlier full suites/upgrades do not certify newer APKs. Wikidata overload and MusicBrainz throttling stop further probing. Large-font navigation, broader localized details/accessibility, storage/native/startup measurements and final complete suites/process-death/seeded upgrades remain acceptance work. No Stage 4 completion, publication readiness or real provider-identity certification is claimed.


## Goldberg 0.11 Stage 7B — verified synthetic recovery, October 24, 2026

Published production remains Goldberg 0.10.1. The unreleased Stage7B branch's test-only correction `fb1d3f971ed79de09dccbdc771e1c45a09dc0a6c` respects the required changed-revision acknowledgement before preparing decisions; production code, personal database, backups and practice behavior are unchanged. [Exact-source acceptance40097540179](https://github.com/stokonn/Gould/actions/runs/40097540179) and automatic quality40097530580 passed. Independent raw XML:187 tests,0 failures/errors,2 existing external-fixture skips; all9 Stage7B cases passed. Clean local verification:275 JVM tests,0 failures/errors/skips;lint0 errors,119 warnings,1 hint;seven validation scripts passed.

All262 required screenshot/tree pairs were retained and inspected, covering32 dashboard configurations and16 actual Queue/Audit row frames, native focus checks and row-open/Back. Seeded same-runner debug upgrade from immutable0.10.1 preserves all12 personal collections/37 sessions, preferences and schema8→10 integrity. Temporary CI signing is not release-signed installation verification. [Owner report, actual evidence and limitations](https://github.com/stokonn/Gould/blob/feature/goldberg-0.11-stage-7b/docs/planning/goldberg-0.11/stage-7/stage-7b/FINAL-OWNER-REPORT.md).

Stage7B remains **In Progress**: owner acceptance, manual TalkBack/complete app navigation/reduced motion, separate-process platform notification-permission revocation and live G1–G9/G11 integration remain open. Larger-font navigation-label truncation, dark-parent status-bar contrast, awkward wrapping and timed-frame limitations remain disclosed. Production networking/moderation stay disabled. No phone testing, production activation, main merge or new release. [Issue31](https://github.com/stokonn/Gould/issues/31) is the current release dashboard; earlier development notes are historical checkpoints.

created by stokonn with love <3


### October 24, 2026 — Stage 7B manual verification closure

Stage 7B Android client verification is **READY FOR OWNER REVIEW**, not accepted or released. CI #25 remains the verified source-bound result (187 native tests, 2 existing skips, no failures; 262 screenshot/tree pairs; seeded upgrade preserved). Representative emulator checks now cover real English/Czech TalkBack navigation and accessible Back, touch exploration, keyboard/IME/system Back, reduced-motion navigation and cross-process notification-permission revocation. The temporary recorder is archived; normal app/test/CI sources and AndroidJUnitRunner are restored.

Proposed owner disposition: ACCEPT WITH DOCUMENTED LIMITATIONS for the verified client scope. Three Admin Settings label/control pairs duplicate TalkBack focus stops; audible speech quality, subjective motion comfort and exhaustive configurations remain unverified. Live G1–G9/G11 integration is BLOCKED until Stage 6 authorization; Stage 8 integration/release gates remain separate. No main merge, production activation or release has occurred. See the branch's Stage 7B FINAL-OWNER-REPORT.md and existing Issue #31 for evidence and the pending owner decision.

created by stokonn with love <3

## Current development publication policy

Owner decision, October 25, 2026: Goldberg 0.11 and future Gould versions use internal debug APKs during development and owner review. Do not create additional RCs, prerelease tags or development GitHub Releases. Preserve historical v0.11-rc.1 and its artifacts. Only after full verification and explicit owner approval, perform a fresh clean non-debuggable stable release build with the trusted certificate and verified safe in-place upgrades. Main merges and stable publication each require explicit approval. The Stage 8 Discover repair is a debug-only deliverable pending native visual acceptance.

created by stokonn with love <3

</details>
