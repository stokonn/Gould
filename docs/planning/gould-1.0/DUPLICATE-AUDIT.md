# Duplicate catalogue audit — Gould 1.0

Source: bundled MusicBrainz snapshot `musicbrainz-core-20261114` (100 artists, 105,032 works).

## Findings

- All 100 MusicBrainz artist rows have distinct case-insensitive titles; no duplicate normalized artist names exist in the bundled snapshot.
- 13 artists carry Cyrillic display titles with Latin sort names. They are distinct artist records and were not merged.
- Duplicate work titles are distinct MusicBrainz work IDs. Examples: 20 rows titled "Pictures at an Exhibition" and 21 rows titled "Symphony no. 9 … IV. Finale". These remain separate records; title alone is not identity.
- The duplicate composer rows visible in older UI came from `catalog_composers` (legacy OpenOpus rows), e.g. "Antonio Salieri" twice and "Antonio Vivaldi" twice.
- No database row is deleted. Display canonicalisation groups only rows sharing normalized name, birth year, death year and period, preferring the row with the most works; ties use the smallest stable ID.
- Missing life dates or period keep rows separate; a shared display name alone is never treated as identity.
- Composer detail resolves a legacy ID to its canonical ID and includes all collapsed IDs' works so no relationship is hidden.

## Regression coverage

- `Gould1SearchFilterTest.duplicateLegacyComposersWithIdenticalEvidenceCollapse`
- `Gould1SearchFilterTest.sharedNameAloneIsNeverMerged`
- `Gould1SearchFilterTest.canonicalComposerPrefersTheRowWithWorks`
- `CatalogueRepository`/`CatalogRepository` use `canonicalCatalogueComposers` without changing Room schema or stored IDs.

## Verified picker duplication and fix — 2026-11-28

Bundled snapshot evidence (read-only, decompressed to a temporary copy; the owner database was
never opened):

- `entities` = 105,132 (100 artists + 105,032 works), every row `active`, every source `musicbrainz`.
- No duplicate active artist title exists **inside** the snapshot. `Antonio Salieri`,
  `Antonio Vivaldi`, `Benjamin Britten` and `Carl Nielsen` each appear exactly once.
- The device picker rendered each of those names twice, so the second row is not bundled data.

Root cause: the composer picker reads active catalogue artists (`ARTIST_FILTER_SQL` in
`DiscoverRepository.kt`), not the legacy `catalog_composers` table. A retained legacy OpenOpus
import (`CatalogueIngestion.accept` / `CatalogueRepository.importLegacySnapshot`) creates a second,
`active` artist entity with the same display name and its own provider identity
(`openopus:<id>`), because cross-provider identity is never inferred from a matching title — that
is deliberate. The picker query then returned both rows and the dropdown drew two identical labels.

Fix (presentation layer only): `groupArtistFilterRows` groups picker rows by normalized display
title, with candidates ordered by composer-credit count in SQL
(`ORDER BY e.title, credits DESC, e.id`) and exposed as `DiscoverFilters.artistGroups`. The dropdown
(`CatalogueFilterRow` in `DiscoverScreen.kt`) shows one label per name and, when selected, applies
**every** underlying entity ID so no credited work becomes unreachable. The query also excludes
redirected artists, matching every other search surface.

No row, alias or relationship was deleted, merged or rewritten: both `entities` rows, both
identities and all credit edges remain, and artist detail still resolves either ID. Genuinely
distinct composers keep their own label; two different people sharing a display name share one
label but keep both identities selected.

Regression coverage: `CatalogueSearchPipelineTest.composerPickerShowsIdenticalNamesOnceAndKeepsBothIdentities`
and `identicalNamesComeFromTwoDistinctStoredEntities`, plus the existing `Gould1SearchFilterTest`
canonicalisation tests.

Documented limitation: the retained legacy copy stays `active`, so full-text search results can
still list the same display name twice. Quarantining or merging it would hide local metadata the
bundled snapshot does not contain, which the data-preservation policy forbids doing implicitly.
