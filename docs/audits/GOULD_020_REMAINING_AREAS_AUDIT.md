# Gould 0.20.0 — Remaining Four Areas Technical Audit

- Date: 2026-12-29
- Repository: `stokonn/Gould`
- Application ID / namespace: `com.opus.piano`
- Target development version: `0.20.0` (code 20)
- Audit baseline: `main` at `4cc3b0053123b56416edb34e960779b5c143bd66`
- Scope: investigation and recommendations only. No product implementation was performed.

## Evidence labels used in this report

- **VERIFIED (source):** read directly from current repository source or bundled data.
- **VERIFIED (data):** measured by read-only queries against bundled SQLite/JSON assets.
- **PRIOR DOC:** stated in existing documentation and not independently re-proven at runtime.
- **ASSUMPTION:** technical inference that needs confirmation.
- **RECOMMENDATION:** proposed implementation direction.
- **OWNER QUESTION:** needs a product decision before implementation.
- **NOT VERIFIED:** could not be confirmed without running the application or external services.

No build, APK, emulator, instrumentation test, or UI screenshot run was performed for this audit. The app was not executed. All runtime conclusions below are source-traced unless marked otherwise.

---

## 1. Executive summary

1. **The bundled catalogue is much smaller than old artwork documentation implies.** The v3 catalogue contains **100 composers, 324 works, 602 movements, 34 work sets, and 6 collections**. Only Bach (200 works) and Chopin (124 works) currently have works. The old `docs/catalogue/artwork-coverage-report.json` target denominator of 82,890 works is a 0.18-era generic catalogue number and is stale for 0.20.
2. **Only 22 of 324 curated works have reachable individual artwork.** The artwork manifest has 76 entries and 75 WebP files. Of those, **22 entries use canonical work CIDs** and are reachable by the current loader; **54 use legacy IDs that `identity-manifest.json` itself marks unresolved**, and the test explicitly treats them as "never shown". Current reachable coverage is **22/324 = 6.79%** (17 Chopin, 5 Bach), not 76 covered works. The other **302 works always show the generic staff-lines/music-note placeholder**, because every call site passes `fallbackToComposer = false`.
3. **The artwork infrastructure is sound but needs policy changes, not a new system.** The existing manifest → SHA-256 → sampled WebP decode → LRU cache pipeline is a good foundation. Work is needed in coverage, fallback policy, attribution display, size strategy, and coverage reporting. All 54 unresolved images should not be treated as coverage.
4. **Goldberg Variations has no Goldberg-specific route bug in the current source with canonical IDs.** The canonical path is: `pieces.catalogWorkId` → `ComposerCatalogues.work()` → `Routes.BACH_WORK` → `CatalogueWorkScreen`. A saved piece added with the canonical CID or `bach-bwv-988` resolves correctly. The real routing gap is that `RepertoireScreen` maps only `piece.catalogWorkId` and ignores the 0.18 identity-link evidence (`linkedWorkIds`). If that stored ID is missing, renamed, or stored only in identity evidence, the row falls back to `CompositionScreen`, where the composer name opens the Bach composer profile. That is the most plausible data-dependent path to the reported behavior. It must be confirmed on the owner's data. There is no cycle-profile destination in the app today.
5. **The C-sharp-minor Nocturne problem is mainly a data-model problem.** Chopin's multi-Nocturne opuses (for example Op. 27) are stored as one work containing two "movements". Separately, standalone works such as Nocturne no. 20 in C-sharp minor have zero rows in `movement`; the UI synthesizes one practice unit with a non-CID ID and still labels the section "Parts", showing "Part 1 of 1". These are two different causes: opus flattening and zero-movement single units. Across the catalogue, **165 works have zero movement rows** and all of them get synthetic single units; **159 works have more than one movement; none has exactly one movement row**.
6. **“Vaše cvičení” is not in the canonical curated work profile.** The literal string `msg_your_practice_e682` is used only in `CompositionScreen.kt:120`, which is the general saved-piece detail screen. `CatalogueWorkScreen` (the canonical curated work detail) has no such card. This is the biggest scope ambiguity for Area 3. The audit documents both screens and proposes a redesign for `CompositionScreen`, plus the constraints if the owner means `CatalogueWorkScreen`.
7. **The “Your practice” section has clear duplication and hierarchy problems.** In `CompositionScreen`, learning status appears above and inside the "Your practice" card; the Practice action appears twice; history links appear twice; two cards ("My Practice" and "Your practice") split tightly related state. The section is also missing attribution between summary sessions and the history destination: `history(personal.id, sourceId)` always navigates to `HISTORY_PIECE` when `personal.id != null`, so the `catalogId` branch is effectively unused from this screen.
8. **The catalogue filter square frame is verified and easy to remove.** `CatalogueFilterButton` calls `FilterCategory(iconOnly = true)`. `FilterCategory` always wraps the control in a `Surface` with a 1 dp border and a surface fill. Repertoire's matching control is a bare `IconButton` with `Icons.Outlined.FilterAlt`. The frame is the `Surface`, not the icon or `IconButton`.
9. **Recommended order:** Area 4 (isolated filter fix) → Area 2 (identity/navigation fix, because work identity is a prerequisite for trustworthy artwork and practice presentation) → Area 3 (work-profile practice redesign, after deciding which screen) → Area 1 (largest content/licensing effort; can start sourcing in parallel but should ship after identity and reporting are corrected).
10. **No schema migration is required for Area 4 or the immediate Area 2 navigation fix.** Area 1 needs no database schema change. Area 3 can preserve all existing tables. Any future split of opus "super-works" into separate works would be a catalogue-content migration with personal data implications and must not be done as a casual UI fix.

---

## 2. Current architecture overview

### 2.1 Catalogue source and identity

**VERIFIED (source/data):**

- The production catalogue is read-only `app/src/main/assets/catalogue/gould-catalogue-v3/catalogue.db`, installed into app files by `GouldCatalogueStore` after hash/schema/count/foreign-key/FTS validation. `GouldCatalogueStore.kt` is the single production store.
- `catalogue_entity` has four kinds only: `composer`, `work`, `collection`, `movement`. Counts: 1032 entities (100 + 324 + 6 + 602).
- `legacy_identity` has 2024 rows mapping old IDs and MusicBrainz IDs to canonical CIDs. Resolution is exact by `(kind, legacy_id)` and only for `resolution_status = verified`.
- `work_set` and `work_set_member` group works for composer-profile headings. A **set is not an entity**: it has no CID, no `catalogue_entity` row, no route, and no profile. `set_id` is a stable text key such as `bach:set:goldberg`.
- `collection` is a first-class entity with entries and optional image. Collections are manuscript/source groupings, not cycles.
- `work.composer_cid` links work to composer. `movement.work_cid` links movement to work. There is no other parent/child entity table.
- `ComposerCatalogue.loadFromStore()` builds `ComposerCatalogue` objects for every composer from the v3 snapshot. Legacy JSON files `app/src/main/assets/bach/bach-catalogue.json` and `.../chopin/chopin-catalogue.json` still exist and are parsed by tests, but production reads the v3 database. Their code comment says the JSON parser is retained only for historical asset tests.

### 2.2 Assets

- Composer portraits: `app/src/main/assets/catalogue/portraits/*.webp` plus `gould-catalogue-v3/portrait-manifest.json`; loaded by `BundledPortraits`.
- Work artwork: `app/src/main/assets/catalogue/artwork/*.webp` plus `gould-catalogue-v3/artwork-manifest.json`; loaded by `BundledCompositionArtwork`.
- Collection images: stored separately under `assets/bach/amb-1722.jpg`, `assets/bach/amb-1725.jpg`, and one work artwork path reused by a Chopin collection. Loaded directly with `AssetManager` in `CatalogueCollectionScreen` and `ComposerCatalogueScreens`.
- Work artwork is **not stored in `catalogue.db`**, not in `opus.db`, not downloaded, and not in backups. It is an APK asset referenced by manifest.

### 2.3 Personal data and practice

- Room database `opus.db`, schema version 16, `com.opus.piano.data.OpusDatabase`.
- Personal work references: `pieces.catalogWorkId` (optional, unique index) plus versioned link evidence in `personal_catalogue_identities` / anchors. `CatalogueRepertoire.catalogueWorkIds()` reads the link evidence.
- Curated movement progress: `movement_progress(movementId, workId, status, updatedAt)`.
- Curated movement sessions: `movement_session_links(sessionId, movementId, workId, durationMillis)` linked to normal `sessions` rows. `MovementRepository.addSession()` creates a normal `PracticeSession` with `pieceId = null` and a movement link.
- Backups: current writer in `BackupRepository.kt` is structured `goldberg-backup` version **10**, `journalSchema: 15`, with a `movements` section since version 10. Version 11 is approved for the separate customization work but is not present in this tree. **No backup format change is proposed by these four areas.**

### 2.4 Navigation

- `AppNavigation.kt` defines `REPERTOIRE`, `PIECE`, `DISCOVER_ENTITY`, `BACH_WORK`, `BACH_COLLECTION`, history, etc. There is no cycle/set route.
- `OpusApp.kt` wires:
  - `RepertoireScreen(... openBachWork = { nav.navigate("bach/work/$it") })`
  - `DISCOVER_ENTITY` → `DiscoverDetailScreen(... openWork = { nav.navigate("bach/work/$it") }, openCollection = ...)`
  - `BACH_WORK` → `CatalogueWorkScreen(id, back, openStudio)`
  - `PIECE` → `CompositionScreen(pieceId, ...)`
- `DiscoverScreen.openEntity()` sends curated work/arrangement results directly to `openCuratedWork`; otherwise generic `DISCOVER_ENTITY`.
- `DiscoverDetailScreen` has an automatic redirect: if its `id` resolves to a curated work, `LaunchedEffect` calls `openWork(it.id)`. This is why a direct `DISCOVER_ENTITY` link for a curated work becomes `BACH_WORK`.

### 2.5 Design system

- `JournalSpace`: tiny 4, small 8, medium 16, page 20, large 28, touch 48 dp.
- `OpusTheme`: Ivory/Nocturne, Cormorant Garamond headings and Inter body, card styles through `journalCardTokens()`.
- Reusable: `JournalCard`, `JournalCardSurface`, `JournalCardButton`, `JournalPrimaryButton`, `JournalSecondaryButton`, `JournalTextButton`, `SessionRow`, `CatalogBack`, `Choice`, `PieceEditor`, `PieceRowContent`, `StateBadge`, `StateCount`, `MovementPopup`.
- `JournalCardSurface` uses active card style tokens for fill, border, shape, elevation.

---

## 3. Area 1 — Individual catalogue work images

### 3.1 Current behavior

**VERIFIED (source):**

- Every `CuratedWork` built from the v3 store receives `artworkWorkId = work.cid` in `ComposerCatalogue.buildCatalogue()` (around lines 307–324). The field is effectively non-null for every production work.
- Every visible composition image uses `CompositionArtwork(...)`:
  - `CatalogueWorkScreen` hero.
  - `CompositionScreen` saved-piece hero.
  - `MovementPopup` thumbnail.
  - Repertoire row thumbnail.
  - `DiscoverDetailScreen` generic work hero.
  - `DiscoverComponents` offline/recent and catalogue row thumbnails.
  - `BalancedHome` continue hero.
- `CompositionArtwork` loads `app.bundledArtwork.bitmap(workId)` on `Dispatchers.IO`. It decodes only if the asset's SHA-256 matches the manifest. It caches decoded bitmaps in an `LruCache(24)`.
- If no artwork resolves, it draws a themed gradient panel with staff lines and a music-note icon. The icon's content description is the work title or "work art unavailable".
- **All call sites pass `fallbackToComposer = false` (or omit it, default false).** No current screen uses the composer portrait as a work fallback. The KDoc says "a missing manifest ... falls back to composer portrait" but the actual code comment says no app call opts in. The code wins.
- `BundledCompositionArtwork` reads `gould-catalogue-v3/artwork-manifest.json` `works`, plus its `aliases` object. It does not read the catalogue database.
- Manifest entries are keyed either by a canonical `gould:work:<uuid>` CID or by a bare legacy ID. The loader does: `entries[workId] ?: aliases[workId]?.let { entries[it] }`. Alias values are CIDs. Therefore a CID lookup can only find a direct CID-keyed entry.
- Manifests also record author, credit, license, license URL, source URL, notes, SHA-256, bytes, dimensions. Entry lookup does not expose credit/license in the UI.
- `BundledCompositionArtwork.bitmap()` has a `maxSidePx` parameter, but `CompositionArtwork` never passes it. Every slot, including a 40–54 dp row thumbnail, decodes at the 768 px default. The cache is keyed by `id@maxSidePx`, so the capacity exists.

### 3.2 Quantitative coverage

**VERIFIED (data, 2026-12-29):**

| Measure | Value |
|---|---:|
| Works in v3 `catalogue.db` | 324 |
| Bach works / Chopin works | 200 / 124 |
| Manifest work entries | 76 |
| Manifest entries keyed by canonical work CID | 22 |
| Manifest entries keyed by bare legacy ID | 54 |
| Bare-key entries marked unresolved in `identity-manifest.json` | 54 of 54 |
| Distinct bundled artwork files | 75 |
| Reachable curated works by `entry(work.cid)` | 22 |
| Unreachable for curated works | 302 |
| Reachable coverage | **6.79%** |
| Reachable Bach coverage | 5 / 200 = 2.5% |
| Reachable Chopin coverage | 17 / 124 = 13.7% |
| Works with composer-portrait fallback | 0 |
| Works showing placeholder | 302 |

The 76 entries are not 76 covered curated works:

- 22 CID-keyed entries are reachable for current curated works: 17 Chopin, 5 Bach.
- 54 bare-key entries are listed as unresolved legacy work aliases in `identity-manifest.json`. The test comment says: "Retained licensed asset for a source work outside the curated scope; never shown." They are historical/outside-scope assets, not coverage for the current 324 works.
- One image file is shared by two legacy Moonlight entries (`11e7e520-...webp` for "Moonlight I. Adagio" and "Moonlight"). Both are among the 54 bare-key entries. It does not create an active duplicate for two curated works.
- There are **no active duplicate CID assets** among the 22 reachable works.

The active 22 works are:

- **Chopin (17):** `Allegro de concert in A major`, `Ballade no. 4 in F minor`, `Barcarolle in F-sharp major`, `Berceuse in D-flat major`, `Boléro in A minor`, `Fantaisie in F minor`, `Piano Sonata no. 2 in B-flat minor, "Funeral March"`, `Polonaise-Fantaisie in A-flat major`, `Scherzo no. 1 in B minor`, `Tarantelle in A-flat major`, `Three Nocturnes, Op. 15`, `Three Nocturnes, Op. 9`, `Three Waltzes, Op. 64`, `Two Nocturnes, Op. 27`, `Two Polonaises, Op. 40`, `Études, Op. 10`, `Études, Op. 25`.
- **Bach (5):** `English Suite no. 1 in A major`, `Goldberg Variations`, `Partita no. 1 in B-flat major`, `Partita no. 5 in G major`, `Prelude and Fugue in C major`.

`Goldberg Variations` currently has a reachable image. Most works, including both C-sharp-minor Nocturne entries and all works of other 98 composers, have no work image.

**Important coverage-document mismatch:**

- `docs/catalogue/artwork-coverage-report.json` is labelled `stage: gould-0.18`, generated 2026-12-08, with `totalValidCanonicalWorks: 82890`, `after.coveredWorks: 76`, and coverage 0.0917%.
- That report measures the old 0.18 generic catalogue and old manifest. It is historical evidence, not current 0.20 coverage.
- For 0.20, the local curated denominator is 324 and the true reachable numerator is 22. The report must not be presented as current coverage. A future implementation should append a dated 0.20 coverage report rather than rewriting the historical one.

### 3.3 Data flow

**VERIFIED (source):**

```
ComposerCatalogues.work(workId)
  -> GouldCatalogueSnapshot.resolve(workId, "work")
  -> buildCatalogue(): CuratedWork.artworkWorkId = work.cid
  -> CompositionArtwork(workId = work.artworkWorkId, ...)
  -> BundledCompositionArtwork.bitmap(workId)
       -> manifest.entry(workId): works[workId] or works[aliases[workId]]
       -> assets.open("catalogue/" + entry.assetPath)
       -> SHA-256 check
       -> decodeSampled(bytes, 768)
       -> LruCache(24)
  -> image, or composer portrait only if explicitly enabled, or staff-lines placeholder
```

Collection images use a different path: `CollectionCard` and `CatalogueCollectionScreen` decode the asset directly with `BitmapFactory`, without SHA-256 verification or the shared cache. That is existing scope; Area 1 is about works.

### 3.4 Root causes and gaps discovered

1. **Coverage accounting is misleading.** 76 manifest entries look like 76 covered works, but only 22 keys align with the 324 curated works. The remaining 54 are deliberately unresolved historical assets. The old coverage report also uses an obsolete denominator.
2. **No composer fallback is active.** The product now explicitly allows a composer portrait fallback, but the component defaults to no fallback and every screen disables it. `ComposerProfileHero`, cards, Repertoire rows, and search rows all show placeholders for 302 works.
3. **No artwork credit/license surface for works or bundled portraits.** The manifest stores provenance, but composition image display shows no credit. Bundled composer portraits are also shown without attribution in `ComposerProfileHero`, `BundledComposerAvatar`, and favorites. Many portraits are CC BY / CC BY-SA (24 CC BY-SA variants + 3 CC BY variants, plus some "No restrictions"; 66 Public domain; 3 CC0). Those licences require attribution. Using a composer portrait as a work fallback without attribution would create a licensing defect. This applies to existing portrait use too, not only fallback.
4. **Row decode size is larger than needed.** Every thumbnail requests the default 768 px. The decoder supports `maxSidePx`, so the fix is low-risk but not yet wired to slot size.
5. **Manifest/test policy blocks adding new images in a clean new structure.** The existing `scripts/fetch_composition_artwork.py` validates against `musicbrainz-core-20261205/catalogue.dbz` (which does not appear in the current checked-in assets), not directly against the v3 324-work database. Its script can validate licensing/Commons data, but the checked-in 0.20 pipeline needs a v3-aware coverage path. This is a tooling gap, not necessarily a runtime bug.
6. **No `work` image field in DB.** That is deliberate and good. Do not add image BLOBs or file paths to `catalogue.db` without need; the manifest keeps provenance outside the read-only catalogue and avoids database churn.
7. **Composer portraits cover 97 of 100 composers.** 3 have no portrait; they will still need the neutral placeholder, regardless of fallback policy.

### 3.5 Sourcing and licensing

**VERIFIED (manifest/script):**

- Existing 75 work assets: 73 `Public domain`, 3 `CC0` (by manifest count of 76 entries: 73+3). Sources are Wikimedia Commons file pages. The fetch script requires public-domain tokens (`public domain`, `pd-`, `cc0`, `cc-zero`, `no restrictions`), verifies live Commons metadata, rejects portrait wording/categories, rejects arrangements, checks work existence, and checks file hashes.
- Existing work images range 572–900 px wide, 205–1024 px high, 4,422–142,552 bytes; total 3,788,520 bytes for 75 files. Average is about 50.5 KB.
- Individual work images come from first-edition title pages, manuscripts, score pages, and similar public-domain material.

**Suitable sources (RECOMMENDATION):**

| Source | Suitability | Conditions |
|---|---|---|
| Wikimedia Commons | Best automated-first source; already used by script | Verify file-level licence live through MediaWiki API; require PD/CC0; reject portraits, arrangements, analysis, and non-PD photographs of editions; retain page URL, author, credit, licence, hash. |
| Institutional digital collections (national libraries, Bach Digital, Chopin Institute, Gallica/BnF, Library of Congress, IMSLP only as discovery) | Good for high-value works where Commons is thin | Treat as manual review. Do not bulk download. Check each item's rights statement; prefer PD scans/rights-cleared first editions; do not assume "publicly viewable" means redistributable. IMSLP files have individual licences and often cannot be bundled automatically. |
| Composer portraits (existing bundled set) | Allowed fallback by product requirement | Prefer PD or CC0. For CC BY / CC BY-SA, display attribution and licence link. ShareAlike must be reviewed before treating modified/cropped files as app-owned; attribution alone may not satisfy SA. Keep metadata unchanged. |
| Modern sheet-music covers / publisher scans | Mostly unsuitable | Modern editions are usually in copyright even when the composition is PD. Do not bundle without explicit licence. |
| AI-generated or generic decorative images | Not recommended as a work representation | Violates "actual work" intent and provenance expectations. |

**LICENCE WARNING:** public accessibility is not redistribution permission. The existing rule "only PD/CC0 work-specific documents" should remain the default for new work images. If the owner wants the composer portrait fallback now, the safest MVP is: use a bundled composer portrait only when its licence is PD/CC0 or when the UI displays attribution; for CC BY-SA, defer until legal review. Do not silently convert a portrait into a "work cover" without a visible label that it is a composer portrait fallback.

### 3.6 Offline architecture and performance

**VERIFIED (source/data):**

- Work artwork, composer portraits, collection images, and the catalogue database are bundled. The app is fully offline for local catalogue displays. The only online image path is `CataloguePortraits` for remote generic Discover portraits, not `BundledCompositionArtwork`.
- Adding 302 images at the current average (~50.5 KB) would add roughly **14–15 MiB** of APK asset bytes. This is an estimate, not a measured APK delta; cover scans can be larger. A 302-work fill would bring bundled artwork to roughly 16–17 MiB decimal before any thumbnail strategy.
- Current decoding: sampled to max side 768 and cached in a 24-entry LRU. At 768 px max, a worst-case portrait-aspect bitmap is roughly 768×1024×4 ≈ 3 MiB; typical images are smaller. A grid scrolling many works can churn the LRU and decode repeatedly.
- `CompositionArtwork` is called for thumbnails as small as 40×54 dp; passing a smaller `maxSidePx` (for example 256) for small slots would cut memory/CPU without changing assets. This is a recommendation, not implemented.
- Collection images bypass hash verification and LRU; not in scope unless collection consistency is requested.

**Offline impact conclusion:** the existing architecture can support every curated work offline without network dependencies. The cost is APK size and decode work, not connectivity.

### 3.7 Data integrity and maintenance

**VERIFIED (source/data):**

- Work artwork is keyed by canonical work CID in the manifest for all 22 reachable images. CID linking is safe and exact.
- The legacy key fallback is exact alias lookup through the manifest `aliases` object. It does not use title matching.
- `CompositionArtworkAssetsTest` allows unresolved legacy IDs and requires a `legacy_identity` row with `entity_cid IS NULL`. That is why 54 stale assets ship without a test failure. The test is internally consistent but does not measure current curated coverage.
- If a future v3 catalogue changes a work CID, any manifest key must be updated or an alias must be added. Adding a new generation should validate that every manifest entry is either a live CID/verified alias or explicitly listed as unresolved, and should fail on accidental title-only or ambiguous mapping.
- The test `everyArtworkWorkIdExistsInTheV3Catalogue` does not require manifest entries to be reachable by the runtime loader for current curated works. It accepts unresolved historical entries. Recommended new contract: separate `works` (reachable current entries) from a clearly documented archive list, or keep unresolved entries but report reachable vs archived counts explicitly.
- Attribution/licensing metadata can stay in the manifest alongside each asset. If work artwork uses attribution-required licences, the UI needs a provenance/credit view; currently no such UI exists for bundled work images.
- Future works added to `catalogue.db` gain `artworkWorkId = work.cid` automatically; they show a placeholder until a manifest entry for that CID is added. No schema change is needed.

### 3.8 Recommended solution

**RECOMMENDATION (phased):**

1. **Fix reporting first.** Produce a v3-aware coverage script/report that distinguishes:
   - current curated works with reachable CID artwork;
   - current works with valid manifest alias artwork;
   - unresolved historical entries (never shown);
   - works with no image;
   - works with portrait fallback vs placeholder.
   Keep `docs/catalogue/artwork-coverage-report.json` as historical 0.18 evidence; append a new dated 0.20 report.
2. **Make fallback a deliberate policy.** Change `CompositionArtwork` calls to enable composer fallback for work contexts only if the owner approves attribution behaviour. Recommended fallback order:
   - work-specific image (bundled; later maybe licensed offline cache);
   - composer portrait, with an explicit "composer portrait" semantics/credit;
   - neutral placeholder.
   Add a compact credit/source line or info disclosure to work detail and a global licenses/about page entry. Do not show a portrait as the work's cover without disclosure.
3. **Keep the manifest/asset architecture.** Add new work images by canonical CID. Do not create a new image database or remote runtime dependency. For unsolved works, use a portrait fallback rather than inventing a generic image.
4. **Sourcing pipeline:**
   - Reuse `scripts/fetch_composition_artwork.py` validation logic.
   - Add a v3 mode that targets the 302 missing curated works (or a reviewed priority subset).
   - For each candidate: specific work, PD/CC0, no portrait/arrangement, dimensions, hash, credit, source page, notes.
   - Manually review a sample; do not trust automated title similarity alone.
5. **Asset performance:**
   - Keep max side around 900, WebP quality ~68; validate actual APK growth.
   - Pass slot-appropriate `maxSidePx` in `CompositionArtwork` (e.g., 256 for rows, 512 for cards, 768 for heroes). The LRU key already supports this.
   - Consider a small thumbnail asset set only if measurement shows the single 900 px file causes real decode/memory pressure.
6. **Runtime/backup:** no changes to `opus.db`, catalogue schema, or backup format. Images remain part of the APK.

### 3.9 Required files, regressions, tests, complexity

Files likely to change later:

- `app/src/main/java/com/opus/piano/ui/CompositionArtwork.kt` — fallback/credit policy, slot-size decode.
- `app/src/main/java/com/opus/piano/data/catalogue/BundledCompositionArtwork.kt` — reachable entry semantics, optional metadata access; preserve SHA check.
- `app/src/main/java/com/opus/piano/ui/CatalogueWorkScreen.kt`, `CompositionScreen.kt`, `MovementPopup.kt`, `DiscoverDetailScreen.kt`, `DiscoverComponents.kt`, `RepertoireScreen.kt`, `BalancedHome.kt` — pass policy/credits as needed.
- `app/src/test/java/com/opus/piano/catalogue/CompositionArtworkAssetsTest.kt`, `ChopinCatalogueTest.kt`, `GouldCatalogueV3ContractTest.kt` — coverage/reachability contract.
- `scripts/fetch_composition_artwork.py` (or a new v3-focused helper) and a dated coverage report.
- `app/src/main/assets/catalogue/artwork/` and `gould-catalogue-v3/artwork-manifest.json`.
- `app/src/main/res/values/strings.xml` / `values-cs/strings.xml` for credit/fallback labels, if added.

Potential regressions:

- Showing a portrait where a work image is expected changes semantics for 302 works; test descriptions and visual hierarchy.
- Attribution/credit text can crowd hero cards and rows.
- Smaller decode sizes can look blurry on large font / high-density displays; verify hero and cards.
- Adding many images raises APK size and install/read time; measure.
- Avoiding a new fallback for generic online work IDs: `DiscoverDetailScreen` can receive provider work IDs. Only bundled CIDs should hit the manifest; online IDs may have no image.

Tests required (future):

- Manifest entry: every reachable current work key is a v3 work CID; no duplicate assets; SHA/bytes/dimensions/license/source/credit present; no orphan files; legacy unresolved entries explicitly separated.
- Loader: CID lookup and legacy alias lookup return expected entries; corrupt hash falls back; unknown ID falls back; fallback policy off keeps placeholder; fallback on uses portrait only when requested.
- Decode: sampling respects requested max side and LRU keys; no main-thread decode.
- Coverage report: 324 total, 22 reachable, 302 missing (before adding), and correct per-composer counts.
- Compose/UI: work with artwork shows image; work without artwork shows composer fallback when enabled, else placeholder; placeholder still accessible; credit displayed where legally required.
- APK measurement/manual check: final asset size delta, cold-start catalogue scroll, memory during long list scroll.

Complexity: **High** for full 302-work coverage (sourcing + legal review + curation + QA); **Low–Medium** for reporting/fallback/credit/loader fixes. Main cost is content and licensing, not code.

---

## 4. Area 2 — Composer / work / cycle / movement navigation

### 4.1 Current entity model

**VERIFIED (source/data):**

```
composer (cid)
  ├── work (cid, composer_cid)
  │     └── movement (cid, work_cid, position)
  ├── work_set (set_id text, composer_cid, title, subtitle)
  │     └── work_set_member (set_id, work_cid, position)
  └── collection (cid, composer_cid)
        ├── collection_entry (collection_cid, work_cid, title, composer, catalog, confidence)
        └── collection_image
```

- **Canonical IDs:** CIDs `gould:<kind>:<uuidv4>`. Composer IDs, work IDs, movement IDs, collection IDs exist. **Sets have no CID and no entity kind.**
- **Aliases:** `legacy_identity` maps exact old IDs/MBIDs to CIDs. `GouldCatalogueStore.resolve(value, kind)` returns active CID when value is a CID, or exact verified legacy alias by kind.
- **Work sets:** 34 sets, 324 members total. Several are "cycle-like" groups (WTC I/II, English/French Suites, Partitas, Chopin Nocturnes/Études/Ballades), but they are only composer-profile grouping sections. `CuratedSet(id, title, subtitle, artworkWorkId)`; `buildCatalogue` sets `artworkWorkId = null` in v3.
- **Collections:** 6; 3 with images. Collections can list entries with a `workId` resolved to current work CIDs. `CatalogueCollectionScreen` opens `BACH_WORK` for an entry with a work ID.
- **Movements vs practice units:** `CuratedWork.movements` is the database list. `CuratedWork.practiceMovements` returns `movements` if non-empty, otherwise one synthetic `CuratedMovement("$id-m1", 1, title)`. `CuratedWork.movementCount` is the raw DB movement count, so UI for a zero-movement work shows "single movement" in cards but `practiceMovements` creates one part.
- **Counts:** 159 works have >1 movement; 165 have 0; 0 have exactly 1. Total 602 movements.

### 4.2 Current navigation architecture

**VERIFIED (source):**

Routes in `AppNavigation.kt`:

- `REPERTOIRE` → `RepertoireScreen`.
- `BACH_WORK = "bach/work/{id}"` → `CatalogueWorkScreen(id, back, openStudio)`.
- `DISCOVER_ENTITY = "discover/entity/{id}"` → `DiscoverDetailScreen`.
- `BACH_COLLECTION = "bach/collection/{id}"` → `CatalogueCollectionScreen`.
- `PIECE = "piece/{id}"` → `CompositionScreen`.
- `FAVORITE_COMPOSERS` → favorite composer gallery.
- No `BACH_SET` / cycle route; no standalone movement route.

Call paths:

- **Composer profile:** `DiscoverDetailScreen` with `data.entity.kind == "artist"`, uses `composerCatalogueItems(curated, language, openWork, openCollection)`. Works call `openWork(work.id)` → `BACH_WORK`. Set headings are plain `Column`/`Text`, **not clickable**.
- **Search / Catalogue tab:** `DiscoverScreen.openEntity(entity)` checks `entity.kind in {work, arrangement}` and `catalogueLookup?.work(entity.id) != null`, then calls `openCuratedWork(entity.id)` → `BACH_WORK`; otherwise `open(entity.id)` → `DISCOVER_ENTITY`.
- **Discover detail:** if `id` resolves to a curated work, `LaunchedEffect(curatedWork?.id)` calls `openWork(it.id)` → `BACH_WORK`. A work row's composer link in `DiscoverDetailScreen` calls `open(composer.id)` → `DISCOVER_ENTITY` artist.
- **Repertoire:** `curatedWorksByPiece = state.pieces.mapNotNull { piece -> catalogues?.work(piece.catalogWorkId.orEmpty())?.let { piece.id to it } }`. A recognized curated row calls `openBachWork(work.id)`. Otherwise it calls `detail(piece.id)` → `PIECE` / `CompositionScreen`.
- **Repertoire composer label:** `PieceRowContent(title, composer, ..., composerId = workCatalogue?.composer?.id ?: ..., openComposer = composerPage)`. The composer name is a nested `clickable` to `composerPage` (`DISCOVER_ENTITY` with composer ID). This is intentional, but it is a separate click target inside the row.
- **Catalogue work screen:** `CatalogueWorkScreen` resolves `work = catalogues.work(workId)` and `catalogue = catalogues.catalogueOfWork(work.id)`. Composer name is plain text; there is no `openComposer` parameter.
- **CompositionScreen:** saved piece detail; resolves `sourceId = personal.catalogWorkId ?: linkedWorkId`; composer name is clickable only if `composer != null`, leading to `composerPage(composer.id)`.

### 4.3 Traces of known issues

#### A. Goldberg Variations opens the Bach composer profile

**VERIFIED (source/data):**

- There is exactly one current Goldberg work: `gould:work:c44a650d-ad32-4f91-abc3-cac982114c34`, title `Goldberg Variations`, composer `gould:composer:5a008de6-...` (Bach), catalog `BWV 988`.
- It also has a work set `bach:set:goldberg` with the same title and one member, position 97.
- It has 31 movements: Aria, Variatio 1 … Variatio 30.
- Verified aliases include `curated-bach / bach-bwv-988`, and many MusicBrainz work IDs (for example `000fa427-262f-47de-ae1e-5916e5f073ba`). All map to the same work CID.
- `MovementRepository.addWorkToRepertoire("bach-bwv-988", ...)` stores the canonical work CID in `pieces.catalogWorkId`.
- With that canonical/legacy data, `RepertoireScreen` recognizes the work, shows `Bach`/`BWV 988` and movement-derived stage, and the row calls `openBachWork(work.id)`.
- `OpusApp` routes `BACH_WORK` to `CatalogueWorkScreen`, which resolves to `Goldberg Variations` and its 31 movements. **This canonical path does not open the Bach composer profile.**

**Therefore, source alone does not reproduce the reported “opens composer” behavior for a normally added Goldberg work.** The following are concrete failure paths that can produce it:

1. **Stored personal ID is not resolvable by `curatedWorksByPiece`.** If `pieces.catalogWorkId` is null, blank, or holds an identifier not registered as a verified work alias (for example a value such as `bach:work:bach-bwv-988` rather than `bach-bwv-988`, or a 0.18 identity link stored only in `catalogue-link-v1` evidence), the row is treated as a non-curated piece. It opens `PIECE` → `CompositionScreen`. `CompositionScreen` can still resolve the curated work from link evidence, and its composer name is then clickable to the Bach composer profile. From there, a tap on the composer line opens Bach. This is the strongest code-level root cause candidate, and it depends on the owner's stored data. **NOT VERIFIED against the owner's device/database.**
2. **The user taps the composer-name sub-target in the Repertoire row.** `PieceRowContent` makes “Johann Sebastian Bach” a separate clickable that opens the composer. If the title and composer are visually close, this is easy to hit. That is intended semantics, not a wrong route, but the row affordance is ambiguous.
3. **The old 0.18 link evidence is ignored for navigation.** `RepertoireScreen` already computes `linkedWorkIds` for artwork, but uses it only in `CompositionArtwork`; it does not use it for `curatedWorksByPiece`. This is a verified inconsistency and should be fixed.
4. **There is no cycle route.** If the owner expects the Goldberg set/cycle profile, the set heading is not clickable; selecting the nearby Bach header or composer link goes to the composer. The app currently has no cycle screen to open.

There is no `if (id == "Goldberg")` special case and no catalogue duplicate work. The issue is identity resolution / fallback routing, not a Goldberg data error.

#### B. Nocturnes in C-sharp minor show strange/inconsistent parts

**VERIFIED (data):**

There are three relevant records:

1. `gould:work:77783daa-c629-4281-9c94-d493839dd422` — **Two Nocturnes, Op. 27**
   - Parent work title is the opus, not an individual nocturne.
   - Movements: `Nocturne no. 1 in C-sharp minor` (position 1), `Nocturne no. 2 in D-flat major` (position 2).
   - Set: `chopin:set:nocturnes`.
   - UI shows the Op. 27 work, "Parts", 2 tiles, and `Part 1 of 2` / `Movement 1 of 2`.
2. `gould:work:14c1a6d2-6502-47e7-b108-c55a2a149aad` — **Nocturne no. 20 in C-sharp minor** (B. 49, KK IVa/16, WN 37)
   - `movement` rows: **0**.
   - UI card says single movement. `practiceMovements` synthesizes `gould:work:14c1...-m1`.
   - Work detail renders "Parts", one tile with the work title, "Part 1 of 1"; MovementPopup says "Movement 1 of 1".
3. `gould:work:cc909725-83ac-4199-a399-039b49de3984` — **Nocturne in C-sharp minor ("Nocturne oublié")**
   - Doubtful = 1; `movement` rows: **0**; same synthetic single-unit behavior.

**Root causes:**

- **Not UI rendering alone.** The source data normalizes a multi-work opus (Op. 27) into one `work` with movements, so the first C-sharp-minor Nocturne is a child movement of the Op. 27 work and cannot be opened as its own work profile. The UI faithfully renders this model.
- **Separate zero-movement issue.** Standalone Nocturne no. 20 and Nocturne oublié have no movement rows, so `practiceMovements` fabricates a non-canonical unit. The UI still uses words "Parts", "Part 1 of 1", and "Movement", which is odd for a single standalone piece.
- **Systemic scope:** 165 works have zero movements (76 Chopin + 89 Bach); 159 have >1. No work has exactly one stored movement. Therefore every one of those 165 works uses synthetic `"$workCid-m1"` practice IDs. This is a broad normalization/UI inconsistency, not unique to Nocturnes.
- Similar Chopin multi-Nocturne works: Op. 9 (3), Op. 15 (3), Op. 27 (2), Op. 32 (2), Op. 37 (2), Op. 48 (2), Op. 55 (2), Op. 62 (2). Each is a multi-work opus stored as a work with movements.
- Whether Op. 27's two nocturnes "should" be two works or two movements is a music-modelling policy question. In common catalogue practice, each nocturne is its own work, and the opus is a collection/cycle. The current schema has no separate cycle entity, so the import chose work-with-movements.

**Additional implications:**

- `CuratedWork.movementCount` is 0 for these standalone works while `practiceMovements.size` is 1. Composer cards say "single movement" from `movementCount == 0`; `MovementPopup` says `Part 1 of 1` from `practiceMovements.size`. This can look inconsistent.
- Synthetic movement IDs are not in `catalogue_entity` or `legacy_identity`; they work as opaque strings in `movement_progress` and `movement_session_links`, but they are not canonical movement IDs. Do not silently re-key existing rows.
- `MovementRepository.repertoirePiece(workId)` finds existing pieces by aliases. Because `addWorkToRepertoire` stores the canonical work CID, duplicate adds are prevented. Good.

### 4.4 Additional navigation/model inconsistencies

**VERIFIED (source):**

1. **Repertoire routing ignores identity-link evidence.** It uses `piece.catalogWorkId` only, while artwork and `CompositionScreen` also use `linkedWorkIds`. This can split the same saved piece into two behavior classes: image recognizes it, navigation does not.
2. **`CatalogueWorkScreen` cannot open the composer profile.** The composer name is plain `Text` in the title line. `OpusApp`'s `BACH_WORK` destination passes only `back` and `openStudio`. This directly violates the requested contract for composer-name navigation inside a work profile.
3. **No cycle/set profile exists.** Set headings (`bach:set:goldberg`, `chopin:set:nocturnes`) are non-clickable section headers. `CuratedSet.artworkWorkId` is always null in v3 even though legacy JSON had artwork IDs. If a cycle is expected to open a cycle profile, the entity model and route do not support it yet.
4. **Composer cards for work results have separate composer links.** `DiscoverComponents.CatalogueRow` passes `openComposer` and renders composer names as clickables. Repertoire does the same. This is useful but needs clear touch separation and consistent labels.
5. **Movement origins are overloaded.** Opus movements can be individual pieces (Chopin Nocturne no. 1 in an opus), suite movements (Bach Partita), or cycle movements (Bach Goldberg variations). One `movement` table does not encode which semantic type it is. The UI uses one generic "Parts"/"Movements" model for all.
6. **`CompositionScreen` composer link only exists when the work resolves.** For 0.18 pieces whose link is missing/unresolvable, composer name is plain. That is safe, but it means the requirement may work on one route and not another.
7. **Collections give a partial escape hatch.** `CatalogueCollectionScreen` opens work IDs correctly, but collection entries are not cycles. Do not confuse collections with work sets.

### 4.5 Proposed navigation contract

**RECOMMENDATION:**

| Selected entity | Destination | Behavior |
|---|---|---|
| Composer name / composer row | Canonical composer profile (`DISCOVER_ENTITY` with composer CID) | Never interpret as work. |
| Individual work (from composer list, search, collection, Repertoire, favorites) | Canonical work profile (`BACH_WORK` / `CatalogueWorkScreen`) | Resolve CID or verified legacy alias first. |
| Work set / cycle | Dedicated cycle profile, when implemented | Must use a stable cycle ID/CID. If no cycle destination exists, render as a non-clickable section header; never send to composer. |
| Movement / part | Existing `MovementPopup` (and possibly a future movement route) | Always carries parent work CID + movement CID. |
| Composer name inside work profile | Composer profile | Add `openComposer: (String) -> Unit` to `CatalogueWorkScreen`; `OpusApp` passes `{ nav.navigate("discover/entity/$it") }`. |
| Saved repertoire entry | Resolve to canonical entity before navigating | Match by `catalogWorkId` + identity-link `catalogueWorkIds` + verified legacy aliases; recognized work → work profile; unresolved → local `CompositionScreen`, never composer. |
| Curated work from search/recent/offline | Work profile | Keep current `DiscoverScreen.openEntity` and `DiscoverDetailScreen` redirect paths but centralize the resolver. |

**Root-cause fix design:**

1. Add a shared resolver (or extend `ComposerCatalogues`) such as `resolveCuratedWork(piece, linkedWorkId)` that accepts:
   - direct `piece.catalogWorkId` (CID or verified legacy alias),
   - `CatalogueRepertoire.catalogueWorkIds()` evidence,
   - legacy JSON/identity alias as a last exact match.
   Use it in `RepertoireScreen`, `CompositionScreen`, `BalancedHome`, and any offline-row routing. This removes divergent mapping and prevents the identity-evidence gap.
2. In `RepertoireScreen`, build `curatedWorksByPiece` using both raw ID and `linkedWorkIds`; prefer the resolved canonical work ID for `openBachWork` and display.
3. Add `openComposer` to `CatalogueWorkScreen`, pass from `OpusApp`, and make the composer name a `JournalTextButton`/clickable with `Role.Button` and accessible label. Match `DiscoverDetailScreen`'s composer-name pattern.
4. Do not add special cases for Goldberg. The Goldberg set is a one-work set; route its work normally. If the owner wants a cycle profile for one-work sets, decide that separately; do not make the work route open the composer.
5. For cycles, decide first whether a set is a first-class entity. If yes:
   - add a stable cycle ID/CID to the catalogue contract (a schema/content change, not a UI-only change);
   - add a `CYCLE` route and screen;
   - keep `CuratedSet` grouping for composer profiles;
   - do not make an artificial cycle for every Bach suite or Chopin opus without an explicit rule.
6. For zero-movement works, keep the existing synthetic practice unit for progress/session compatibility, but make UI language conditional: one practice unit → "Practice unit"/"Work", not "Part 1 of 1"; do not show a "Parts" section for a single-unit work. For multi-work opus sets, decide whether to keep "Parts" or show a more accurate container label ("Works in this opus") until the data model changes.
7. Do not split Op. 27 or other opus works in this task. If a future import separates individual nocturnes into works, every movement progress and session link must be remapped additively with explicit aliases; current `legacy_identity` would need reviewed entries. This is a content migration, not a safe UI fix.

### 4.6 Data impact

- **Immediate navigation fix:** no Room migration, no catalogue schema change, no backup change. It only reads existing IDs/link evidence.
- **Cycle profiles:** if a new entity/ID is added, it is a catalogue content/schema generation change (new generation package and validation), not an `opus.db` migration.
- **Splitting opus works:** high risk to `movement_progress`, `movement_session_links`, `pieces.catalogWorkId`, session history, achievements. Preserve legacy IDs; do not rewrite historical rows. Treat as a separate future programme.
- **Backup:** current backup preserves raw IDs and movement rows. Restoring older data must still allow the same resolution; do not assume every reference resolves. Current `BackupRepository` already preserves unknown IDs.

### 4.7 Required files, regressions, tests, complexity

Likely files:

- `app/src/main/java/com/opus/piano/ui/RepertoireScreen.kt` — unified work resolution, row navigation.
- `app/src/main/java/com/opus/piano/ui/CompositionScreen.kt` — shared resolution/composer link.
- `app/src/main/java/com/opus/piano/ui/CatalogueWorkScreen.kt` — composer callback, single-unit labels.
- `app/src/main/java/com/opus/piano/ui/OpusApp.kt` — pass `openComposer`; possible cycle route.
- `app/src/main/java/com/opus/piano/data/catalogue/ComposerCatalogue.kt` — shared resolver / cycle model if approved.
- `app/src/main/java/com/opus/piano/ui/ComposerCatalogueScreens.kt` — set behavior if cycle profile is added.
- `app/src/main/java/com/opus/piano/ui/DiscoverDetailScreen.kt`, `DiscoverScreen.kt` — centralize curated redirect.
- `app/src/main/java/com/opus/piano/ui/BalancedHome.kt`, `DiscoverComponents.kt` — resolver usage for home/offline work links.

Potential regressions:

- Changing Repertoire rows to use identity evidence may make previously "plain piece detail" rows open curated work profiles. That is desired, but verify existing notes and custom titles remain visible/editable. A curated work row currently does not offer `PieceEditor`; the design should not silently hide personal notes. Consider showing personal notes/edited fields on the work profile or keep an explicit local-detail action.
- Adding composer click to `CatalogueWorkScreen` must not make the title accidentally clickable or conflict with the back gesture.
- Cycle changes could invalidate saved deep links if route names change; keep old `BACH_WORK` route.
- Single-unit label changes must not alter persisted IDs/status rows.

Tests required (future):

- Unit/repository: `ComposerCatalogues.work()` resolves CID, `bach-bwv-988`, a verified MusicBrainz work ID, and returns null for unresolved IDs. Add an identity-evidence resolver test using a saved piece with blank `catalogWorkId` + link payload.
- Navigation UI/instrumented:
  - Goldberg from Repertoire with canonical CID → `BACH_WORK`, shows Goldberg and Aria/Variatio 30.
  - Goldberg with legacy `bach-bwv-988` → same.
  - Goldberg with identity-link-only piece → `BACH_WORK`, not `PIECE`, not composer.
  - Unresolved saved piece → `PIECE`, never composer.
  - Composer name on `CatalogueWorkScreen` → `DISCOVER_ENTITY` with Bach CID (need NavHost-level test, not just callback).
  - Chopin Op. 27 movement click → parent `Two Nocturnes, Op. 27`, movement 1 popup; verify `Part 1 of 2`.
  - Nocturne no. 20 (zero DB movements) → single-unit UI; no "Part 1 of 1" after fix; existing progress row still displayed.
  - Set headings with no cycle route do nothing (or open cycle if implemented); never open composer.
- Data contract: no duplicate work titles/aliases mapping to two CIDs; all collection entry work IDs resolve; known aliases for Goldberg remain exact.
- Regression: `BachRepertoireUiTest`, `ChopinCatalogueUiTest`, `RepertoireComposerSectionUiTest`, `NavigationRegressionTest`, `DiscoverNavigationTest`.

Complexity: **Medium** for immediate routing/composer/single-unit fix; **High** for a true cycle entity and opus split. Do not combine those with the low-risk fixes.

---

## 5. Area 3 — Redesign of “Vaše cvičení” on work profiles

### 5.1 Critical scope finding: which screen is “the work profile”?

**VERIFIED (source):**

- The literal `R.string.msg_your_practice_e682` ("Your practice" / "Vaše cvičení") is used only in `app/src/main/java/com/opus/piano/ui/CompositionScreen.kt:120`.
- `CompositionScreen` is documented as "Detail for one saved Repertoire entry". It is the generic saved-piece detail (`Routes.PIECE`). Curated Bach/Chopin works are intended to open `CatalogueWorkScreen` instead.
- `CatalogueWorkScreen` has no "Your practice"/"Vaše cvičení" heading. Its practice-related UI is the progress summary, state counts, movement/parts grid, movement popup with status/history/manual session, and add-to-repertoire button.
- There are no tests that compose `CompositionScreen`.

**Consequence:** the task's phrase "work profiles" could mean:

1. **`CompositionScreen`** — the only screen with the exact section. This is the most literal reading; this report gives a full redesign for it.
2. **`CatalogueWorkScreen`** — the canonical curated work profile shown for Goldberg/Chopin works. If the owner means this screen, the requested section does not exist and the implementation must either add a new shared "Your practice" section there or the statement refers to the older generic profile.

**OWNER QUESTION 1:** Confirm whether the redesign targets (a) the saved-piece detail `CompositionScreen` with the literal "Vaše cvičení" card, (b) the canonical curated `CatalogueWorkScreen`, or (c) both as one shared component. The safe product recommendation is to extract a shared practice section and use it in both, but that is a larger change.

### 5.2 Complete inventory — `CompositionScreen`

**VERIFIED (source), current behavior:**

Top-to-bottom `LazyColumn`:

1. Back button (`CatalogBack`, label `msg_the_composition_53cf`).
2. If piece not found: loading text or "composition unavailable" panel. No error retry.
3. Optional hero artwork (if `sourceId` resolves), 16:9, fit, `CompositionArtwork(... fallbackToComposer=false)`.
4. Title `headlineMedium`; composer name. Composer is clickable only when a curated/legacy composer is resolved; click opens composer profile. Catalogue label if not already in title.
5. Current status label (`personal.status.label`) plus a full-width primary button `select_in_practice` ("Select in Practice").
6. Optional `EditorialMetadata` cells: work type/genre, catalogue label, musical era.
7. Optional "Overview" heading; original title/subtitle; personal notes.
8. **My Practice card** (`JournalCardSurface`):
   - heading `msg_my_practice_0448` ("My Practice" / "Moje cvičení");
   - summary line: total localized practice time + session count;
   - latest session date/time (if any);
   - text button "Practice History" (`msg_practice_history_76e7`) → `history(personal.id, sourceId)`.
9. **Your Practice card** (`JournalCardSurface`):
   - heading `msg_your_practice_e682` ("Your practice" / "Vaše cvičení");
   - `Choice` dropdown labeled "Learning status" with all four `LearningStatus` options; selecting saves immediately via `model.save(personal.copy(status = ...)) {}` (no visible result handling);
   - primary "Select in Practice" button again;
   - text button "Edit your repertoire entry" → opens `PieceEditor` dialog.
10. Recent sessions: first 3 `PracticeInsights.forPiece(...)` results, rendered as `SessionRow`; clicking a row opens the historical session review/edit dialog.
11. Text button "Practice History" again (`msg_practice_history_4d00`) → same `history(personal.id, sourceId)`.
12. `PieceEditor` dialog when editing.

There is no delete/remove from repertoire control on this screen. Deletion lives in the Repertoire row overflow menu (`RepertoireScreen`). There is no "Add to practice" in this screen because the piece already exists in personal repertoire.

`PieceEditor` fields: title, composer, difficulty, learning status, notes, optional musical metadata (instrument, genre, era). It creates a copy with existing `catalogWorkId`/`createdAt`; Save/Cancel; title and composer required; saving failure shows a notice and keeps the dialog open. This is a separate draft/Save workflow and must remain.

`PracticeInsights.forPiece(sessions, parts, pieceId, catalogId, links)`:
- includes valid sessions attributed to `pieceId` or `catalogId` through session parts;
- sums part durations for matched sessions;
- also includes sessions linked by `SessionPieceLink` with zero display duration if annotated;
- sorted descending by completion time then id.

**Important integration defect:** `history` in `OpusApp` receives `(id, source)` and chooses `HISTORY_PIECE` when `id != null`, so `CompositionScreen`'s call always drops `sourceId`. The history screen then queries by `pieceId` only. Sessions that match only by `catalogWorkId` (or movement-linked sessions with no pieceId) can appear in the summary but not in this history route. `history/catalog` is only reachable if `id == null`, which this screen never sends. This is a verified source inconsistency to fix while redesigning.

Further data gap: `MovementRepository.addSession()` creates a session with `pieceId = null` and does not set `sessions.catalogWorkId`; it records the work only in `movement_session_links`. `PracticeInsights.forPiece()` does not read `movement_session_links`, so movement practice sessions are absent from `CompositionScreen`'s summary. In addition, `PieceEditor`/Repertoire work entries for curated works do not show movement-linked sessions. If the owner wants one shared "Your practice" summary for curated works, the aggregation must include movement links, or the summary must be explicitly sourced from `MovementRepository`. This must be handled without double-counting sessions that have both piece and movement links.

### 5.3 Inventory — canonical `CatalogueWorkScreen`

**VERIFIED (source), current practice-related features:**

- Back button.
- Hero artwork; title, composer plain text, catalog label/key; set title if distinct; original title; notes; arrangement/doubtful notes.
- Add to repertoire button; after success it becomes a disabled "In repertoire" button. `MovementRepository.addWorkToRepertoire()` adds the whole work as one piece; movement is never added individually.
- If no movements: explanatory text `bach_single_movement_body`.
- Progress block: "Movements" heading, `started of total`, explanatory label, linear bar, and four state counts (Ready / Polishing / Learning / Planned).
- "Parts" heading.
- Movement grid, 4 per row. Each tile shows movement title and short state label; opens `MovementPopup` on tap.
- Selected movement hint card (first/selected tile) with title, hint text, and state badge.
- "Independent progress" section with three bullet lines.
- State note.
- Movement popup (`MovementPopup`): work/set reference, state badge, close, artwork, movement title, "Movement X of Y", parent work title, progress state + "Set by you", four-state bar, state note, total time, practice days, history list with dates/durations, status editor (inline list, saves immediately), "Add practice session" dialog (minutes 1–1440 with presets), "Add to Studio" queue button (closes popup, opens Studio), "Save session" flow.
- No work-level history screen, no work-level status selector, no work-level "Your practice" card, no piece notes/edit/remove control.

If the redesign is intended for this screen, preserve all of that movement-level workflow. Do not replace it with the simple `CompositionScreen` card.

### 5.4 Data and business logic architecture

**VERIFIED (source):**

- State source:
  - `library.pieces` (`LibraryState`) for local piece detail; `OpusViewModel.model.save(piece, done)` persists via repository and Room.
  - `library.sessions`, `library.parts`, `library.links` for `PracticeInsights.forPiece`.
  - `app.movements` (`MovementRepository`) for curated movement progress and `movement_session_links`.
  - `app.database.practiceDao().historyPage(...)` for paged history.
- No dedicated ViewModel for `CompositionScreen`; it is stateless/derived from `LibraryState` plus local Compose state for editor.
- Loading/empty/error:
  - missing piece + library loading → loading text;
  - missing piece + not loading → unavailable panel (no retry);
  - no sessions → summary shows 0 minutes/0 sessions and no latest date; recent session list empty; history button still shown;
  - status selector has no saving indicator/disabled state; callback result ignored;
  - `PieceEditor` has local `saving` flag and error notice;
  - session rows rely on `library.sessions` lookup; if a session disappears between derived list and render, `first {}` could throw (low-risk consistency issue).
- `history` destination is paged (`PracticeHistoryScreen`, 30 per page, keyset `completedAt`/`id`, load more) and uses `SessionRow` with click-to-review.
- Curated work movement state is not stored in `pieces.status`; it is derived from `movement_progress` by `overallWorkState()` and mirrored onto the piece row by `MovementRepository.setStatus()`. The `CompositionScreen` status dropdown edits the piece row directly (`model.save(personal.copy(status=...))`) and therefore is **not** the source of truth for a curated work's movement-derived status. For a curated work that ever lands on `CompositionScreen`, this could show or set a stale/duplicate status. This is another reason to resolve curated works to `CatalogueWorkScreen` and not redesign around the fallback screen alone.

### 5.5 Usability and visual problems

**VERIFIED (source):**

1. **Duplicate labels and concepts:** "My Practice" and "Your practice" both appear as separate cards; top status label, status dropdown, and two Practice buttons repeat the same information.
2. **No clear primary action focus:** the Practice button appears at the top of the metadata block and again in the "Your practice" card, with another "Edit" text button. The main action competes with itself.
3. **History is duplicated:** "Practice History" appears in the summary card and again after the recent-session list. There is no "Recent sessions" heading, so the three `SessionRow`s appear to float between two cards/links.
4. **Status is an always-open dropdown** (`Choice`) showing a wide secondary button; it looks like a form field, not a current-state summary.
5. **The two cards split a single mental model:** time, sessions, latest date, history, status, practice action, and edit are one "practice" concept but split into two unlabeled groups.
6. **Empty state is weak:** a new piece shows a 0-minute summary card, an always-open status selector, and two Practice buttons, with no concise "not practised yet" message.
7. **Visual language is inconsistent with the rest of the app:** the screen uses several simple `JournalCardSurface` cards without eyebrow/heading hierarchy, while newer catalogue screens use `EditorialSectionHeader`, `StateBadge`, `JournalCard`/`JournalCardSurface` with tonal spacing. The filter and composer profile are more visually deliberate.
8. **Long content / large font:** stacked full-width buttons and Choice rows + 3 session cards make the page long; `LazyColumn` scrolls, but actions can be pushed far apart.
9. **Accessibility:** heading semantics are absent on the card titles; the duplicate buttons can confuse screen-reader traversal; `Choice` uses a generic secondary button; status change has no announcement/error; color alone is used for status text in places.
10. **History summary/history mismatch** as described in 5.4.

### 5.6 Proposed redesigned layout

**RECOMMENDATION — one concrete layout for `CompositionScreen` (preserves all existing features):**

Keep the header/identity block unchanged in order (back, artwork, title, composer, catalogue label). Replace the current status line + first Practice button + two cards + floating sessions with one clear section:

```
[ Back ]
[ artwork ]
Title
Composer (clickable when resolved)
Catalogue label · era/genre (metadata row)
[ Overview / personal notes ]                (only if present)

── Vaše cvičení ─────────────────────────────
[ JournalCardSurface ]
  Eyebrow: "Vaše cvičení"                    (small, primary)
  Row: status badge (Proměnný stav) + "Změnit" text button
  Primary action: "Cvičit"                   (full-width JournalPrimaryButton)
  Row of two subtle stats:
      Celkový čas        Počet cvičení
      (tnum, titleMedium) (tnum, titleMedium)
  Caption: "Naposledy cvičeno {date}"        (only if sessions exist)
  Secondary row:
      JournalTextButton "Historie cvičení"   → full history
      JournalTextButton "Upravit záznam"     → PieceEditor

── Poslední cvičení ──────────────────────────
  (EditorialSectionHeader, action "Zobrazit vše" → history)
  if empty: quiet empty state "Zatím nemáte žádná cvičení. Začněte tlačítkem Cvičit."
  else: up to 3 SessionRow cards (existing click-to-review behavior)

[ status change bottom sheet / dropdown ]
[ PieceEditor dialog ]                         (existing, unchanged)
```

Why this is better:

- **One primary action.** Practice is the clear primary action, repeated only once.
- **Current state separated from history.** Status is a compact badge with an explicit "Change" action; history is a separate section with a single link.
- **One summary card, not two.** Time + session count are the only metrics; latest date is a supporting caption. This also respects the general "do not clutter with statistics" direction from the customization decisions without imposing Home/Profile rules on this screen.
- **Empty state is explicit.** Zero sessions shows a short message, not an empty card plus a duplicate button.
- **All functionality remains:** status change (immediate save), practice, edit entry, history, recent sessions, note review, composer link, artwork.
- **Reorderable/large-font friendly:** use `BoxWithConstraints` or `FlowRow` so the two stats and secondary actions wrap at narrow width or font scale > 1.3. Do not put two long buttons in a fixed row.

Status interaction options:

- **Option A (recommended):** status badge + `JournalTextButton("Změnit")` opens a `ModalBottomSheet` or `DropdownMenu` with the four states and checkmark. Selecting saves immediately and closes; show a small progress indicator/disable while saving; show failure notice on error. Preserve current API `model.save(...)`.
- **Option B (minimal):** keep `Choice` but place it inside the card as a secondary control under a "Change status" label. Less elegant, least code.
- Do not add Save/Cancel to this status selector: the confirmed customization decision limits Save/Cancel to layout/statistics editing, and status has always been immediate.

Scroll behavior: recent sessions should remain in the same `LazyColumn`; use `item` for header/card and `items` for sessions. Keep the three-session cap with an explicit "Show all" action. For large fonts, the header uses `Text` wrapping; the primary button stays at least 52 dp tall.

### 5.7 Reusable components and extraction

**RECOMMENDATION:**

- Reuse `JournalCardSurface` / `JournalCard` for the main card, using active card style tokens.
- Reuse `JournalPrimaryButton` for "Practice" (heightIn min 52 dp as existing) and `JournalTextButton` for secondary actions.
- Reuse `StateBadge` and `movementStateColor` for status; these live in `ComposerCatalogueScreens.kt` and are already shared across catalogue screens.
- Reuse `SessionRow` for recent sessions.
- Reuse `PieceEditor` unchanged.
- Reuse `CatalogBack`.
- Consider a small `PracticeSection` composable shared between `CompositionScreen` and (if approved) `CatalogueWorkScreen`. If shared with the canonical work screen, its data source must be abstracted:
  - status (piece status vs movement-derived overall status),
  - summary (piece sessions vs movement sessions),
  - history (piece history vs work/movement history),
  - actions (Practice vs queue movement/Studio).
  Do not force the two models into one component without this abstraction.

Do not introduce a new design system. Do not add a new dependency. Do not add a second status enum; use `LearningStatus`.

### 5.8 Files, regressions, tests, complexity

Likely files:

- `app/src/main/java/com/opus/piano/ui/CompositionScreen.kt` — new layout/extracted section.
- `app/src/main/java/com/opus/piano/ui/OpusApp.kt` — history navigation must carry both `pieceId` and `catalogId` (e.g. optional query param or always route to a combined history destination).
- `app/src/main/java/com/opus/piano/ui/PracticeHistoryScreen.kt` — support both piece and catalog filter if the combined route is added.
- Possibly `app/src/main/java/com/opus/piano/ui/JournalComponents.kt` or a new small file for a shared status selector/card.
- Strings in `values/strings.xml` and `values-cs/strings.xml` if labels change; keep both locales and plurals.
- `app/src/main/java/com/opus/piano/data/PracticeInsights.kt` — only if adding movement-link aggregation; otherwise reuse.
- `app/src/main/java/com/opus/piano/ui/CatalogueWorkScreen.kt` — only if the shared section is also placed on the canonical work profile.

What must remain untouched:

- `OpusDatabase` schema, `pieces`/`sessions`/`movement_progress`/`movement_session_links` tables, `Piece` fields and IDs.
- `PieceEditor` field semantics and Save/Cancel behavior.
- `PracticeInsights.forPiece` semantics unless deliberately extended; preserve historical session review.
- Immediate status persistence; do not introduce a Save/Cancel workflow for status.
- Movement popup manual session behavior and Studio queue.

Regressions to check:

- Existing personal pieces with no artwork, legacy catalogue-only, or unresolved link still display correctly.
- Status change persists after process restart and remains reflected in Repertoire filter/sort.
- Recent session click still opens historical review/edit.
- `history` route shows sessions matched by both piece and catalogue link, with correct focused duration and no duplicate rows.
- Empty state, one-session state, long history, large font, narrow phone, and tablet width.
- Composer click still opens the correct composer and never opens the current work again.

Tests required (future):

- Unit/repository: `PracticeInsights.forPiece` includes expected piece/catalog sessions and excludes unrelated; verify history query with both `pieceId` and `catalogId`; verify movement-link sessions if aggregation is added.
- Compose UI: `CompositionScreen` renders one primary action, status badge/change, two metrics, empty state, recent sessions, history and edit actions; status change calls save once; edit opens `PieceEditor`, save closes, cancel preserves fields.
- Navigation: history action reaches a screen showing catalog-linked sessions; composer click reaches composer. A small composable test should cover `OpusApp` history callback logic.
- Accessibility: heading semantics, 48 dp targets, labels for change status and stats, live region/notice on save failure.
- Backup: no backup schema change; a current backup round-trip preserves pieces, status, sessions, links. Verify after any resolver change.
- Manual: normal and fontScale 1.5/2.0, narrow 320 dp, tablet 840 dp max width, no-session/populated/long-title cases.

Complexity: **Low–Medium** for `CompositionScreen` redesign without shared work-profile integration; **Medium–High** if `CatalogueWorkScreen` must gain a unified work-level "Your practice" section with movement-session aggregation. No database migration in either case.

---

## 6. Area 4 — Catalogue filter icon: remove square frame

### 6.1 Exact locations and root cause

**VERIFIED (source):**

- Repertoire filter: `app/src/main/java/com/opus/piano/ui/RepertoireScreen.kt`, `LibraryFilterSort` (around lines 222–254). It is a bare `IconButton`:
  - `Icon(Icons.Outlined.FilterAlt, L.s(R.string.library_filter_sort), tint = MaterialTheme.colorScheme.primary)`.
- Catalogue filter icon: `app/src/main/java/com/opus/piano/ui/DiscoverFilters.kt`, `CatalogueFilterButton` (lines 125–139), rendered in `RepertoireScreen` header line 112 when the Catalogue tab is selected.
- Both call `FilterCategory` in `DiscoverFilters.kt` (lines 158–186):
  - `CatalogueFilterButton` calls `FilterCategory(..., iconOnly = true)`.
  - `FilterCategory` **always** wraps its content in:
    ```kotlin
    Surface(
        onClick = { expanded = true },
        enabled = enabled,
        modifier = modifier.semantics { contentDescription = description },
        shape = MaterialTheme.shapes.small,
        color = if (selectedCount > 0) primaryContainer else surface,
        border = BorderStroke(1.dp, outlineVariant)
    )
    ```
  - The inner icon-only content is a 48 dp `Box` with a 22 dp `Icon`.
- The unwanted square is the `Surface`'s 12 dp rounded rectangle, 1 dp `outlineVariant` border, and surface fill. The icon itself has no frame.

### 6.2 Exact comparison

| Property | Repertoire (`LibraryFilterSort`) | Catalogue (`CatalogueFilterButton` → `FilterCategory`) |
|---|---|---|
| Icon | `Icons.Outlined.FilterAlt` | `Icons.Outlined.FilterAlt` (same) |
| Icon size | Material `IconButton` default, typically 24 dp | explicitly 22 dp |
| Container | `IconButton` (48 dp minimum), no fill/border/shape | `Surface` with `MaterialTheme.shapes.small` (12 dp radius), `surface` or `primaryContainer` fill, 1 dp `outlineVariant` border |
| Inner box | Material IconButton content | `Box(Modifier.size(48.dp))` |
| Touch target | 48 dp (Material default) | 48 dp |
| Padding | IconButton internal | Box centers icon, no extra padding |
| Pressed state | Material ripple inside IconButton | Surface ripple |
| Selected state | No selected count; active filter shown by checkmarks in menu | `selectedCount > 0` changes fill to `primaryContainer`, icon to `onPrimaryContainer`; semantics description becomes `"Filter, N selected"` |
| Disabled state | Not disabled (filter always available) | Disabled when filters have no values; `Surface(enabled=false)` |
| Accessibility | `IconButton` uses icon content description = localized "Filter & sort" | `modifier.semantics { contentDescription = description }` on Surface; icon has null description; tag `library-catalogue-filter`; count description when selected |
| TestTag | `library-filter-sort` | `library-catalogue-filter` (on Surface via modifier) |
| Menu | `DropdownMenu` with sort + stage, checkmarks | `DropdownMenu` via `FilterCategory`, opens `CatalogueFilterMenu` |
| Screen | Library Repertoire tab header | Library Catalogue tab header; `CatalogueFilterRow` in standalone Discover uses `iconOnly=false` and is not this icon |

### 6.3 Recommended minimal fix

**RECOMMENDATION:**

In `DiscoverFilters.kt` `FilterCategory`, branch the `iconOnly` case to a bare `IconButton` with no `Surface` border/background; keep the existing `Surface` for labelled (`iconOnly=false`) controls (Sort/Filter in standalone Discover).

Target behavior for `iconOnly=true`:

- `Box` remains the menu anchor.
- `IconButton(onClick = { expanded = true }, enabled = enabled, modifier = modifier.semantics { contentDescription = description })`:
  - `Icon(Icons.Outlined.FilterAlt, null, Modifier.size(24.dp), tint = if (selectedCount > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primary)`.
  - If selected count must remain visible, use a small count badge or tint; do not add a bordered square back. Preserve the existing semantic description `"Filter, N selected"` from `library_catalogue_filter_count`.
  - Keep `testTag("library-catalogue-filter")` on the clickable semantics node (the IconButton/modifier) so `LibraryCatalogueFilterUiTest` continues to find it.
  - Keep 48 dp minimum touch target and default ripple.
- Do not change `CatalogueFilterRow`'s labelled Sort/Filter controls unless the owner also wants those de-squarified. They are not the icon-only control compared with Repertoire.
- Do not remove `selectedCount` semantics or selection persistence; filtering, search integration, menu content, close-on-select, and tab-state retention must remain unchanged.

Potential implementation shape (not applied): add `val iconOnlyChrome = iconOnly` branch inside `FilterCategory`, or add an optional `framed: Boolean = true` and pass `framed = false` from `CatalogueFilterButton`. Prefer keeping the branch local to `FilterCategory` so callers do not accumulate style flags.

### 6.4 Tests and visual checks

**Existing tests to preserve:**

- `LibraryCatalogueFilterUiTest.eachTabShowsOnlyItsOwnFilterControl` — tag presence/absence per tab.
- `catalogueFilterOffersCanonicalSectionsAndKeepsItsSelectionAcrossTabs` — click by tag, menu sections, selection count semantics, state across tabs.
- `catalogueFilterCombinesWithSearchAndChangesResults` — search + period filter.
- `LibraryHomeNavigationUiTest.filterAndSortLivesInTheHeaderAndKeepsEveryOptionWorking` — Repertoire control remains unchanged.

**New test (future):** assert the catalogue icon has 48 dp minimum touch target, is enabled when filters load, opens the menu, exposes `library-catalogue-filter` + content description, and has no border/fill semantics? Compose semantics does not expose border; verify pixels via screenshot/visual QA or a test-tagged component with a `Surface` absence impossible in semantics. Use screenshot comparison/manual check on both Ivory and Nocturne, plus selected and disabled states. A unit/UI test can assert only behavior/semantics; visual frame removal needs a screenshot or owner device check.

Complexity: **Low**. One composable branch; low regression risk if tag, semantics, enabled logic, and menu anchoring are kept.

---

## 7. Cross-cutting dependencies

**VERIFIED/ASSUMPTION:**

- **Work identity is foundational for Areas 1, 2, and 3.** Artwork is keyed by work CID, movement progress by work/movement IDs, and Repertoire routing by work identity. Fixing the shared resolver in Area 2 first prevents artwork and practice UI from being attached to the wrong entity and lets 0.18 linked pieces reach the right profile.
- **Area 1 depends on the current 324-work definition, not the old 82k catalogue.** Do not source images against stale IDs. Use v3 CIDs and exact aliases.
- **Area 2 movement semantics affect Area 3.** A redesigned "Your practice" section must decide whether it summarizes piece sessions, movement sessions, or both. Those are different stored relations (`pieces`, `session_parts`, `movement_session_links`). Fixing navigation to `CatalogueWorkScreen` means the chosen practice UI must be able to show movement-based practice, not only `pieces.status`.
- **Area 4 is independent.** It shares `RepertoireScreen` with Area 2's Repertoire row changes, but touches only `DiscoverFilters.kt`/header. It can ship first.
- **Design system is shared across all UI areas.** Reuse `JournalCardSurface`, `JournalTextButton`, `JournalPrimaryButton`, `StateBadge`, `SessionRow`; do not create parallel card/typography tokens. Theme/card/cosmetics changes are immediate per confirmed decisions.
- **Backup:** none of the four areas needs a backup format change. The current writer is v10; v11 is separately approved for customization work and must keep reading older formats. Do not change it as part of these areas.
- **Localization:** any new labels need `values/strings.xml` and `values-cs/strings.xml`, with plurals and locale formatting. Do not translate user-entered titles/composer names or original catalogue work names.
- **Accessibility/visual sign-off:** filter icon, practice redesign, and any fallback labels change visuals; owner visual/accessibility sign-off is required before publication unless waived. Passing Compose tests is not visual sign-off.

---

## 8. Data integrity and migration risks

| Change | DB schema change? | Catalogue content change? | Backup change? | Risk |
|---|---|---|---|---|
| Filter icon | No | No | No | Low; test tags/semantics |
| Repertoire work resolver + composer link | No | No | No | Medium; must not lose local piece notes/custom fields when redirecting to work profile |
| Composer profile link on work profile | No | No | No | Low |
| Single-unit label fix | No | No | No | Low; preserve synthetic IDs and existing progress |
| True cycle/set entity | Likely yes (new kind/CID or new generation contract) | Yes | Probably no (optional references) | High; new entity identity and validation |
| Split multi-work opus (e.g., Op. 27) into separate works | Catalogue schema/content migration | Yes | No new format needed for raw IDs, but old IDs may not resolve | **Very high**; `movement_progress`, `movement_session_links`, `pieces.catalogWorkId`, session history, achievements |
| Add more work artwork | No | Manifest/assets only | No | Medium; licensing, APK size, provenance |
| Enable composer fallback | No | No | No | Medium–High legal (attribution/SA), visual |
| Work-level practice aggregation with movement links | No | No | No | Medium; avoid double counting |

**Non-negotiable data constraints (from project policy and source inspection):**

- Never recreate `opus.db` or run destructive Room migrations for these features.
- Never rewrite historical session snapshots or raw IDs in old backups.
- Preserve `movement_progress` and `movement_session_links` rows; synthetic IDs for zero-movement works are already persisted and must remain readable even if the UI stops calling them "movements".
- Preserve unresolved legacy identities. Do not map by title similarity. The 54 unresolved artwork IDs must stay unresolved (or be explicitly reviewed into a future mapping) and never be shown for a different work.
- Artwork/assets are not user data and are not backed up; backup/restore compatibility must remain unaffected.
- Do not add catalogue DB columns for image paths just to avoid the manifest. The manifest already stores SHA/provenance and supports offline distribution.

---

## 9. Recommended implementation order

**RECOMMENDATION (dependency-based):**

1. **Phase 1 — Area 4 (filter icon).** Isolated, low risk, immediately visible, independent of identity work. Ship first.
2. **Phase 2 — Area 2A (identity/navigation correction).** Shared Repertoire work resolver + composer link on work profile + single-unit wording. This fixes the "wrong profile" class and stabilizes work identity for Areas 1 and 3. Do not combine cycle entity or opus splitting here.
3. **Phase 3 — Area 3A (`CompositionScreen` redesign).** After owner confirms target screen; reuse design components; keep all fields/actions; fix history target mismatch. If the owner wants `CatalogueWorkScreen`, plan a separate shared section and movement-session aggregation sub-phase.
4. **Phase 4 — Area 1A (artwork reporting + fallback policy/credit + thumbnail decode).** Fix coverage report and fallback/credit first, then source images in reviewed batches.
5. **Phase 5 — Area 1B (content expansion to 302 works).** Parallelizable sourcing after Phase 2 identity is stable; release after APK size and licence review.
6. **Phase 6 (optional, large) — Area 2B cycle entity/profile and opus normalization.** Only if owner approves a proper model change and a data migration plan. Do not let this block Phases 1–5.

This differs from the example order in the brief because the code makes work identity a prerequisite for trustworthy work-profile practice and artwork, while the filter fix is genuinely independent and can land first.

---

## 10. Detailed implementation roadmap

### Phase 1 — Catalogue filter icon

- **Scope:** Remove the `Surface` frame for `iconOnly=true`; match Repertoire's bare filter icon.
- **Files:** `ui/DiscoverFilters.kt` (primary), possibly no other production file. Tests: `androidTest/.../LibraryCatalogueFilterUiTest.kt` if assertions need tag placement.
- **Dependencies:** none.
- **Risks:** losing semantics/touch target/menu anchor; do not alter `iconOnly=false` filters.
- **Tests:** existing `LibraryCatalogueFilterUiTest`, `LibraryHomeNavigationUiTest`; manual/screenshot check Ivory/Nocturne, selected/disabled/default.
- **Acceptance:** Catalogue header icon visually has no square/fill; matches Repertoire icon size/placement; filter menu opens; selection count/tab persistence unchanged; 48 dp target.
- **Complexity:** Low.

### Phase 2 — Navigation and identity correction

- **Scope:** Shared curated-work resolver using `catalogWorkId` + identity-link evidence; Repertoire uses it for routing/artwork/stage; composer name on `CatalogueWorkScreen` opens composer profile; zero-movement works use single-unit language; no cycle profile yet; no opus split.
- **Files:** `RepertoireScreen.kt`, `CatalogueWorkScreen.kt`, `OpusApp.kt`, `CompositionScreen.kt`, `ComposerCatalogue.kt` or a small resolver helper; possibly `CuratedWork`/`CuratedSet` model for nullable single-unit semantics; tests `BachRepertoireUiTest`, `RepertoireComposerSectionUiTest`, add a new nav test.
- **Dependencies:** Phase 1 optional; none hard.
- **Risks:** newly redirected rows may hide local editing/notes; composer link needs correct navigation semantics; unresolved IDs must still open local detail.
- **Tests:** Goldberg CID/legacy/identity-only cases; unresolved fallback; composer link; Op. 27 part 1 of 2; Nocturne no. 20 single unit; no NavHost-only callback gaps.
- **Acceptance:** Goldberg from Repertoire reaches Goldberg work detail in all resolvable stored-ID forms; never composer. Tapping composer inside work reaches Bach profile. Nocturne single-unit UI no longer says "Part 1 of 1"; multi-movement Op. 27 remains correct.
- **Complexity:** Medium.

### Phase 3 — "Vaše cvičení" redesign

- **Scope:** Confirm target screen (owner decision). For `CompositionScreen`: one primary practice action, status badge + change, consolidated time/session stats, separate recent sessions with one history link, empty state, preserved editor and session review. Fix history destination to include `catalogId`. If canonical work profile is included, add work-level aggregation from movement links carefully.
- **Files:** `CompositionScreen.kt`; `OpusApp.kt` history route; `PracticeHistoryScreen.kt` query params; strings both locales; maybe `JournalComponents.kt`/new shared card; tests new UI/repository tests.
- **Dependencies:** Phase 2 recommendation (otherwise moving curated works to work profile can change which practice UI is seen).
- **Risks:** losing features hidden behind duplicates; double-counting movement/piece sessions; save failure feedback; history filter mismatch.
- **Tests:** UI inventory of all actions; save/persist; history/piece+catalog; empty/populated/large-font; backup round-trip unchanged.
- **Acceptance:** all current functionality remains; one primary action; status/history unambiguous; history list matches summary; no DB/backup change.
- **Complexity:** Low–Medium for `CompositionScreen`; Medium–High if shared with `CatalogueWorkScreen`.

### Phase 4 — Artwork reporting, fallback, credit, decode

- **Scope:** v3-aware coverage report; fallback policy and attribution for composer portraits; smaller thumbnail decode; tests updated; no new image sourcing yet if legal review pending.
- **Files:** `scripts/fetch_composition_artwork.py` (or new v3 helper), `BundledCompositionArtwork.kt`, `CompositionArtwork.kt`, call sites for `maxSidePx`/fallback/credit, strings, tests, dated `docs/catalogue/` report.
- **Dependencies:** Phase 2 canonical work identity; owner decision on fallback and attribution.
- **Risks:** licence compliance for portraits; visual regression; APK size from fallback (portraits already bundled, so no size change for fallback itself); credit clutter.
- **Tests:** reachability/coverage, hash fallback, fallback on/off UI, decode sample sizes, credits, no orphan/manifest mismatch.
- **Acceptance:** report shows 22/324 current reachable (pre-expansion) and separates 54 unresolved; every reachable image is verified; fallback policy is deliberate and credited; row decode uses bounded sizes.
- **Complexity:** Low–Medium (code/report), plus legal decision.

### Phase 5 — Artwork content expansion

- **Scope:** Add reviewed PD/CC0 work-specific images for missing curated works in batches; update manifest/counts; keep unresolved keys separated.
- **Files:** `app/src/main/assets/catalogue/artwork/*.webp`, `gould-catalogue-v3/artwork-manifest.json`, coverage report.
- **Dependencies:** Phase 4; stable v3 CIDs.
- **Risks:** wrong-work association, licence mistakes, APK size, poor scans, duplicate assets.
- **Tests:** per-batch manifest/hash/licence validation; manual review of each accepted file; APK size and scroll/memory check; full asset test.
- **Acceptance:** agreed coverage target reached (owner decides whether 100% work-specific or "work-specific where feasible + credited portrait fallback"); no unresolved asset accidentally mapped; no APK regression beyond accepted budget.
- **Complexity:** High (content/legal/QA), not architecture.

### Phase 6 — Optional cycle/opus model

- **Scope:** Decide whether cycles are entities/profiles and whether multi-work opuses should become separate works or a cycle container. If yes, design additive catalogue generation and migration mapping for personal IDs.
- **Files:** catalogue generation scripts/schema, `GouldCatalogueStore`, `ComposerCatalogue`, `CuratedSet`, new route/screen, maybe `MovementRepository` alias maps.
- **Dependencies:** owner product decision; strong data migration plan; do not start with UI.
- **Risks:** very high for personal data, backups, progress/session links, achievements, tests.
- **Acceptance:** only after explicit owner approval and a reviewed additive migration with rollback/preservation proof.
- **Complexity:** High.

---

## 11. Testing and verification checklist

Use the smallest tier in `docs/VERIFICATION-MATRIX.md` for each phase. Compilation is not instrumentation execution. Emulator screenshots are not owner physical-device evidence. Owner tests on the physical phone; agents must not run ADB/instrumentation against the owner's phone.

### Per-area tests

**Area 1 — images**

- [ ] `CompositionArtworkAssetsTest`: all manifest entries valid, hashes, dimensions, licence, source, credit; separate reachable CID entries from unresolved legacy entries; no orphan files.
- [ ] Coverage report v3: 324 works; 22 reachable before expansion; correct per-composer counts; 54 unresolved explicitly labelled not shown.
- [ ] Loader unit: CID hit, alias hit, unknown miss, hash corruption fallback, decode sampling at 256/512/768, LRU key separation.
- [ ] UI: work with image, work without image + fallback disabled (placeholder), fallback enabled with PD portrait, fallback with attribution-required portrait showing credit, accessible description.
- [ ] Manual: offline/airplane mode, scrolling through long composer list, low-memory behavior, font scale, Ivory/Nocturne, check APK size delta.
- [ ] Not tested here: no actual UI/APK was run.

**Area 2 — navigation**

- [ ] Resolver unit tests: CID, legacy curated slug, MusicBrainz ID, identity-link-only piece, unresolved ID.
- [ ] Navigation regression with real `NavHost`: Goldberg canonical, legacy, identity-only, unresolved; composer link from work; Op. 27 movement → popup; Nocturne no. 20 single unit; set heading behavior.
- [ ] Data audit: all collection entries resolve to work CIDs; no duplicate titles mapping unexpectedly; movement counts by work.
- [ ] UI tests: `BachRepertoireUiTest`, `ChopinCatalogueUiTest`, `RepertoireComposerSectionUiTest`, `NavigationRegressionTest`, `DiscoverNavigationTest`.
- [ ] Backup test: after restore of old fixture, raw IDs preserved; resolved display does not rewrite stored IDs.
- [ ] Not tested here: no navigation execution.

**Area 3 — "Vaše cvičení"**

- [ ] UI test: all existing actions present and functional; duplicate actions removed; one primary Practice; status change; edit dialog; session row review; history.
- [ ] Unit/repository: `PracticeInsights.forPiece`; history by piece and catalog; movement-link aggregation if added; no double counting; save success/failure.
- [ ] Navigation: history route includes both IDs and shows matching sessions; composer click works.
- [ ] UI states: missing piece/loading, no sessions, one session, >3 sessions, long titles, large font, narrow/tablet.
- [ ] Accessibility: headings, 48 dp targets, change-status label, error notice.
- [ ] Backup: no format change; round-trip pieces/sessions/movement rows.
- [ ] Manual/owner visual sign-off; not tested here.

**Area 4 — filter icon**

- [ ] `LibraryCatalogueFilterUiTest` all pass unchanged in behavior.
- [ ] `LibraryHomeNavigationUiTest` Repertoire control unchanged.
- [ ] New semantics/touch test; screenshot/manual check selected/disabled/default in Ivory and Nocturne.
- [ ] Not tested here.

### Shared checks for any future implementation

- `scripts/verify-fast.sh [--tests <pattern>]` for affected daily changes.
- `scripts/verify-integration.sh` at feature boundaries, full JVM tests + lint + instrumentation compilation.
- `scripts/verify-release.sh` only at release freeze with owner approval.
- Never edit verification script source for a version; no blind retries; append audit entries through `scripts/verify-audit.py`.
- Preserve `app/schemas/`, backup fixtures, historical docs; do not include AI co-author trailers.

---

## 12. Open product decisions

1. **Which screen is “work profile” for Area 3?** `CompositionScreen` (literal “Vaše cvičení”) or canonical `CatalogueWorkScreen`, or both shared? This blocks the redesign scope.
2. **Scope of “every catalogue work” for images.** The bundled v3 catalogue has 324 works. Online provider results can be thousands and are unbounded. Recommended scope: all 324 bundled curated works; generic online results keep existing behavior. Confirm.
3. **Work image coverage target.** Is the goal "work-specific image for every work" (302 new images, high effort/legal review), or "work-specific where feasible + composer portrait fallback" with full coverage visually? The latter can be reached faster.
4. **Composer portrait fallback and attribution.** Are CC BY / CC BY-SA composer portraits acceptable as work fallbacks if credited? Should the app show a credit/link on every fallback card, or only in an info sheet? Legal review is needed for ShareAlike. Recommended safe default: PD/CC0 only until credit UI is implemented.
5. **Goldberg “cycle” expectation.** Should a one-work set like `bach:set:goldberg` have its own cycle profile, or is the work profile the intended destination? The current model has no cycle profile.
6. **Cycle entity / multi-work opus normalization.** Should Chopin's multi-Nocturne opuses (Op. 9, 15, 27, 32, 37, 48, 55, 62) become separate works inside a cycle, or remain a single work with movements? This affects data semantics, practice units, history, and artwork. Do not change existing data without a migration plan.
7. **Zero-movement work labels.** Confirm the desired wording for single-unit works: “Work”, “Practice unit”, or keep “Part” with a different layout? Recommended: no "Part 1 of 1"; use work-level status.
8. **Repertoire row click behavior for curated works.** When identity-link evidence resolves a 0.18 piece to a curated work, should tapping the row open the work profile (recommended) even though that removes direct access to `PieceEditor`? If yes, confirm where personal notes/custom title should be shown/edited.
9. **Artwork credit surface.** Where should image credits/licences live: work detail only, a global licences screen, or both? Requirement says retain metadata; display policy needs owner/legal sign-off.
10. **History scope for curated works.** Should work-level practice history include movement-linked sessions, piece-linked sessions, or both? If both, define de-duplication and display rules.
11. **Standalone Discover filter controls.** Should the labelled Sort/Filter buttons in standalone `DiscoverScreen` also lose their frames, or only the icon-only Library Catalogue filter? Recommended: only the icon-only control to match Repertoire; labelled controls keep their established look.

---

## 13. Appendix — file and symbol index

### Area 1
- `app/src/main/java/com/opus/piano/ui/CompositionArtwork.kt` — `CompositionArtwork`, fallback policy, placeholder.
- `app/src/main/java/com/opus/piano/data/catalogue/BundledCompositionArtwork.kt` — manifest load, alias lookup, SHA check, `bitmap`, `decodeSampled`, LRU.
- `app/src/main/assets/catalogue/gould-catalogue-v3/artwork-manifest.json` — 76 entries, 22 CIDs + 54 unresolved legacy, 22 aliases.
- `app/src/main/assets/catalogue/artwork/` — 75 WebP files.
- `app/src/main/assets/catalogue/gould-catalogue-v3/identity-manifest.json` — unresolved alias evidence.
- `app/src/main/assets/catalogue/gould-catalogue-v3/catalogue.db` — 324 works.
- `docs/catalogue/artwork-coverage-report.json` — historical 0.18 report.
- `scripts/fetch_composition_artwork.py`, `scripts/optimize_bundled_images.py`.
- `app/src/test/java/com/opus/piano/catalogue/CompositionArtworkAssetsTest.kt`, `ChopinCatalogueTest.kt`.

### Area 2
- `app/src/main/java/com/opus/piano/data/catalogue/GouldCatalogueStore.kt` — `resolve`, snapshot, sets.
- `app/src/main/java/com/opus/piano/data/catalogue/ComposerCatalogue.kt` — `CuratedWork`, `CuratedSet`, `practiceMovements`, `ComposerCatalogues.work`, `buildCatalogue`.
- `app/src/main/java/com/opus/piano/data/Movements.kt` — progress, session links, `addWorkToRepertoire`, `addSession`.
- `app/src/main/java/com/opus/piano/data/catalogue/CatalogueRepertoire.kt` — `catalogueWorkIds`, `existingPiece`, link evidence.
- `app/src/main/java/com/opus/piano/ui/AppNavigation.kt` — routes.
- `app/src/main/java/com/opus/piano/ui/OpusApp.kt` — route wiring.
- `app/src/main/java/com/opus/piano/ui/RepertoireScreen.kt` — `curatedWorksByPiece`, row, composer sub-link, `LibraryFilterSort`.
- `app/src/main/java/com/opus/piano/ui/CatalogueWorkScreen.kt` — canonical work profile.
- `app/src/main/java/com/opus/piano/ui/ComposerCatalogueScreens.kt` — composer profile, set headings, `WorkCard`.
- `app/src/main/java/com/opus/piano/ui/DiscoverDetailScreen.kt`, `DiscoverScreen.kt`, `DiscoverComponents.kt` — search/profile/redirect.
- `app/src/main/java/com/opus/piano/ui/MovementPopup.kt` — movement status/history/manual session/Studio.

### Area 3
- `app/src/main/java/com/opus/piano/ui/CompositionScreen.kt` — literal "Your practice" section.
- `app/src/main/java/com/opus/piano/ui/OpusComponents.kt` — `PieceEditor`, `PieceRowContent`, `SessionRow`, `Choice`.
- `app/src/main/java/com/opus/piano/ui/JournalComponents.kt` — journal cards/buttons.
- `app/src/main/java/com/opus/piano/data/PracticeInsights.kt` — `forPiece`.
- `app/src/main/java/com/opus/piano/ui/PracticeHistoryScreen.kt` — history paging.
- `app/src/main/java/com/opus/piano/data/PracticeData.kt` — `historyPage` query.
- `app/src/main/java/com/opus/piano/ui/OpusViewModel.kt` — `save`.
- `app/src/main/res/values/strings.xml`, `values-cs/strings.xml` — `msg_your_practice_e682`, `msg_my_practice_0448`, etc.

### Area 4
- `app/src/main/java/com/opus/piano/ui/DiscoverFilters.kt` — `CatalogueFilterButton`, `FilterCategory`, `CatalogueFilterRow`.
- `app/src/main/java/com/opus/piano/ui/RepertoireScreen.kt` — header, `LibraryFilterSort`.
- `app/src/androidTest/java/com/opus/piano/LibraryCatalogueFilterUiTest.kt`.
- `app/src/androidTest/java/com/opus/piano/LibraryHomeNavigationUiTest.kt`.

### Verification status of this audit

- Inspected source and bundled data: yes.
- Ran existing tests/builds/emulator/UI: **no**.
- Verified actual app behavior on device: **no**.
- Modified tracked product files: **no**.
- Only file created: this report.

created by stokonn with love <3
