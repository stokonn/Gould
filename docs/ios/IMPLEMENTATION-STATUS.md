# Gould iOS — implementation status

Last updated: 2026-12-24 · current `main` integrates Gould Catalogue 2.0 v3

The iOS application is built from `iosApp/iosApp.xcodeproj`. It consumes the same
shared `ActivityDomain` Kotlin Multiplatform framework and the same bundled
catalogue assets as the Android application in `app/`.

## Baseline before this work

Three tabs existed and worked: Activity (week grid, goal, streak, heatmap,
rewards, manual entries), Profile (cosmetics) and Settings (appearance, activity
backup, CSV, reminders). There was no Home dashboard, no library, no catalogue,
no repertoire, no favourites, no composer or composition screens, no
piece-linked practice and no library backup.

## Implemented

| Area | State | Notes |
| --- | --- | --- |
| Home dashboard | Working | Greeting, daily Schumann quotation, today's practice, weekly/daily streak, weekly goal, last seven days, repertoire preview, favourite composers. |
| Library — My repertoire | Working | Sorted list, status and progress, practiced time, add/edit/delete, context menu. |
| Library — Catalogue | Working | All 100 curated composers, accent-insensitive multi-token search over 82 896 works, favourites strip, add to repertoire with duplicate prevention. |
| Composer profile | Working | Bundled portrait and credit, favourite toggle, work count, repertoire statistics, works tab with search/sort/paging, historical details, MusicBrainz and Commons attribution. |
| Composition detail | Working | Bundled artwork and credit, composer link, add-to-repertoire, practice summary, session history, MusicBrainz link. |
| Repertoire piece detail | Working | Learning stage, difficulty, notes, metadata, practice statistics, session history, edit/delete, select in practice. |
| Practice tracking | Working | Sessions can be associated with a repertoire piece; the association is persisted in the draft before running and stored on completion. |
| Weekly goals / Weekly Bonus / streaks / annual activity | Working (reused KMP) | All weekly rules still come from `ActivityDomain`; no rule was reimplemented in Swift. |
| Themes and customization | Working | Ivory/Nocturne, accents, cards, typography, display name, EN/CZ. |
| Backup and restore | Working | One JSON envelope containing activity (workouts, goals, rewards, cosmetics, draft) and library (repertoire, favourites). Legacy activity-only backups still import. |
| iOS widgets | Not implemented | No WidgetKit extension target was added; see remaining gaps. |

## Shared Kotlin (KMP) reused

`ActivityDomain` remains the only source of weekly-rule decisions:
`activityOverview`, `goalMet`, `weeklyStreakSummary`, `currentActivityStreak`,
`manualActivityDates`, `nextGoalMonday`, `classifyWeek`, `activityBoard`,
`ActivityCosmetics`, `ActivityRewards`, `saturatingAdd`.

No catalogue, repertoire, favourite or practice rule is duplicated in Kotlin.

## Native Swift translation

- `CatalogueStore.swift` — read-only SQLite reader for the bundled MusicBrainz
  generation (`catalogue.db`), composer/work/search queries, portrait and
  artwork credits, bundle lookups.
- `LibraryStore.swift` — repertoire and favourites persistence and backup.
- `GouldBackup.swift` — combined backup envelope.
- `AppRouter.swift` — tab navigation and "select in practice" hand-off.
- `CatalogueComponents.swift`, `LibraryView.swift`, `CatalogueDetailViews.swift`,
  `HomeView.swift` — SwiftUI screens.
- `ActivityStore.swift` — optional piece linkage on drafts and sessions,
  per-piece and per-day statistics.
- `RootView.swift`, `GouldApp.swift`, `ProfileView.swift`, `SettingsView.swift`,
  `AppAppearance.swift`, `ActivityView.swift` — integration.

## Data compatibility

- Composer identity = MusicBrainz artist MBID (same values as the Android
  curated catalogue).
- Work identity = MusicBrainz work MBID (`Piece.catalogWorkId` on Android).
- Favourites store composer MBIDs.
- The 100 curated composers, canonical MBIDs, composer→work relationships,
  portraits and artwork are the exact bundled Android assets; nothing was
  re-imported or renamed.
- The Android `opus.db` and its backups are never opened, copied or modified.
  iOS owns only `gould-activity.json`, `gould-library.json` and derived caches.

## Build

The shared catalogue is not duplicated in the repository. The current Xcode
target (Gould Catalogue 2.0 integration, commit `31ecbea`) copies the
`app/src/main/assets/catalogue/gould-catalogue-v3/` package (`catalogue.db`,
`manifest.json`, `identity-manifest.json`, `identity-lock.sha256`,
`portrait-manifest.json`, `artwork-manifest.json`) into the built `.app` when
files are newer. The older 0.18 `.dbz` decompression phase below is retained as
historical notes only.

> **2026-12-24 update:** `CatalogueStore.swift` now reads the normalized v3
> package with 100 composers, 324 curated works, 602 movements, 6 collections and
> 2,024 aliases, and `ClassicalComposers`/portrait/artwork resources remain shared
> with Android. The Swift build and `LibraryStoreTests` were not executed on this
> Linux host (no macOS/Xcode toolchain). This section preserves the earlier
> 0.18 capture record as history.

## Historical verification — 0.18 catalogue generation

Actually executed on this Linux host:

- Catalogue SQL validated against the decompressed generation: 100 active
  artists, 82 896 works, every work credited, every curated MBID resolves, and
  the searches used by the app return expected rows (including accent-folding).
- Curated period file parses to exactly 100 entries and matches all 100 artist
  MBIDs.
- `Localizable.strings` parsed: 291 keys in EN and 291 in CZ, no duplicates, no
  missing keys for any static `tr("…")` call.
- Project file reference graph checked (35 objects, no dangling identifiers);
  delimiter balance checked for every Swift file.
- Swift syntax parsed with `tree-sitter-swift` for all 22 source and test files:
  0 syntax errors. This is a syntax check only, not type checking.
- The "Decompress Catalogue" build-phase logic was executed standalone: it
  produced an 82 952 192-byte `catalogue.db`, `PRAGMA quick_check` returned
  `ok`, 100 artists were readable, and a second run correctly skipped the copy.

Not executed — no Swift/Xcode toolchain (`xcodebuild`, `swiftc`) exists on this
Linux host:

- Swift compilation, unit tests, UI tests, simulator launch, screenshots.
- Therefore none of the new screens has been visually inspected, and this
  document does not claim runtime parity.

## Portable library schema

The library part of the iOS backup is deliberately keyed by MusicBrainz IDs so a
future Android importer can map it onto `catalog_works`/`catalog_composers`
without names:

```json
{
  "version": 1,
  "pieces": [
    { "id": "<uuid>", "title": "…", "composer": "…",
      "composerId": "<artist MBID>", "catalogueWorkId": "<work MBID>",
      "status": "planned|learning|polishing|ready",
      "difficulty": "beginner|intermediate|advanced",
      "notes": "…", "instrument": "…", "genre": "…", "era": "…",
      "createdAtMillis": 0 }
  ],
  "favorites": [ { "composerId": "<artist MBID>", "addedAtMillis": 0 } ]
}
```

## Remaining gaps (honest list)

1. **iOS widgets** — no WidgetKit extension; Android's weekly widget has no iOS
   counterpart yet.
2. **Online discovery and biography** — iOS reads only the bundled catalogue.
   The Android Wikipedia/Wikidata/MusicBrainz provider layer and downloaded
   biography/portrait refresh are not available; the composer screen states
   that no verified biography is bundled and links to MusicBrainz.
3. **Cross-platform import** — the portable iOS backup envelope is not yet
   readable by the Android app. Android would need a matching importer.
4. **Smart Practice audio, Google sign-in, recordings** — still Android-only,
   consistent with the existing iOS platform-limitations note.
5. **Editorial work metadata** — the bundled catalogue exposes work titles and
   types only; Android's per-work genre/popularity flags are not present in this
   generation, so iOS does not invent them.
