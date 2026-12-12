# Gould scripts

Only the scripts listed under **Authoritative pipeline** and **Catalogue data
pipeline** are expected to be current. Everything else is retained for
reproducibility of older evidence and must not be assumed to run against the
current tree. See [AGENTS.md](../AGENTS.md) for the rules that govern when each
tier may run.

## Authoritative pipeline

| Script | Purpose |
|---|---|
| `verify-fast.sh` | FAST tier: affected-module compilation, JVM unit tests, fast Python checks. Everyday use. |
| `verify-integration.sh` | INTEGRATION tier: full JVM suite, lint, instrumentation compilation, optional single-emulator execution. |
| `verify-release.sh` | RELEASE tier: the mandatory Gradle command plus all mandatory policy checks. |
| `gradle-lock.sh` | Host-wide lock so only one heavyweight Gradle workflow runs at a time. |
| `verify-audit.py` | Appends one audit line per tier run to `docs/planning/gould-0.13/verification-audit.jsonl`. |
| `build-optimized-local.sh` | Local unsigned R8 build for invalidated sources (no daemon, no emulator). |
| `check_*.py` | Fast policy/data checks wired into `quality.yml` and the tier scripts (`check_migrations`, `check_backup_fixtures`, `check_localization`, `check_history_paging`, `check_ui_literals`, `check_agent_policy`, `check_admin_retirement`, `check_publication_workflows`, `check_curated_catalogue`, `check_curated_composers`, `check_gould_bach_catalogue`, `check_gould_chopin_catalogue`). |
| `audit_canonical_catalogue.py`, `audit_bach_catalogue.py`, `audit_chopin_catalogue.py` | Canonical/Bach/Chopin data audits; the `--check` mode is mandatory in CI. |
| `test_*.py` | Python regressions for the checks above, the curated pin, publication workflows and emulator network assertion. |
| `check_curated_apk.py`, `verify-upgrade-signing.sh` | Release-artifact gates: bundled catalogue bytes in the APK and certificate/upgrade compatibility. |
| `verify_quality_apk.py` | Historical APK layout/quality inspector; useful for release audits, not part of CI. |

## Catalogue data pipeline

Run deliberately when the bundled catalogue must change; each step writes to
`build/curated-018/` (ignored) and the committed outputs are listed in
`docs/planning/gould-0.18/`.

| Script | Purpose |
|---|---|
| `fetch_curated_catalogue.py` | Download the reviewed 100-composer MusicBrainz dataset into the on-disk cache. |
| `fetch_composer_portraits.py`, `fetch_composition_artwork.py` | Fetch licensed portrait/artwork metadata and images. |
| `build_gould_bach_catalogue.py`, `build_gould_chopin_catalogue.py` | Generate the curated per-composer JSON assets under `app/src/main/assets/`. |
| `build_curated_bundle.py` | Build the compact schema-2 `catalogue.dbz` bundle from the cached dataset. |
| `optimize_bundled_images.py` | Reprocess bundled images to the size budget and update the artwork manifests. |
| `curated-catalogue-pin.json`, `*-superseded.json`, `catalogue-exclusions.json`, `curated-composer-mbids.json` | Reviewed inputs pinned by the audits; change only with a new audit run. |

## Common commands

```bash
scripts/verify-fast.sh                         # everyday change
scripts/verify-fast.sh --tests '*Catalogue*'   # focused JVM test pattern
scripts/verify-integration.sh                  # feature boundary
scripts/verify-release.sh                      # frozen release gate
python3 scripts/check_gould_bach_catalogue.py  # one curated catalogue
audit_chopin_catalogue.py --check              # audit mode used by CI
scripts/build_curated_bundle.py                # rebuild catalogue.dbz from the dataset
```

All tier scripts take the host Gradle lock and run one heavyweight workflow at a
time; see `AGENTS.md` for when each tier may run.

## Optional device/release helpers

`ci_android_acceptance.sh`, `ci_android_instrumentation.sh`,
`ci_install_api36_image.sh`, `ci_wait_for_system_services.sh`,
`verify_emulator_upgrade.py`, `run-gould014-emulator-verification.sh`,
`emulator_ui.py`, `measure-startup.sh` and `package_musicbrainz_catalogue.py`
drive an explicitly identified disposable emulator or produce release/benchmark
evidence. They never target the owner's phone and are not required for
acceptance.

## Historical and one-off tools

Retained as provenance or to reproduce older evidence; not referenced by the
current pipeline:

- `catalogue_generator.py`, `generate_musicbrainz_catalogue.py`,
  `build_curated_catalogue.py` — earlier (0.11–0.15) catalogue builders, covered
  by their own regressions.
- `benchmark_catalogue_search.py` — Gould 1.0 search benchmark.
- `stage8/`, `stage8c/`, `community-local/` — Goldberg 0.11 Stage 8 acceptance
  harnesses referenced by the dated maintenance records. `community-local/` keeps
  its historical name; the application package it once exercised is now
  `data/drafts/` and is device-local only.
- `render_gould_012_icon.py`, `gradle-lock.sh`-adjacent release helpers and
  `resolve_classical_composers.py` — generation/provenance utilities for
  already-shipped assets.
- `fixtures/` — input fixtures for the emulator network assertion test.

When adding a script, put it in the appropriate group above so the next
developer does not have to guess which tool is authoritative.
