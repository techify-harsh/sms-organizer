#!/usr/bin/env bash
# Quick test while building: only the test classes a change touched, in minutes instead of the hour run.sh takes.
# run.sh stays the one full run at the end, before a release.
#
#   e2e/quick.sh F08SwipeTest F32ChatStampTest       instrumented classes on the emulator
#   e2e/quick.sh F08SwipeTest#sw_h6_armedRowShowsBothActions   one test
#   e2e/quick.sh --jvm 'net.smsdesk.data.sms.*'       JVM tests only (no emulator), a Gradle --tests pattern
#   e2e/quick.sh F31SenderIdTest --jvm '*SenderNormalizer*'   both
#   e2e/quick.sh --list                               the instrumented classes there are
#
# Emulator only: needs ANDROID_SERIAL=emulator-NNNN and refuses anything else (the phone holds real SMS).
# SKIP_BUILD=1 reuses the last debug build. Output in e2e/out-quick/, never e2e/out/, so a full run is not disturbed.
set -u
cd "$(dirname "$0")/.."
export JAVA_HOME="${JAVA_HOME:-/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home}"
export PATH="$HOME/Library/Android/sdk/platform-tools:$PATH"
PKG=net.smsdesk.debug
TESTS=app/src/androidTest/java/net/smsdesk/e2e

classes=(); jvm=()
while [ $# -gt 0 ]; do
  case "$1" in
    --list) ls "$TESTS" | sed -n 's/\.kt$//p' | grep -v '^Harness$'; exit 0 ;;
    --jvm) [ $# -ge 2 ] || { echo "--jvm needs a pattern"; exit 2; }; jvm+=("$2"); shift 2 ;;
    -h|--help) sed -n '2,13p' "$0"; exit 0 ;;
    *) classes+=("$1"); shift ;;
  esac
done
[ ${#classes[@]} -gt 0 ] || [ ${#jvm[@]} -gt 0 ] || { sed -n '2,13p' "$0"; exit 2; }

fail=0
if [ ${#jvm[@]} -gt 0 ]; then
  echo "== JVM tests: ${jvm[*]}"
  args=(); for p in "${jvm[@]}"; do args+=(--tests "$p"); done
  log=$(./gradlew -q :app:testDebugUnitTest "${args[@]}" 2>&1); rc=$?
  echo "$log" | grep -vE '^w:|SDK processing'
  [ $rc -eq 0 ] && echo "JVM: passed" || { echo "JVM: FAILED (app/build/reports/tests/testDebugUnitTest/index.html)"; fail=1; }
fi
[ ${#classes[@]} -gt 0 ] || exit $fail

case "${ANDROID_SERIAL:-}" in
  emulator-*) ;;
  *) echo "Set ANDROID_SERIAL=emulator-NNNN first. quick.sh never runs on a phone (now: '${ANDROID_SERIAL:-unset}')."; exit 2 ;;
esac
adb get-state >/dev/null 2>&1 || { echo "$ANDROID_SERIAL is not attached. Start one: ~/Library/Android/sdk/emulator/emulator -avd smsorg17"; exit 2; }

# Class names to fully qualified ones; an unknown name stops here rather than running nothing and "passing".
fq=()
for c in "${classes[@]}"; do
  base="${c%%#*}"
  [ -f "$TESTS/$base.kt" ] || { echo "No test class $base in $TESTS (see --list)"; exit 2; }
  fq+=("net.smsdesk.e2e.$c")
done

if [ "${SKIP_BUILD:-0}" != 1 ]; then
  echo "== build"
  ./gradlew :app:assembleDebug :app:assembleDebugAndroidTest -q 2>&1 | grep -E "^e:|FAILED" && { echo "build failed"; exit 1; }
fi
adb install -r app/build/outputs/apk/debug/app-debug.apk >/dev/null && adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk >/dev/null || { echo "install failed"; exit 1; }
adb shell cmd role add-role-holder android.app.role.SMS $PKG
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS; adb shell pm grant $PKG android.permission.READ_CONTACTS
adb shell am force-stop $PKG

OUT=e2e/out-quick; mkdir -p "$OUT"; : > "$OUT/summary.txt"
list=$(IFS=,; echo "${fq[*]}")
echo "== instrumented: ${classes[*]}"
adb shell am instrument -w -r -e class "$list" "$PKG.test/androidx.test.runner.AndroidJUnitRunner" > "$OUT/instrument.txt" 2>&1
python3 e2e/parse_instrument.py "$OUT/instrument.txt" "$OUT/summary.txt"
read -r ip ifail < "$OUT/summary.txt.counts"
grep -q "Process crashed" "$OUT/instrument.txt" && { echo "runner: process crashed (see $OUT/instrument.txt)"; ifail=$((ifail + 1)); }
[ "$ip" -gt 0 ] || [ "$ifail" -gt 0 ] || { echo "no tests ran (see $OUT/instrument.txt)"; ifail=1; }
echo "== quick: $ip passed, $ifail failed"
[ "$ifail" -eq 0 ] && exit $fail || exit 1
