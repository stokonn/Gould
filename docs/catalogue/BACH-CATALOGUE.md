# Bach catalogue, composer profiles and work movements

Owner-requested feature (2026-12-09) developed on top of `f6102f9` on branch
`gould-0.18-ui-fixes`. The three owner-provided reference screens (Czech UI: composer page, work
detail and the movement popup) are kept in private owner records and are not
published in the repository.

## Scope

- Curated catalogue of **200 J. S. Bach works**, the **Notebook for Anna Magdalena
  Bach 1722** and **1725** as separate collections, and 400 movements across
  16 work groups.
- Reusable composer profile content below the **unchanged** existing artist header
  (portrait, name over the image, favourite star): about text, essentials,
  collections and a two-column work grid.
- Work → movement hierarchy. Movements are learning units, never repertoire
  entries. Work detail shows artwork, aggregate state counts and a four-column
  movement grid; a movement opens a popup (dialog ≥ 600 dp, bottom sheet on
  phones) and never navigates.
- Four user-set learning states only: To learn, Learning, Polishing, Ready. No
  percentage mastery is stored or displayed. Every movement keeps its own state,
  practice time and history; practice sessions remain in the journal through the
  existing `OpusRepository.complete` path.

## Data and architecture

- `app/src/main/assets/bach/bach-catalogue.json` (129 KB) is read-only reference
  data shipped like the artwork manifest. It is parsed by
  `data/catalogue/BachCatalogue.kt` and never copied into Room.
- The shipped MusicBrainz bundle no longer carries a generic duplicate of these
  works: `scripts/audit_bach_catalogue.py` identified 894 superseded Bach records
  and the reviewed rebuild removed them (6,318 → 5,424 Bach works), keeping the 5
  artwork sources, every Anna Magdalena Notebook work and all other composers.
  See [BACH-CATALOGUE-AUDIT.md](BACH-CATALOGUE-AUDIT.md).
- Manifest fields: stable id, title, BWV, group/set, key, type, instrumentation,
  attribution confidence (`secure` / `attributed` / `doubtful`), arrangement flag
  and model, original title, movements (id, number, title), collections and
  collection entries (number, composer, BWV, confidence, optional linked work).
- Only **user data** is persisted: `movement_progress` (movementId, workId,
  status, updatedAt) and `movement_session_links` (sessionId, movementId, workId,
  FK to `sessions` with CASCADE). `Movements.kt` holds the entities, DAO and
  `MovementRepository` (`progress`, `sessions`, `setStatus`, `addSession`).
- Room **migration 14 → 15** only creates the two new tables; exported schema
  `app/schemas/com.opus.piano.data.OpusDatabase/15.json`. No existing table or
  migration is rewritten.
- Backup format **10 / journalSchema 15** adds a signed `movements` section
  (progress + links). Versions 5–9 remain importable; tests that downgrade a
  current export to v5/v6 drop the `movements` section explicitly.
- `OpusRepository.complete` now returns the created session id so a movement popup
  can link the session without duplicating time or history.

## Provenance and images

- Titles, BWV numbers, movement lists, keys and attributions were compiled from
  the public BWV catalogue listings, the Wikipedia BWV keyboard/lute list, the
  Anna Magdalena Notebook article and IMSLP / Bach-Cantatas movement lists.
  Concerto transcriptions are marked `arrangement: true` with the source model
  named; doubtful notebook entries name their composer (Petzold, C. P. E. Bach,
  Couperin, Böhm, Stölzel, Hasse, J. C. Bach, Unknown).
- Notebook scans are public-domain files from Wikimedia Commons, verified through
  the Commons API, stored at `assets/bach/amb-1722.jpg` and `amb-1725.jpg` with
  licence and attribution shown on the collection screen.
- Work artwork reuses the existing bundled artwork manifest by BWV (BWV 846, 829,
  988, …); no image ids are guessed. Works without artwork get a neutral staff
  placeholder, never a broken image.

## UI

`ui/BachScreens.kt` adds `bachComposerItems`, `CollectionCard`, `WorkCard`,
`BachCollectionScreen`, `BachWorkScreen` and `MovementPopup`. `DiscoverDetailScreen`
receives `openWork` / `openCollection`; the Bach sections replace the generic
artist works list only for the Bach composer id
`24f1766e-9635-4d58-a4d4-9413f9f98a4c`, so other composers are unchanged. Routes
`BACH_WORK` / `BACH_COLLECTION` are wired in `AppNavigation.kt` / `OpusApp.kt`,
services in `AppContainer.kt`. 60 new strings exist in English and Czech.

Visual checks on a disposable API 36 emulator (screenshots in
`build/reports/gould-0.18-qa/final/`):

- `bach_profile_top/collections/works` — header untouched, bio, essentials,
  notebook cards and 2-column work grid.
- `bach_work_detail`, `bach_goldberg_detail/grid` — artwork, aggregate counts,
  2- and 31-movement grids in four columns.
- `bach_movement_popup`, `bach_popup_edit_states`, `bach_popup_saved` — sheet
  header, state chip, independent state bar, totals, history, state change and a
  saved 30-minute session reflected immediately.
- `bach_work_after_progress` — grid and counts update after closing the sheet
  (1/2 started, one Learning).
- `bach_collection_hero` — notebook scan, description, manuscript metadata and
  entries.
- Light and Nocturne palettes checked; short state labels keep the four-column
  count row readable at default font scale.

## Verification (executed 2026-12-09)

- `python3 scripts/build_gould_bach_catalogue.py` → 200 works, 400 movements,
  2 collections, 53 entries.
- `scripts/check_gould_bach_catalogue.py` → PASS; `scripts/test_gould_bach_catalogue.py`
  → 12/12 pass.
- `BachCatalogueTest` (JVM) → 10/10 pass; `:app:compileDebugKotlin`,
  `:app:compileDebugAndroidTestKotlin` successful.
- `scripts/verify-fast.sh` → **FAST PASS 25 s** (compilation, JVM tests, all static
  checks including localization, migrations, backup fixtures, UI literals and the
  new catalogue checks); audit line appended to `verification-audit.jsonl`.
- Instrumentation on the disposable API 36 emulator: `BachMovementTest` **6/6
  pass** (stable ids, per-movement states, aggregation, idempotence, session link
  and journaling, deletion keeps unrelated sessions).
- `StudioBackupTest.historicalV5…` and `historicalV6…` pass after dropping the
  `movements` section in those downgraded fixtures.
- **Pre-existing failures, reproduced at `f6102f9` with this work stashed:** four
  `StudioBackupTest` media-archive tests (`MediaBackupRepository.rows` rejects the
  fixture audio) and
  `Stage3bBackupTest.fullV5PreservesIdentitiesJournalRawArchivesAndAllowlistedPreferences`
  (journal hash includes `sessionTitle` while the v5 fixture predates it). Left
  unfixed and reported; they are outside this feature.

## Limitations

- All changes are local and uncommitted; nothing was pushed, merged to `main`,
  tagged or published. The owner's physical phone was not touched.
- Instrumentation ran only on the disposable emulator, so real-device rendering,
  font scaling and accessibility acceptance remain owner checks.
- The catalogue is curated, not exhaustive; attribution confidence and
  arrangement flags are preserved but a scholarly review of individual BWV
  attributions was not performed.
- Work progress is derived from movement states only; it is not a practice-time
  percentage.

created by stokonn with love <3
