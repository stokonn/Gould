# Gould 0.19.0 — Card Styles Final Visual Verification

**Date:** 2026-12-16
**Worktree:** `/home/stokonn/Projects/Gould-appearance-layout`
**Branch:** `feature/appearance-layout-system`
**HEAD:** `f192042c8c50cd59a67ae5585662366c99050fb8`
**Verification device:** disposable API 36 AVD `gould018-verify` (`ro.kernel.qemu=1`, `-gpu swangle`), never a physical device.

## 1. Visual verification

### Combinations tested

All 24 combinations were rendered and captured:

- **Themes:** Nocturne Ivory, Forest Practice, Midnight Conservatoire, Burgundy Salon
- **Modes:** Light, Dark
- **Card styles:** Elevated (`Soft`), Flat (`Open`), Outlined (`Outline`)

For each combination, six screens were captured:

1. Home
2. Profile
3. Library
4. Catalogue
5. Activity
6. Appearance → Card style

**Screenshots:** `docs/design/card-style-final-verification/screenshots/`
**Count:** 144 PNGs (24 combinations × 6 screens), 1080 × 2400 each.
**Naming:** `<screen>-<theme>-<style>-<mode>.png`
Example: `home-nocturne-ivory-elevated-light.png`, `appearance-card-style-burgundy-salon-outlined-dark.png`.

All 144 screenshots were inspected through full-resolution samples and 12 comparison sheets covering every theme, mode, style and screen.

### Findings

- **Styles are visibly distinct in every theme and mode.**
  - **Elevated:** visible soft shadow, 1 dp divider hairline, and a tonal lift in dark mode.
  - **Flat:** no border and no shadow; cards remain calm filled panels separated by spacing and tonal fill.
  - **Outlined:** clear but restrained 1.5 dp outline frame with minimal background fill and no shadow.
- **Hero and Subtle cards follow the selected style** while preserving the hero's 20 dp radius, accent/staff identity and the subtle card's quieter container role.
- **NatureQuoteCard artwork remains visible** in all three styles and both modes; only the existing system high-contrast path may omit it.
- **Flat does not alter global surfaces, dialogs, navigation, controls or unrelated shapes.** Bottom navigation, dropdowns, buttons, chips, search fields, tabs and dialogs retain their stable shapes and theme surfaces. `ThemeSurfaceRolesTest` also verifies card style never rewrites the global color scheme.
- **Theme and card style remain independent.** Each theme's palette is preserved across all three card styles, and each card style is recognizable in all four themes.
- **Text contrast, hierarchy, spacing, corners and alignment remain consistent.** No clipping, overflow, missing content or theme-specific layout regressions were found.
- **Appearance preview matches the selected theme and card style.** The dropdown label and live preview reflect Elevated, Flat or Outlined correctly in both modes.

### Defect found and fixed

- **Flat preview blended into the Flat parent panel.** In the initial capture, the Appearance preview card used the same `cardSurface` fill as the Flat outer panel and had no border/shadow, so the sample card visually disappeared into its parent.
- **Fix:** `CustomizePanel.kt` now places the preview sample on the theme's page background (`colorScheme.background`) inside a rounded preview area. This makes the Flat sample visibly distinct while keeping Elevated and Outlined accurate.
- **Retest:** rebuilt the debug APK, reinstalled it on the disposable emulator, verified the corrected preview, and recaptured all 144 final screenshots from the fixed build.

## 2. Automated verification

| Check | Result | Notes |
| --- | --- | --- |
| `scripts/verify-fast.sh` | **PASS** (26 s) | `compileDebugKotlin`, full JVM suite (516 tests), and all static checks passed. |
| `scripts/verify-integration.sh` | **PASS** (109 s) | Full JVM suite, `lintDebug`, and `assembleDebugAndroidTest` passed. |
| `./gradlew :app:compileDebugAndroidTestKotlin --max-workers=1 --no-parallel` | **PASS** | Android-test Kotlin compilation succeeded. |
| Release build command | **PASS** (2 m 36 s) | Clean release build with the mandated signing init script and `-PgoldbergStable=true`. |

No tests were weakened, removed or skipped to obtain these results.

## 3. Release APK

**Output path:** `app/build/outputs/apk/release/app-release.apk`

| Property | Verified value |
| --- | --- |
| Package | `com.opus.piano` |
| Version name | `0.19.0` |
| Version code | `19` |
| Min SDK / target SDK | 30 / 37 |
| File size | **48,697,404 bytes** (48.70 MB; under 50 MB) |
| SHA-256 | `59f2c3312e8dedb0e36cad578cc7533d21b3cb601bf1652e974c543f933ec651` |
| Signature | Valid APK Signature Scheme v2 |
| Signer certificate SHA-256 | `53eface4978f03dd7f0d7f1eb97ab94eed97055fe04a2a0fab9a7f280141d59e` |
| Zipalign | `zipalign -c -v 4` passed |
| ZIP integrity | `unzip -t` passed |
| Debuggable | No `android:debuggable` attribute in the release manifest |

The APK was built from the current feature worktree after the preview fix and after all automated verification passed. The previous release APK was removed by `:app:clean` before this build.

### Release smoke test

- Installed the release APK on the disposable API 36 emulator after uninstalling the debug build.
- Cold launch succeeded (`Status: ok`, `LaunchState: COLD`); `MainActivity` became the top resumed activity.
- No `FATAL EXCEPTION` or `AndroidRuntime` crash was recorded for `com.opus.piano`.
- Dismissed the first-run tour and confirmed Home rendered normally.
- Smoke screenshots (ignored build artifacts): `app/build/release-smoke.png`, `app/build/release-smoke-home.png`.
- This was an emulator smoke test only; no physical-device test was performed.

## 4. Limitations

- Visual verification used the disposable API 36 emulator with a debug APK; no physical phone was accessed.
- No TalkBack or font-scale accessibility session was run for this verification.
- Instrumentation tests were compiled, not executed; no instrumentation execution is claimed.
- The release smoke test covered launch and Home rendering, not a full repeat of the 24-combination visual matrix.

## 5. Final Git state

- **Branch:** `feature/appearance-layout-system`
- **HEAD:** `f192042c8c50cd59a67ae5585662366c99050fb8`
- **Working tree:** existing Appearance redesign, card-style implementation, audit documents and screenshots remain preserved; this verification added `docs/design/GOULD-CARD-STYLES-FINAL-VERIFICATION.md` and `docs/design/card-style-final-verification/screenshots/` (144 PNGs). The verification scripts also appended audit lines to the then-active release audit trail (historical run; current runs append to `docs/verification/verification-audit.jsonl`).
- **No commit, push, merge, rebase, tag or publication occurred.**
- No changes were made to the application ID, version, signing identity, Room schema or backup format.
