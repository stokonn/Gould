# Chopin catalogue audit — bundled MusicBrainz duplicates removed

The curated Chopin catalogue
(`app/src/main/assets/chopin/chopin-catalogue.json`) and the generic
MusicBrainz bundle are separate datasets. The bundle still contained generic
records for works the curated catalogue now presents, so the reviewed Bach
cleanup pipeline was extended to Chopin.

## What was compared

| Source | Chopin works | Notes |
| --- | --- | --- |
| Curated `chopin-catalogue.json` | 124 works, 202 movements | 111 confirmed, 1 probable, 8 uncertain, 3 doubtful, 1 disputed |
| Bundled `catalogue.dbz` (before) | 563 | generic MusicBrainz works credited to Frédéric Chopin |
| Bundled `catalogue.dbz` (after) | 541 | 22 superseded duplicates removed |

Classification of the 563 bundled records:

- **22** matched a curated secure work by normalized title plus opus or
  B./KK identity, carried no arrangement/version disambiguation and were not
  artwork sources → superseded and removed.
- **73** protected records were kept: bundled artwork sources, movement-level
  records, arrangements/transcriptions/orchestrations and records whose
  curated work is uncertain or doubtful.
- **468** are Chopin works outside the curated scope or are not direct
  duplicates (individual opus movements, songs, concert works, tributes) and
  remain in the general catalogue.

Two doubtful curated works (Mazurka B. 4, Contredanse B. 17) deliberately keep
their generic records; the audit never treats an uncertain attribution as
`high` confidence. `Cantabile` (BI 84) is also preserved because its generic
identifier form differs from the curated B. 84 form.

## Removal mechanism

Removal happens in the reviewed bundle rebuild, never by editing the asset by
hand:

- `scripts/audit_chopin_catalogue.py` performs the comparison, validates the
  curated catalogue, and with `--write-superseded` writes
  `scripts/chopin-superseded.json`. Every entry records the MusicBrainz id,
  title, curated work id and catalogue number, evidence and reason.
- `scripts/build_curated_bundle.py` reads that list with strict validation: the
  record must be a `work`, action `SUPERSEDED`, confidence `high`, with evidence
  and a reason; it must name an existing **secure** curated Chopin work, must not
  be an artwork source, and must exist in the cached dataset. Its normalized
  title group is scoped to the Chopin composer id, so a second MusicBrainz
  variant of the same composition cannot become the new representative.
- `scripts/audit_chopin_catalogue.py --check` is the regression gate and runs in
  `scripts/verify-fast.sh` and `.github/workflows/quality.yml`. It fails if any
  superseded id returns, if a listed entry names an unknown or uncertain work,
  or if a listed record is an artwork source.

Rebuild command (same reviewed snapshot as the shipped bundle):

```
python3 scripts/build_curated_bundle.py \
  --snapshot 20261205-012900 --retrieved-at 2026-12-05T01:29:00Z
python3 scripts/package_musicbrainz_catalogue.py \
  build/curated-catalogue/bundle/catalogue.db \
  app/src/main/assets/catalogue/musicbrainz-core-20261205/catalogue.dbz
python3 scripts/check_curated_catalogue.py --write-pin
```

Result: 81,996 → **81,974 works**; database 81,866,752 → **81,846,272 bytes**
SHA-256 `bff64a1b095a33a1b71043f023577e4439b93d10ffdcc122756d2a5c703a774a`;
asset 29,407,338 → **29,403,781 bytes** SHA-256
`5cdb2fae4b3c49442b776640a261e055fd10e88610404fc926f434284f26ce19`.
`scripts/curated-catalogue-pin.json` was re-recorded with `--write-pin`.

## User data preservation

No Room database, piece, session, favourite, journal entry, movement progress,
backup or draft was modified. Only the read-only bundled catalogue shrank. A
personal piece that stored a removed MusicBrainz id keeps its stored title,
composer, practice time and history; the catalogue lookup simply stops resolving
that generic record, using the existing fallback paths. Curated Bach and Chopin
works, their movements and `movement_progress` are unaffected.

## Verification (executed)

- `python3 scripts/audit_chopin_catalogue.py --check` → PASS, 0 superseded
  records left, 73 protected records retained.
- `python3 scripts/audit_bach_catalogue.py --check` → PASS, 894 Bach duplicates
  still removed, 5 artwork and 49 notebook works retained.
- `python3 scripts/audit_canonical_catalogue.py --check` → PASS.
- `python3 scripts/check_curated_catalogue.py` → PASS against the new pin.
- `python3 scripts/check_curated_composers.py` → PASS.

**Not executed.** Owner physical-device acceptance (agent device access is
prohibited); emulator visual QA is recorded separately in
`CHOPIN-CATALOGUE.md`.

created by stokonn with love <3
