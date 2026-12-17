# Chopin composer profile and curated catalogue

Date: 2026-12-10
Branch: `gould-0.18-ui-fixes` (uncommitted source changes)
Scope: post-release addition to the Gould 0.18 line. No APK, tag or GitHub Release is produced by
this work.

## Purpose

Give Frédéric Chopin the same curated composer profile as Johann Sebastian Bach: the existing
portrait hero with the name overlaid and the favourite star, biography and essentials, collection
cards, a complete Works catalogue grouped by genre, and the shared Work detail with its movement
grid, four learning states, popup and practice history. Chopin must be *content*, not a second UI.

## Architecture — one data-driven pipeline

The Bach catalogue was already JSON-driven (`app/src/main/assets/bach/bach-catalogue.json`) but
its Kotlin model and screens were named for Bach. That pipeline is now composer-agnostic:

* `data/catalogue/ComposerCatalogue.kt` (replaces `BachCatalogue.kt`) parses any catalogue asset:
  composer identity, asset directory, sets, works (identifiers, publication state, attribution,
  movements), collections and artwork. `BachWork`/`BachCatalogue` remain type aliases so existing
  Bach call sites and tests stay source-compatible.
* `ComposerCatalogues` loads both assets once per process and resolves a composer, a work, its
  owning catalogue, or a collection by id.
* `ui/ComposerCatalogueScreens.kt` (replaces `BachScreens.kt`) renders the profile sections,
  collection screen and Work detail from a `ComposerCatalogue`. `CatalogueWorkScreen` is the one
  Work detail used by the composer profile, the Repertoire row and the collection screen.
  `BachWorkScreen` / `BachCollectionScreen` are thin aliases for existing tests.
* `DiscoverScreen` renders the curated sections for whichever composer the loaded catalogue names;
  all other composers keep the MusicBrainz-backed artist page unchanged.
* `RepertoireScreen` resolves a curated Work through the registry, so Chopin repertoire entries
  show the same derived state, artwork and shared Work detail as Bach.
* Collections render two per row (Bach's two cards render exactly as before), and the collection
  subtitle/source label are catalogue data rather than Bach-specific copy.
* The manual practice-session dialog now accepts any whole number of minutes (1–1440) in addition
  to the presets; movement practice is not limited to a fixed duration.

No Bach content or visual layout was changed. No Room schema, migration, backup format or
user-data table was touched.

## Catalogue content

Source of truth: `scripts/build_gould_chopin_catalogue.py` →
`app/src/main/assets/chopin/chopin-catalogue.json`. Checker:
`scripts/check_gould_chopin_catalogue.py`; regression tests:
`scripts/test_gould_chopin_catalogue.py` and
`app/src/test/java/com/opus/piano/data/catalogue/ChopinCatalogueTest.kt`.

| Measure | Value |
| --- | --- |
| Works | 124 |
| Movements (individually trackable units) | 202 |
| Confirmed attribution | 111 |
| Probable | 1 |
| Uncertain / incomplete | 8 |
| Doubtful | 3 |
| Disputed / spurious | 1 |
| Published during Chopin's lifetime | 64 |
| Published posthumously | 12 |
| Without an opus number | 48 |
| Collections | 4 (14 entries) |
| Works with bundled, provenance-verified artwork | 17 |
| Works using the neutral placeholder | 107 |

Groupings follow the documented publications: `Op. 28` is one Work with 24 preludes, Opp. 10 and
25 are one Work each with 12 études, the four Ballades are four separate Works, and the three
piano sonatas are three separate four-movement Works. Posthumous and doubtful works are explicitly
marked and never counted as confirmed.

Identifiers use Op., KK, B. and WN where they apply; a work keeps every identifier it legitimately
has (`identifiers`), and `catalog` is the displayed primary identifier. Internal ids are stable
(`chopin-…`) and independent of titles.

Categories: ballades, études, impromptus, mazurkas, nocturnes, polonaises, preludes, rondos,
scherzos, piano sonatas, waltzes, variations, fantasies, other piano works, piano concertos,
concertante works, chamber music, songs. Chamber and orchestral works are included, not silently
omitted.

## Sources and provenance

* The Fryderyk Chopin Institute catalogue (chopin.nifc.pl).
* Chopin National Edition (Wydanie Narodowe) and its WN numbering.
* Krystyna Kobylańska, *Chopin: Thematisch-bibliographisches Werkverzeichnis* (KK).
* Maurice J. E. Brown, *Chopin: An Index of His Works in Chronological Order* (B.).
* Wikipedia, "List of compositions by Frédéric Chopin by genre" and "by opus number".
* IMSLP first-edition and manuscript records for the bundled artwork.

Artwork is never invented. Works reference the already bundled, SHA-256 verified Chopin artwork in
`app/src/main/assets/catalogue/artwork/manifest.json`; the builder maps an artwork record by its
opus number and the checker rejects an artwork whose stated opus differs from the work. Works
without verified artwork use the existing neutral staff-lines placeholder. The composer hero uses
the existing bundled Chopin portrait (`catalogue/portraits/manifest.json`).

Collections are documented publications/albums, not editorial inventions: Hexameron (1839),
Album de pianistes polonais (1841), Six morceaux de salon (1841) and posthumous first editions
(1855+). The posthumous collection card uses the bundled first-edition scan of the
Fantaisie-Impromptu, which the collection itself lists.

## Verification actually run

* `python3 scripts/build_gould_chopin_catalogue.py` — wrote 124 works, 202 movements, 4
  collections, 14 entries.
* `python3 scripts/check_gould_chopin_catalogue.py` — PASS (124 works, 111 confirmed).
* `python3 -m unittest scripts/test_gould_chopin_catalogue.py` — 16 tests, OK.
* `scripts/verify-fast.sh` — FAST PASS; affected module compilation, full JVM unit suite and all
  fast static checks, including the Bach and Chopin catalogue checks and audits.
* Mandatory release command `clean assembleDebug testDebugUnitTest assembleDebugAndroidTest
  lintDebug` — BUILD SUCCESSFUL; 463 JVM tests, 0 failures.
* `./gradlew :app:compileDebugAndroidTestKotlin` — builds, including `ChopinCatalogueUiTest` and
  the screenshot harness `ChopinVisualQaTest`.
* `ChopinCatalogueUiTest` and `ChopinVisualQaTest` were **not executed**: both API 36 and API 37
  emulator images crash during guest boot on this host (KVM and TCG). See
  `build/reports/gould-0.18-qa/EMULATOR-UNAVAILABLE.txt`. No visual conclusion is claimed.

## Studio integration and generic bundle cleanup

* The shared Work detail now has **Add to Studio** for any curated Movement (Bach and Chopin). It
  queues a normal Studio part carrying the canonical Work and Movement ids, never a Piece or a
  second Work. Re-queueing selects the existing part; the queue supports selecting, reordering,
  removing and undo like library pieces.
* Completed Studio sessions write one `movement_session_links` row per queued Movement with that
  part's own credited time. Room v15 → v16 changes only that table (composite
  `(sessionId, movementId)` identity plus `durationMillis`); existing links keep their session
  duration, and old backups are normalized on import. Movement history and Work totals are
  per-movement, and a multi-movement session remains one journal entry.
* The generic bundle rebuild removed 22 demonstrably superseded Chopin records (563 → 541
  Chopin-credited works) while keeping artwork sources, movement-level records, arrangements and
  uncertain works. See `CHOPIN-CATALOGUE-AUDIT.md`; both audits pass and `verify-fast` now runs the
  Chopin audit.

## Remaining limitations

* The catalogue is broad but not a critical edition: works survive only where they are documented;
  lost works are not invented as entries.
* A few early/fragmentary works carry `uncertain` confidence and are shown with that label.
* Czech UI is complete for the shared labels; biographies are shown in English with the existing
  "biography is shown in English" note, because no verified Czech biography was authored.
* Visual/theme/responsive QA and emulator installation remain unexecuted on this host; owner
  physical-device acceptance is separate and was not performed.

created by stokonn with love <3
