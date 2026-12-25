# Gould 0.20.0 — implementation checklist

Date: 2026-12-24 · Version 0.20.0 · versionCode 20

Status: unreleased development version. Gould 0.19.0 is the latest official release.

## Completed

- [x] Shared info popup, card button and floating-navigation clearance components.
- [x] Activity: remove subtitle; goal, Additional Quest, freeze and heatmap info popups; reward row; Legend; freeze balance; streaks only.
- [x] Library: card-token search and category controls; compact icon-only Catalogue filter; retained filter state.
- [x] Settings: correct icons; even grouped-card spacing; Google panel; card-style About actions; Support on Ko-fi; bottom clearance.
- [x] Floating-navigation clearance on Library, Achievements, Badge detail, Cosmetics, Settings and Appearance only.
- [x] Statistics: Home current progress (Today + This week default), Profile long-term figures, real seven-day chart, Activity continuity.
- [x] Unified session + manual-entry calculations for Home and Profile chart.
- [x] Cosmetics: avatar emblem over photo; visible frame ring; full profile-card background; real previews; category labels; remove action; Graph chart accent.
- [x] Composer profiles: factual birth/death/period fallback; honest no-biography and no-works states; hide empty collection sections.
- [x] EN/CZ resources, plurals and placeholders.
- [x] Unit tests updated/added; instrumentation tests updated and compiled.
- [x] Version 0.20.0 / 20; development notes, README, Wiki and handoff updated with the release-status correction that keeps 0.20.0 unreleased.

## Verification

- FAST: initial new-test assertion failed; focused `RedesignTest` passed after correction.
- INTEGRATION: PASS in 144 s.
- RELEASE host gate: PASS in 149 s.
- JVM: 507 app tests / 68 classes; 63 activity-domain tests / 4 classes; 0 failures.
- Lint: 0 errors, 191 warnings.
- Signed APK: `Gould-0.20.0-release.apk`, 20,203,099 bytes,
  SHA-256 `e0e6875b6eaf949c04bfc2eaf900636a428ffaf4e0e1bd6f208ebed99adcde24`.
- Trusted V2 certificate SHA-256:
  `53eface4978f03dd7f0d7f1eb97ab94eed97055fe04a2a0fab9a7f280141d59e`.

## Not executed

- APK install/launch: the `gould020-verify` AVD exited during guest boot.
- Android instrumentation runtime.
- Visual and accessibility review; no 0.20 screenshots captured.
- iOS build/tests; no macOS/Xcode toolchain.
- Owner physical-device acceptance.

created by stokonn with love <3
