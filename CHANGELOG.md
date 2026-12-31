# Changelog

> **Latest official release:** Gould **0.19.0**. Version **0.20.0** is under development and has not been officially released.

## Gould 0.20.0 development update — Studio action-bar clearance and Avatar symbol removal (unreleased)

- Fix Studio: reserve the shared floating-navigation clearance in the action bar so Continue/Start, Record audio and Finish/Evaluate stay accessible above the floating panel at every size, orientation and label setting. Scroll content no longer reserves the clearance a second time.
- Remove the Avatar cosmetic category and its symbols completely from the catalogue, rewards, profile rendering, Android/iOS, strings and tests. Older backups and local profiles are sanitized on restore and startup: removed ownership, grants and loadout are cleared or retired as neutral history, while unrelated cosmetics and profile data survive.
- Keep versionCode 20 / versionName `0.20.0` (or `0.20.0-dev` without `-PgoldbergStable=true`); application ID, database identity, schema 16, backup formats 1–11 and signing identity are unchanged.
- Final audit on 2026-12-31: RELEASE host gate PASS from clean commit `daffeb3`; 520 app JVM tests and 65 activity-domain tests; lint 0 errors / 208 warnings; static checks and 105 Python tests PASS. Signed local APK `Gould-0.20.0-final-audit.apk`, 20,252,127 bytes, SHA-256 `e8d890db5dc132ea68dcd372793e2f585fa94b6c3bc8b55d98290a5b6841abc4`. Not released, tagged or published.

## Gould 0.20.0 — clearer progress, visible customization and honest profiles (unreleased development version)

- Clear floating navigation from Library, Achievements, Badge detail, Cosmetics, Settings and Appearance; the last row stays above the pill, and the legacy bar adds no extra space.
- Make Library search and category controls use the active card style, and replace the Catalogue filter button with a compact icon that matches Repertoire filter and sort while retaining its menu and selection.
- Redesign Activity: remove the subtitle, move goal rules, Additional Quest, freezes and heatmap detail into info popups, name the Additional Quest reward with art/name/rarity, add a Legend and freeze balance, and keep only weekly/daily streaks there.
- Separate progress reporting: Home defaults to Today and This week in one Practice momentum card; Profile shows long-term figures and a real seven-day chart from unified session and manual-entry data; Activity owns continuity. Home and Profile totals now include manual entries consistently.
- Apply cosmetics visibly: frame rings and full profile-card backgrounds render, previews show category effects, items name their category, equipped items can be removed, and the Graph accent drives the new chart (the Avatar emblem category was removed in this 0.20.0 development source).
- Give every bundled composer a factual profile with birth, death and period fallback plus honest no-biography/no-works empty states; Bach and Chopin keep their curated content.
- Correct Settings icons to Notifications, Folder and Explore, align spacing, use card-style About actions and add Support on Ko-fi (`https://ko-fi.com/stokonn`).
- Bump versionCode 20 / versionName `0.20.0`; application ID, database identity, backup format 10 / Room schema 16 and signing identity are unchanged.
- Verified on 2026-12-24: INTEGRATION PASS (144 s) and RELEASE host gate PASS (149 s); 507 app JVM tests and 63 activity-domain tests with 0 failures; lint 0 errors (191 warnings); all shared static checks and 105 Python tests PASS. Signed APK `Gould-0.20.0-release.apk`, 20,203,099 bytes, SHA-256 `e0e6875b6eaf949c04bfc2eaf900636a428ffaf4e0e1bd6f208ebed99adcde24`, versionCode 20, not debuggable/testOnly, trusted certificate `53eface4978f03dd7f0d7f1eb97ab94eed97055fe04a2a0fab9a7f280141d59e`, V2 verified. This APK is a local development artifact, not a public release download. The 0.20.0 GitHub release entry is a draft, and the `v0.20.0` tag remains. The new disposable emulator exited during boot, so install/launch, instrumentation and visual review were not executed; owner physical-device acceptance remains pending.
- [Release notes](docs/releases/GOULD-0.20.md) · [stage checklist](docs/planning/gould-0.20/STAGE-CHECKLIST.md).

## Gould 0.19.0 — onboarding, favorite composers, floating navigation and Catalogue 2.0 (latest official release; GitHub pre-release)

- Add versioned five-step onboarding for clean installations (name, favorite composers, period, weekly goal, summary) with progressive resume; existing installations and restored backups skip it automatically.
- Unify favorite composers in one ordered list with custom `custom:<name>` entries, migration of the legacy single favorite composer, and an editor in Profile; remove the separate Repertoire favorite composer section.
- Add opt-in Floating Navigation (Beta) with a show/hide labels setting and a redesigned Settings hub; About update checking now runs from the version text and keeps the seven-tap Harpsichord easter egg and introduction replay.
- Complete the 0.19 card-style appearance system, separate Home and Profile statistics selection, add a daily streak statistic, unify Activity day-streak achievement rules and add ten audited achievements with compact expandable cards.
- Replace the old MusicBrainz schema-2 bundle with Gould Catalogue 2.0 v3 (100 composers, 324 works, 602 movements, 6 collections, 2,024 aliases), preserving legacy alias resolution and adding the same v3 package to iOS.
- Persist per-movement practice with composite session/movement links and durations (additive Room 15→16 migration), store Legacy timing quality for manual movement sessions, and strengthen backup validation and restore failure traces. Portable format 10 now round-trips favorite composers and optional navigation preferences while old backups keep safe defaults.
- Complete practice continuation and Today's Practice widget projections; widgets never start the timer or microphone.
- Targets Android 11 (minSdk 30), compile/target API 37, versionCode 19 and versionName `0.19.0`; application ID, database identity, backup compatibility and signing identity are unchanged.
- Verified on 2026-12-24: `scripts/verify-release.sh` PASS (38 s); 506 app JVM tests and 63 activity-domain tests with 0 failures; lint 0 errors (182 warnings); all shared static checks and 105 Python tests PASS. The signed release APK (`Gould-0.19.0-release.apk`, 20,156,391 bytes, SHA-256 `7d9a329e97250329da9d6654b1dcf638b4f78ffd03df0088af8199c475c38420`) is not debuggable, not testOnly, uses trusted certificate SHA-256 `53eface4978f03dd7f0d7f1eb97ab94eed97055fe04a2a0fab9a7f280141d59e` and passes APK Signature Scheme v2 verification. This is the latest official release. GitHub marks it as a **pre-release**, not Stable. The release APK was not installed by an agent because the host emulator crashed during boot; owner physical-device acceptance remains pending.
- [Release notes](docs/releases/GOULD-0.19.md) · [stage checklist](docs/planning/gould-0.19/STAGE-CHECKLIST.md) · [Catalogue 2.0 report](docs/architecture/catalogue-2.0-phase-2-implementation-report.md) · [redesign captures](docs/redesign/CAPTURE-EVIDENCE.md).

## Gould 0.18.0 — Bach catalogue, Work-based Repertoire and UX redesign (pre-release)

- Add the reviewed 200-work Bach keyboard catalogue with 400 movements, both Anna Magdalena Notebook collections, licensed manuscript artwork and movement-level practice; Johann Sebastian Bach's Catalogue profile now shows this curated catalogue.
- Remove 894 superseded bundled Bach duplicates through the audited, artwork-safe rebuild, retaining 5 artwork-source records and 49 Notebook/appendix works and leaving every other composer untouched.
- Make each canonical Bach Work the Repertoire unit: add a whole work once, see its artwork, composer, BWV and movement-derived state in the Library, and open the same Work detail as the composer profile with the same movement grid, states and popup. Existing pieces, sessions, favourites, journal, badges and backups remain intact through additive Room 14→15 tables and backup format 10.
- Redesign the five everyday screens: a Continue-practicing hero on Home, a single-sentence goal rule and named reward states on Activity, composition artwork and stage progress in Library, consistent tool labels in Studio and a badge showcase above the statistics on Profile.
- Fix five defects found in visual QA: reward preview/grant mismatch, missing Home hero artwork, an unlabelled weekly streak, Studio label casing and a wrapped claim-dialog button.
- Targets Android 11 (minSdk 30), versionCode 18 and versionName `0.18.0`; application ID, database identity, backup compatibility and signing identity are unchanged.
- Verified on 2026-12-10: RELEASE host gate passed (161 s at merged commit `4be2d8d`); FAST and INTEGRATION passed; 448 JVM tests and 63 activity-domain tests with 0 failures; lint 0 errors; 12/12 Bach movement/Repertoire instrumentation tests passed on a disposable API 36 emulator; visual QA covered Gold, Olive, Rose and Slate in light and dark. The signed release APK (`Gould-0.18.0-release.apk`, SHA-256 `70e77ef8234146712168cd7210c933fb9f71281487e38a2b8e0a9688a524d8a6`, 54,023,327 bytes) is not debuggable, not testOnly and uses the trusted certificate `53eface4978f03dd7f0d7f1eb97ab94eed97055fe04a2a0fab9a7f280141d59e`. Published as a GitHub **pre-release**, not Stable; owner physical-device acceptance remains unexecuted.
- [Release notes](docs/releases/GOULD-0.18.md) · Repertoire work integration (archived; historical reference removed) · Bach catalogue audit (archived; historical reference removed) · visual QA (archived; historical reference removed).

## Gould 0.15.0 — pre-release

- Bundle a curated offline catalogue from the verified MusicBrainz Core snapshot `20261114-002230`: 100 composers, 105,032 works and 105,421 composer relationships (MusicBrainz Core data is CC0), with provenance and licence boundaries documented in the repository.
- Add opt-in online catalogue search through the public MusicBrainz service with the existing debounce, cancellation, rate-limit and cache behaviour; local results always appear first and offline use is unaffected.
- Keep private Repertoire separate from public Catalogue records: browsing, adding or removing repertoire entries never deletes catalogue data.
- Redesign the Library with full-width equal Repertoire/Catalogue tabs and give Artist pages scoped search, deterministic sorting and work-type/period filters.
- Add guided onboarding and safer export/recovery for unfinished community drafts; a successful Activity week now consistently requires both configured weekly goals.
- Targets Android 11 (minSdk 30), compile/target API 37, versionCode 17 and versionName `0.15.0-dev` (the owner-tested build's metadata).
- The signed, non-debuggable APK is distributed as a GitHub pre-release, not Stable. The published artifact is the exact APK the owner tested on a Samsung Galaxy A55; Android instrumentation was compiled but not executed. The Google dependency licensing question remains unresolved and is transparently recorded — see the licensing audit (archived; historical reference removed) and the owner's release authorization in [docs/LICENSES.md](docs/LICENSES.md).
- [Release notes and verification](docs/releases/GOULD-0.15.md) · [GitHub pre-release](https://github.com/stokonn/Gould/releases/tag/v0.15.0).

## Gould 0.14.0 — pre-release

- Add a deterministic Kotlin Multiplatform domain module with `commonMain` rules for Monday-first weeks, historical goals, Beta Week, daily Training/Day Off/Miss classification and weekly streak/Freeze projections. It has a JVM target; Android remains the only application platform in this update.
- Add a Room 11→12 additive Activity schema and backup format 7 while retaining legacy backup readers and existing journal records.
- Add Activity navigation, annual heatmap, week overview, statistics details and retrospective manual Activity records distinct from microphone evidence.
- Add a data-driven cosmetic collection, equipped appearance items and idempotent weekly rewards; temporarily hide Discover and the visible administration entry while preserving their implementation.
- Targets Android 11 (minSdk 30), compile/target API 37, versionCode 16 and versionName `0.14.0`.
- Each eligible perfect week earns an independent cosmetic. Four consecutive perfect official Streak weeks grant one additional Freeze; Beta Week may earn its weekly cosmetic but does not advance official Streak or Freeze progress.
- The signed, non-debuggable APK is distributed as a GitHub pre-release, not Stable. Signed in-place upgrade verification and visual emulator review remain unexecuted.
- [Release notes and verification](docs/releases/GOULD-0.14.md) · [GitHub pre-release](https://github.com/stokonn/Gould/releases/tag/v0.14.0).

## Gould 0.13 — Project Renaissance (pre-release)

- Reduce APK size to approximately 6.3 MB.
- Optimize recording metadata loads and database queries.
- Improve Studio recording-list refresh and recovery reliability.
- Preserve compatibility with 0.12 application identity, database and signing certificate.
- This is a **pre-release**, not Stable.
- [Release notes and verification](docs/releases/GOULD-0.13.md).

## Gould 0.12 Stable — The Practice Studio Update

- Add the Studio record/stop flow with Previous takes, playback, export and
  restart-safe recovery; the metronome now plays through media volume with
  proper focus, and the multi-piece queue gains safe Undo and notes.
- Add four launcher widgets (Quick Practice, Weekly Activity, Monday–Sunday and
  adaptive) with offline snapshots, honest stale/unavailable states and bounded
  refresh; widget taps never start practice or recording on their own.
- Preserve all personal data through additive schema 10→11 and backup format 6
  (JSON plus journal/audio ZIP); 17 original badges, dates, profile, repertoire
  and drafts retained, joined by five new awards and Founding Pianist.
- Ship the faithful adaptive/monochrome/legacy launcher icon, bundled Tux font
  rendering, Library Previous alignment, Profile 2×2 statistics and EN/CZ
  localization.
- Trusted published 0.11→0.12 in-place upgrade, security/privacy/licensing,
  performance and release-artifact gates pass; required CI green.
- [Release notes and verification](docs/releases/GOULD-0.12.md).

## 0.11 — The Music Database Update

- Integrate the verified catalogue, encyclopedia, offline/cache and Android work.
- Share canonical catalogue data/details across Discover and Library; retain all
  personal data, legacy caches/metadata, provider IDs and backup compatibility.
- Activate the then-existing read-only public catalogue API; keep its empty
  projection, disabled backend OAuth/community writes and local practice
  boundary explicit. (That catalogue API and the whole community/backend
  architecture were retired on 2026-11-25; the catalogue is now bundled
  locally and online search goes directly to third-party providers.)
- Correct unknown-rights preservation and immutable-evidence verification; pass
  focused native, seeded upgrade, quality and trusted signed release gates.
- [Release notes and verification](docs/releases/GOLDBERG-0.11.md).

## 0.11-rc.1 — release candidate

Music database/offline/encyclopedia andaccepted Android Admin work integrated.
Canonical community service tested locally;production community networking and
real-user collection remain disabled. See docs/releases/GOLDBERG-0.11-rc.1.md.

# Goldberg 0.10.1 — Final Redesign Polish

- Refine Home, unified Library, saved-session completion, Profile, About, Tux and live appearance previews.
- Preserve package/signing identity, schema 8, backup format 4 and measured session accounting.
- Correct optional-Google privacy notices and record licensing/privacy applicability findings.
- Prepare the planning-only 0.11 Database Update proposal.
- Release notes (archived; historical reference removed) · verification (archived; historical reference removed).

# Goldberg 0.10 — The Definitive UI/UX Redesign

- Refine Home, Repertoire, Practice, Profile and Settings while retaining four-tab navigation and appearance customization.
- Add locally pinned composer favorites, local Favorite Artist autocomplete and safe editing of completed-session piece lists without inventing credited time.
- Additive schema 8 and backup format 4 retain import compatibility with formats 1–3.
- 72 JVM tests and 36 executed emulator instrumentation tests pass; migration, backup, history and localization checks pass. Lint has zero errors and 78 warnings.
- Google sign-in, name/avatar import with consent, manual override preservation, restart, sign-out/account switching and local-data preservation passed owner-reported manual verification on a Samsung Galaxy A55. Codex did not test on a physical phone. The owner waived screenshot review; small visual differences are tracked for possible 0.10.1 refinement.
- Full notes and limitations: release notes (archived; historical reference removed) and verification (archived; historical reference removed).

# 0.9.2 — Final Redesign

- Editorial theme tokens and shared controls; compact Home, Repertoire, Profile and Settings.
- Real daily activity overview, ten sourced offline quotations and bounded daily source/cache access.
- One Practice start destination; explicit archival of unchanged failed-recovery data.
- Profile favorites/biography, reusable licensed composer portraits and metered-media consent.
- Optional Credential Manager Google identity with manual nickname/avatar preservation; sign-in, display-name/avatar import, nickname preservation, restart, switching and sign-out passed owner-reported manual verification on a Galaxy A55.
- Fix Google-avatar sampling initialization; add an Android regression for small and bounded large image decoding.
- Connected harpsichord keyboard and offline logo-long-press terminal easter egg.
- Correct keyboard-inset ownership across Practice and nested editors; show recorded Free Practice on Home instead of a first-session empty message.
- Fix Czech composer collection/sort identifiers and translate standard catalogue metadata without rewriting stored user content.
- Explicit schema 6→7 migration, backup format 3 with older format readers, new regression checks.
- Permanent agent policy, GitHub tracking and English Wiki.

Verified with 70 JVM tests, 31 executed emulator tests and host data/localization/APK checks. Lint: zero errors/57 warnings. Owner-reported Google results are distinct from automated evidence. See docs/RELEASE-0.9.2.md and docs/VERIFICATION-0.9.2.md for upgrade instructions, evidence and limitations.

# 0.9.1 Beta — The Quality Update

- Durable practice startup, retryable failed recovery with unchanged-data export and separate fresh-session confirmation, bounded note checkpoints and explicit unsaved-state retry.
- Compact shared typography and piece rows, collapsed Practice editing, dedicated Profile history, incremental database history with piece/catalogue attribution and Back navigation.
- Czech/English display, accessibility-label and count fixes; theme-aware study controls; supplied Classic Piano adaptive, monochrome and splash artwork.
- Schema 6 and compatible package/signing identity retained. Physical-device verification is waived for this Beta and remains unexecuted; see docs/RELEASE-0.9.1.md and docs/VERIFICATION-0.9.1.md.

# 0.9.0 Beta — The Redesign Update

- Unify Ivory/Nocturne colors, editorial typography, curated accents and global card styling.
- Focus bottom navigation on Home, Repertoire, Practice and Profile; retain the complete badge collection inside Profile.
- Add Balanced Home with hybrid free/piece practice start, two chosen credited-time metrics and distinct recently practiced pieces.
- Improve repertoire search, persistent sorting/density, contextual add and compact piece details with attributed practice history.
- Prioritize the timer, real Smart Practice states and anchored controls while retaining the existing background service and timing semantics.
- Reorganize Settings into focused subpages; persist visual section order/visibility and provide a confirmed appearance-only reset.
- Localize application UI, notifications and achievements into Czech and English with per-app language support and plural resources.
- Introduce the original adaptive Classic Minimal Piano icon, night artwork and monochrome themed icon.
- Retain application ID, compatible signing identity, Room schema 6, migration graph and supported format-1/format-2 backups.
- Verify 52 JVM tests, clean APK/test compilation, lint (zero errors), host migration/legacy fixture/localization checks and the actual published 0.8 signing certificate. On-device checks remain unverified and disclosed for this beta.
- Details: release notes (archived; historical reference removed), verification (archived; historical reference removed).

# 0.8.0 Beta — Smart Practice

- Add one authoritative practice coordinator, durable drafts, measured timing intervals and idempotent completion.
- Add optional experimental local microphone activity detection with a microphone foreground service, locked-screen/background operation, sensitivity, Smart Pause and notification Pause/Stop.
- Add Practice Review, elapsed/credited/detected time separation, session reflection and editable per-piece/session notes.
- Add opt-in inexact reminders, separate spreadsheet-safe UTF-8 CSV reports, integrated content headers and skippable first-run onboarding that excludes upgrades.
- Add Bach’s Secret with synthesized plucks and an insert-once Curious Pianist badge.
- Add explicit schema 5 → 6 migration and format-2 backups with format-1/schema-4/5 conversion; preserve historical IDs, notes, dates, preferences and totals.
- Add in-app privacy/license notices, runtime dependency audit and targeted regression tests.
- Beta publication explicitly authorized with physical-device testing, screen-off microphone behavior, Android instrumentation execution, real installation upgrades, accessibility and battery behavior unverified. Automated results are preserved in docs/VERIFICATION-0.8.md.

# 0.7.0 — Smart Cache & Classical Editorial (unpublished candidate)

- Add bounded disposable response/portrait caches, usage display and safe Clear Cache.
- Share transactional background journal summaries across screens; retain offline catalogue rows and retry visible failed pages after connectivity returns.
- Introduce Classical Editorial typography, bundled Cormorant Garamond/Inter and a persistent System Font option.
- Add a personal Home overview, compact repertoire, timer-first Practice, contextual navigation, numbered badge widgets and configurable profile statistics.
- Add schema 4 → 5 preference migration and compatible schema-4 backup conversion; preserve historical records, badge dates and selections.
- Add delayed static skeletons, startup/summary diagnostics, upgrade-signing checks and regression coverage.
- Publication blocked: the current host debug key does not match the published 0.6.1 certificate. Device validation and runtime performance measurements remain outstanding.

# Changelog

## Goldberg 0.6.1 — Profile Reimagined

- Replace the large Profile editor card with a circular avatar, display name and dedicated Edit Profile dialog.
- Add responsive lifetime practice/repertoire/session/streak cards and compact period filters, readable scrollable activity bars and explicit empty states.
- Present selected badges in a horizontal shelf with a dedicated selection/reordering editor; retain the five-unlocked-badge limit and full Badges tab.
- Move Appearance and Backup & Restore into dedicated Settings, opened from the Profile app-bar gear. Remove Search from Profile’s app bar.
- Fix bottom tabs restoring saved Search stacks; select tab roots and dismiss search focus/keyboard, with keyboard-safe bottom navigation insets.
- Use system-default typography in the shared theme, with adaptive spacing and accessibility descriptions.
- Cache per-session part grouping for history and retain lightweight lazy lists.
- Keep schema 4, backup format 1, application ID, database and signing configuration unchanged; increment version code to 4.
- Add JVM coverage for period/streak/formatting/tab ownership/showcase behavior and instrumentation for real navigation and 0.6.0-format backup/theme compatibility.
- Full release description: docs/RELEASE-0.6.1.md (archived; historical reference removed).

## Goldberg 0.6.0 — A New Era

- Rebrand Opus to Goldberg, version code 3; retain application ID, database name, stable identifiers and signing setup.
- Add a flat harpsichord adaptive/themed icon and native Android 12+ splash resources.
- Add multi-piece sessions, live switching/selection/removal, per-piece timing and notes, free practice, pause/resume checkpoints and expandable summaries.
- Replace Home with Profile: editable identity/gallery avatar, period statistics/charts, current streak, most-practiced compositions and lazy visible history.
- Add persistent, ordered, user-selected showcase of up to five unlocked badges; keep the complete Badges destination.
- Unify search across personal repertoire, cached/online composers and works.
- Add validated version-1 JSON export/import using Android document pickers and explicit atomic replacement confirmation.
- Add Light/Dark/System appearance and matching system-bar contrast; retain scalable text and reduced-motion behavior.
- Add lightweight repertoire/addition changes, saved-session feedback and badge-unlock notices.
- Add schema 3 → 4 migration, preserving old session rows and backfilling per-piece history, plus targeted query indexes.
- Remove duplicate startup achievement evaluation, stop idle timer polling, reduce active refreshes from five per second to one, isolate timer collection to relevant destinations and bound portrait decoding.
- Add timer/attribution/showcase tests, seeded migration and backup persistence instrumentation, host schema checks and a local APK naming script.

## Opus 0.5 — The Classical Experience

Previous committed baseline: `346bc04`. Historical behavior and verification are preserved in `docs/OPUS-0.5.md`.
