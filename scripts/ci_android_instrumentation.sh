#!/usr/bin/env bash
# Full connected suite on the single disposable Actions emulator. Never a phone.
set -euo pipefail
mkdir -p emulator-ci-results
export ANDROID_SERIAL=emulator-5554
SERIAL="$ANDROID_SERIAL"
QEMU="$(adb -s "$SERIAL" shell getprop ro.kernel.qemu | tr -d '\r')"
test "$QEMU" = 1 || { echo 'Refusing non-emulator target'; exit 1; }
# Reject additional devices rather than allowing Gradle to select them.
adb -s "$SERIAL" devices > emulator-ci-results/adb-devices.txt
test "$(awk 'NR>1 && NF>=2 {count++} END {print count+0}' emulator-ci-results/adb-devices.txt)" = 1
# Refuse to start the connected suite until system_server has published the
# services installation and the runner depend on; the pinned action only
# gates on sys.boot_completed (see scripts/ci_wait_for_system_services.sh).
source "$(dirname "${BASH_SOURCE[0]}")/ci_wait_for_system_services.sh"
wait_for_system_services "$SERIAL" emulator-ci-results
{
  echo "serial=$SERIAL"
  adb -s "$SERIAL" shell getprop ro.build.version.sdk
  adb -s "$SERIAL" shell getprop ro.build.fingerprint
  adb -s "$SERIAL" shell wm size
  adb -s "$SERIAL" shell wm density
  adb -s "$SERIAL" shell settings get system font_scale
} > emulator-ci-results/emulator-identity.txt
EXPECTED_API_LEVEL="${CI_EXPECTED_API_LEVEL:-36}"
ACTUAL_API_LEVEL="$(adb -s "$SERIAL" shell getprop ro.build.version.sdk | tr -d '\r')"
test "$ACTUAL_API_LEVEL" = "$EXPECTED_API_LEVEL" || {
  echo "Expected emulator API $EXPECTED_API_LEVEL, got $ACTUAL_API_LEVEL"
  exit 1
}
collect() {
  # Instrumentation exports synthetic Admin renders before suite uninstall.
  adb -s "$SERIAL" pull /data/local/tmp/goldberg-discover emulator-ci-results/discover-evidence > emulator-ci-results/discover-evidence-pull.txt 2>&1 || true
  adb -s "$SERIAL" pull /data/local/tmp/goldberg-stage7b emulator-ci-results/admin-evidence > emulator-ci-results/admin-evidence-pull.txt 2>&1 || true
  adb -s "$SERIAL" logcat -d -v threadtime > emulator-ci-results/logcat.txt 2>&1 || true
  adb -s "$SERIAL" shell dumpsys activity activities > emulator-ci-results/activity.txt 2>&1 || true
  adb -s "$SERIAL" exec-out screencap -p > emulator-ci-results/final-screen.png 2> emulator-ci-results/screencap.err || true
}
trap collect EXIT
set -o pipefail
case "${CI_VERIFICATION_SCOPE:-all}" in
  simplifier)
    CLASSES='com.opus.piano.DatabaseSimplifierTest,com.opus.piano.DatabaseSimplifierUiTest,com.opus.piano.DiscoverEditorialAcceptanceTest'
    echo "Focused follow-up: $CLASSES; prior full-run and upgrade evidence retained separately" | tee emulator-ci-results/instrumentation-scope.txt
    ./gradlew --no-daemon --max-workers=1 connectedDebugAndroidTest "-Pandroid.testInstrumentationRunnerArguments.class=$CLASSES" 2>&1 | tee emulator-ci-results/instrumentation-gradle.log
    ;;
  recordings)
    CLASSES='com.opus.piano.StudioRecordingTest'
    echo "Focused recording regression: $CLASSES" | tee emulator-ci-results/instrumentation-scope.txt
    ./gradlew --no-daemon --max-workers=1 connectedDebugAndroidTest "-Pandroid.testInstrumentationRunnerArguments.class=$CLASSES" 2>&1 | tee emulator-ci-results/instrumentation-gradle.log
    ;;
  all|stage7b|stage7b-acceptance)
    echo 'Full connected suite' | tee emulator-ci-results/instrumentation-scope.txt
    ./gradlew --no-daemon --max-workers=1 connectedDebugAndroidTest 2>&1 | tee emulator-ci-results/instrumentation-gradle.log
    ;;
  *) echo 'Unsupported verification scope'; exit 1 ;;
esac
# A real UI smoke artifact, not proof of the Admin visual acceptance matrix.
# The connected-test runner removes its installed app during suite teardown.
# Restore the same built APK; keep signature compatibility strict with install -r.
adb -s "$SERIAL" install -r app/build/outputs/apk/debug/app-debug.apk > emulator-ci-results/smoke-install.txt
adb -s "$SERIAL" shell am start -W -n com.opus.piano/.MainActivity > emulator-ci-results/ui-start.txt
sleep 2
adb -s "$SERIAL" exec-out screencap -p > emulator-ci-results/app-smoke.png
