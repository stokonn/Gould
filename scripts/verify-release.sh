#!/usr/bin/env bash
# RELEASE tier — mandatory full release verification for Gould (final source freeze).
#
# Executes the project-policy mandatory host command (clean build, no daemon,
# single worker — reproducibility over speed), including the shared JVM suite and
# :activity-domain:jvmTest, plus all mandatory pure-Python policy checks. This
# script never publishes, never signs, never tags and never touches main.
# Release-specific artifact gates (signing identity, ZIP integrity, genuine
# published-version upgrade, security/privacy/licensing) run afterwards through
# their own documented scripts against the exact frozen commit — see
# docs/VERIFICATION-MATRIX.md.
set -euo pipefail
cd "$(dirname "$0")/.."
if [[ "${GOULD_GRADLE_LOCK_HELD:-}" != 1 ]]; then
  exec scripts/gradle-lock.sh "$PWD/scripts/verify-release.sh" "$@"
fi

start=$(date +%s)
detail_parts=()

fail() {
  scripts/verify-audit.py RELEASE FAIL $(($(date +%s) - start)) "${detail_parts[*]:-failed}" || true
  exit 1
}

echo "== RELEASE: mandatory policy build & tests (clean, no-daemon, max-workers=1) =="
./gradlew clean assembleDebug testDebugUnitTest :activity-domain:jvmTest \
  assembleDebugAndroidTest lintDebug --no-daemon --max-workers=1 --no-parallel || fail
detail_parts+=("policy-clean-gate")

echo "== RELEASE: mandatory policy checks =="
scripts/check_static.sh || fail
detail_parts+=("static-checks")

elapsed=$(($(date +%s) - start))
scripts/verify-audit.py RELEASE PASS "$elapsed" "${detail_parts[*]}"
echo "== RELEASE host gate PASS in ${elapsed}s =="
echo "Remaining release gates (signing artifact, compatible upgrade, security/privacy/licensing,"
echo "performance, owner physical-device acceptance) are executed separately per"
echo "docs/VERIFICATION-MATRIX.md against this exact commit before any publication decision."
