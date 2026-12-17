# Repertoire work integration — Gould 0.18

Date: 2026-12-10 · Branch: `gould-0.18-ui-fixes` · Base: `f6102f9`

## Outcome

A curated Bach **Work** is now the unit added to the Repertoire. The Repertoire row is the
canonical work (title, composer, BWV, own artwork), its state is derived from its movement
states, and opening it navigates to the **same** `BachWorkScreen` / `Routes.BACH_WORK` used by
the composer profile. No second work-detail implementation exists.

Individual movement progress, practice time and history stay independent: state lives in
`movement_progress`, practice lives in `sessions` linked through `movement_session_links`.
Nothing about the user's existing pieces, sessions, favourites, journal, badges or movement
rows changes.

## How it works

### Repertoire entry

- The **whole work** is added: `MovementRepository.addWorkToRepertoire(workId, title, composer)`
  inserts one `Piece` whose `catalogWorkId` is the canonical work id (`bach-bwv-988`).
- `pieces.catalogWorkId` is already a **unique index**, so a work cannot be added twice.
  The insert uses `INSERT OR IGNORE` and returns the existing row on a repeat add; the
  Work screen reads `repertoirePiece(workId)` and shows **In repertoire** instead of the
  add button.
- No movement is ever a repertoire entry: movement ids are not written to `catalogWorkId`,
  and no per-movement add affordance exists.
- Existing Repertoire entries (pieces without a Bach canonical id) keep their old behaviour,
  including edit, delete, sorting and piece-specific practice totals.

### Derived overall state

`overallWorkState(total, statuses)` in `data/catalogue/BachCatalogue.kt` derives one of the
existing four states from the movement rows:

| Movement states | Overall work state |
| --- | --- |
| no movement started (or no rows) | **To learn** (`PLANNED`) |
| any movement in Learning | **Learning** |
| else any movement in Polishing | **Polishing** |
| else some movements Ready but not all | **Polishing** |
| every movement Ready | **Performance ready** (`READY`) |

When a movement state changes, the linked Repertoire piece's `status` mirror is updated
(`setStatus(..., totalUnits)`), keeping the rest of the app (achievements, statistics, stage
filters) consistent with the movements, which remain the source of truth.
The Repertoire row's stage bar, stage filter and "Recently practiced" sort use this derived
state and the work's movement-session totals.

### Single-movement works

Works without a parsed movement list (for example BWV 772) are one practice unit:
`BachWork.practiceMovements` returns a stable `"<workId>-m1"` unit named after the work.
The same work-detail grid, tile, movement popup, state and practice history therefore work
for single- and multi-movement works alike.

### Navigation

- `Routes.BACH_WORK` = `bach/work/{id}` was already shared.
- Composer profile → `openWork(id)` → `bach/work/{id}`.
- Repertoire row (`openBachWork`) → `bach/work/{id}`.
- Back from either entry returns to the screen that opened the work.

## Files

| File | Change |
| --- | --- |
| `data/catalogue/BachCatalogue.kt` | `practiceMovements`, `overallWorkState` |
| `data/Movements.kt` | work totals query, `repertoirePiece`, `addWorkToRepertoire`, state mirror, `totalUnits` |
| `ui/BachScreens.kt` | Add/In repertoire control; grid/popup use practice units; single-movement copy |
| `ui/RepertoireScreen.kt` | work rows, derived stage/filter/sort/time, shared-route open, no rename for works |
| `ui/OpusApp.kt` | Repertoire `openBachWork` → `bach/work/{id}` |
| `androidTest/…/BachMovementTest.kt` | work add idempotency, derived state, time totals, single-movement unit |
| `androidTest/…/BachRepertoireUiTest.kt` | repertoire row route, shared work detail |

## Verification (actually executed)

| Check | Result |
| --- | --- |
| `scripts/verify-fast.sh` | **PASS** (25 s, incremental) |
| `scripts/verify-integration.sh` | **PASS** (129 s; full JVM suite, lint, androidTest compile) |
| `:app:testDebugUnitTest` (full) | **448 tests, 0 failures** |
| Bach catalogue data tests | **12/12** (incl. new practice-unit and overall-state cases) |
| Instrumentation on disposable API 36 emulator | **12 tests, 0 failures** (`BachMovementTest` 10 + `BachRepertoireUiTest` 2) |
| Visual QA | 8 theme/scheme combinations captured and 8 rows + Gold light/dark detail inspected (see `VISUAL-QA.md`) |
| Bach catalogue audit | `audit_bach_catalogue.py --check` PASS (894 superseded duplicates removed; 5 artwork sources and 49 Notebook works retained) |
| Migration/backup checks | `check_migrations.py` v1→v15 PASS; `check_backup_fixtures.py` PASS via the tiers |

Scenarios covered by tests: single-movement work (BWV 772), multi-movement Bach work
(Goldberg, 31 movements), duplicate add returning the existing entry, and opening the Work
detail from Repertoire and from the composer route.

## Limitations

- Owner physical-device acceptance was **not** performed by an agent; it remains an owner
  check on the Samsung Galaxy A55. Emulator evidence is not physical-device evidence.
- The derived-state mirror is best-effort for external writers: it updates through
  `MovementRepository.setStatus`; direct database edits would bypass it.
- Backups already carry the `pieces` row and movement tables unchanged; no new backup
  section or schema version was added.

created by stokonn with love <3
