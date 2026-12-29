<div align="center">

<img src="app/src/main/res/mipmap-xxxhdpi/ic_goldberg.png" alt="Gould app icon" width="104" />

<h1>Gould</h1>

<p><strong>Make every practice session count.</strong></p>

<p>A thoughtful, local-first piano practice companion for Android.<br />
Build your repertoire, record your sessions, and see how far you've come.</p>

<p><a href="https://github.com/stokonn/Gould/releases/tag/v0.19.0"><strong>Gould 0.19.0 — latest official release</strong></a> · <a href="docs/wiki/User-Guide.md">User guide</a></p>

<p>
<img alt="Android 11+" src="https://img.shields.io/badge/Android-11%2B-3DDC84?logo=android&amp;logoColor=white" />
<img alt="Kotlin" src="https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?logo=kotlin&amp;logoColor=white" />
<img alt="Languages" src="https://img.shields.io/badge/Languages-EN%20%7C%20CZ-64748b" />
<img alt="Offline-first" src="https://img.shields.io/badge/Practice%20data-on%20device-256b5b" />
<a href="https://github.com/stokonn/Gould/stargazers"><img alt="Stars" src="https://img.shields.io/github/stars/stokonn/Gould?style=flat&amp;logo=github&amp;label=Stars" /></a>
</p>

</div>
---

## Your music. Your progress.

> **Latest official release: Gould 0.19.0.** Version 0.20.0 is under development and has not been officially released. The 0.20.0 development work separates current practice progress from long-term history, clears floating navigation from every long list, moves dense Activity explanations into info popups, unifies customization in a six-section collage editor, resolves exact work identity and movement-linked history, shows credible artwork for all 324 curated works, removes the square Catalogue filter frame, and writes additive backup format 11 while keeping formats 1–10 readable. See the [0.20.0 development notes](docs/releases/GOULD-0.20.md) for behavior and verification details.

Each eligible perfect week can earn its own claimable cosmetic. Beta Week can earn that weekly reward but does not count toward official Streak or Freeze progress; four consecutive perfect official Streak weeks award one additional Freeze.

Gould brings the practical parts of piano practice together without turning your journal into another social network.

| 🎼 **Repertoire & history** | ⏱️ **Practice Studio** | 🎙️ **Local recordings** |
| :--- | :--- | :--- |
| Organize works and pieces, add an entire Work from the catalogue, and revisit sessions, movement progress and practice history. The bundled Gould Catalogue 2.0 v3 package includes curated Bach and Chopin profiles. | Track manual sessions, use experimental Smart Practice, add notes, switch pieces, queue individual movements and use the metronome. | Record deliberately from **Record → Stop**, then replay, export or recover saved takes. |

| 📊 **Progress & achievements** | 📱 **Home-screen widgets** | 💾 **Backups & control** |
| :--- | :--- | :--- |
| Follow weekly activity, statistics, streaks, weekly rewards and earned badges. | Quick Practice and Weekly Activity bring your journal to the launcher without automatically starting the microphone or timer. | Export and restore portable journal backups, with a separate option for audio files. |

## A look inside

<table>
  <tr>
    <th align="center">Home (opt-in floating navigation)</th>
    <th align="center">Profile</th>
    <th align="center">Settings</th>
  </tr>
  <tr>
    <td align="center"><img src="docs/redesign/screenshots/32-floating-labels-hidden-fixed.png" width="250" alt="Gould Home with floating navigation and labels hidden"></td>
    <td align="center"><img src="docs/redesign/screenshots/09-profile.png" width="250" alt="Gould 0.19 Profile (preserved capture)"></td>
    <td align="center"><img src="docs/redesign/screenshots/10-settings-redesigned.png" width="250" alt="Gould 0.19 Settings hub (preserved capture)"></td>
  </tr>
</table>

<sub>These are preserved Gould 0.19 development captures with test data. No 0.20 screenshots were captured, so the 0.20 visual changes are not shown here and were not visually verified. See the [0.19 capture evidence](docs/redesign/CAPTURE-EVIDENCE.md) and [verification status](docs/wiki/Verification.md) for provenance and limitations.</sub>

## Get Gould

**Latest official release: [Gould 0.19.0](https://github.com/stokonn/Gould/releases/tag/v0.19.0)**. Version 0.20.0 is under development and has not been officially released; the [0.20.0 tag](https://github.com/stokonn/Gould/tree/v0.20.0) and local development APK are preserved. [Gould 0.18.0](https://github.com/stokonn/Gould/releases/tag/v0.18.0), [Gould 0.15.0](https://github.com/stokonn/Gould/releases/tag/v0.15.0), [Gould 0.14.0](https://github.com/stokonn/Gould/releases/tag/v0.14.0) and [Gould 0.13 — Project Renaissance](https://github.com/stokonn/Gould/releases/tag/v0.13) remain available as earlier releases.

- **Android:** 11 or newer (API 30+).
- **Languages:** English and Czech, with light and dark appearance.
- **Install:** download the signed [Gould-0.19.0-release.apk](https://github.com/stokonn/Gould/releases/download/v0.19.0/Gould-0.19.0-release.apk) from GitHub Releases. This is the latest official release.
- **Sideload safely:** read [Is it safe to sideload Gould?](docs/SAFE-SIDELOADING.md) for source, hash, compatibility and update checks.
- **Already using Goldberg/Gould?** Export a backup before updating, then install over your existing compatible application. **Do not uninstall** just to bypass a signing or version mismatch.
- **Release integrity:** SHA-256 `7d9a329e97250329da9d6654b1dcf638b4f78ffd03df0088af8199c475c38420` (20,156,391 bytes).

Gould 0.19.0 supports Android 11 (API 30) and newer, and compiles/targets API 37. Android 8–10 remain supported only by earlier releases.

[All releases](https://github.com/stokonn/Gould/releases) · [Getting started](docs/wiki/Getting-Started.md) · [FAQ & troubleshooting](docs/wiki/FAQ-and-Troubleshooting.md)

## Privacy by design

Your practice journal, repertoire, saved recordings, profile and backups are local to your device unless you deliberately export them. Optional online catalogue-provider searches require separate consent; Google sign-in through Android Credential Manager does **not** synchronize your practice data. Microphone recording starts only when you explicitly request it.

Gould operates no product community backend, BFF or custom cloud service: the composer catalogue is bundled locally, music discovery talks to third-party providers such as MusicBrainz directly from your device, and Google profile name/avatar updates stay on the device. Community submissions, backend OAuth and practice-data uploads therefore do not exist; this does not affect local practice. [Local-first architecture and backend retirement](docs/architecture/BACKEND-RETIRED-2026-11-25.md). Smart Practice sound detection is experimental, not a perfect measure of piano activity.

[Privacy information](docs/PRIVACY.md) · [Settings & data controls](docs/wiki/Settings-and-Customization.md)

## Built for pianists, built with Kotlin

Gould is a native Android app using **Kotlin**, **Jetpack Compose**, **Material 3** and **Room**. Its roots are in **Opus → Goldberg → Gould**; earlier names remain in some technical paths to preserve app and database compatibility.

For developers:

- Start with [AGENTS.md](AGENTS.md) for repository and release-safety rules, and the [Developer Guide](docs/wiki/Developer-Guide.md) for architecture.
- Use **JDK 17 or newer** (a local JDK 25 runtime is supported), the **Android SDK 37 platform** and the committed Gradle wrapper.
- The current source uses the bundled Gould Catalogue 2.0 v3 package (100 composers, 324 curated works, 602 movements, 6 collections and 2,024 aliases) to render curated Bach and Chopin profiles through the same Work and Movement screens. Room (`opus.db`, schema 16) remains the Android personal database, alongside the JVM-targeted Kotlin Multiplatform domain module. Only Bach and Chopin currently have bundled works, biographies and collections; every other composer profile shows factual birth, death and period data plus honest empty states. Every curated work has hash-verified artwork or a credited composer-portrait fallback (22 work-specific + 302 fallback = 324/324; see [the dated coverage report](docs/catalogue/GOULD-020-ARTWORK-COVERAGE.md)). These 0.20.0 features are in the unreleased development source, not in the 0.19.0 official release. See [the 0.20.0 development notes](docs/releases/GOULD-0.20.md), [the Catalogue 2.0 implementation report](docs/architecture/catalogue-2.0-phase-2-implementation-report.md) and [catalogue provenance](docs/catalogue/).
- Gould **0.13 Project Renaissance** remains available as an earlier [pre-release](https://github.com/stokonn/Gould/releases/tag/v0.13). See its [release notes](docs/releases/GOULD-0.13.md).
- Verify changes with `scripts/verify-fast.sh`, `scripts/verify-integration.sh` or `scripts/verify-release.sh`; the decision matrix is [docs/VERIFICATION-MATRIX.md](docs/VERIFICATION-MATRIX.md) and evidence is recorded in `docs/verification/verification-audit.jsonl`.
- Source compilation and CI are not substitutes for on-device, upgrade or release-signing acceptance. Published releases undergo separate checks.

[Changelog](CHANGELOG.md) · [Third-party licences and credits](docs/LICENSES.md) · [Signing guidance](docs/SIGNING.md) · [Wiki](https://github.com/stokonn/Gould/wiki)

## License

Project-owned application source is available under [GPL-3.0-or-later](LICENSE). Project-owned documentation and original prose are available under [CC-BY-SA-4.0](LICENSE-DOCS). These licenses do not replace the separate terms for third-party code, fonts, artwork, quotations, or data; see [third-party licenses and provenance](docs/LICENSES.md). The bundled MusicBrainz catalogue is a separate CC0-derived data set.

## Enjoy using Gould?

If Gould helps your practice or you find the code useful, consider **[starring the repository ⭐](https://github.com/stokonn/Gould/stargazers)**. It makes the project easier for other musicians and Android developers to discover. Feedback and reproducible bug reports are welcome in [Issues](https://github.com/stokonn/Gould/issues).

---

<div align="center">

<sub>created by stokonn with love &lt;3</sub>

</div>
