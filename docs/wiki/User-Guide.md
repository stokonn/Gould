# User Guide — Gould

> **Latest official release:** [Gould 0.19.0](https://github.com/stokonn/Gould/releases/tag/v0.19.0). Version 0.20.0 is under development and has not been officially released. Historical sections retain their original evidence.

## What is planned for 0.20.0 (unreleased development)

Version 0.20.0 is under development and has not been officially released. These changes are in the development source and are not in the 0.19.0 APK. They change how existing information is presented; your journal, backups and account stay the same.

- **Home and Profile** — Home shows current progress in a Practice momentum card. Its default figures are Today and This week. Profile shows long-term figures and a real seven-day practice chart. The chart uses actual sessions and manual entries; a zero day is shown as a quiet marker, not a bar.
- **Activity** — Weekly goal rules, Additional Quest, freezes and the detailed heatmap description are behind info icons. The weekly reward row shows its art, name and rarity. Activity shows weekly and daily streaks; all-time totals are on Profile.
- **Library** — Search and category controls follow the selected card style. The Catalogue filter is a compact icon; it keeps the same period, composer and type filters and retains them when you switch tabs.
- **Cosmetics** — Frame rings and profile backgrounds are visible. Each item names its category, and an equipped item can be removed. The former Avatar cosmetic category was removed in the final 0.20.0 development update; an older backup that contains it imports safely with that symbol cleared and every other cosmetic kept.
- **Composers** — Every bundled composer shows birth, death and period facts when available. Profiles without bundled works or a reviewed biography say so; nothing is invented. Bach and Chopin keep their curated works and biographies.
- **Settings and About** — Settings groups align consistently. About uses card-style actions and includes **Support on Ko-fi**.
- **Navigation** — The floating navigation no longer covers the last rows on Library, Achievements, Cosmetics, Settings or Appearance.
- **Customization** — One Appearance & Customize screen holds Home, Profile, Themes and colours, Card style, Typography and Cosmetics. Home and Profile are real card collages with removable, restorable, reorderable and resizable cards. Layout and statistics use Save/Cancel; themes, card style, typography, cosmetics, profile details, favorite composers and badge showcase apply immediately. Each screen shows at most two statistics. Backup format 11 stores explicit layouts and canonical statistics while formats 1–10 stay readable.
- **Works and practice** — Saved entries resolve to curated works by exact identity. Composer names on work detail open the composer profile. Goldberg Variations stays one work; Chopin Op. 27 stays one work with two movements; single-unit works such as Nocturne no. 20 say "Whole work", never "Part 1 of 1". "Your practice" is redesigned, and work history includes movement-linked sessions.
- **Artwork** — Every curated work shows hash-verified work artwork (22) or a credited composer-portrait fallback (302). Work, composition and movement detail show an Image credit action with author, credit, licence and source. The Catalogue filter no longer has a square frame.

No screenshots were captured for 0.20.0. The visual changes are not visually verified.

## What changed in 0.19.0 (latest official release)

0.19.0 adds first-run onboarding, unified favorite composers, opt-in floating navigation and the Gould Catalogue 2.0 v3 package. Your database, backups and practice data are preserved.

- **Onboarding** — a clean installation starts a five-step flow: name, favorite composers (including custom entries), favorite period, weekly goal and a summary. Answers save as you go and resume after interruption. Existing installations and restored backups skip onboarding. The old guided tour no longer starts automatically after onboarding; replay the introduction from the lightbulb action in About.
- **Favorite composers** — Profile's editor holds one ordered list of catalogue and custom composers. Custom names appear with a Custom badge and are kept in backups. The old single favorite composer migrates automatically. Repertoire no longer shows a separate favorite composer section.
- **Navigation** — Settings → Navigation has **Floating Navigation (Beta)** (off by default) and **Show labels**. The legacy bottom bar stays the default; hidden labels keep accessible names. The Settings hub was redesigned with section rows, icons and subtitles.
- **About** — tap the version text once to check GitHub releases for an update after a short delay. Seven taps open the Harpsichord easter egg (or the practice warning while a session runs). The standalone update button, update note and replay button were removed.
- **Profile and Home statistics** — Appearance layout editing selects the two Profile statistics and the shared statistics base list separately from Home statistics. A daily streak can be added alongside the weekly streak.
- **Catalogue** — the bundled Gould Catalogue 2.0 v3 package replaces the old MusicBrainz `.dbz` bundle: 100 composers, 324 works, 602 movements, 6 collections and 2,024 aliases. Existing saved catalogue links resolve through the alias tables. Curated Bach and Chopin profiles, Work detail, collections, movements and search use the canonical v3 store.
- **Achievements and practice** — Activity day-streak rules are unified and ten new achievements were added. Movement practice stores per-movement session links and durations (additive Room 15→16 migration); manual movement sessions use Legacy timing quality. Backup validation keeps format 10 compatible with formats 1–9 and traces restore failures. Practice continuation and the Today's Practice widget layout were completed.

<p align="center">
  <img src="images/gould-0.19/onboarding-name.png" width="170" alt="Onboarding name step">
  <img src="images/gould-0.19/onboarding-complete.png" width="170" alt="Onboarding completion summary">
  <img src="images/gould-0.19/home-floating.png" width="170" alt="Home with opt-in floating navigation and labels hidden">
  <img src="images/gould-0.19/profile.png" width="170" alt="Profile with favorite composers">
</p>

These 0.19 development captures use test data and are not physical-device acceptance evidence. See [capture evidence](images/gould-0.19/CAPTURE-EVIDENCE.md).

## What changed in 0.18.0

0.18.0 is a UX pass over the five everyday screens. It does not change your database, backups, account or practice accounting.

- **Home** now leads with a **Continue practicing** card for the piece you worked on last, showing its artwork, last practice date and total time, plus a **Practice now** button that opens Studio with that piece already selected. A brand-new journal gets an empty state instead. The daily streak states its unit ("0 weeks in a row"), the weekly goal appears once, and the gear opens Settings.
- **Activity** explains the week's goal in a single sentence, shows sessions and optional minutes progress toward it, and names the cosmetic you are working toward while the week is still locked. Once the goal is met the card switches to **A cosmetic reward is ready** for the open week, and after claiming it reads **Reward claimed** with no second Claim button. The claim dialog stacks its buttons so the primary action never wraps.
- **Library** shows each piece's own composition artwork (a neutral placeholder when no licensed image exists — never a composer portrait), `Stage 1 of 4 · To learn` progress and `Composer · era · years` metadata.
- **Studio** uses consistent sentence-case tool labels (Metronome, Session notes, Pieces in this session), keeps the **Selected composition** visible above the timer and shows one status indicator.
- **Profile** places the badge showcase above the statistics, which are now limited to two chosen figures; the current week's summary and favourite composer follow. The default name is localized instead of always showing "Musician".

<p align="center">
  <img src="images/gould-0.18/home-en-ivory.jpg" width="190" alt="Home in English">
  <img src="images/gould-0.18/activity-en-ivory.jpg" width="190" alt="Activity in English with a claimable reward">
  <img src="images/gould-0.18/home-cs-ivory.jpg" width="190" alt="Home in Czech">
  <img src="images/gould-0.18/activity-cs-ivory.jpg" width="190" alt="Activity in Czech with a locked reward">
</p>
<p align="center">
  <img src="images/gould-0.18/library-en-ivory.jpg" width="190" alt="Library in English">
  <img src="images/gould-0.18/studio-en-ivory.jpg" width="190" alt="Studio in English">
  <img src="images/gould-0.18/profile-en-ivory.jpg" width="190" alt="Profile in English">
  <img src="images/gould-0.18/activity-en-nocturne.jpg" width="190" alt="Activity in the Nocturne dark theme">
</p>

These are inspected emulator captures with synthetic data, not physical-device evidence. Full provenance is in the [capture evidence](images/gould-0.18/CAPTURE-EVIDENCE.md).

> **Gould 0.14.0:** Activity replaces Discover in visible navigation. Its annual heatmap groups days into Training, Day Off and Miss; tapping a day shows its date, workout count and exercise minutes. Week Overview reports sessions and optional minutes progress. Discover code remains in the app but its navigation entry is hidden.

Activity's manual entries are local records separate from practice-session and microphone-detection evidence. They can be added for today or either of the previous two local calendar dates, including dates before Activity was first opened, and deleted with confirmation. They count as one workout and their entered duration contributes to Activity progress, global activity totals and daily streaks. They do not rewrite the historical practice journal or assert microphone verification. The same source activity is included once; separate workouts on the same day remain separate.

Edit weekly goals from the pencil action in Activity's header; changes take effect the following Monday. The initial Beta Week is a transition period: it can grant its own claimable cosmetic when the configured session and optional minutes goals are met, but it does not count as an official Streak week or advance Freeze progress. From the official start, each eligible perfect week has an independent cosmetic reward to claim in Activity's Weekly Goal section. Since 0.18.0, a reward unlocks **as soon as the week's configured goals are met**, even while the week is still open; you do not wait for Monday. The locked card names the cosmetic in advance, so it matches the reward you are later granted. Four consecutive perfect official Streak weeks grant one additional Freeze; a broken streak resets only this milestone progress. Claiming one cosmetic does not affect other weeks' rewards. Open the Profile collection shortcut to apply claimed cosmetics.

The first partial week after Activity is initialized is a non-streak Beta Week; a Monday start is a normal week. Inactive dates use the weekly Day Off allowance, assigned chronologically; remaining inactive dates are Miss. Day Off is a daily calendar label and does not use or grant a Freeze. A Freeze protects a closed week that missed its configured weekly requirements; a daily Miss alone does not fail the weekly streak. Historical outcomes are recomputed from the activity record.

Year navigation shows historical dates and hides future dates. Activity uses local calendar dates and records a time-zone identifier per observed week; existing practice session dates are not rewritten. Correcting manual history recomputes progression. A cosmetic already granted remains owned after a later correction.

Use Library for your personal repertoire and the shared local catalogue. Library → Catalogue embeds the catalogue search; Discover is not a separate top-level destination. Public catalogue rows are labelled separately from music saved in your repertoire; open details to add an eligible work or open its existing repertoire entry.

Search uses saved catalogue data first. Automatic online provider search requires Settings consent. Source and licence information is available in Sources & credits. Existing cached metadata is retained; a local snapshot without its original provider response does not acquire approved rights merely by being copied.

Manual and Smart Practice, session review, piece attribution, history, profile and backups remain local. Keep unfinished recovery data until it has been successfully recovered or separately exported. Network or catalogue failures do not authorize deleting the journal or draft.

## Studio and local audio

Studio keeps credited practice time separate from recording duration. Manual timing, Smart Practice and explicit audio recording share the existing practice coordinator and one microphone owner. Smart Practice is experimental. It analyzes transient sound to estimate active practice; it does not identify a piano perfectly. Recording starts only after explicit Record audio consent. Pause affects practice credit; an explicitly started take continues through silence until Stop recording or Finish & Review. Recovery never restarts the microphone automatically.

Expand Metronome for tempo and beats per bar. It stops when Studio leaves the foreground. Pieces played opens the session queue: choose, reorder or remove future intentions and use Undo for the latest queue change. Existing credited intervals remain assigned to the piece that earned them. Session and piece notes use the same durable draft as timing.

The upper-right Previous action opens separate Practice History and Recordings tabs. Local recordings retain the title/composer and piece changes captured during the take. Open a saved recording to play, pause or seek; export its WAV through the Android file picker. Playback stops before capture. Deletion requires confirmation. Interrupted audio offers explicit recovery or unchanged original-byte export; do not delete it while recovery is unresolved. Existing external recording links remain separate.

## Profile, badges and widgets

Profile presents the badge showcase above two centered statistics, followed by the current week's summary and favourite composer. The editor offers composer and era suggestions while preserving manual entries. Draft edits survive interruption. Leaving a changed editor offers Save, Discard or Keep editing; successful persistence is required before a save is acknowledged.

Existing badges and unlock dates are retained. Six badges added in 0.18 use persisted practice, notes, verified recording and listening evidence; 0.19 adds ten audited repertoire, rest, return and composer-path achievements and aligns day-streak badges with the canonical Activity day streak. Unlock notices queue in the app and defer during active practice. Their View Badge action opens the corresponding badge.

### Achievement cards (included in 0.19.0)

Gould 0.19.0 uses one single-column list of compact, expandable achievement cards. The redesigned cards were not part of the published 0.18.0 APK. The screenshot set currently on the wiki does not show them; the [0.13 badge captures](images/gould-0.13/CAPTURE-EVIDENCE.md) are historical and show the older layout.

Each collapsed card shows only the badge artwork, name, rarity and one status line. An earned card shows its acquisition date. A locked card shows its current progress and a compact progress bar. Descriptions, unlock instructions and detailed explanations stay hidden until you tap the card.

Tap a card to expand it in place, and tap it again to collapse it. The expanded card shows the full description, the earned or locked label, the exact requirement, the current recorded progress and progress bar, and any relevant note about streaks, composer identity or permanence. An earned card also shows its full local acquisition date and time zone.

All achievements use the same card component, artwork placement, spacing and text styles. The title takes at most two lines, and earned cards reserve the same progress-track space as locked cards, so collapsed cards keep a consistent height. Existing achievement IDs, unlock conditions, rarity, progress calculations, earned timestamps, persistence and rewards are unchanged, and no data migration is needed.

Screen readers announce the card state as Collapsed or Expanded (Czech: Sbaleno or Rozbaleno). The layout supports larger font sizes, smaller screens and English/Czech text.

The 0.13 badge screenshots remain historical evidence. No screenshot of the redesigned cards is included in the 0.19 capture set; the host emulator crashed during boot on 2026-12-24.

Add Continue Practice, Today's Practice and Weekly Activity from the Android launcher widget picker. None starts a timer or microphone. Continue Practice shows the current, draft, review or recovery state unchanged; when ready, it points to the latest piece or curated movement and selects it in Studio without starting capture. Today's Practice opens Activity and shows today's credited time and sessions. Weekly Activity opens Activity and adds current-week goal progress to its Monday–Sunday heatmap, with compact and expanded layouts. An unavailable or stale snapshot is labelled; it is not a newly verified zero. The widgets work from local data without online catalogue consent.

created by stokonn with love <3

<details>
<summary>Preserved earlier documentation and dated development history</summary>

# User Guide

## Home

Home shows today's practice, current streak, seven local calendar days, a daily sourced music quotation and recent pieces. It removes practice-start actions from Home. Zero activity is not drawn as a practice bar. Sessions use their recorded local practice day, consistently with historical statistics.

## Library and repertoire

Goldberg 0.10.1 uses one Library with All and My Repertoire filters. Search, sort and filter personal pieces and browse catalogue suggestions; add manually or from a catalogue work, and open piece details. Original titles, composer names and personal notes are retained. Library pins search/Add and uses compact licensed composer portraits with placeholders when unavailable. This release does not expand or repair the entire catalogue database.

## Practice and review

Practice is the entry point for starting sessions. Piece details select an intended piece and navigate there; they do not start timing. Timer calculations remain centralized. Multi-piece session parts and their notes are preserved. Pause/Resume and Finish & Review are the essential controls. Pieces expand when needed. New note entry is offered after saving in the Practice completed summary. Add pieces played creates untimed associations without extra credit. Add note offers measured piece notes or session notes; notes about untimed added pieces are labeled by title in the session note. Done saves optional notes and dismisses; skipping extras leaves the completed session saved. Later editing remains in History. Unsaved changes are explicitly indicated; keep the app open and retry persistence when necessary.

Recovery never automatically restarts the microphone. If a draft cannot be read, retry or export the unchanged data. A separately confirmed fresh session first archives the original payload transactionally; failure to archive prevents the fresh session. Exported recovery payloads are diagnostic data, not ordinary importable backups. Full history loads incrementally and supports per-piece history without duplicate sessions for multiple parts.

## Profile, statistics and badges

Local nickname and avatar editing remain independent of any account. Profile supports manually entered favorite artist, piece, era and biography, two chosen long-term statistics, a real seven-day chart and up to five showcased earned badges. Activity owns weekly and daily streaks. Use the avatar pencil to edit identity, biography and favorite preferences. The badge icon opens the collection; the showcase + opens selection directly from Profile, including removal/reordering and the five-badge limit. History is accessible from Home. Unlock dates and progress remain part of the journal. History has its own destination.

## Composer information

Catalogue data and original composer/work names are not automatically translated. Licensed small portraits may download on unmetered Wi-Fi; metered/cellular downloads need permission. Biography/large portrait content is optional and requested from composer details. Missing or unlicensed portraits use placeholders. Open portrait/source credits for artist, license and original source.

[Home](Home) · [Settings](Settings-and-Customization)

</details>
