# Gould 0.20 artwork coverage report — 2026-12-29

This dated report appends the 0.20 coverage accounting to the historical 0.18 record
(`artwork-coverage-report.json` and `COMPOSITION-ARTWORK-PROVENANCE.md`). Those older files are
kept unchanged as evidence, including their obsolete 82,890-work denominator.

## Method

Coverage is measured against the bundled Gould Catalogue 3.0 package
(`app/src/main/assets/catalogue/gould-catalogue-v3/`), which contains **324 curated works**
(200 Bach, 124 Chopin). `scripts/check_artwork_coverage.py` verifies every work independently:

- **Work-specific artwork** is found only by the work's canonical CID or an explicit manifest
  alias for its legacy `artworkWorkId`. No lookup uses title text. The file must exist under
  `catalogue/artwork/`, match its recorded SHA-256 and byte count, have positive dimensions and
  carry title, author, credit, source page and a public-domain/CC0 licence.
- **Composer-portrait fallback** is found only by the work's exact composer key. The portrait
  must exist under `catalogue/portraits/`, match its recorded SHA-256 and byte count, and carry
  author, credit, licence and source-page metadata. The UI labels it as a composer portrait
  fallback and exposes an Image credit action.
- Historical artwork entries that belong to unresolved source identities are **not** counted as
  coverage and are never shown. All 54 remain verified in the manifest with valid files.

## Result

| Bucket | Works |
| --- | ---: |
| Curated works | 324 |
| Work-specific verified artwork | 22 |
| Credited composer-portrait fallback | 302 |
| Uncovered | 0 |
| **Total visual coverage** | **324 / 324 (100%)** |

Per composer:

| Composer | Works | Work-specific artwork | Credited portrait fallback |
| --- | ---: | ---: | ---: |
| Johann Sebastian Bach | 200 | 5 | 195 |
| Frédéric Chopin | 124 | 17 | 107 |

Retained unresolved legacy artwork entries: 54 (valid hashes, not reachable by any curated work,
explicitly excluded from coverage).

Machine-readable output: `docs/catalogue/artwork-coverage-report-0.20.json`.

created by stokonn with love <3
