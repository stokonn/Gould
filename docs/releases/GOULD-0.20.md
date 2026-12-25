# Gould 0.20.0 — unreleased development version

Prepared: 2026-12-24 · Status updated: 2026-12-25 · Tag `v0.20.0` · **under development; not officially released**

Gould 0.20 is an in-development UI and reporting update. It makes the floating
navigation usable over long Library, Achievement, Cosmetics, Settings and
Appearance content, replaces dense explanatory text with info popups, separates
current progress from long-term history, and makes every cosmetic and composer
profile honest about the bundled data. Version 0.19.0 remains the latest official
release. The 0.20.0 GitHub release entry was converted to a draft, and the
`v0.20.0` tag and local development APK were preserved.

Owner physical-device acceptance on a Samsung Galaxy A55 remains outstanding
before any future release decision.
The release APK was not installed or launched on this host because the
disposable emulator exited during guest boot.

## What is new

### Floating navigation and layout

- Floating Navigation now reserves its exact height and navigation-bar inset on
  Library (both tabs), Achievements, Badge detail, Cosmetics, Settings and
  Appearance content. The last row no longer sits behind the floating pill.
- The legacy bottom navigation keeps working; the clearance is zero there, so
  no space is added twice.

### Library

- The search field uses the active card style for shape, fill, border and
  elevation and keeps its accessible text input and IME search action.
- All / Works / Artists controls use the same card tokens for their selected and
  unselected states.
- The Catalogue filter is now a compact icon-only action that matches the
  Repertoire filter and sort control. It keeps the same menu, selection count
  semantics and retained filters.

### Activity and weekly progress

- The redundant Activity subtitle is removed.
- Weekly goal rules, the Additional Quest explanation, streak freezes and the
  detailed heatmap description move behind compact info icons and popups.
- The reward area now has an **Additional Quest:** heading and a compact row:
  reward art, reward name, rarity and a clear lock state.
- Week Overview includes a named Legend and a streak-freeze row with its exact
  balance and explanation.
- All-time totals are no longer repeated on Activity. Activity now shows the
  continuity metrics that belong there: current weekly streak, longest weekly
  streak and daily streak.

### Statistics

- Home defaults to **Today** and **This week** and shows them in one Practice
  momentum card. Values use the unified practice history, including manual
  entries, so Home, Activity and Profile agree.
- Profile now shows long-term figures: Practice at a glance (Total practice,
  Repertoire pieces, Practice sessions, or streaks if selected) and Most
  practiced. The previous duplicate "This week" summary is replaced by a real
  seven-day bar chart with localized day labels and accessible descriptions.
- A zero-activity day draws a quiet baseline marker, not a practice bar.
- Legacy stored metric selections remain valid for backup compatibility. New
  Home choices focus on current progress.
- The Graph cosmetic now supplies the chart accent.

### Cosmetics and Profile

- Avatar emblems stay visible when a profile photo is present, as a badge on the
  avatar instead of disappearing.
- Frames render as a visible ring at a stronger width.
- Backgrounds now paint the whole profile card, not only a small halo behind the
  avatar.
- Cosmetic previews show the actual category effect, and each item names its
  category. An equipped item can be removed explicitly.
- Heatmap accents remain applied to Activity; chart accents apply to the new
  seven-day chart.

### Composer profiles

- Every bundled composer profile shows factual birth, death and period data when
  the curated facts are absent. No biography or work is invented.
- Profiles without a reviewed biography or bundled works show clear empty-state
  text instead of blank sections or empty collection headers.
- Existing Bach and Chopin biographies, works and collections render as before.

### Settings and About

- Reminders, Data & Storage and About now use Notifications, Folder and Explore
  icons.
- Settings groups use an even, aligned card layout; the Google page is now a
  normal panel instead of a bare column.
- About actions use card-style buttons. **Support on Ko-fi** opens
  `https://ko-fi.com/stokonn`; GitHub and Privacy & licenses remain available.

### Version and compatibility

- Version `0.20.0`, versionCode `20`.
- Application ID/namespace `com.opus.piano`, database `opus.db`, backup format
  10 / Room schema 16 and all historical backup compatibility are unchanged.

## Verification

Executed on this host on 2026-12-24 from commit `de6663e` with the 0.20 working
tree:

- **FAST** — initial run failed on one newly added assertion. The assertion was
  corrected. The focused `RedesignTest` then passed. This was not a product
  failure.
- **INTEGRATION** — **PASS** in 144 s: JVM suites, instrumentation compilation,
  lint and every shared static check.
- **RELEASE host gate** — **PASS** in 149 s:
  `./gradlew clean assembleDebug testDebugUnitTest :activity-domain:jvmTest
  assembleDebugAndroidTest lintDebug --no-daemon --max-workers=1 --no-parallel`
  plus all shared static checks.
- JVM suites — **507 app tests / 68 classes** and **63 activity-domain tests /
  4 classes**, 0 failures, 0 errors, 0 skipped.
- Lint — **0 errors**, 191 warnings; instrumentation APK compiles.
- Static checks — PASS: migrations v1→v16, historical backup fixtures, portable
  v5 fixtures, EN/CZ localization (1,415 resources), history paging, UI literals,
  agent policy, admin retirement, publication workflows, curated Bach/Chopin
  audits, Gould catalogue v3 (SHA-256
  `65f21991e7595c42a3d3122aea8f3baaab7a14e9f05a54def3f5d24c674519d3`) and
  105 Python tests.
- Signed release build:
  `./gradlew -PgoldbergStable=true -I docs/releases/goldberg-0.11-stable-signing.init.gradle :app:assembleRelease --offline --max-workers=1 --no-parallel`
  — **BUILD SUCCESSFUL**.
- APK metadata (`aapt2`): package `com.opus.piano`, versionCode **20**,
  versionName **0.20.0**, minSdk 30, targetSdk 37; no `debuggable` or `testOnly`
  attribute.
- Signature (`apksigner`): APK Signature Scheme v2 verified; certificate SHA-256
  `53eface4978f03dd7f0d7f1eb97ab94eed97055fe04a2a0fab9a7f280141d59e` (trusted
  Gould identity).
- Archive integrity (`unzip -t`): no errors.

Not executed:

- **APK installation and launch on a disposable emulator** — a new
  `gould020-verify` AVD exited during guest boot before `sys.boot_completed`
  became 1. No install or launch was attempted.
- **Android instrumentation execution** — `assembleDebugAndroidTest` compiled,
  but no test ran at runtime. Agents did not target the owner's phone.
- **Visual and accessibility screenshots** — this release has no captured
  screenshot review. The UI changes were not visually inspected on a device or
  emulator.
- **iOS build/tests** — no macOS/Xcode toolchain exists on this host.

## Install and upgrade

The 0.20.0 APK is a local development artifact, not a public download. The file
details below identify that artifact. The APK keeps application ID
`com.opus.piano`, database identity `opus.db` and the previous signing identity,
so a normal in-place upgrade is expected. No
destructive migration or backup format change was made. Do not uninstall or
clear app data to work around a signing warning.

- File: `Gould-0.20.0-release.apk`
- Size: 20,203,099 bytes (about 19.3 MiB)
- SHA-256: `e0e6875b6eaf949c04bfc2eaf900636a428ffaf4e0e1bd6f208ebed99adcde24`

## Known limitations

- Not officially released. Version 0.19.0 is the latest official release.
- The host emulator cannot boot reliably, so installation, launch,
  instrumentation and visual review remain **NOT VERIFIED**.
- Android and iOS instrumentation are compiled, not executed here.
- The owner's physical-device acceptance and visual sign-off are still required
  before 0.20.0 can be considered for release.
- The legacy `scripts/check_curated_apk.py` is not part of the current gate; the
  v3 gate is `scripts/check_gould_catalogue_v3.py`.

created by stokonn with love <3
