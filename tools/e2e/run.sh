#!/usr/bin/env bash
# Runs on the emulator. walk0 to walk4 are parts of the tests with their pictures; day0 to day2 are an ordinary day of leaving and coming home; update puts this build over older ones and restarts the phone; release is the real (shrunk) build with stops and a monkey.
# run.sh <api> <part>
set -u
mkdir -p e2e-out; code=0; P=com.uruj.launcher; D=$P.debug
adb wait-for-device; adb logcat -c; adb shell settings put secure long_press_timeout 500; adb shell settings put global hide_error_dialogs 1
A=app/build/outputs/apk; O=$A/old${2#old}; [ "$2" = old6 ] && { mkdir -p $O; cp $A/debug/app-debug.apk $A/androidTest/debug/app-debug-androidTest.apk $O/; }; mkdir -p e2e-out/shots
adb install -r -g -t $O/app-debug.apk; adb install -r -t $O/app-debug-androidTest.apk
timeout 840 adb shell am instrument -w -e class com.uruj.launcher.OldKeys $D.test/androidx.test.runner.AndroidJUnitRunner | tee e2e-out/tests.txt; grep -q '^OK (' e2e-out/tests.txt || code=1
adb pull /sdcard/Android/data/$D/files e2e-out/shots >/dev/null 2>&1; adb logcat -d -v time Tour:I '*:S' > e2e-out/steps.txt; adb logcat -d -v brief AndroidRuntime:E '*:S' > e2e-out/crashes.txt; exit $code
