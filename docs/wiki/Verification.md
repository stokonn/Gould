# Verification status — Gould

## Gould 0.18.0 — development verification (not published)

Gould 0.18.0 / versionCode 18 for `com.opus.piano` is complete on `main` at `e95050e`,
but **no tag and no GitHub Release exist**, so there is no published 0.18.0 APK to
verify. The following is source-bound development evidence from 2026-12-08.

- FAST (`scripts/verify-fast.sh`, 20 s) and INTEGRATION (`scripts/verify-integration.sh`,
  120 s) tiers passed; app JVM **414 tests, 0 failures** and activity-domain
  **63 tests, 0 failures**; `lintDebug` **0 errors, 65 warnings**; `assembleDebug` and
  `assembleDebugAndroidTest` built successfully. Localization (1,140 resources), UI-literal,
  migration, backup-fixture, history-paging and curated-catalogue checks passed.
- Instrumentation **was executed** on a disposable API 36 emulator (`gould018-verify`,
  `ro.kernel.qemu=1`), never on the owner's device: affected classes
  `ActivityRepositoryTest`, `ActivityGoalEditorUiTest` and `AppLanguageTest` ran
  **21 tests, 0 failures**. The full connected suite reported 321 passes,
  38 failures and 13 skips; the same failures reproduce on a pristine `HEAD` worktree
  (320/39/13) and are pre-existing catalogue and Studio backup fixtures, so this change
  introduces none of them and fixes one.
- The weekly reward flow was verified end-to-end through the real UI: locked preview naming
  the cosmetic → immediate unlock at 3/3 in the open week → claim → persisted after a
  force-stop and relaunch → no second claim. See
  [Visual QA and reward verification](../planning/gould-0.18/VISUAL-QA.md).
- The signed release build `build/release-artifacts/Gould-0.18.0-release.apk` is
  50,829,286 bytes, SHA-256
  `eb8678e9cf99373d51d0ea2e19777f55612126192a8de7cd44da2f7b2c884a05`, not debuggable, and
  carries the trusted certificate `53eface4…d59e`. It installs, launches and preserves
  data on an in-place `-r` update.
- **Not executed:** owner physical-device acceptance (the agent must not access the phone),
  the iOS build (no macOS host) and a minutes-gated goal driven through the UI (new minutes
  goals take effect the following Monday; covered by domain and repository tests instead).

Screenshots are inspected emulator captures with synthetic data; see the
[capture evidence](images/gould-0.18/CAPTURE-EVIDENCE.md). They are not physical-device
or owner-acceptance evidence.

created by stokonn with love <3

## Gould 0.15.0 — pre-release verification

[Gould 0.15.0](https://github.com/stokonn/Gould/releases/tag/v0.15.0) is a
signed, non-debuggable pre-release for `com.opus.piano` (versionCode 17,
version name `0.15.0-dev`). The published artifact is the exact APK the owner
tested on a Samsung Galaxy A55: 97,931,121 bytes, SHA-256
`f3df006e36aa55fb940b5a938cc36737156c3ff77a5c960a9c5da10b53ade8ea`,
signed with the trusted certificate SHA-256
`53eface4978f03dd7f0d7f1eb97ab94eed97055fe04a2a0fab9a7f280141d59e`.

The RELEASE-tier host gate `scripts/verify-release.sh` passed on 2026-11-16
(76 s): the exact mandatory policy command (clean build, no daemon, single
worker) plus all seven mandatory policy checks. The app JVM suite passed
**338 tests, 0 failures, 0 errors, 0 skipped** (the test task restored
identical inputs from the Gradle build cache after `clean`), `lintDebug`
executed and passed, and the Android-test APK compiled. Fast policy checks
also passed in the same session (agent policy, localization, migrations,
backup fixtures, history/paging, UI literals, curated catalogue, admin
retirement, publication workflows, MusicBrainz catalogue, fixture and
publication/upgrade/backup unit suites, curated-APK payload check, schema
immutability, `git diff --check`). The 13-test activity-domain JVM suite and
additional lint/Release-assembly evidence come from the earlier
final-verification run recorded in
[the detailed release record](../releases/GOULD-0.15.md) and
`docs/planning/gould-0.15/RELEASE-VERIFICATION.md`.

Android instrumentation was compiled but **not executed**; this is not
reported as an instrumentation pass. The agent did not access the owner's
device.

The Google dependency licensing audit verdict remains **LEGAL REVIEW
REQUIRED** and the questions are **unresolved**; the owner explicitly
authorized publishing this prerelease despite them. See
[the licensing audit](../planning/gould-0.15/GOOGLE-DEPENDENCY-LICENSING-AUDIT.md)
and [Licenses](../LICENSES.md).

created by stokonn with love <3

# Gould 0.14.0 — pre-release verification

[Gould 0.14.0](https://github.com/stokonn/Gould/releases/tag/v0.14.0) is a
signed, non-debuggable pre-release for `com.opus.piano` (versionCode 16). The
published APK and trusted signing certificate were verified against the
release source. Signed in-place upgrade verification and visual emulator
review remain unexecuted; see [the detailed release record](../releases/GOULD-0.14.md).

# Goldberg 0.11 — verified Stable release

[Goldberg 0.11 Stable](https://github.com/stokonn/Gould/releases/tag/v0.11) is a signed, non-debuggable com.opus.piano APK,version0.11/code13. The annotatedv0.11tag points to ab7d66d; its195application/build inputs match the accepted a7bb2aa source. Main history is preserved.

APK SHA256: `290a15e7b15da701b8f0a40e98bf8b7c1f7cc00ce487504dcb6d4ab2e11b40d6`. Trusted signer: `53eface4978f03dd7f0d7f1eb97ab94eed97055fe04a2a0fab9a7f280141d59e`. GitHub asset digest and re-downloaded APK bytes match. Signed release lint/package/version/ZIP/notice/resource checks pass.

348JVM passed;quality40491886948 passed. Initial full API36 run217cases had204passes,2subsequently corrected failures and11documented external/probe skips. Focused40491890436 then passed all6affected cases;200unaffected native passes are reused. This is not a claim of a new217case run. Seeded0.10.1schema8→10 offline/network/restart acceptance preserves every original row/preference and37sessions,with integrity/FK pass. CI uses disposable debug rebuilds;release certificate compatibility is checked independently.

Nine actual final frames were inspected across both themes,EN/CZ,standard/small and1x/2x. Three sharedLibraryframes are component renders. Small2x primary action requires scrolling;latercreditsframes show it fully. Navigation labels retain existing wrapping. No physical-phone or newAPI26 execution is claimed.

[Detailed evidence and limitations](https://github.com/stokonn/Gould/blob/main/docs/releases/GOLDBERG-0.11.md). At that time the now-retired public catalogue API passed its 10/10 security checks once and its projection remained empty. That service and the backend OAuth/community-write path have since been retired (2026-11-25); no first-party backend exists. Private-data uploads were and remain disabled.

created by stokonn with love <3

<details><summary>Preserved earlier verification history</summary>

# Current verification

See [Goldberg 0.10.1 verification](Verification-0.10.1) for the current release. Prior results below remain historical evidence.

# Verification — Goldberg 0.9.2

Application acceptance review passes. The normal [Goldberg 0.9.2 release](https://github.com/stokonn/Gould/releases/tag/v0.9.2) uses the verified compatible APK. A build alone was not used as release acceptance.

## Owner-reported manual Google results

On 2026-10-17, the owner personally tested the latest installed build on a Samsung Galaxy A55 and individually confirmed these scenarios. **Codex did not perform the physical-device tests. No exact installed APK digest or device logs were supplied.** Do not infer unrelated authentication, networking, migration or UI results.

| Scenario | Result | Reported observation |
| --- | --- | --- |
| Google display-name import | PASS — owner-reported manual verification | Account name retrieved and displayed |
| Google profile-picture import | PASS — owner-reported manual verification | Imported after required media consent |
| Manual nickname preservation | PASS — owner-reported manual verification | Customized nickname not overwritten |
| Authentication persistence | PASS — owner-reported manual verification | Signed-in state retained after full close/reopen |
| Sign-out and local data preservation | PASS — owner-reported manual verification | Sign-out worked; existing local data remained intact |
| Google account switching | PASS — owner-reported manual verification | Another account selected without losing existing local data |

The owner previously reported successful real sign-in and an in-place installation. These statements are not automated tests and are not emulator results.

## Automated and emulator evidence

- 70 JVM tests and 31 actually executed Android instrumentation tests passed on the unchanged final application source.
- Host migrations (schemas 1–6 into 7), historical backup formats, history paging, 755 CZ/EN resources and canonical agent-policy/Wiki checks pass.
- Lint: zero errors, 57 reviewed warnings; warnings are not claimed resolved.
- Seeded 0.9.1-to-0.9.2 emulator upgrade retained the tested 37 sessions, two pieces, draft, timing/parts/intervals, profile and existing badge date.
- Actual rendered screens were inspected in light/dark, CZ/EN and representative 360dp/130% font layouts. Keyboard focus in Practice/review/history/recording editors passes without duplicate inset space.
- Cache/consent/failed-download/quote-offline fixtures pass. Live Wi-Fi, offline cached content, cellular denial without consent and cellular completion after consent were separately checked.
- Final offline Google provider shows its network error; Back returns with localized cancellation and unchanged local test data. Offline catalogue fallback and online retry pass.

The new avatar regression initially exposed division by zero, then passed after sample-size initialization. Actual small/large Android bitmap decoding is separate from the owner's authenticated picture-import result. Home correctly shows recorded Free Practice when no recent repertoire piece exists.

Screenshots are actual emulator captures with controlled test data. Original design mockups were unavailable; inspection used the written approved specification. The full screen/theme/font/hardware cross-product, audible keyboard playback and physical-device Smart Practice screen-off/battery behavior are not certified. Claude/Gemini/Cursor/Copilot runtime loading was not tested; instruction syntax/references were checked. The permanent Project remains private to authorized accounts; Board layout/Status grouping are verified.

## Artifact

Package com.opus.piano; version 0.9.2; code 9. Archive, supplied icon resources and actual signing compatibility against the trusted published 0.9.1 APK pass. The existing compatible Android Debug certificate is retained, not a new production signing identity.

APK SHA-256: `7470fe7b477678946040df452813fc47708489883543bb3ea57bb2148bab4e7f`.

Signing SHA-256: `53eface4978f03dd7f0d7f1eb97ab94eed97055fe04a2a0fab9a7f280141d59e`.

[Home](Home) · [Developer Guide](Developer-Guide) · [Settings](Settings-and-Customization)

## Goldberg 0.10

See [Goldberg 0.10 Verification](Verification-0.10) for the release build, automated checks, screenshots and owner-reported Google results. The 0.9.2 verification above remains historical and release-specific.

</details>
