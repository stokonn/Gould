# Settings & Customization — Gould

> **Latest official release:** [Gould 0.19.0](https://github.com/stokonn/Gould/releases/tag/v0.19.0). Version 0.20.0 is under development and has not been officially released. Historical sections retain their original evidence.

This guide describes the settings in the unreleased 0.20.0 development source and retained backup compatibility.

## Settings in 0.20.0 (unreleased development)

Settings groups use one aligned card layout with even row spacing. Reminders uses a Notifications icon, Data & Storage uses Folder, and About uses Explore. Settings, Appearance, Achievements, Cosmetics and Library reserve space for the floating navigation so the last row stays reachable.

About actions use the active card style. **Support on Ko-fi** opens `https://ko-fi.com/stokonn`; GitHub and Privacy & licenses remain available. The version text keeps the manual update check and the seven-tap Harpsichord easter egg.

Home now defaults to Today and This week. Profile shows long-term figures and a real seven-day chart; Activity shows weekly and daily streaks. Existing stored metric selections remain valid for backup compatibility.

**Appearance & Customize** is one destination with six sections: Home, Profile, Themes and colours, Card style, Typography and Cosmetics. Home and Profile use a responsive collage editor that renders the same real cards as the production screens. Each content card can be removed, restored, reordered, or given a width (full, two-thirds, half or third) and a minimum height. Layout and statistics are drafts with explicit Save and Cancel; leaving with unsaved changes asks before discarding them. Themes, card style, typography, cosmetics, profile details, favorite composers and badge showcase apply immediately. Each screen shows at most two statistics. Profile details, favorite composers and the badge showcase now live in the Profile section instead of being repeated in the profile editor. Profile and piece editors remain available.

Backup format 11 writes the explicit Home and Profile card layouts and canonical statistics. Formats 1–10 remain readable: missing layouts are derived from the old section order and visibility, and missing or legacy statistic ids map to canonical defaults. Earned themes are permanent and are never revoked by a restore.

## Settings in 0.19.0 (latest official release)

The Settings hub is grouped into Google account, Personalization (Profile), Appearance (Appearance & Customize, Navigation, Language), Smart Practice (Smart Practice, Reminders), Data & Storage (Data & Storage, Privacy & Permissions) and About. Each row shows an icon and a short subtitle.

- **Profile** opens the profile editor, including the unified favorite composer editor: search the bundled catalogue, select several composers, or add a custom composer name. Custom entries appear with a Custom badge in Profile and the favorite composer gallery. The legacy single favorite composer is migrated idempotently; a custom composer has no catalogue identity anchor. Repertoire no longer shows a separate favorite composer row.
- **Appearance & Customize** retains Ivory, Nocturne and system theme selection, the card-style system, typography, density and layout customization. Layout editing controls the shared Profile statistics base list (including the optional daily streak) and the two statistics shown on Profile separately from the Home statistics choices. Appearance reset preserves profile identity, favorite composers, repertoire, drafts, history, badges and backups.
- **Navigation** contains the opt-in **Floating Navigation (Beta)** switch and **Show labels** switch. Floating navigation is off by default and shows a solid rounded bottom panel with the five destinations; the legacy navigation bar stays available when it is off. Hidden labels keep accessible content descriptions. Navigation is local presentation state; backups store it as an optional `navigation` object and older backups restore floating off / labels visible.
- **Language** supports Czech, English and system selection. User titles, notes, nicknames and original catalogue names are not translated. Online catalogue search remains default-off until enabled in Settings; downloaded media and offline bundles retain their separate network and storage controls.
- **Smart Practice and Reminders** keep their existing consent, sensitivity and local notification controls.
- **Data & Storage** exports a format-10 / journal-schema-15 portable JSON backup (personal Room schema 16) and retains readers for formats 1–9. JSON preserves recording metadata, Activity records, movement links, favorite composers (including custom entries) and optional navigation preferences; the optional media ZIP is the separate transfer of local audio bytes. These exports are not encrypted. Choose their destination carefully and retain original backups. Restore validates the archive in an isolated database and requires explicit confirmation; active capture must end first. Missing audio remains explicitly unavailable rather than becoming a fabricated recording. Diagnostic recovery exports and CSV reports serve different purposes from portable backups.
- **About** centers the installed app icon and version. The version text is the only manual update-check control: one tap checks the official GitHub releases API after a short delay and reports up to date/available/offline/error, opening the release page in a browser; it never downloads or installs an APK. Seven taps open the Harpsichord easter egg (with a practice warning while a session runs). A lightbulb action in the About header replays the introduction, GitHub opens the repository and Privacy & licenses opens the legal notices. The older separate update button, update note and replay button were removed.

Onboarding for a clean installation is a five-step flow (name, favorite composers, favorite period, weekly goal and summary) with progressive resume and skip. Existing installations and restored backups skip onboarding automatically. Its completion or skip suppresses the legacy guided tour; About can replay the introduction later.

The bundled privacy notice describes request metadata, provider processing and the manual support/rights procedure. Privacy/support contact: stokonn.us@gmail.com. Gould has no backend: Google sign-in uses Android Credential Manager with a device-local profile, and there are no community writes or practice uploads.

Smart Practice transient analysis and explicit continuous WAV recording have distinct consent and privacy disclosures. Recorded audio stays in app-private local storage unless you explicitly export it. Neither starts an upload or cloud synchronization.

created by stokonn with love <3

<details>
<summary>Preserved earlier documentation and dated development history</summary>

# Settings & Customization

Goldberg 0.10.1 provides compact live previews for theme, typography, accent, card style, density and sorting. Choose Ivory, Nocturne or the system theme; editorial or system typography; accent, density and supported layout preferences. Android font scaling and reduced-motion settings remain relevant. Appearance reset must preserve profile identity, musical favorites, repertoire, drafts, history and badges.

Language supports Czech, English and system selection. User titles, notes, nicknames and original catalogue names are not translated.

Data & Storage provides explicit metered-media consent. It is off by default. Unmetered Wi-Fi permits small portrait downloads automatically. Optional composer biographies/large portraits are requested on their composer page and may be removed there. Cached images work offline. Cache clearing affects downloaded responses/media, not critical journal tables. Downloaded content is separate from practice data.

Historical Goldberg 0.10.1 backup behavior: portable journal/profile/settings data used format 4/schema 8 and retain import compatibility with formats 1–3 (schemas 4–7). Older app versions cannot import a new format-4 backup. Keep your original backups. Restore validates data separately and requires explicit replacement confirmation. Recovery exports differ from portable backups. Session and per-piece CSV exports are separate to avoid double-counting.

Google identity is optional. Credential Manager + Google ID use the public Web client ID supplied by the owner. On the 0.10 candidate, the owner reports successful sign-in, display-name/avatar import after consent, nickname/avatar override preservation, authenticated restart, sign-out, account switching and local-data preservation on a Samsung Galaxy A55. This is owner-reported manual verification, not Codex physical-device testing. Local profiles remain fully usable. No client secret belongs in the APK. Sign-out retains journal and local profile data. This is not cloud synchronization. See [official Credential Manager guidance](https://developer.android.com/identity/sign-in/credential-manager-siwg).

About centers the installed app icon/version and provides a manual Check for updates action, Introduction, GitHub and Privacy & licenses actions with a narrow-screen fallback. The update check contacts only the official GitHub releases API on demand, reports up to date/available/offline/error, and opens the release page in a browser; it never downloads or installs an APK. About retains the seven-tap Bach's Secret activation with its connected thirteen-note keyboard and a separate logo-long-press terminal easter egg. Neither requires downloaded artwork.

[Home](Home) · [FAQ](FAQ-and-Troubleshooting)

</details>
