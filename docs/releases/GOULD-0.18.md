# Gould 0.18.0 — pre-release

Released: 2026-12-10 · Tag `v0.18.0` · **pre-release, not Stable**

Gould 0.18 brings the curated Bach catalogue and Work-based Repertoire to the redesigned
0.18 interface. It is published as a GitHub **pre-release**. Owner physical-device
acceptance on the Samsung Galaxy A55 and iOS verification remain outstanding, so this build
is not declared Stable.

## What is new

### Bach catalogue

- A reviewed catalogue of **200 Bach keyboard works**, with **400 movements**, two Anna
  Magdalena Notebook collections and licensed manuscript artwork. Opening Johann Sebastian
  Bach in the Catalogue now shows this curated profile instead of the generic work list.
- Every work has a Work detail with its artwork, composer, BWV/key, movement grid, the
  existing four learning states and a movement popup for state, practice time and history.
- Movement progress and practice are independent: each movement keeps its own state, session
  history and total time, while the work's overall progress is derived from its movements.
- The bundled MusicBrainz Bach duplicates were removed through the audited rebuild pipeline:
  **894 superseded records** removed, 5 artwork-source records and 49 Notebook/appendix works
  retained, and no other composer touched. The canonical 200-work catalogue is unchanged.

### Repertoire

- Users add an **entire Work** to the Repertoire — never one movement at a time. A work is
  stored once and cannot be added twice.
- A Repertoire entry is the canonical work: its own artwork, composer, BWV and a state derived
  from its movements (To learn / Learning / Polishing / Performance ready).
- Opening the entry shows **exactly the same Work detail** as opening it from the composer
  profile: same artwork, composer information, movement grid, states and movement popup.
- Practice time shown for the entry is summed from its movement sessions; the row participates
  in stage filtering and "Recently practiced" sorting.
- Single-movement works (for example BWV 772) are one stable practice unit, so they get the
  same detail and tracking.
- Existing Repertoire pieces, practice history, progress, favourites, journal entries, badges,
  settings and backups are preserved. Movement progress and session links are additive
  Room 14→15 tables and backup format 10.

### 0.18 interface

- Continue-practicing hero on Home, a single-sentence goal rule and named reward states on
  Activity, composition artwork and stage progress in Library, consistent Studio tool labels
  and a Profile badge showcase.
- Weekly cosmetic rewards unlock as soon as the configured goals are met, and five visual-QA
  defects from the 0.18 redesign are fixed.

## Verification

- RELEASE host gate: `scripts/verify-release.sh` — **PASS** (clean build, 161 s at `4be2d8d`).
- `scripts/verify-fast.sh` — PASS; `scripts/verify-integration.sh` — PASS.
- Full JVM suite — **448 tests, 0 failures**; lint 0 errors.
- Instrumentation on a disposable API 36 emulator — **12/12**
  (`BachMovementTest`, `BachRepertoireUiTest`).
- Bach catalogue audit, canonical catalogue audit, curated catalogue/composer checks,
  migrations v1→v15 and backup fixtures — PASS.
- Visual QA: Gold, Olive, Rose and Slate in light and dark, Repertoire rows and the Work
  detail inspected.
- Signed release APK verified: versionCode **18**, versionName **0.18.0**, **not debuggable**,
  **not testOnly**, certificate SHA-256
  `53eface4978f03dd7f0d7f1eb97ab94eed97055fe04a2a0fab9a7f280141d59e` (trusted identity).

## Install and upgrade

The APK keeps application ID `com.opus.piano`, the database identity `opus.db`, backup format
compatibility and the previous signing identity, so a normal in-place upgrade is expected.
Do not uninstall or clear app data to work around a signing warning.

- File: `Gould-0.18.0-release.apk`
- Size: 54,023,327 bytes (about 51.5 MiB)
- SHA-256: `70e77ef8234146712168cd7210c933fb9f71281487e38a2b8e0a9688a524d8a6`

## Known limitations

- Published as a **pre-release**; not a Stable release.
- Owner physical-device acceptance on the Galaxy A55 was not performed by an agent.
- iOS is not part of this Android release; the unsigned iOS CI build passes.
- Achievement/statistics coverage for movement-only Bach work practice follows the existing
  journal rules; movement sessions count as normal practice sessions.

See [Repertoire work integration](../planning/gould-0.18/REPERTOIRE-WORK-INTEGRATION.md),
[Bach catalogue audit](../planning/gould-0.18/BACH-CATALOGUE-AUDIT.md) and
[visual QA](../planning/gould-0.18/VISUAL-QA.md).

created by stokonn with love <3
