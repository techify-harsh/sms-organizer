#!/usr/bin/env bash
# End-to-end run for the clone: builds, installs, re-grants the SMS role, runs the Compose specs,
# then delivers real SMS through the emulator radio and checks from the outside. Output in e2e/out/.
set -u
cd "$(dirname "$0")/.."
export JAVA_HOME="${JAVA_HOME:-/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home}"
export PATH="$HOME/Library/Android/sdk/platform-tools:$PATH"
PKG=com.example.smsclone.debug
OUT=e2e/out; mkdir -p "$OUT"; : > "$OUT/summary.txt"
pass=0; fail=0
note(){ echo "$1" | tee -a "$OUT/summary.txt"; }
check(){ local id="$1" ok="$2" msg="$3"; if [ "${ok:-0}" -ge 1 ] 2>/dev/null; then pass=$((pass+1)); note "PASS $id $msg"; else fail=$((fail+1)); note "FAIL $id $msg"; fi; }
dumpui(){ adb shell uiautomator dump /sdcard/ui.xml >/dev/null; adb shell cat /sdcard/ui.xml | python3 -c '
import sys,re
s=sys.stdin.read()
for m in re.finditer(r"<node[^>]*?(?:text|content-desc)=\"([^\"]{1,70})\"[^>]*?bounds=\"\[(\d+),(\d+)\]\[(\d+),(\d+)\]\"",s):
    t,x1,y1,x2,y2=m.groups()
    if t.strip(): print(t[:60], (int(x1)+int(x2))//2, (int(y1)+int(y2))//2)'; }
titles(){ adb shell dumpsys notification --noredact 2>/dev/null | grep -E "android.title=|android.text=" | sed 's/.*String (//; s/)$//'; }
# Polls up to 10 s: on Android 17 the first SMS after the specs reaches a cold, frozen app process.
waitfor(){ for _ in $(seq 1 20); do eval "$1" >/dev/null 2>&1 && return 0; sleep 0.5; done; return 1; }
chan(){ adb shell dumpsys notification --noredact 2>/dev/null | grep -c "pkg=$PKG.*channel=$1"; }

if [ "${SKIP_BUILD:-0}" != 1 ]; then
  note "== build"
  ./gradlew :app:assembleDebug :app:assembleDebugAndroidTest -q 2>&1 | grep -E "^e:|FAILED" && { note "build failed"; exit 1; }
fi
adb devices | grep -q "device$" || { note "no emulator attached; start it with: ~/Library/Android/sdk/emulator/emulator -avd smsorg"; exit 1; }
adb install -r app/build/outputs/apk/debug/app-debug.apk >/dev/null && adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk >/dev/null
adb shell cmd role add-role-holder android.app.role.SMS $PKG
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS; adb shell pm grant $PKG android.permission.READ_CONTACTS
adb shell am force-stop $PKG; adb logcat -c

note "== instrumented specs"
adb shell am instrument -w -r "$PKG.test/androidx.test.runner.AndroidJUnitRunner" > "$OUT/instrument.txt" 2>&1
python3 e2e/parse_instrument.py "$OUT/instrument.txt" "$OUT/summary.txt"
mkdir -p "$OUT/shots"; adb shell run-as $PKG ls files/e2e-shots 2>/dev/null | while read -r f; do [ -n "$f" ] && adb shell run-as $PKG cat "files/e2e-shots/$f" > "$OUT/shots/$f"; done; adb shell run-as $PKG rm -rf files/e2e-shots 2>/dev/null
ls "$OUT/shots" 2>/dev/null | head -5 | sed 's/^/  shot: /' 
read ip ifail < "$OUT/summary.txt.counts"; pass=$((pass+ip)); fail=$((fail+ifail))

note "== radio checks"
adb shell am start -n $PKG/com.example.smsclone.ui.MainActivity >/dev/null; sleep 2
adb shell input keyevent 3; sleep 1   # home, so notifications are not swallowed by an open thread
T=$(date +%s | tail -c 5)
adb emu sms send 7700${T}01 "Radio test: personal hello" >/dev/null; waitfor 'titles | grep -q "Radio test: personal hello"' 
check F01-H2 "$(titles | grep -c "Radio test: personal hello")" "personal SMS over the radio notifies on the People channel ($(chan personal) on channel)"
adb emu sms send VM-TSTOTP-S "Your OTP for login is 775533. Valid for 5 min." >/dev/null; waitfor 'titles | grep -q "Code 775533"' 
check F02-H2 "$(titles | grep -c 'Code 775533')" "OTP over the radio posts the custom code notification ($(adb shell dumpsys notification --noredact 2>/dev/null | grep -c 'contentView=com.example.smsclone') custom views)"
adb emu sms send AD-TSTOFR-P "Radio promo: 50% off. Reply STOP" >/dev/null; sleep 2
check F04-H1 "$([ "$(chan promotions)" -ge 1 ] && echo 1 || echo 0)" "promo over the radio lands on the quiet Offers channel"
# Start the Delete check from an empty shade, so leftovers from the specs and Android's grouping cannot hide the button.
adb shell cmd statusbar expand-notifications; sleep 1.5
C=$(dumpui | awk '/^Clear all /{print $(NF-1), $NF; exit}'); [ -n "$C" ] && adb shell input tap $C; sleep 1; adb shell cmd statusbar collapse; sleep 1
adb emu sms send VM-TSTOTP-S "Your OTP for login is 775533. Valid for 5 min." >/dev/null; waitfor 'titles | grep -q "Code 775533"'
before=$(adb shell content query --uri content://sms --projection _id --where "\"address='VM-TSTOTP-S'\"" | grep -c Row)
adb shell cmd statusbar expand-notifications; sleep 1.5
# The Delete beside the code, inside the notification row. Android 11+ lifts the personal message into "Conversations" above it, and
# Android 16+ bundles the app's notifications into a collapsed group whose items are collapsed too: open the nearest
# Expand at or above the code line until its Delete shows.
pick(){ echo "$1" | awk '/775533|^OTP from VM-TSTOTP-S/{ if (!oy) oy=$NF } /^Delete /{ if (oy && $NF > oy - 80 && (!best || $NF < by)) { best=$0; by=$NF } } END { print best }'; }
D=""
for _ in 1 2 3 4 5 6; do
  sleep 1.5; U=$(dumpui); D=$(pick "$U"); [ -n "$D" ] && break
  E=$(echo "$U" | awk '/775533|^OTP from VM-TSTOTP-S/{ if (!oy) oy=$NF } { y[NR]=$NF; l[NR]=$0 } END { for (i=1;i<=NR;i++) if (l[i] ~ /^Expand / && y[i] <= oy+30) e=l[i]; print e }')
  [ -n "$E" ] && adb shell input tap $(echo $E | awk '{print $(NF-1), $NF}') # an empty dump (it happens) just retries
done
X=$(echo $D | awk '{print $(NF-1)}'); Y=$(echo $D | awk '{print $NF}')
if [ -n "$X" ]; then adb shell input tap $X $Y; sleep 2; fi; adb shell cmd statusbar collapse
after=$(adb shell content query --uri content://sms --projection _id --where "\"address='VM-TSTOTP-S'\"" | grep -c Row)
check F01-N2 "$([ -n "$X" ] && [ "$after" -lt "$before" ] && echo 1 || echo 0)" "Delete from the shade removes the provider row ($before -> $after)"
# The WebOTP form Android 17 holds back for 3 hours from apps that are not the default SMS app: it must alert at once here.
adb emu sms send VM-TSTWEB-S "629104 is your Example code. @example.com #629104" >/dev/null; waitfor 'titles | grep -q "Code 629104"' 
check F02-H3 "$(titles | grep -c 'Code 629104')" "a WebOTP-format code alerts at once as a code"
adb shell am start -n $PKG/com.example.smsclone.ui.MainActivity -a android.intent.action.SENDTO -d smsto:9876543210 >/dev/null 2>&1; sleep 2.5
check F10-E2 "$(dumpui | grep -c '98765 43210')" "smsto: intent opens the conversation for that number"
adb shell input keyevent 4
# Fix #1: take the permission away, send a message, and the app must record which switch stopped the alert; give it back and the record clears.
missed(){ adb shell run-as $PKG cat files/datastore/settings.preferences_pb 2>/dev/null | strings -n 3 | grep -A1 missed_alert_problem | tail -1; }
adb shell pm revoke $PKG android.permission.POST_NOTIFICATIONS; sleep 1
adb emu sms send 7700${T}02 "Radio test: silent hello" >/dev/null; waitfor '[ -n "$(missed)" ]' 
check NH-H4 "$(missed | grep -c PERMISSION)" "a message with notifications refused records the switch ($(missed))"
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS
adb shell am start -n $PKG/com.example.smsclone.ui.MainActivity >/dev/null; sleep 3; adb shell input keyevent 3; sleep 1
check NH-H5 "$([ -z "$(missed)" ] && echo 1 || echo 0)" "the record clears once the switch is back on and the app is opened"
crashes=$(adb logcat -d -s AndroidRuntime:E 2>/dev/null | grep -c "$PKG")
check CR-H1 "$([ "$crashes" = 0 ] && echo 1 || echo 0)" "no crashes in logcat for the package ($crashes)"
# clean up the radio senders (the provider keeps a number in the form it was sent)
for a in VM-TSTOTP-S VM-TSTWEB-S AD-TSTOFR-P "+917700${T}01" "+917700${T}02" "7700${T}01" "7700${T}02"; do adb shell content delete --uri content://sms --where "\"address='$a'\"" >/dev/null 2>&1; done

note "== total: $pass passed, $fail failed"
[ "$fail" = 0 ]
