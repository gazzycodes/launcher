#!/usr/bin/env bash
# On the emulator: a tidy phone with invented apps, then the takes. film.sh <take> [<take> ...]
set -u; P=com.uruj.launcher.debug; O=film-out; mkdir -p $O; code=0
adb root; sleep 3; adb wait-for-device
adb shell settings put global hide_error_dialogs 1; adb shell settings put secure long_press_timeout 400
if [ -n "${BIG:-}" ]; then adb shell wm size 2160x4680; adb shell wm density 840; fi
adb shell cmd overlay list | grep -i "cutout\|emulation" > $O/overlays.txt
adb shell cmd overlay enable-exclusive --category com.android.internal.emulation.pixel_6_pro || adb shell cmd overlay enable com.android.internal.emulation.pixel_6_pro
adb shell cmd overlay enable-exclusive --category com.android.internal.systemui.navbar.gestural
# only the invented apps are left to open
for p in $(adb shell cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.LAUNCHER | tr -d '\r' | grep / | sed 's/^ *//; s,/.*,,' | sort -u); do case $p in com.android.settings|$P*) ;; *) adb shell pm disable-user --user 0 $p >/dev/null;; esac; done
for a in demo-apps/*.apk; do adb install -r $a >/dev/null || { echo "no $a"; code=1; }; done
adb install -r -g app/build/outputs/apk/debug/app-debug.apk && adb install -r -g app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell appops set $P GET_USAGE_STATS allow; adb shell appops set $P SYSTEM_ALERT_WINDOW allow; adb shell cmd notification allow_listener $P/com.uruj.launcher.data.Alerts
adb shell settings put global auto_time 0; adb shell settings put global auto_time_zone 0; adb shell settings put system time_12_24 24; adb shell settings put global sysui_demo_allowed 1
adb shell settings put global window_animation_scale 1; adb shell settings put global transition_animation_scale 1
adb shell dumpsys battery unplug; adb shell dumpsys battery set level 82; adb shell dumpsys battery set temp 290
adb shell settings put secure show_ime_with_hard_keyboard 0; adb shell svc bluetooth enable; adb shell settings put system accelerometer_rotation 0
adb shell am force-stop com.google.android.gms 2>/dev/null
for t in "$@"; do df -h . | tail -1 | tee -a $O/disk.txt
  timeout 2400 adb shell am instrument -w --no-hidden-api-checks -e class com.uruj.launcher.FilmTest#$t $P.test/androidx.test.runner.AndroidJUnitRunner | tee $O/$t.txt; grep -q '^OK (' $O/$t.txt || code=1
  adb exec-out screencap -p > $O/$t-end.png
  adb pull /sdcard/Android/data/$P/files/film $O/ >/dev/null 2>&1; adb pull /sdcard/Android/data/$P/files/shots $O/ >/dev/null 2>&1; adb shell rm -rf /sdcard/Android/data/$P/files/film; python3 tools/promo/pack.py $O; rm -rf $O/film
done
adb logcat -d -v brief AndroidRuntime:E '*:S' > $O/crashes.txt; adb logcat -d -v time Film:I '*:S' > $O/steps.txt; exit $code
