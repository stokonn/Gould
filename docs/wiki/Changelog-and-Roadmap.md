# Changelog & Roadmap — Gould

> **Latest release:** [Gould 0.19.0 (pre-release)](https://github.com/stokonn/Gould/releases/tag/v0.19.0). This is not Stable.

## Gould 0.19.0 — published pre-release (versionCode 19)

- Versioned five-step onboarding for clean installations with progressive resume; existing installations and restored backups skip it, and the legacy auto-tour is suppressed while the introduction stays replayable from About.
- Unified favorite composers with catalogue and custom `custom:<name>` entries, an editor in Profile, idempotent migration of the legacy single favorite composer, and removal of the separate Repertoire favorite composer section.
- Opt-in Floating Navigation (Beta) with show/hide labels, the redesigned Settings hub and Navigation page, and About update checking from the version text with the seven-tap Harpsichord easter egg.
- Completed 0.19 card-style appearance system, separate Home/Profile statistic choices, daily streak statistic, unified Activity day-streak rules, ten new achievements and compact expandable achievement cards.
- Gould Catalogue 2.0 v3 package (100 composers, 324 works, 602 movements, 6 collections, 2,024 aliases) with legacy alias resolution; Android and iOS share the v3 package.
- Per-movement practice uses composite session/movement links with durations (additive Room 15→16 migration), manual movement sessions use Legacy timing quality, and backup validation/restore tracing is strengthened. Format 10 carries favorite composers and optional navigation preferences with safe defaults for older backups.
- Practice continuation, Today's Practice widget layout, Discover routing/labels and Settings localization cleanup.

Signed APK: `Gould-0.19.0-release.apk`, 20,156,391 bytes, SHA-256 `7d9a329e97250329da9d6654b1dcf638b4f78ffd03df0088af8199c475c38420`.
See the [0.19.0 release notes](https://github.com/stokonn/Gould/blob/main/docs/releases/GOULD-0.19.md), [capture evidence](images/gould-0.19/CAPTURE-EVIDENCE.md) and [Verification](Verification).

## Gould 0.18.0 — published pre-release (versionCode 18)

- Work-based Repertoire and the curated Bach catalogue (shared catalogue architecture also provides a curated Chopin profile).
- Five-screen UX redesign: Home Continue-practicing hero, Activity weekly goal and immediate reward unlock, Library composition artwork/progress metadata, consistent Studio labels, Profile badge showcase.
- Weekly rewards unlock as soon as the configured goals are met; the preview and granted reward share the same ISO week.
- Localized plurals, dates and default profile name in English and Czech.

Signed APK: `Gould-0.18.0-release.apk`, SHA-256 `70e77ef8234146712168cd7210c933fb9f71281487e38a2b8e0a9688a524d8a6`.
See [release notes](https://github.com/stokonn/Gould/blob/main/docs/releases/GOULD-0.18.md), [catalogue notes](https://github.com/stokonn/Gould/blob/main/docs/catalogue/CHOPIN-CATALOGUE.md), [capture evidence](images/gould-0.18/CAPTURE-EVIDENCE.md) and [Verification](Verification).

## Earlier releases

- [Gould 0.15.0](https://github.com/stokonn/Gould/releases/tag/v0.15.0) — curated offline MusicBrainz Core catalogue, opt-in online search and redesigned Library/Artist pages. [Release notes](https://github.com/stokonn/Gould/blob/main/docs/releases/GOULD-0.15.md).
- [Gould 0.14.0](https://github.com/stokonn/Gould/releases/tag/v0.14.0) — deterministic weekly Activity, yearly heatmap, retrospective manual records, Beta Week, Streak Freeze and durable cosmetic rewards. [Release notes](https://github.com/stokonn/Gould/blob/main/docs/releases/GOULD-0.14.md).
- [Gould 0.13](https://github.com/stokonn/Gould/releases/tag/v0.13) — Project Renaissance. [Release notes](https://github.com/stokonn/Gould/blob/main/docs/releases/GOULD-0.13.md).
- Earlier releases are listed in [GitHub Releases](https://github.com/stokonn/Gould/releases) and [CHANGELOG.md](https://github.com/stokonn/Gould/blob/main/CHANGELOG.md).

## Roadmap

Development focuses on a clean, version-independent repository and continued local-first practice quality. No feature is promised for a future release; no performance or compatibility claim is made before repeatable measurement and verification. Owner physical-device acceptance of 0.19.0 remains pending, and the legacy `scripts/check_curated_apk.py` tool needs removal or replacement for the v3 catalogue package.

See [current project status](https://github.com/stokonn/Gould/blob/main/docs/ai/GOULD-CURRENT-STATUS.md) for the engineering handoff.

created by stokonn with love <3
