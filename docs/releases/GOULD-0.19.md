# Gould 0.19.0 — latest official release

Released: 2026-12-24 · Tag `v0.19.0` · **latest official release; GitHub pre-release, not Stable**

Gould 0.19 completes the 0.19 redesign with a new first-run onboarding flow,
unified favorite composer management, opt-in floating navigation and the
Gould Catalogue 2.0 v3 package. It is the latest official release. GitHub marks
the release as a **pre-release**, not Stable.
Owner physical-device acceptance on a Samsung Galaxy A55 remains outstanding,
and the release APK could not be installed on this host because the disposable
emulator crashed during boot.

## What is new

### First-run onboarding

- A versioned five-step onboarding flow for clean installations: name, favorite
  composers, favorite period, weekly goal and a completion summary.
- Answers save progressively and resume on the same step after process death.
- Existing installations and restored backups skip onboarding automatically and
  never lose their previous data.
- The new flow owns first-run guidance; completing or skipping it suppresses the
  legacy guided tour. The introduction can still be replayed from About.

### Favorite composers

- Favorite composers now live in one ordered list that can contain catalogue
  composers and user-created custom composers.
- The Profile editor can search the catalogue, select several composers and add a
  custom name; custom entries are stored in the same table with a stable
  `custom:<name>` identifier and appear in Profile and the favorite composer
  gallery.
- The legacy single `favoriteArtist` value migrates idempotently into the unified
  list, resolving a catalogue name when possible and preserving any other name as
  a custom entry.
- Repertoire no longer shows a separate favorite composer section; favorites are
  shown from Profile, the favorite composer gallery and the catalogue.

### Navigation and settings

- **Floating Navigation (Beta)** is an opt-in setting in the new Settings →
  Navigation page. It shows a solid rounded panel with the five destinations.
  The legacy bottom navigation stays the default, and labels can be hidden while
  accessible names remain.
- Navigation preferences are local presentation settings. Portable backups store
  them as an optional `navigation` object; older backups restore the safe
  defaults (floating off, labels visible).
- Settings has a redesigned hub with section rows, icons and subtitles, and a new
  Appearance & Customize entry.
- About keeps the manual GitHub release update check on the version text: one tap
  checks after a short delay, seven taps open the Harpsichord easter egg (or the
  practice warning while a session runs). The separate update button, update note
  and replay button were removed, and a lightbulb action replays the introduction.

### Appearance, profile and statistics

- The 0.19 card-style appearance system uses centralized Ivory/Nocturne semantic
  tokens and card styles.
- Appearance layout editing selects the two Profile statistics separately from
  the shared statistics base list; a daily streak can be added alongside the
  weekly streak and existing statistics.
- Home statistics are chosen separately from the Profile statistics.
- The Profile editor retains its draft recovery behavior and now offers the
  unified favorite composer editor.

### Gould Catalogue 2.0 v3

- The bundled MusicBrainz schema-2 `.dbz` bundle was replaced by the generated
  Gould Catalogue 2.0 v3 package: **100 composers, 324 works, 602 movements,
  6 collections and 2,024 aliases**, with a SHA-256 manifest, identity manifest
  and lock file.
- The Android application reads the installed read-only v3 store through
  `GouldCatalogueStore`; canonical and legacy identifiers resolve through the
  alias tables so saved repertoire, favorites and practice history are preserved.
- Curated Bach and Chopin profiles, Work detail, collections, movements and
  search are built from the canonical v3 store.
- The native iOS application uses the same v3 package. The Swift build was not
  executed on this Linux host.

### Achievements, practice and backups

- Activity day-streak rules are unified with the canonical Activity day streak,
  and the badge registry gains ten audited repertoire, rest, return and
  composer-path achievements.
- Achievement cards use one compact, expandable single-column layout: collapsed
  cards show artwork, name, rarity and one status line; tapping a card shows the
  full description, requirement, progress and earned date in place.
- Per-movement practice uses composite session/movement links with each
  movement's own credited duration (additive Room 15→16 migration; existing
  links are preserved at their session duration).
- Manual movement sessions store Legacy timing quality, matching their lack of
  measured intervals. Backup validation preserves integrity and adds clearer
  restore failure traces.
- Portable backup format 10 remains current (journal schema 15), with readers for
  formats 1–9. Custom favorite composer entries and the optional navigation
  object round-trip through validation and restore.
- Practice continuation and widget projections were completed, including a
  Today's Practice widget layout. Widgets never start the timer or microphone.

### Repository and release work

- Documentation was updated for 0.19.0 across the README, changelog, wiki,
  architecture notes, backup/privacy notes and this release record.
- Repository tooling was cleaned up and made version-independent, and obsolete
  Stage 8 harnesses and stale generated design artifacts were removed while
  historical records were preserved.

## Verification

Executed on this host on 2026-12-24:

- `scripts/verify-release.sh` — **PASS** (38 s): clean `assembleDebug`,
  `testDebugUnitTest`, `:activity-domain:jvmTest`, `assembleDebugAndroidTest`,
  `lintDebug` and all shared static checks.
- JVM suites — **506 app tests / 68 classes** and **63 activity-domain tests /
  4 classes**, 0 failures, 0 errors, 0 skipped.
- Lint — **0 errors**, 182 warnings; instrumentation APK compiles.
- Static checks — PASS: migrations v1→v16, historical backup fixtures, portable
  v5 fixtures, EN/CZ localization (1,382 resources), history paging, UI literals,
  agent policy, admin retirement, publication workflows, curated Bach/Chopin
  audits, Gould catalogue v3 check (SHA-256
  `65f21991e7595c42a3d3122aea8f3baaab7a14e9f05a54def3f5d24c674519d3`) and
  **105 Python tests**.
- Signed release build:
  `./gradlew -PgoldbergStable=true -I docs/releases/goldberg-0.11-stable-signing.init.gradle :app:assembleRelease --offline --max-workers=1 --no-parallel`
  — **BUILD SUCCESSFUL**.
- APK metadata (`aapt2`): package `com.opus.piano`, versionCode **19**,
  versionName **0.19.0**, minSdk 30, targetSdk 37; no `debuggable` or `testOnly`
  attribute.
- Signature (`apksigner`): APK Signature Scheme v2 verified; certificate SHA-256
  `53eface4978f03dd7f0d7f1eb97ab94eed97055fe04a2a0fab9a7f280141d59e` (trusted
  Gould identity).
- Archive integrity (`unzip -t`): no errors. The packaged catalogue asset is
  `assets/catalogue/gould-catalogue-v3/catalogue.db` and matches the checked v3
  package.

Not executed:

- **APK installation and launch on a disposable emulator** — the host emulator
  exited with SIGSEGV during guest boot on two attempts. The APK was therefore
  not installed or launched here. Owner physical-device acceptance remains
  outstanding.
- **Android instrumentation execution** — `assembleDebugAndroidTest` compiled,
  but the tests were not run at runtime (no working emulator; agents never target
  the owner's phone).
- **iOS build/tests** — no macOS/Xcode toolchain exists on this host.

## Install and upgrade

The APK keeps application ID `com.opus.piano`, database identity `opus.db` and
the previous signing identity, so a normal in-place upgrade is expected. Room
schema 16 migrations are additive and existing data, backups, progress, badges
and preferences are preserved. Do not uninstall or clear app data to work around
a signing warning.

- File: `Gould-0.19.0-release.apk`
- Size: 20,156,391 bytes (about 19.2 MiB)
- SHA-256: `7d9a329e97250329da9d6654b1dcf638b4f78ffd03df0088af8199c475c38420`

## Known limitations

- Latest official release. GitHub marks it as a **pre-release**; not Stable.
- The signed APK was verified statically but not installed on a device by the
  agent. Owner physical-device acceptance on the Galaxy A55 is pending.
- iOS is not part of this Android release; the iOS Catalogue 2.0 integration is
  present in source but was not built on this host.
- The retired backend/admin surface remains absent.
- `scripts/check_curated_apk.py` still targets the removed 0.18 MusicBrainz
  `.dbz` bundle and fails against v3 by design; the current catalogue gate is
  `scripts/check_gould_catalogue_v3.py` (run by `scripts/check_static.sh`).

See the [0.19 stage checklist](../planning/gould-0.19/STAGE-CHECKLIST.md),
[redesign capture evidence](../redesign/CAPTURE-EVIDENCE.md) and
[verification matrix](../VERIFICATION-MATRIX.md).

created by stokonn with love <3
