# Gould engineering handoff

Read [GOULD-CURRENT-STATUS.md](GOULD-CURRENT-STATUS.md), root
[AGENTS.md](../../AGENTS.md), [docs/VERIFICATION-MATRIX.md](../VERIFICATION-MATRIX.md)
and [docs/maintenance/LEGACY-CLEANUP.md](../maintenance/LEGACY-CLEANUP.md) first.

## Current state — December 17, 2026

- Latest published: Gould **0.18.0** GitHub pre-release (not Stable). Current
  source versionName `0.19.0-dev` / versionCode 19 contains the unreleased card-style
  appearance redesign and expanded achievements.
- Repository cleanup on branch `chore/repository-cleanup-universal` removed obsolete
  Stage 8 harnesses, obsolete catalogue generators and stale generated design
  artifacts while preserving historical checkpoints, verification/QA records and
  audit trails under `docs/ai`, `docs/planning`, `docs/verification` and
  `docs/maintenance`; consolidated static checks into `scripts/check_static.sh`
  (now used by CI and all verification tiers); added `:activity-domain:jvmTest`
  to the main JVM verification suite and CI; made `scripts/verify-audit.py`
  version-independent with a stable audit trail at
  `docs/verification/verification-audit.jsonl`; relocated current catalogue
  provenance to `docs/catalogue/`; restored the preservation/restore-retry
  instrumentation probes; and reimplemented the deleted Stage 3B fixture
  validation as `scripts/check_portable_v5_fixtures.py`.
- No commit or push was made as part of the cleanup without explicit owner
  authorization.

## Next steps

1. Review the cleanup branch changes and run commit/push only with owner approval.
2. Keep future tooling/CI free of release-specific paths; update only
   `app/build.gradle.kts` for version changes.
3. Owner-run physical-device acceptance and release signing/publication remain
   separate gates; never perform them automatically.

## Protected boundaries

- Preserve `app/schemas/`, historical backup fixtures, catalogue assets/audits and
  licensing/attribution files.
- Do not touch the owner's physical phone or production signing credentials.
- Do not reintroduce the retired backend/admin surface or remote infrastructure
  operations.
- Do not modify the independent PMP repository.

created by stokonn with love <3
