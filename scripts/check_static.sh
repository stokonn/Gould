#!/usr/bin/env bash
# Pure-Python host checks shared by CI and the verification tiers.
# Runs from the repository root; exits non-zero on the first failing check.
set -euo pipefail
cd "$(dirname "$0")/.."

checks=(
  check_migrations
  check_backup_fixtures
  check_portable_v5_fixtures
  check_localization
  check_history_paging
  check_ui_literals
  check_agent_policy
  check_admin_retirement
  check_publication_workflows
  check_curated_catalogue
  check_curated_composers
  check_gould_bach_catalogue
  check_gould_chopin_catalogue
)
for check in "${checks[@]}"; do
  echo "== $check"
  python3 "scripts/$check.py"
done

echo "== audit_canonical_catalogue --check"
python3 scripts/audit_canonical_catalogue.py --check
echo "== audit_bach_catalogue --check"
python3 scripts/audit_bach_catalogue.py --check
echo "== audit_chopin_catalogue --check"
python3 scripts/audit_chopin_catalogue.py --check

echo "== python unit tests"
python3 -m unittest discover -s scripts -p 'test_*.py'

echo "== static checks PASS"
