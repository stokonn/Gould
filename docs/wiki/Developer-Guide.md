# Developer Guide — Gould

> Latest official release: [Gould 0.19.0](https://github.com/stokonn/Gould/releases/tag/v0.19.0).
> Version 0.20.0 is under development and has not been officially released.
> Current `main` is versionCode 20 / versionName `0.20.0` (or `0.20.0-dev`
> without `-PgoldbergStable=true`).

## Current architecture

Gould is a local-first Android piano-practice companion: Kotlin, Jetpack Compose,
Material 3 and Room, application ID/namespace `com.opus.piano`, personal database
`opus.db` (Room schema 16), minimum Android 11 (API 30), compile/target API 37.
The `:activity-domain` Kotlin Multiplatform module holds platform-free calendar
and weekly-projection rules with a JVM target and iOS targets consumed by the
native SwiftUI app in `iosApp/`. There is no first-party backend.

| Area | Where it lives | Responsibility |
|---|---|---|
| App wiring | `OpusApplication.kt`, `AppContainer.kt`, `MainActivity.kt` | Single application-scoped container; repositories, databases, practice coordinator and schedulers are created once. |
| Navigation/UI | `ui/` (`OpusApp.kt`, `AppNavigation.kt`, screens, `Theme.kt`, `ThemeColors.kt`) | Five destinations (Home, Library, Activity, Studio, Profile) plus detail routes and optional floating navigation; one semantic theme system for Ivory/Nocturne and card styles. |
| Practice | `practice/` (`PracticeCoordinator.kt`, `PracticeEngine.kt`) | Serialized commands and monotonic accounting. UI and services never own a competing timer. |
| Personal data | `data/` (`OpusDatabase.kt`, repositories, `BackupRepository.kt`) | Room entities/DAOs, CSV export, journal backups and media archives. |
| Bundled catalogue | `data/catalogue/` | Canonical catalogue: read-only `GouldCatalogueStore` over the installed `gould-catalogue-v3` package, alias resolution, curated Bach/Chopin profiles built from that store (`ComposerCatalogue`), Work/Movement screens, portraits/artwork and optional provider adapters. |
| Offline bundles | `data/offline/` | Consented, resumable catalogue-bundle downloads and installation. |
| Identity, reminders, widgets | `identity/`, `reminders/`, `widgets/`, `service/`, `audio/` | Credential Manager profile, notification rescheduling, launcher widgets, foreground capture, playback. |
| Manual update check | `update/`, `ui/UpdateViewModel.kt`, `ui/AboutUpdateTap.kt` | Pure version parser/selector and injectable HTTPS transport for the official GitHub releases endpoint; triggered from the Settings → About version text, with no APK download or install. |
| Onboarding, navigation and favorites | `data/OnboardingStore.kt`, `data/FavoriteComposerStore.kt`, `preferences/NavigationStore.kt`, `ui/OnboardingScreen.kt`, `ui/FloatingNavigationBar.kt`, `ui/FavoriteComposersEditor.kt` | Versioned first-run gate, unified catalogue/custom favorite composer list, and opt-in navigation presentation preferences. |
| Local contribution drafts | `data/drafts/` | Device-local draft storage and archive export/import. Nothing leaves the device; the production transport is disabled. |

**Data flow.** Compose screens observe ViewModels; ViewModels call repositories;
repositories own Room access. Practice commands go through the application-scoped
`PracticeCoordinator`, which persists a draft before publishing running state and
reconciles completion idempotently. The bundled catalogue is validated and
installed from `app/src/main/assets/catalogue/gould-catalogue-v3/` into the
separate, disposable catalogue database; personal `opus.db` is never replaced.

## Canonical catalogue architecture

There is one catalogue architecture, with three deliberately separate layers:

1. **Personal data — `opus.db`.** Repertoire (`pieces`), practice sessions and parts,
   movement progress, movement-to-session links, favorites, recordings and settings.
   Room is authoritative here and migrations are additive and committed under `app/schemas/`.
2. **Bundled entity catalogue — separate disposable database.**
   `app/src/main/assets/catalogue/gould-catalogue-v3/` (`catalogue.db`, manifest,
   identity manifest and lock, portrait/artwork manifests) is the generated Gould
   Catalogue 2.0 v3 package: 100 composers, 324 curated works, 602 movements,
   6 collections and 2,024 aliases. `GouldCatalogueStore` validates its SHA-256
   manifest and installs it into a separate disposable database;
   `DiscoverRepository` and the work/movement screens query it using canonical
   CIDs with exact typed alias resolution for saved references. Reinstalling it
   never touches `opus.db`.
3. **Curated composer profiles — built from the v3 store.**
   `ComposerCatalogue.loadFromStore` builds composer profiles, sets,
   `CuratedWork` and `CuratedMovement` rows from the canonical v3 store, so Bach
   and Chopin share the same models, screens and navigation. The legacy
   `bach-catalogue.json` / `chopin-catalogue.json` assets remain only for the
   historical asset checks.

**Work and Movement model.** A curated `CuratedWork` is the Repertoire unit: adding it creates
one saved `Piece` whose `catalogWorkId` is the work id. Each `CuratedMovement` is a practice
unit; `overallWorkState` derives the work's four-state status from its movement states, and
`PracticeInsights`/`CatalogueRepertoire` resolve practice history and movement-to-session
links. `CuratedWork.practiceMovements` guarantees works without a parsed movement list still
behave as one stable practice unit.

**Where the UI sits.** Library → Catalogue embeds `DiscoverScreen` (the bundled entity
catalogue). Discover is split by responsibility: `DiscoverScreen.kt` owns the search screen,
`DiscoverFilters.kt` the filter/sort menu, `DiscoverComponents.kt` the reusable result rows and
autocomplete panel, `DiscoverDetailScreen.kt` the entity detail, `DiscoverLabels.kt` the display
labels, and `DiscoverSearch.kt` the ordering helpers, query session and outcome formatting.
Curated composers open `CatalogueWorkScreen.kt` / `CatalogueCollectionScreen.kt`; the shared
composer profile sections live in `ComposerCatalogueScreens.kt`, and the movement sheet in
`MovementPopup.kt`. Activity follows the same split (`ActivityScreen.kt`, `ActivityCalendar.kt`,
`ActivityDialogs.kt`, `ActivityCosmetics.kt`), and shared app-shell components live in
`OpusComponents.kt`. A saved piece without a curated work opens the general
`CompositionScreen`. Practice selection always flows through the application-scoped
`PracticeCoordinator`.

**Changing catalogue data.** Regenerate the v3 package through
`scripts/build_gould_catalogue_v3.py` from its checked-in identity manifest, and
let `scripts/check_gould_catalogue_v3.py`, the curated Bach/Chopin audits and
`scripts/check_static.sh` validate entity counts, CIDs, aliases, integrity and
artwork/portrait manifests. No Bach-specific behavior belongs in the generic
models, screens or navigation.

**Legacy `catalog_*` Room tables.** These are retained as migration input only. They hold
metadata that older installations cached from the retired Open Opus online catalogue;
`LegacyCatalogueImport` replays them into the bundled store, and saved repertoire entries
still read their catalogue label/composer name from them. Gould no longer browses, searches
or downloads that catalogue. Do not add features to that path, and do not drop the tables
until the import and saved-entry labels have a verified replacement.

## Build, test and release

Use JDK 17+ and the committed Gradle wrapper. Verify at the smallest tier that
covers the change (see [`VERIFICATION-MATRIX.md`](../VERIFICATION-MATRIX.md)):

```
scripts/verify-fast.sh          # compile + app/activity-domain JVM tests + static checks
scripts/verify-integration.sh   # full JVM suites, shared static checks, lint, instrumentation compile
scripts/verify-release.sh       # mandatory frozen-source gate
```

Each run appends a version-independent audit entry (application version, commit,
timestamp, tier, result, source/tool hashes) to
`docs/verification/verification-audit.jsonl` through `scripts/verify-audit.py`.
The pure-Python checks live in `scripts/check_static.sh` and are shared by CI
and the verification tiers. [`scripts/README.md`](../../scripts/README.md)
classifies every script as authoritative, catalogue-pipeline, optional-emulator
or release helper. Compiling an instrumentation APK is not execution, and no
agent may target the owner's phone. Publication additionally requires the
artifact, version, certificate and upgrade gates plus explicit owner approval;
see [AGENTS.md](../../AGENTS.md).

## Generated versus authoritative files

- `app/src/main/assets/catalogue/gould-catalogue-v3/` — **generated** by
  `scripts/build_gould_catalogue_v3.py` from the checked-in identity manifest;
  the manifest, identity lock and `scripts/check_gould_catalogue_v3.py` are
  authoritative for the bundled catalogue bytes.
- `app/schemas/` — generated by Room, committed and authoritative for migrations.
- `app/src/main/assets/catalogue/artwork`, `portraits` and curated JSON — committed
  data assets; regenerate only through the documented catalogue pipeline.
- `docs/redesign/` — 0.19 development captures with provenance;
  `docs/wiki/images/gould-0.19/` holds the wiki copies. They are not physical-device acceptance evidence.
- `build/`, `app/build/`, `.gradle/` — disposable outputs. `build/curated-catalogue/`
  holds the cached source dataset and can be regenerated online.
- `docs/catalogue/` — current catalogue provenance, audits and licensing records.
- `docs/releases/`, `docs/planning/`, `docs/verification/`,
  `docs/design/card-style-final-verification/` — release notes, planning/verification
  history and the historical 0.18 card-style visual verification. Preserve existing
  evidence rather than rewriting it to look current.
- `scripts/check_curated_apk.py` is retained legacy tooling for the removed 0.18
  `.dbz` bundle; the active catalogue check is `scripts/check_gould_catalogue_v3.py`.

## Google local identity

`identity/GoogleIdentity.kt` owns optional Credential Manager requests and
device-local identity selection. The public Web client ID is a non-secret string
resource. Credentials 1.5.0 and Google ID 1.1.1 are selected for the existing
Kotlin compiler; Google ID 1.2.1 requires incompatible Kotlin metadata and is not
used. Tokens are never persisted. `IdentityPolicy` protects legacy/manual
nicknames; local avatars and media consent remain authoritative. This is not
backend authorization or journal synchronization. Read
[`GOOGLE-IDENTITY-SETUP.md`](../GOOGLE-IDENTITY-SETUP.md) before changing signing
or identity configuration.

## iOS

`iosApp/` contains a native SwiftUI application built from
`iosApp/iosApp.xcodeproj`. It consumes the shared `ActivityDomain` Kotlin
Multiplatform framework and the same bundled catalogue assets as Android.
`.github/workflows/ios-cloud-build.yml` builds and tests it on macOS runners.
See [`docs/ios/IMPLEMENTATION-STATUS.md`](../ios/IMPLEMENTATION-STATUS.md).

## AI coding agents

`AGENTS.md` is the canonical permanent policy for Codex, Claude Code, Gemini CLI,
Cursor and GitHub Copilot. Claude's `CLAUDE.md` imports `@AGENTS.md`; `GEMINI.md`
imports `@./AGENTS.md`; Cursor uses `.cursor/rules/goldberg.mdc` with
`alwaysApply: true` and an explicit read requirement; Copilot uses
`.github/copilot-instructions.md` pointing to the canonical file. Update policy
only in `AGENTS.md`, and keep tool adapters thin.

## Repository maintenance

Before development or cleanup, read root `AGENTS.md` and the
[permanent maintenance ledger](../maintenance/LEGACY-CLEANUP.md). Finish release
verification before substantial cleanup; preserve historical schemas, fixtures,
attribution, signing identity and upgrade identities.

[Home](Home) · [Verification](Verification) · [Credits](Credits-and-Licenses)

created by stokonn with love <3
