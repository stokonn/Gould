# FAQ & Troubleshooting — Gould

## Gould 0.19.0 latest official release

Version 0.20.0 is under development and has not been officially released. Gould 0.19.0 is the latest official release; GitHub marks it as a pre-release. Beta Week is a transition period: it can earn an independent weekly cosmetic when configured goals are met, but is excluded from official Streak and Freeze progress. Starting official tracking on Monday begins a normal week. A daily Miss is not by itself a failed weekly goal. Optional weekly minutes, when configured, are part of a perfect week's eligibility. A Freeze protects a closed week that missed its configured weekly requirements.

Manual Activity is a separate local record, not a historical practice session and not microphone-verified activity. It may be entered for today or the previous two local calendar dates; future and older dates are rejected. This window does not depend on when Activity was first opened. Deletion requires confirmation. Existing practice journal dates and microphone-related achievements are not fabricated or rewritten.

Day Off labels an inactive date within the weekly session allowance. It does not consume or grant a streak Freeze. A Freeze protects a completed week that missed its configured weekly requirements; daily labels alone do not decide whether a weekly streak is rescued.

Eligible rewards stay pending until Claim is tapped in Activity's Weekly Goal section. Ownership and the claim timestamp are saved together; an app restart preserves an unclaimed reward, and a claimed reward is not offered again. Older rewards already granted automatically remain owned and are not offered twice. If no unowned or pending cosmetic remains, a successful eligible week is recorded as collection complete without issuing a duplicate. Owned cosmetics are available through the Profile collection shortcut and can be equipped with Apply.

Library → Catalogue embeds the bundled catalogue search; Discover is not a separate top-level destination. The retired administration/community surface remains absent.

> **Latest official release:** [Gould 0.19.0](https://github.com/stokonn/Gould/releases/tag/v0.19.0). Version 0.20.0 is under development and has not been officially released.

> Gould 0.19.0 and the 0.20.0 development source require Android 11 (API 30) or later; Android 8–10 are supported by earlier releases only.

**Where can I install the current release?** Download [Gould 0.19.0 official release](https://github.com/stokonn/Gould/releases/download/v0.19.0/Gould-0.19.0-release.apk). Android 11+ is required. Compare SHA-256 `7d9a329e97250329da9d6654b1dcf638b4f78ffd03df0088af8199c475c38420` first. The 0.20.0 development APK is not a public download.

**Why does onboarding show after a fresh install?** A clean installation starts the five-step onboarding. Existing installations and restored backups are marked complete and skip it. You can change every answer later in Profile and Settings, or replay the introduction from About.

**How do custom favorite composers work?** In the Profile editor, search the bundled catalogue or type a custom name. Custom entries are stored locally with a `custom:<name>` identifier and appear in Profile and the favorite composer gallery. They are included in portable backups.

**Where is the floating navigation bar?** Settings → Navigation enables **Floating Navigation (Beta)** and **Show labels**. It is off by default; the legacy navigation bar remains the default. Hidden labels keep accessible content descriptions.

**How do I check for updates?** Settings → About: tap the version text once to check the official GitHub releases API after a short delay. Seven taps open the Harpsichord easter egg (or show a practice warning while a session runs). Gould never downloads or installs an APK automatically.


**Does my journal upload?** No. Practice, notes, drafts/recovery and backups remain local. Online provider queries process their necessary network metadata; Gould operates no backend service, so there is no journal-upload endpoint of any kind.

**Is there a Goldberg server or community service?** No. Gould is local-first: the catalogue is bundled on the device, online search goes directly to third-party providers such as MusicBrainz, and Google sign-in uses Android Credential Manager. The earlier community/BFF/admin backend work was retired and no longer exists in the application or repository.

**Why are older metadata rights unknown?** A retained local snapshot is not new publication evidence. The original cache and personal records are preserved. Check Sources & credits or refresh through an approved provider when permitted.

**Can I replace the app to fix a signature error?** Preserve your data and contact support; do not uninstall to bypass it. The latest official 0.19.0 release and the 0.20.0 development source retain the compatible signing identity. Send minimal support details to stokonn.us@gmail.com, never credentials or an entire journal by default.

**Why is a recording missing after a JSON-only restore?** JSON carries its metadata. Transfer the separately exported media archive to restore its actual bytes. A missing file is shown as unavailable; it is not silently recreated.

**Does Pause stop a take?** Practice Pause freezes credit. Explicit recording continues through silence until Stop recording or Finish & Review. Reopening the app after interruption does not restart capture; inspect Previous for explicit recovery.

**Can a widget start recording?** No. Widget taps only open the existing Studio state or Activity. Continue may select a saved piece or curated movement, but it never starts the timer or microphone; start or resume practice and recording explicitly in the app.

created by stokonn with love <3

<details>
<summary>Preserved earlier documentation and dated development history</summary>

# FAQ & Troubleshooting

**Can I use Goldberg without Google?** Yes. Local profiles and practice do not require an account. The owner reports successful Google authentication on a Samsung Galaxy A55, performed manually by the owner. The owner individually confirmed all six Google identity scenarios: PASS — owner-reported manual verification. See [Verification](Verification) for exact observations and evidence boundaries.

**Does Google mean cloud backup?** No. No practice synchronization is implemented. Export portable backups yourself.

**Android refuses an update.** Check package, version code and actual signing compatibility. Keep the installed app and backup; never uninstall solely to bypass an unknown signing mismatch.

**An unfinished session cannot be recovered.** Keep the app/data intact, retry, then export the unchanged recovery payload where possible. Do not start a new session by deleting files. The 0.9.2 workflow archives the original before a confirmed fresh session; archive failure prevents replacement. Recovery never restarts capture by itself.

**Images are missing.** A placeholder may mean no reusable licensed image is available, no connection exists, or metered-media permission is off. Existing cached portraits remain usable offline. Download optional composer content explicitly, and see Settings for consent/storage controls.

**The quotation did not download.** The exactly-ten bundled verified library remains available offline. Selection is stable for the local calendar day. No anonymous replacement quote is invented.

**My new backup will not import into an old app.** Format 4/schema 8 is for 0.10 and later. Goldberg 0.10 can import formats 1–3; older app versions do not support format 4. Keep previous backups.

**Who tested the owner's phone?** The owner personally reported the Google scenarios in [Verification](Verification). Codex performs no physical-phone operations. Automated and emulator results are recorded separately.

**Where is development tracked?** The permanent [Goldberg Development Project](https://github.com/users/stokonn/projects/2) is private and accessible to authorized accounts. Public Issues and milestones live in [the repository](https://github.com/stokonn/Gould/issues). The Wiki is published separately from the Android release. The verification page separates owner-reported Google results from automated/emulator evidence.

[Home](Home) · [Getting Started](Getting-Started)

</details>
