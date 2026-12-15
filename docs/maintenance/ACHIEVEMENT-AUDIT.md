# Gould achievement system — audit, repair and expansion proposal

**Date:** 2026-12-13
**Baseline:** `main` at `e4b3e64c45df5ee1af29e2e3b68b7e229b231762`, app version 0.18.0 (versionCode 18)
**Scope:** every existing achievement, the streak/Day Off dependency chain, persistence, backup,
UI/localization, confirmed fixes, regression tests, and a 30-item expansion proposal.
**Not done:** no commit, push, tag, release, version change or APK publication. The top ten
proposals from §11 are implemented in this change; the remaining twenty stay proposals only.

---

## 1. Complete inventory of existing achievements

Definitions live in `AchievementRegistry` in
`app/src/main/java/com/opus/piano/data/Achievements.kt`. There are now **33** achievements: the
original 23 audited below plus the 10 implemented 0.19 additions, all localized in English and
Czech through `BadgeLocalization.kt` + `strings.xml` / `values-cs`.
Unlock state is permanently stored in `badge_unlocks` (`ExperienceData.kt`); popups use
`badge_notices` (`StudioData.kt`); studio evidence uses `achievement_events`.

| # | ID | Name (EN) | Category | Rarity | Metric | Target | Unlock condition (after fix) |
|---|---|---|---|---|---|---|---|
| 1 | `curious_pianist` | The Curious Pianist | Practice | Rare | DISCOVERY | 1 | Discover the hidden harpsichord in About. Direct event, not derived from practice. |
| 2 | `first_notes` | First Notes | Practice | Common | SESSIONS | 1 | Complete one valid session (≥1 s credited, valid completion time). |
| 3 | `dedicated_musician` | Dedicated Musician | Practice | Common | SESSIONS | 10 | Complete 10 valid sessions. |
| 4 | `week_streak` | Week Streak | Practice | Rare | STREAK | 7 | Reach a 7-day canonical Day streak (Day Off days count). |
| 5 | `month_streak` | Month Streak | Practice | Epic | STREAK | 30 | Reach a 30-day canonical Day streak (Day Off days count). |
| 6 | `century_club` | Century Club | Practice | Epic | PRACTICE_MILLIS | 360,000,000 | Accumulate 100 hours of valid credited practice. |
| 7 | `first_piece` | First Piece | Repertoire | Common | PIECES | 1 | One composition in repertoire. |
| 8 | `growing_collection` | Growing Collection | Repertoire | Common | PIECES | 10 | 10 compositions in repertoire. |
| 9 | `dedicated_collector` | Dedicated Collector | Repertoire | Rare | PIECES | 25 | 25 compositions in repertoire. |
| 10 | `grand_repertoire` | Grand Repertoire | Repertoire | Epic | PIECES | 50 | 50 compositions in repertoire. |
| 11 | `the_maestro` | The Maestro | Repertoire | Legendary | MASTERED | 100 | 100 repertoire pieces with status Performance ready. |
| 12 | `piano_virtuoso` | Piano Virtuoso | Repertoire | Epic | PIANO_MASTERED | 25 | 25 Performance-ready pieces positively identified as piano works. |
| 13 | `chopin_enthusiast` | Chopin Enthusiast | Composers | Rare | CHOPIN_PIECES | 5 | 5 Chopin works in repertoire (catalogue IDs or exact canonical name). |
| 14 | `chopin_master` | Chopin Master | Composers | Legendary | CHOPIN_MASTERED | 25 | 25 Performance-ready Chopin works. |
| 15 | `baroque_lover` | Baroque Lover | Composers | Rare | BAROQUE_PRACTICED | 5 | Practice 5 distinct works whose era resolves to Baroque. |
| 16 | `bach_explorer` | Bach Explorer | Composers | Rare | BACH_PIECES | 5 | 5 Bach works in repertoire. |
| 17 | `mozart_admirer` | Mozart Admirer | Composers | Rare | MOZART_PIECES | 5 | 5 Mozart works in repertoire. |
| 18 | `first_take` | First Take | Practice | Common | RECORDING_SAVED_COUNT | 1 | One verified, non-empty saved recording (content hash, once). |
| 19 | `recording_artist` | Recording Artist | Practice | Rare | RECORDING_SAVED_COUNT | 10 | 10 distinct verified recordings. |
| 20 | `versatile_pianist` | Versatile Pianist | Practice | Rare | VERSATILE_SESSIONS | 1 | Three distinct works/pieces credited inside one valid session. |
| 21 | `musical_journal` | Musical Journal | Practice | Rare | SESSION_NOTES_COUNT | 10 | 10 distinct non-blank session/part notes. |
| 22 | `critical_listener` | Critical Listener | Practice | Rare | PLAYBACK_COUNT | 1 | One verified playback of a saved recording (≥10 s or full short take). |
| 23 | `founding_pianist` | Founding Pianist | Practice | Legendary | FOUNDING_PRACTICE | 1 | A valid session completed before the 1.0 stable cutoff. |

### 0.19 implemented additions (33 definitions total)

| ID | Name | Category | Metric | Target | Condition |
|---|---|---|---|---|---|
| `first_movement_ready` | First Movement Ready | Repertoire | MOVEMENTS_READY | 1 | One curated movement is Performance ready. |
| `work_complete` | Work Complete | Repertoire | WORK_COMPLETE | 1 | Every movement of one curated work (≥2 known movements) is Performance ready. |
| `work_cycle` | Work Cycle | Repertoire | WORK_CYCLE | 1 | Every movement of one curated work (≥2) has at least one linked session. |
| `repertoire_trio` | Repertoire Trio | Repertoire | REPERTOIRE_COMPOSERS | 3 | Repertoire resolves to 3 distinct composers. |
| `repertoire_gardener` | Repertoire Gardener | Repertoire | REPERTOIRE_REVISITED | 5 | 5 repertoire works revisited after a gap of ≥30 days. |
| `rest_well` | Rest Well | Practice | REST_DAYS | 3 | One completed successful week contains ≥3 Day Off days. |
| `gentle_return` | Gentle Return | Practice | RETURN_DAYS | 3 | After a ≥14-day break, 3 practice days within two weeks. |
| `hundred_sessions` | One Hundred Sessions | Practice | SESSIONS | 100 | 100 valid sessions. |
| `bach_path` | Bach’s Path | Composers | BACH_PRACTICED | 5 | 5 distinct Bach works actually practised. |
| `chopin_path` | Chopin’s Path | Composers | CHOPIN_PRACTICED | 5 | 5 distinct Chopin works actually practised. |

Work completion uses the bundled curated catalogue’s `practiceMovements` totals (injected by
`AppContainer`), never a guessed count. Movement progress and links are already persisted user
data, so no schema change is needed.

### Progress calculations as implemented

- **Sessions:** count of rows in `sessions` where `durationMillis >= 1000 && completedAt > 0`.
  A multi-movement Studio session is one row, so it counts once.
- **Streak:** longest historical credited run (see §4).
- **Practice millis:** saturating sum of valid session durations.
- **Pieces/mastered:** direct repertoire rows; mastered = status `READY`.
- **Piano mastered:** mastered **and** instrument/title/work text positively names piano.
- **Chopin/Bach/Mozart:** repertoire rows grouped by `ComposerIdentity` (stable catalogue ID
  first, exact canonical name second).
- **Baroque practiced:** distinct work keys from attributed session parts, era resolved from
  session → part → work composer epoch.
- **Recordings:** distinct SHA-256 values backed by a valid `recording_saved` event.
- **Notes:** distinct trimmed note text across valid sessions and their parts.
- **Versatile:** any valid session with ≥3 distinct work/piece keys among positive parts.
- **Playback:** distinct verified `playback_verified` events with positive played duration.
- **Founding:** valid session at/before verification time and before the 1.0 cutoff; the cutoff
  is currently `null` (pre-1.0), so present-day practice qualifies by design.

---

## 2. Dependency map

```
PracticeCoordinator (credits monotonic time per part)
  └─ PracticeRepository.complete ─┐
  └─ MovementRepository.addSession ┼─> OpusRepository.complete     (one sessions row)
                                    │      ├─ session_parts (per-work credited time)
                                    │      ├─ movement_session_links (movement history)
                                    │      └─ AchievementStore.evaluateInTransaction()
Manual Activity entry ──> activityDao ──┐
Weekly Goal (Monday-effective) ──────────┼─> ActivityRepository.refresh()
Activity week rows (Beta flag) ──────────┘      ├─ activityWorkouts(sessions + manual)
                                               ├─ dayStreak / longestDayStreak (activity-domain)
                                               ├─ AppearanceStore.recordStreakUnlocks (themes)
                                               └─ AchievementStore.evaluate()
Recording publish / verified playback ──> achievement_events
Note text ──> session_parts / sessions
Repertoire edit/delete ──> pieces ──> OpusRepository.save/delete ──> AchievementStore
Backup restore ──> BackupRepository (journal + activity + studio events) ──> evaluate()
All of the above feed:
  AchievementStore.badges (Room flows) ──> AchievementEngine.evaluate
  AchievementStore.evaluate / evaluateInTransaction
      ├─ badge_unlocks (first timestamp is immutable, INSERT IGNORE)
      └─ badge_notices (durable popup queue, acknowledged once)
          └─ OpusApp dialog ──> BadgesScreen / BadgeDetailScreen
```

Theme ownership is **not** an achievement dependency. Both themes and the streak badges now read
the same canonical Day streak. Weekly Bonus/cosmetics use weekly goals but do not feed badges.

---

## 3. Root cause of the 30-day streak bug

Two different streak definitions existed:

1. `AchievementEngine.longestStreak(days)` — longest run of **calendar days that contain a valid
   practice session**. Any day without a session ended the run.
2. `dayStreak(...)` in `activity-domain` — the owner-confirmed Day streak used by Activity, the
   profile statistic and permanent theme unlocks. A Day Off in a week that met its Weekly Goal
   (or in the still-open current week that can still meet it) is credited.

`AchievementMetric.STREAK` used definition 1. A user practising five days a week with a
three-session weekly goal could see a 30+ day Day streak in Activity and unlock the Olive theme at
30, while `month_streak` stayed at 3–6/30 indefinitely. The 7-day badge had the same defect.
The progress bar was also derived from a different history than the number the user saw elsewhere.

Contributing defects found in the same dependency chain:

- The badge flow combined repertoire/sessions/catalogue/unlocks/parts/recordings but **not**
  weekly goals, manual activity, activity week rows or achievement events. Day Off changes and
  verified playback could not refresh progress.
- Achievement evaluation ran only on piece/session mutations and one app-start retry. Adding a
  manual activity or changing a Weekly Goal could complete a streak day without persisting the
  award or queuing its popup.
- Backup restore did not re-evaluate imported history.
- `curious_pianist` was written directly to `badge_unlocks` with no notice, so its popup was
  missing.

---

## 4. Correct Days Off semantics (implemented)

Gould does **not** store individual "planned rest day" rows. `ActivityDay` classification is
derived from the Weekly Goal:

- A date with activity is `TRAINING`.
- A date without activity is `DAY_OFF` while a week still has unused non-session days
  (`7 - requiredSessions`), or when the week's goal is already met / still reachable.
- Otherwise the date is `MISS`.

For the canonical **Day streak** (`dayStreak`, `longestDayStreak` in `ActivityDomain.kt`):

1. Days before the first recorded activity never count.
2. Today counts only after it carries real activity (an unfinished day is not a rest day yet).
3. A date is credited when it has any activity (practice **or** manual Activity entry) or is a
   Day Off in a week that met its goal, or in the open current week that can still meet it.
4. A closed week below its goal breaks the run. Beta weeks are neutral.
5. Weekly Goal changes apply from their effective Monday, so historical classification uses the
   goal that was active for that week.
6. Dates use each session's stored `practiceDay`/`practiceZone`; manual entries use their stored
   `activityDay`. DST and later device-zone changes do not move recorded days.

`longestDayStreak` returns the historical best run using exactly the same predicate, and the
badges use it. `month_streak` therefore means **30 credited days in one unbroken canonical Day
streak**, including planned Day Off days, not "30 sessions".

### Alternatives considered (not invented into the product)

| Definition | Consequence |
|---|---|
| 30 consecutive calendar days with a session (old) | Inconsistent with Activity/themes; planned rest destroys progress; rejected and fixed. |
| 30 consecutive practice days with no rest concept | A different, stricter badge; would need new copy and would still disagree with Activity. |
| User-pinned rest dates | Not supported by current data. Would need a new table, schema 17, backup format change and owner product approval. |
| Current streak only (not historical best) | Would never award retroactively and could miss a genuine 30-day run; rejected for permanent badges. |

Achievement awards remain permanent historical facts: deleting a session can lower a **locked**
badge's progress but never revokes an earned badge.

---

## 5. Confirmed bugs fixed

| # | Bug | Fix |
|---|---|---|
| 1 | `week_streak` and `month_streak` ignored Days Off, manual activity and weekly goals | Both now use `longestDayStreak` through `longestActivityDayStreak`; one canonical rule. |
| 2 | Badge progress stale after a Weekly Goal, manual activity, Beta week or studio event change | `AchievementStore` observes goals, manual entries, activity weeks and `achievement_events`; added `weeksFlow()` and `eventsFlow()`. |
| 3 | Unlocks/notices not persisted after manual activity or goal changes | `ActivityRepository.refresh()` now evaluates achievements; production passes the app `AchievementStore`. |
| 4 | Restored history did not immediately re-evaluate achievements | `ProfileViewModel.restore()` evaluates after the restore transaction. |
| 5 | `curious_pianist` unlocked without an unlock popup | One-shot transactional unlock + notice; repeated taps are silent. |
| 6 | Verified playback updated evidence but progress did not react | Event flow is now an input to badge evaluation. |
| 7 | EN/CS text described "consecutive recorded days" and did not explain Day Off | Both languages now describe the canonical Day streak and Day Off rule. |

Not changed: database schema (still 16), application ID, versions, signing, backup format,
unlock IDs, existing user data, or award permanence.

### Audit findings that were **not** bugs

- Duplicate unlock prevention: `newlyEarned` filters existing IDs and `badge_unlocks` uses
  `INSERT IGNORE`; first `unlockedAt` is immutable.
- Multiple sessions on one day count once for the streak and once each for session totals.
- A multi-movement session is one `sessions` row; `VERSATILE_SESSIONS` uses distinct parts, so it
  does not double-count sessions.
- Repeating one movement increases sessions but not distinct Baroque works.
- Deleting repertoire/session rows revokes nothing.
- Backup restore unions destination unlocks with imported ones; imported old awards are
  pre-acknowledged so they do not replay as new popups.
- English and Czech badge resources are complete (92 badge keys each for 23 badges).
- `FoundingPolicy.stableOneCutoffMillis = null` is intentional before 1.0, but must be set at the
  1.0 release or the badge will keep being earnable after launch.

---

## 6. Files and architecture changed

| File | Change |
|---|---|
| `activity-domain/src/commonMain/kotlin/com/opus/piano/activity/domain/ActivityDomain.kt` | Extracted shared `dayStreakRuns`; added `longestDayStreak`; behaviour of `dayStreak` preserved. |
| `app/src/main/java/com/opus/piano/data/ActivityHistory.kt` | Added `activityDayStreak`, `longestActivityDayStreak`, `currentActivityDayStreak` adapter using the canonical domain rule. |
| `app/src/main/java/com/opus/piano/data/Achievements.kt` | `facts()` accepts the canonical `streakDays` and the new movement/rest/return inputs; added 9 metrics and 10 definitions; shared practised-work helper. |
| `app/src/main/java/com/opus/piano/data/AchievementStore.kt` | Reactive goals/manual/beta/event inputs; one shared `facts()` construction for flow and transaction paths. |
| `app/src/main/java/com/opus/piano/data/ActivityData.kt` | Added `weeksFlow()`. |
| `app/src/main/java/com/opus/piano/data/StudioData.kt` | Added `eventsFlow()`. |
| `app/src/main/java/com/opus/piano/data/Movements.kt` | Read-only `allProgress()` and reactive `linksFlow()` for achievements. |
| `app/src/main/java/com/opus/piano/data/BadgeLocalization.kt` | Mapping for the 10 new badges. |
| `app/src/main/java/com/opus/piano/data/PracticeInsights.kt` | Streak insight now uses `currentActivityDayStreak` with optional goals/manual/Beta inputs. |
| `app/src/main/java/com/opus/piano/data/ProfileStatistics.kt` | Removed the legacy `currentPracticeStreak` helper. |
| `app/src/main/java/com/opus/piano/data/ActivityRepository.kt` | Optional `AchievementStore`; evaluates after daily/weekly refresh. |
| `app/src/main/java/com/opus/piano/AppContainer.kt` | Wires the AchievementStore into ActivityRepository and supplies curated movement totals. |
| `app/src/main/java/com/opus/piano/ui/ProfileViewModel.kt` | Idempotent discovery notice; post-restore evaluation. |
| `app/src/main/res/values/strings.xml`, `values-cs/strings.xml` | Corrected streak requirement and Day Off explanation; added 40 localized resources for the 10 new badges. |
| `app/src/test/java/com/opus/piano/AchievementStreakRegressionTest.kt` | **New:** 23 JVM regression tests. |
| `app/src/test/java/com/opus/piano/AchievementExpansionTest.kt` | **New:** 11 JVM tests for the 10 new badges and the canonical streak insight. |
| `app/src/androidTest/java/com/opus/piano/AchievementStreakPersistenceTest.kt` | **New:** 2 device persistence tests (compiled only here). |
| `docs/maintenance/ACHIEVEMENT-AUDIT.md` | This report. |

No competing streak calculator remains in production. The legacy `currentPracticeStreak` helper
was removed and `PracticeInsights.metric("streak")` now reads `currentActivityDayStreak` with the
same goals/manual/Beta rules as Activity.

---

## 7. Regression tests and executed results

### New JVM tests — `AchievementStreakRegressionTest` (23 tests, PASS)

Covered:

- 1, 7, 14 and 30 consecutive practice days; exact threshold and one below/above.
- Planned Day Off inside a completed week; multiple Day Off days; 30 credited days over four
  weeks + two days.
- Missed non-rest day breaking the run; no bridging across a failed week.
- Rest day before the first activity never credited; trailing Day Off days and "today needs
  activity"; goal changes reclassifying past rest days; raising a goal removing rest days.
- Session date edits; deleting a contributing session (progress drops, award stays).
- Midnight completion, local midnight after a UTC instant, DST/time-zone stability, month and
  week boundaries.
- Manual activity contributing to the canonical streak; weekly minute goals affecting Day Off.
- Multiple achievements from one fact snapshot; zero progress; repeated evaluation idempotence;
  one-unit-above keeps the badge and 1.0 fraction.
- One session with three movements = one session + Versatile; repeated same Baroque work = many
  sessions but one distinct work; four sessions in one day = streak 1.
- Adapter/domain equivalence assertion for `dayStreak`, `longestDayStreak` and
  `longestActivityDayStreak`.

### Expansion tests — `AchievementExpansionTest` (11 tests, PASS)

- One ready movement; all-movements `Work Complete` with curated totals, partial, unknown-total,
  single-movement and still-missing-movement cases.
- `Work Cycle` with every movement linked, repeated links and single-movement exclusion.
- Distinct repertoire composers; 30-day repertoire revisit threshold and a 20-day negative case.
- Rest Well and Gentle Return thresholds; closed successful week vs open week and Beta week;
  real 14-day gap, 13-day gap and a return window containing two practice days.
- 99 vs 100 sessions; distinct Bach/Chopin practised works, repeated-work deduplication and
  composer separation.
- `PracticeInsights.metric("streak")` equals the canonical Day Off-aware streak.

### Device persistence tests — `AchievementStreakPersistenceTest` (2 tests)

- 4 weeks + 2 days with a 3-session goal → `month_streak` row + notice, survives closing and
  reopening the database, survives deleting a contributing session without revocation.
- Persisted weekly goal 7 vs 3 decides whether Day Off days complete `week_streak`.

**These two instrumentation tests were compiled but NOT executed** (no usable emulator and policy
forbids physical-phone access).

### Executed verification

| Check | Result |
|---|---|
| `scripts/verify-fast.sh` | **PASS in 34 s** (compile + full JVM suite + static checks). |
| JVM unit tests | **497 tests, 0 failures, 0 errors, 0 skipped** (was 463; +34 new). |
| Python suite `python3 -m unittest discover -s scripts -p 'test_*.py' -q` | **112 tests, OK**. |
| Migration/static gates (`check_migrations.py`, `check_backup_fixtures.py`, localization, paging, catalogue audits) | PASS as part of FAST. |
| `./gradlew lintDebug assembleDebug assembleDebugAndroidTest assembleRelease -PgoldbergStable=true --no-daemon --max-workers=1` | **BUILD SUCCESSFUL** (4 m 26 s). |
| Lint | **0 errors, 157 warnings**; the only warning in a touched file is the pre-existing `Bitmap.scale` suggestion in `ProfileViewModel`. |
| Debug APK | built, 121,895,275 bytes |
| Instrumentation APK | built, 8,180,994 bytes |
| Release APK (`app-release-unsigned.apk`) | built, 48,620,028 bytes; **unsigned**, as expected for this task |
| Physical-device / emulator UI journeys | **not executed** |

No live UI journey was run. Compilation of instrumentation is not execution, and this report does
not claim otherwise.

---

## 8. Database and backup compatibility

- **Schema unchanged at 16.** No migration, no table/column change, no data rewrite. The new DAO
  queries are read-only flows over existing tables.
- `badge_unlocks`, `badge_notices`, `achievement_events`, `activity_weekly_goals`,
  `manual_activity_entries` and `activity_weeks` are already in backup sections; backup format
  version is unchanged.
- `BackupRepository` keeps destination `badge_unlocks` and merges imported ones; old imported
  badges are acknowledged so they never replay as fresh popups.
- Restore now re-evaluates imported history, so a restored 30-day streak can earn the badge and
  queue exactly one notice.
- Session/tz backfill in `evaluateInTransaction` only fills missing `practiceDay`/`practiceZone`
  for legacy rows; it is idempotent and never rewrites a recorded day.
- Existing unlocks remain valid. No destructive Room migration or database recreation was added.

---

## 9. UI and localization findings

- **Locked achievements are visible**; All/Unlocked/Locked filters and Practice/Repertoire/
  Composers categories exist.
- **Progress is understandable**: a bar plus `current / target unit`; hours use one decimal.
- **Completed achievements are distinguishable**: unlock date replaces the requirement, the rarity
  label switches to the primary colour and the progress bar is hidden.
- **Why an award unlocked** is shown by the requirement text, the permanent-award statement and
  the unlock timestamp/zone on the detail screen; the popup shows name, rarity and description.
- **Large catalogue readiness**: adaptive grid, sort by Collection/Name/Rarity/Recently unlocked,
  "Recently unlocked" rail and a collection percentage. There is no text search or tier filter;
  this is acceptable for 23 badges but should be revisited beyond ~60.
- **Localization**: complete for EN/CS (92 badge keys each); this change corrected both streak
  requirement strings and the long progress note.
- **No redesign was made.** The only UI-visible fixes are corrected copy and the restored
  discovery popup.

Remaining UI risks: progress for a locked badge can remain stale across midnight until the next
activity refresh/badges-screen evaluation; there is no per-badge "why now" explanation beyond the
requirement; there is no unlock animation beyond the existing dialog/medal.

---

## 10. Expansion proposal — 30 new achievements

The first ten (A1, A3, B1, C1, C2, C3, D1, D2, F1, F3) are **implemented**; the other twenty are
proposals only. "Retroactive" means existing stored history can satisfy the condition when the
achievement ships. No proposal rewards very long sessions, sleep loss, practising through
illness/injury, or competitive ranking.

Data available without schema changes: sessions (day, duration, work/composer/era, mode, notes),
session parts, session-piece links, repertoire pieces/status, movement progress/links, favourites,
saved recordings, achievement events, catalogue works/composers/collections, weekly goals, manual
activity and activity weeks.

### A. Consistency & Habits

**A1. Gentle Return / Návrat k pianu**
- Description: A break is part of the journey; coming back is the achievement.
- Unlock: after a gap of ≥14 days with no credited activity, practise on 3 distinct days within
  the following 14 days.
- Progress: return days completed / 3 (0 while no qualifying gap exists).
- Difficulty: Easy · Repeatable: No (a repeatable variant needs per-period grant keys).
- Data: session/day rows + manual entries. Dependencies: canonical Day streak days.
- Retroactive: Yes, from the latest qualifying gap.
- Edge: gap at the very start of history; a single manual entry counts as activity; multiple
  devices restoring the same history must not double-count.
- Why: rewards returning instead of punishing a lapse.

**A2. Four-Week Rhythm / Čtyřtýdenní rytmus**
- Description: A month of sustainable routine, not a sprint.
- Unlock: four consecutive Monday weeks, each with ≥3 credited practice days.
- Progress: qualifying weeks / 4.
- Difficulty: Medium · Repeatable: No.
- Data: sessions/manual days + weekly goals.
- Dependencies: week boundaries and the Day Off rule.
- Retroactive: Yes.
- Edge: partial first/last week; goal changes mid-run; Beta weeks should be neutral.
- Why: teaches a repeatable weekly habit.

**A3. Rest Well / Zdravý odpočinek**
- Description: Planned rest is practice discipline too.
- Unlock: finish one successful week (goal met) that contains ≥3 Day Off days.
- Progress: best number of Day Off days in a completed successful week / 3.
- Difficulty: Easy · Repeatable: No.
- Data: weekly goal + activity weeks.
- Dependencies: Day Off classification.
- Retroactive: Yes.
- Edge: a 7-session goal makes it impossible; goal changes after the fact can satisfy it; it must
  never pressure users to lower goals (copy frames it as a valid choice).
- Why: the only achievement that explicitly celebrates rest.

**A4. Weekday Explorer / Poznání všedních dnů**
- Description: A flexible week, not a rigid streak.
- Unlock: practise on all seven weekdays inside any 14-day window.
- Progress: distinct weekdays in the best 14-day window / 7.
- Difficulty: Medium · Repeatable: No.
- Data: local recorded days.
- Dependencies: stored practiceDay / activityDay.
- Retroactive: Yes.
- Edge: DST and zone changes; manual entries count.
- Why: accommodates shift work and irregular schedules without breaking a streak.

**A5. Balanced Month / Vyrovnaný měsíc**
- Description: Spread practice across the month instead of bingeing.
- Unlock: 12 distinct practice days in one calendar month, with no single day over 120 credited
  minutes.
- Progress: distinct practice days in the best month / 12.
- Difficulty: Medium · Repeatable: No.
- Data: sessions + manual entries.
- Dependencies: none beyond day attribution.
- Retroactive: Yes.
- Edge: first partial month; long but legitimate sessions over 120 minutes simply do not count
  toward this badge (they are not penalised elsewhere).
- Why: rewards distribution and explicitly avoids rewarding marathon days.

### B. Practice Milestones

**B1. One Hundred Sessions / Sto sezení**
- Description: A hundred visits to the instrument.
- Unlock: 100 valid sessions.
- Progress: valid sessions / 100.
- Difficulty: Medium · Repeatable: No.
- Data: sessions. Dependencies: session validity rule.
- Retroactive: Yes.
- Edge: multi-movement Studio session counts once; deleting sessions lowers locked progress.
- Why: a meaningful long-term milestone beyond the existing 10-session badge.

**B2. Fifty Hours / Padesát hodin**
- Description: Fifty hours of credited listening to your own playing.
- Unlock: 180,000,000 ms of valid practice.
- Progress: credited millis / 180,000,000.
- Difficulty: Medium · Repeatable: No.
- Data: sessions. Dependencies: none.
- Retroactive: Yes. Edge: saturating sum; import duplicates must stay one row.
- Why: bridges the gap between the 0.18 catalogue and the 100-hour badge.

**B3. Two Hundred Fifty Hours / Dvě stě padesát hodin**
- Description: Deep, patient work over years.
- Unlock: 900,000,000 ms of valid practice.
- Progress: credited millis / 900,000,000.
- Difficulty: Very Hard · Repeatable: No.
- Data: sessions.
- Dependencies: none.
- Retroactive: Yes.
- Edge: must not incentivise long unhealthy days; copy frames cumulative patience.
- Why: a long-horizon goal for long-term users.

**B4. Practice Palette / Paleta přístupů**
- Description: Different tools for different problems.
- Unlock: 10 valid sessions recorded in Manual mode **and** 10 in a detected Smart/Mixed mode.
- Progress: min(manual sessions, detected sessions) / 10.
- Difficulty: Medium · Repeatable: No.
- Data: `practiceMode`.
- Dependencies: existing mode labels only.
- Retroactive: Yes.
- Edge: legacy sessions with `Manual`/`Legacy`; never infer a mode.
- Why: encourages learning both honest manual logging and detected timing.

### C. Work & Movement Mastery

**C1. First Movement Ready / První zvládnutá věta**
- Description: One movement brought to performance readiness.
- Unlock: one `movement_progress` row reaches `READY`.
- Progress: ready movements / 1 (or 0/1).
- Difficulty: Easy · Repeatable: No.
- Data: `movement_progress`.
- Dependencies: 0.18 Movement system.
- Retroactive: Yes.
- Edge: a piece status alone must not fabricate movement readiness; deleted works.
- Why: the first concrete step into the 0.18 movement model.

**C2. Work Complete / Dokončené dílo**
- Description: Every movement of a work is performance ready.
- Unlock: all movements of one curated work (minimum 2) are `READY`.
- Progress: best work's ready movements / its total movements.
- Difficulty: Medium · Repeatable: No.
- Data: `movement_progress` + bundled catalogue movement counts.
- Dependencies: curated works with known movement totals.
- Retroactive: Yes (from stored movement statuses).
- Edge: works with one movement excluded; catalogue updates that add movements must not revoke.
- Why: the natural capstone of the movement workflow.

**C3. Work Cycle / Celý cyklus**
- Description: Visit every movement of a work at least once.
- Unlock: a `movement_session_links` row exists for every movement of one work.
- Progress: best work's practised movements / total movements.
- Difficulty: Medium · Repeatable: No.
- Data: movement session links + catalogue.
- Dependencies: PracticeRepository movement links.
- Retroactive: Yes.
- Edge: repeated practice of one movement counts once; deleted sessions reduce progress.
- Why: encourages breadth inside a work rather than looping the easy movement.

**C4. Return to Mastery / Návrat k mistrovství**
- Description: A finished work is kept alive.
- Unlock: practise a work again ≥30 days after its last movement reached `READY`.
- Progress: 0/1 until revisited.
- Difficulty: Easy · Repeatable: No.
- Data: movement statuses + session links.
- Dependencies: both movement and session systems.
- Retroactive: Yes.
- Edge: multiple ready timestamps; use the earliest verified ready date; timezone day rules.
- Why: rewards maintenance, not just acquisition.

### D. Composer Exploration

**D1. Bach's Path / Bachova stezka**
- Description: Five different Bach works actually practised.
- Unlock: 5 distinct Bach works with valid practice.
- Progress: distinct practised Bach works / 5.
- Difficulty: Easy · Repeatable: No.
- Data: sessions/parts + catalogue composer.
- Dependencies: ComposerIdentity.
- Retroactive: Yes.
- Edge: arrangements must resolve to the parent composer; display-name edits must not create new
  works.
- Why: complements the repertoire-based Bach Explorer with real practice.

**D2. Chopin's Path / Chopinova stezka**
- Description: Five different Chopin works actually practised.
- Unlock: 5 distinct Chopin works with valid practice.
- Progress: distinct practised Chopin works / 5.
- Difficulty: Easy · Repeatable: No.
- Data: sessions/parts + catalogue.
- Dependencies: ComposerIdentity.
- Retroactive: Yes.
- Edge: same as D1.
- Why: practice-based sibling of Chopin Enthusiast.

**D3. Three Epochs / Tři epochy**
- Description: Baroque, Classical and Romantic voices in one practice life.
- Unlock: distinct practice in ≥3 different composer epochs.
- Progress: distinct epochs practised / 3.
- Difficulty: Medium · Repeatable: No.
- Data: session/part `musicalEra` + composer epoch.
- Dependencies: era resolution.
- Retroactive: Yes.
- Edge: unknown era must not count; era edits after the fact reclassify.
- Why: encourages breadth across musical history.

**D4. Deep Devotion / Hluboký ponor**
- Description: Twenty different works by one composer.
- Unlock: 20 distinct practised works by a single composer.
- Progress: max distinct practised works for one composer / 20.
- Difficulty: Hard · Repeatable: No.
- Data: sessions/parts + catalogue.
- Dependencies: ComposerIdentity.
- Retroactive: Yes.
- Edge: manual free practice without composer is excluded; unknown composers.
- Why: a serious exploration goal for a favourite composer.

### E. Catalogue & Collection Challenges

**E1. Notebook Discoverer / Objevitel sešitů**
- Description: Step into Bach's teaching notebooks.
- Unlock: practise 3 distinct works that belong to the 1722 or 1725 notebook collection.
- Progress: distinct notebook works practised / 3.
- Difficulty: Medium · Repeatable: No.
- Data: curated collection entries + sessions.
- Dependencies: bundled collection membership.
- Retroactive: Yes.
- Edge: a work in both notebooks counts once; collection curation updates.
- Why: connects practice to Gould's curated notebook content.

**E2. Notebook Devotee / Znalec sešitů**
- Description: Ten notebook pieces, a real historical journey.
- Unlock: 10 distinct works from the 1722/1725 notebooks.
- Progress: distinct / 10.
- Difficulty: Hard · Repeatable: No.
- Data: same as E1.
- Dependencies: collection membership.
- Retroactive: Yes.
- Edge: same work via different catalogue arrangements.
- Why: long-term reward for exploring the core Bach collection.

**E3. Collection Sweep / Průřez sbírkou**
- Description: Explore one curated collection in depth.
- Unlock: practise 5 distinct works from any single curated collection.
- Progress: best collection's practised works / 5.
- Difficulty: Medium · Repeatable: No.
- Data: collections + sessions.
- Dependencies: curated collection data.
- Retroactive: Yes.
- Edge: collections with fewer than 5 works excluded; duplicate entries.
- Why: makes collections a practice destination.

**E4. Catalogue Wanderer / Poutník katalogem**
- Description: Twenty-five works across at least five composers.
- Unlock: 25 distinct practised catalogue works and ≥5 distinct composers.
- Progress: min(distinct works, composers×5) / 25.
- Difficulty: Hard · Repeatable: No.
- Data: sessions/parts + catalogue.
- Dependencies: composer resolution.
- Retroactive: Yes.
- Edge: free practice excluded; arrangements resolve to parent work.
- Why: rewards genuine breadth without requiring purchases.

### F. Personal Repertoire

**F1. Repertoire Trio / Trojice skladatelů**
- Description: A repertoire with more than one voice.
- Unlock: pieces from ≥3 distinct composers in repertoire.
- Progress: distinct repertoire composers / 3.
- Difficulty: Easy · Repeatable: No.
- Data: pieces + ComposerIdentity.
- Dependencies: none.
- Retroactive: Yes.
- Edge: manual composer names without catalogue IDs; unknown composer text.
- Why: encourages a balanced personal archive.

**F2. Stage Gardener / Zahradník fází**
- Description: Works at different stages of learning, deliberately.
- Unlock: ≥2 repertoire pieces in each of Learning, Polishing and Ready.
- Progress: min(count per stage) / 2.
- Difficulty: Medium · Repeatable: No.
- Data: pieces.status.
- Dependencies: existing status enum.
- Retroactive: Yes.
- Edge: Planned is excluded; status edits immediately change progress.
- Why: normalises unfinished and in-progress repertoire.

**F3. Repertoire Gardener / Péče o repertoár**
- Description: Revisit five pieces you have not touched in a month.
- Unlock: valid practice on 5 distinct repertoire pieces whose previous practice was ≥30 days ago.
- Progress: revisited pieces / 5.
- Difficulty: Medium · Repeatable: No.
- Data: pieces + sessions + parts.
- Dependencies: piece attribution.
- Retroactive: Yes.
- Edge: never-practised pieces do not count as "revisit"; deleted pieces.
- Why: counters the "learn and abandon" pattern.

**F4. Living Repertoire / Živý repertoár**
- Description: Ten repertoire works kept active within 90 days.
- Unlock: 10 distinct repertoire pieces practised in the last 90 days.
- Progress: active repertoire pieces / 10.
- Difficulty: Medium · Repeatable: No.
- Data: pieces + sessions.
- Dependencies: piece attribution.
- Retroactive: Yes (evaluated against the current 90-day window at award time).
- Edge: window-based badges can decay; the award is permanent once earned.
- Why: rewards maintaining a working repertoire.

### G. Special & Hidden

**G1. Harpsichord Echo / Ohlas cembala** (hidden until unlocked)
- Description: The hidden instrument answers with Baroque practice.
- Unlock: discover the About harpsichord and practise a Baroque work within the next 7 days.
- Progress: 0/1 until both conditions are evidenced.
- Difficulty: Medium · Repeatable: No.
- Data: discovery unlock + sessions/era.
- Dependencies: existing `curious_pianist` event.
- Retroactive: Yes if the dates line up.
- Edge: must not unlock from discovery alone; timezone day boundaries.
- Why: a musical Easter egg connecting two existing features.

**G2. Contrapuntal Curiosity / Kontrapunktická zvědavost** (hidden)
- Description: Follow the fugue across composers.
- Unlock: practise works whose titles contain "Fugue"/"Fuga" by ≥3 different composers.
- Progress: distinct composers with a practised fugue / 3.
- Difficulty: Medium · Repeatable: No.
- Data: catalogue titles + sessions.
- Dependencies: title matching/localization.
- Retroactive: Yes.
- Edge: language variants; arrangements; false matches.
- Why: rewards a specific musical form without grinding.

**G3. Bach's Birthday / Bachovy narozeniny** (hidden)
- Description: A birthday salute to the cantor.
- Unlock: any valid practice on 21 March (local recorded day).
- Progress: 0/1.
- Difficulty: Easy (time-gated) · Repeatable: No; an annual repeat needs period keys.
- Data: recorded practice days.
- Dependencies: stored practiceDay.
- Retroactive: Yes if history contains 21 March.
- Edge: timezone; users who start after the date wait a year.
- Why: a small, meaningful calendar Easter egg.

**G4. Chopin's Birthday / Chopinovy narozeniny** (hidden)
- Description: A birthday salute to the poet of the piano.
- Unlock: any valid practice on 1 March (local recorded day).
- Progress: 0/1.
- Difficulty: Easy (time-gated) · Repeatable: No.
- Data: recorded practice days.
- Dependencies: stored practiceDay.
- Retroactive: Yes.
- Edge: same as G3.
- Why: pairs with G3 and the existing Chopin catalogue.

**G5. One Hundred Works / Sto děl** (visible after 50)
- Description: A century of distinct repertoire explored.
- Unlock: 100 distinct works practised (catalogue or personal pieces).
- Progress: distinct practised works / 100.
- Difficulty: Very Hard · Repeatable: No.
- Data: sessions/parts + repertoire.
- Dependencies: work identity rules.
- Retroactive: Yes.
- Edge: arrangements; free practice; duplicate imports.
- Why: the long-horizon capstone of catalogue exploration.

---

## 11. Additional expansion analysis

### Supportable without schema changes

All 30 proposals can be evaluated from existing tables **except** repeatable period grants and
explicit user-pinned rest days. Collection membership, movement readiness/links, composer identity,
recorded days, modes, events and repertoire statuses already exist.

### Concepts that need new persisted data

- **Repeatable achievements:** a grant key per period (like `activity_reward_grants`), otherwise a
  single permanent `BadgeUnlock` can never repeat.
- **User-pinned rest days:** a new table + schema 17 + backup format change; not proposed for
  implementation without owner product approval.
- **Hidden discovery flags** beyond the existing harpsichord: a generic discovery event, though the
  existing `achievement_events` table can hold typed keys.
- **Bronze/Silver/Gold tier state:** avoid a schema change by shipping three IDs, or add a tier
  column later.

### Purely dynamic (no stored progress)

A1–A5, B2–B4, C1–C4, D1–D4, E1–E4, F1–F4, G2, G5. G3/G4 are dynamic from dates; G1 needs the
existing discovery unlock. Derived values must keep using `practiceDay`/`activityDay`, not
recompute from raw instants.

### Hidden until unlocked

G1, G2, G3, G4 (and optionally G5 until 50 works). Hidden badges should still appear in the
collection as silhouettes only if the owner wants discovery; otherwise omit them from counts.

### Good bronze/silver/gold candidates

- Sessions: 10 / 100 / 500.
- Hours: 10 / 100 / 500.
- Catalogue breadth: 10 / 25 / 100 works.
- Composer depth: 5 / 20 / 50 works by one composer.
- Notebook: 3 / 10 / 24 works.
- Collections: 5 / 15 / 40 works in one collection.
- Repertoire maintenance: 5 / 10 / 25 active works.
Do not tier healthy-rest or return-after-break badges; tiering them rewards absence.

### Should never be implemented

- 8-hour/24-hour single-session badges or "practice until midnight".
- "Practise every day for 365 days" without Day Off credit.
- Badges for practising while ill/injured, or for ignoring reminders to rest.
- Purchasable streak repair/achievement boosts.
- Competitive leaderboards or comparison with other users.
- Rewards for raw session count with no cap that encourage junk sessions.
- Duplicate rewards for the same movement repeated many times.
- Anything that requires disabling accessibility, reduced motion or battery/health safeguards.

### Tier ranking

- **Tier 1 (easy, high value):** C1, C2, C3, F1, F3, A1, A3, D1, D2, B1.
- **Tier 2 (strong gameplay):** A2, A4, A5, B4, C4, D3, E1, E3, F2, F4, G1, G2.
- **Tier 3 (rare/long-term):** B2, B3, D4, E2, E4, G3, G4, G5.

### Best 10 — implemented in this change (in this order)

1. **C1 First Movement Ready** — smallest bridge to the 0.18 movement model.
2. **C2 Work Complete** — the obvious capstone users will expect.
3. **C3 Work Cycle** — rewards exploring all movements instead of looping one.
4. **F1 Repertoire Trio** — trivial to compute, broad appeal.
5. **F3 Repertoire Gardener** — encourages returning to neglected music.
6. **A3 Rest Well** — the clearest healthy-practice signal and directly aligned with Day Off.
7. **A1 Gentle Return** — reduces the shame of breaking a streak.
8. **B1 One Hundred Sessions** — a natural next milestone after 10 sessions.
9. **D1 Bach's Path** — practice-based Bach goal tied to the bundled catalogue.
10. **D2 Chopin's Path** — symmetrical Chopin goal and existing data.

These ten need no schema change, use existing identity rules, and cover consistency, repertoire,
movement mastery and composer exploration without encouraging overpractice. They are registered
with the IDs and thresholds shown in §1 and are covered by `AchievementExpansionTest`.

---

## 12. Remaining technical debt and risks

1. **Legacy streak helper:** removed in this change. `PracticeInsights.metric("streak")` now reads
   the canonical `currentActivityDayStreak`; no competing activity-day calculator remains.
2. **Founding cutoff:** `FoundingPolicy.stableOneCutoffMillis` is `null`. It must be set to the
   real 1.0 release time before shipping 1.0, otherwise later users can still earn the badge.
3. **Midnight freshness:** a locked badge's progress can stay visually stale across midnight
   until the next activity refresh or badge-screen evaluation. The stored result is correct.
4. **DISCOVERY special case:** `curious_pianist` is not represented in `AchievementFacts`; it is
   a one-off event. New hidden achievements should use typed `achievement_events` rather than
   growing more special cases.
5. **Repeatable achievements** are not supported by the current one-row-per-ID unlock model.
6. **No explicit rest-day planning:** users cannot pin a rest date; Day Off is derived from the
   Weekly Goal. If the owner wants pinned rest, it is a product + schema + backup change, not an
   audit fix.
7. **Day Off semantics depend on weekly goals:** a user with a 7-session goal gets no rest days,
   so long streak badges are intentionally harder. Copy explains this; do not silently lower the
   bar.
8. **Manual activity is activity, not practice:** it counts toward the Day streak but not toward
   session/time badges. This distinction is intentional and should remain documented.
9. **Instrumentation evidence** for the new persistence tests was not executed in this
   environment; owner-device or disposable-emulator verification is still required.
10. **No commit/push** was made; all changes remain in the working tree at `e4b3e64` + edits.
