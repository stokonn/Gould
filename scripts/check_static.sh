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
  check_gould_bach_catalogue
  check_gould_chopin_catalogue
  check_artwork_coverage
)
for check in "${checks[@]}"; do
  echo "== $check"
  python3 "scripts/$check.py"
done

echo "== check_gould_catalogue_v3"
python3 scripts/check_gould_catalogue_v3.py

echo "== python unit tests"
python3 -m unittest discover -s scripts -p 'test_*.py'

echo "== static checks PASS"
