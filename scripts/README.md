# Gould scripts

All general-purpose scripts are version-independent and run against the current
repository structure. Use the project Gradle wrapper; see
[`AGENTS.md`](../AGENTS.md) and [`docs/VERIFICATION-MATRIX.md`](../docs/VERIFICATION-MATRIX.md)
for when each verification tier may run.

## Verification pipeline

| Script | Purpose |
|---|---|
| `verify-fast.sh` | FAST tier: app compile, app JVM tests, `:activity-domain:jvmTest`, shared static checks. |
| `verify-integration.sh` | INTEGRATION tier: full app and activity-domain JVM suites, shared static checks, lint, instrumentation compilation, optional single-emulator execution. |
| `verify-release.sh` | RELEASE tier: mandatory clean Gradle command (including `:activity-domain:jvmTest`) + all shared static checks. |
| `check_static.sh` | Shared pure-Python checks used by CI and all verification tiers. |
| `gradle-lock.sh` | Host-wide lock so only one heavyweight Gradle workflow runs at a time. |
| `verify-audit.py` | Appends one source-bound audit line to `docs/verification/verification-audit.jsonl` (app version, commit, time, tier, status, hashes). |
| `build-optimized-local.sh` | Local unsigned R8 build for invalidated sources (no daemon, no emulator). |
| `build-apk.sh` | Debug APK build with versioned output filename and metadata. |

## Static checks (used by `check_static.sh` and CI)

| Script | Purpose |
|---|---|
| `check_migrations.py` | Host SQLite check of every exported Room schema migration to the latest schema. |
| `check_backup_fixtures.py` | Historical backup fixture preservation and schema compatibility. |
| `check_portable_v5_fixtures.py` | Validated synthetic portable v5 fixtures against the real Room schema. |
| `check_localization.py` | English/Czech resource parity, placeholders, plurals and locales. |
| `check_history_paging.py` | History paging and duplicate/legacy attribution invariants. |
| `check_ui_literals.py` | Prevents new raw hard-coded UI strings. |
| `check_agent_policy.py` | Canonical policy keywords, `AppContainer` boundary, thin agent adapters and local Wiki navigation. |
| `check_admin_retirement.py` | Fails if the retired backend/admin surface reappears. |
| `check_publication_workflows.py` | Ensures workflows stay verification-only with least privilege and no release publishing. |
| `check_gould_catalogue_v3.py` | Read-only validation of the bundled Gould Catalogue 2.0 v3 package (`catalogue.db` hash, counts, CIDs, aliases, FKs, FTS). |
| `check_curated_catalogue.py`, `check_curated_composers.py` | Legacy reviewed pin and composer data checks for historical assets. |
| `check_gould_bach_catalogue.py`, `check_gould_chopin_catalogue.py` | Curated Bach/Chopin JSON asset validation (historical asset checks). |
| `check_artwork_coverage.py` | Validates that all 324 curated works resolve to hash-verified work artwork or a credited composer-portrait fallback; unresolved legacy assets never count. |
| `audit_canonical_catalogue.py`, `audit_bach_catalogue.py`, `audit_chopin_catalogue.py` | Catalogue audits; `--check` mode is mandatory in CI. Reports live in `docs/catalogue/`. |
| `test_*.py` | Python regression tests discovered by `unittest discover -p 'test_*.py'`. |

## Catalogue data pipeline

Run deliberately when the bundled catalogue must change; working files go to
`build/curated-catalogue/` (ignored). Committed outputs are under
`app/src/main/assets/` and `docs/catalogue/`.

| Script | Purpose |
|---|---|
| `fetch_curated_catalogue.py` | Download the reviewed 100-composer MusicBrainz dataset into the on-disk cache. |
| `fetch_composer_portraits.py`, `fetch_composition_artwork.py` | Fetch licensed portrait/artwork metadata and images. |
| `build_gould_bach_catalogue.py`, `build_gould_chopin_catalogue.py` | Generate the curated per-composer JSON assets. |
| `build_curated_catalogue.py` | Build a compact Room catalogue from selected MBIDs in an inspected Core database (schema-allowlisted object copy). |
| `build_curated_bundle.py` | Build the compact schema-2 `catalogue.dbz` bundle from the cached dataset. |
| `package_musicbrainz_catalogue.py` | Deterministic gzip packaging helper for large catalogue databases. |
| `optimize_bundled_images.py` | Reprocess bundled images to the size budget and update artwork manifests. |
| `resolve_classical_composers.py` | Regenerate the reviewed composer MBID selection from a Core dump. |
| `benchmark_catalogue_search.py` | Host search-ranking benchmark for a catalogue database. |
| `curated-catalogue-pin.json`, `*-superseded.json`, `catalogue-exclusions.json`, `curated-composer-mbids.json` | Reviewed inputs pinned by audits; change only with a new audit run. |

## Release and artifact helpers

| Script | Purpose |
|---|---|
| `verify-upgrade-signing.sh` | Compare published and candidate APK certificates with `apksigner`. |
| `check_curated_apk.py` | Legacy 0.18 MusicBrainz `.dbz` bundle APK check; not applicable to the current v3 package. Use `check_gould_catalogue_v3.py` plus APK archive inspection for the current catalogue. |
| `verify_quality_apk.py` | APK layout/quality inspector for release audits. |
| `verify_emulator_upgrade.py`, `upgrade_table_expectations.py` | Seeded in-place upgrade verification on an identified disposable emulator. |

## Optional emulator/device helpers

These never target the owner's physical phone and are not required for acceptance.

- `ci_android_acceptance.sh`, `ci_android_instrumentation.sh`,
  `ci_install_api36_image.sh`, `ci_wait_for_system_services.sh` — drive the
  optional GitHub emulator workflow.
- `emulator_ui.py`, `measure-startup.sh` — explicitly `emulator-NNNN`-only UI
  capture and startup timing helpers.
- `fixtures/` — committed input fixtures for the emulator network assertion test.

When adding a script, place it in one of the groups above and keep it free of
release-specific paths and version assumptions.
