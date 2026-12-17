# Bach catalogue audit — bundled MusicBrainz duplicates removed

Owner request (2026-12-09): compare every bundled Bach work with the curated
200-work Bach catalogue, remove obsolete old entries safely, preserve user data,
Notebook works and other composers, check duplicates and collection references,
and run the catalogue/database tests. All changes stay local on
`gould-0.18-ui-fixes`; nothing was committed, pushed, merged or published.

## What was compared

| Source | Bach works | Notes |
| --- | --- | --- |
| `assets/bach/bach-catalogue.json` (curated) | 200 works, 400 movements | BWV 772–998 keyboard scope, 2 Notebook collections, 53 entries |
| `assets/catalogue/musicbrainz-core-20261205/catalogue.dbz` (before) | 6,318 | generic MusicBrainz works credited to J.S. Bach |
| `catalogue.dbz` (after) | 5,424 | 894 superseded duplicates removed |

Classification of the 6,318 bundled records:

- **899** carried a BWV that the curated catalogue presents (185 of the 200
  curated works had a generic counterpart).
- **5** of those are the MusicBrainz ids the curated works use for composition
  artwork — protected and kept.
- **894** were superseded duplicates → removed.
- **5,419** are Bach works outside the curated keyboard scope (cantatas, organ
  works, vocal music, appendix works) or not covered by it → retained. They are
  not obsolete; the app never claimed to replace them.
- **49** Bach-credited BWV Anh./Notebook works remain. No Anna Magdalena work
  was removed.

## Removal mechanism

Removal happens in the reviewed bundle rebuild, never by editing the asset by
hand:

- `scripts/audit_bach_catalogue.py` performs the comparison, validates the
  curated catalogue and (with `--write-superseded`) writes the reviewed list to
  `scripts/bach-superseded.json`. Every entry records the MusicBrainz id, title,
  BWV, the curated work id and its evidence.
- `scripts/build_curated_bundle.py` reads that list with strict validation: a
  record is only dropped if it is a `work`, action `SUPERSEDED`, confidence
  `high`, has evidence and a reason, names an existing curated work with the same
  BWV, is **not** an artwork source, and is present in the cached dataset. The
  whole normalised-title group of a superseded record is dropped too, otherwise
  MusicBrainz's duplicate record would return through the title dedup step
  (the first rebuild showed exactly that: 894 listed, 562 net removed).
- `scripts/audit_canonical_catalogue.py --check` now also fails if any
  superseded id returns to the bundle or the list names an unknown curated work.

Rebuild command (same reviewed snapshot as the shipped bundle):

```
python3 scripts/build_curated_bundle.py \
  --snapshot 20261205-012900 --retrieved-at 2026-12-05T01:29:00Z
python3 scripts/package_musicbrainz_catalogue.py \
  build/curated-catalogue/bundle/catalogue.db \
  app/src/main/assets/catalogue/musicbrainz-core-20261205/catalogue.dbz
python3 scripts/check_curated_catalogue.py --write-pin
```

Result: 82,890 → **81,996 works**, 82,943 → **82,049 credits**, 113,075 →
110,204 aliases, 82,990 → 82,096 external identities; bundle 29,764,550 →
29,407,338 bytes; database 82,944,000 → 81,866,752 bytes, SHA-256
`71aa31e6014d43e7b2071b7a1a79d7e3a3b365cd3305de9ad23ddc2b70e71b26`; asset
SHA-256 `560002b99c679a70a6195aee2013cc801d94f647cbf204ae10f21b8328d04e21`.
Pin re-recorded in `scripts/curated-catalogue-pin.json`.

## Duplicates and references

- Curated catalogue: 0 duplicate work ids, 0 duplicate BWV numbers, 0 duplicate
  collection ids, 0 duplicate movement ids, 0 broken `workId` links and 0
  BWV/link mismatches. Repeated titles are legitimate (e.g. *Prelude and Fugue in
  C major* exists in both WTC books with different BWV 846/870).
- Two Notebook entries carry a movement-level BWV (`BWV 988/1`, `BWV 846/1`)
  while linking the full work; the audit compares base BWV numbers so these are
  valid, not broken.
- Bundle after removal: no curated BWV has a generic duplicate left, and the 5
  artwork-source rows stay so `CompositionArtworkAssetsTest` and the curated
  works' artwork continue to resolve.

## User data preservation

No Room database, backup, piece, session, favourite, journal entry, progress or
movement state was modified. Removal only shrinks the read-only bundled
catalogue. A personal piece that stored one of the removed ids keeps its stored
title, composer, practice time and history; the nullable catalogue lookup simply
stops resolving artwork/detail for that id (existing fallback paths, inspected in
`RepertoireScreen`, `CompositionScreen` and `CompositionArtwork`). The curated
Bach works, their movements and `movement_progress` are unaffected.

## Verification (executed)

- `python3 scripts/audit_bach_catalogue.py --check` → PASS, canonical integrity
  clean, 0 superseded records left, 5 artwork records and 49 notebook works
  retained.
- `python3 scripts/audit_canonical_catalogue.py --check` → PASS (0 high, 22
  medium, 13 low candidates; integrity ok).
- `python3 scripts/check_curated_catalogue.py` → PASS, bundle matches the new
  pin (100 composers, 81,996 works).
- `python3 scripts/check_curated_composers.py` → PASS.
- `python3 scripts/check_gould_bach_catalogue.py` → PASS;
  `scripts/test_gould_bach_catalogue.py` → 12/12.
- JVM catalogue/database tests and `scripts/check_migrations.py` → see the
  stage checklist for the exact executed counts.

**Not executed.** Owner physical-device acceptance (agent device access is
prohibited); no APK/emulator run for this data-only change. All changes remain
uncommitted and local.

created by stokonn with love <3
