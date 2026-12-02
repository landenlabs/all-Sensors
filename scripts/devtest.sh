#!/bin/bash
# Dev helpers for driving the app over adb.  source scripts/devtest.sh ; then: build_install, tap_text "Map", shot name
export ANDROID_SERIAL=${ANDROID_SERIAL:-R52X90F9TKF}
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
build_install() { (cd "$ROOT" && ./gradlew :app:assembleDebug -q 2>&1 | grep -E "^e:|FAIL" ; adb install -r -g app/build/outputs/apk/debug/sensors-v*-debug.apk >/dev/null && echo installed); }
restart() { adb shell am force-stop com.landenlabs.all_sensors; adb shell am start -n com.landenlabs.all_sensors/.MainActivity >/dev/null; sleep 3; }
find_text() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null; adb shell cat /sdcard/ui.xml | python3 -c "
import sys,re
x=sys.stdin.read(); t=sys.argv[1]
for m in re.finditer(r'<node [^>]*>', x):
    n=m.group(0)
    if ('text=\"%s\"'%t) in n or ('content-desc=\"%s\"'%t) in n:
        b=list(map(int,re.search(r'bounds=\"\[(\d+),(\d+)\]\[(\d+),(\d+)\]\"',n).groups())); print((b[0]+b[2])//2,(b[1]+b[3])//2); break
" "$1"; }
tap_text() { local p; p=$(find_text "$1"); [ -n "$p" ] && adb shell input tap $p || echo "not found: $1"; }
shot() { mkdir -p "$ROOT/screens/dev"; adb exec-out screencap -p > "$ROOT/screens/dev/$1.png"; }
crashes() { adb logcat -d -b crash | tail -${1:-20}; }
