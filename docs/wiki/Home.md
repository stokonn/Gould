# Gould — Piano Practice Journal

> **Latest official release:** [Gould 0.19.0](https://github.com/stokonn/Gould/releases/tag/v0.19.0). Version 0.20.0 is under development and has not been officially released.

Gould is a local-first Android music practice journal for repertoire, sessions, notes, recordings and achievements. Library includes a bundled, sourced music catalogue. Studio supports manual or experimental Smart Practice and explicit local audio recording.

**Download:** [Gould 0.19.0 official release](https://github.com/stokonn/Gould/releases/download/v0.19.0/Gould-0.19.0-release.apk) · [All releases](https://github.com/stokonn/Gould/releases)

## What is in Gould

- **Onboarding & profile** — a five-step first-run setup for name, favorite composers, period and weekly goal, while existing installations and restored backups skip it. Favorite composers can be catalogue composers or custom entries.
- **Repertoire & history** — organise works and pieces, add an entire Work from the catalogue, and revisit sessions, movement progress and practice history. The bundled Gould Catalogue 2.0 v3 package includes curated Bach and Chopin profiles.
- **Practice Studio** — track manual sessions, use experimental Smart Practice, add notes, switch pieces, queue movements and use the metronome.
- **Local recordings** — record deliberately from Record → Stop, then replay, export or recover saved takes.
- **Progress & achievements** — Home and Profile keep separate statistic choices, including a daily streak. Ten new achievements use compact, expandable cards, and Activity day-streak rules are unified.
- **Navigation & appearance** — opt-in Floating Navigation (Beta) with label visibility and the card-style appearance system.
- **Home-screen widgets** — Continue Practice, Today's Practice and Weekly Activity bring your journal and weekly goal to the launcher without automatically starting the microphone or timer.
- **Backups & control** — export and restore portable format-11 journal backups (formats 1–10 remain readable), with a separate option for audio files.

<p align="center">
  <img src="images/gould-0.19/onboarding-name.png" width="180" alt="Gould 0.19 onboarding name step">
  <img src="images/gould-0.19/home-floating.png" width="180" alt="Gould 0.19 Home with opt-in floating navigation and labels hidden">
  <img src="images/gould-0.19/profile.png" width="180" alt="Gould 0.19 Profile">
  <img src="images/gould-0.19/settings.png" width="180" alt="Gould 0.19 Settings hub">
</p>

<p align="center"><em>Development captures of the 0.19 interface with test data. Home shows the opt-in floating navigation with labels hidden. These are not physical-device acceptance evidence; see <a href="images/gould-0.19/CAPTURE-EVIDENCE.md">capture evidence</a>.</em></p>

> **Version 0.20.0 is under development and has not been officially released.** The development source adds separated Home/Profile/Activity statistics, a real seven-day chart, floating-navigation clearance, Activity info popups, card-token Library controls, visible cosmetics, factual composer profiles and card-style About actions. The 2026-12-29 update unifies customization in a six-section collage editor, resolves exact work identity and movement-linked history, shows credible artwork for all 324 curated works (22 work-specific + 302 credited portrait fallbacks), removes the square Catalogue filter frame, and adds backup format 11 while keeping formats 1–10 readable. These features are not in the 0.19.0 APK.

Gould 0.19.0 is versionCode 19 for `com.opus.piano`. The unreleased 0.20.0 development source is versionCode 20 and keeps the same local database identity, backup compatibility and signing identity. See the [User Guide](User-Guide) for behaviour, [Changelog & Roadmap](Changelog-and-Roadmap) for the change list, the [0.19.0 release notes](https://github.com/stokonn/Gould/blob/main/docs/releases/GOULD-0.19.md), the [0.20.0 development notes](https://github.com/stokonn/Gould/blob/main/docs/releases/GOULD-0.20.md) and [Verification](Verification) for test evidence and limitations.

## Data and privacy

Practice data and recordings remain local unless deliberately exported. The composer catalogue is bundled locally; optional online catalogue search talks to third-party providers such as MusicBrainz directly from your device and requires explicit consent. Gould operates no product community backend, BFF or cloud catalogue API. Google sign-in uses Android Credential Manager and stays on the device; there are no community submissions or practice uploads.

[Getting Started](Getting-Started) · [User Guide](User-Guide) · [Settings & Customization](Settings-and-Customization) · [Developer Guide](Developer-Guide) · [FAQ & Troubleshooting](FAQ-and-Troubleshooting) · [Changelog & Roadmap](Changelog-and-Roadmap) · [Credits & Licenses](Credits-and-Licenses) · [Verification](Verification)

created by stokonn with love <3
