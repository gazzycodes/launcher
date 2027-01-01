#!/usr/bin/env bash
# Runs on the emulator. walk0 to walk4 are parts of the tests with their pictures; tidy0 to tidy2 are the tidy grid, sizes, fonts, seconds and the guide; day0 to day2 are an ordinary day of leaving and coming home; edge0 to edge2 are the edge lights, the pages that ask first and codes in pictures; rush0 to rush2 are someone in a hurry; move brings the setup of older builds, which had another app id, into this one, removes them and restarts the phone; release is the real (shrunk) build with stops and a monkey.
# nine0 and nine1 are sizing right on home, apps that show their news, and the familiar start.
# ten0 and ten1 are two apps made into one, pieces that lie around, and a day turned back.
# eleven0 to eleven3 are seconds that stay and widgets that leave room, the lock on home, the edge panel and the ring's card, and that everything opens something.
# twelve0 to twelve2 are the numbers on icons: every way to post and what Android does in between, every look and list, and the pages and marks.
# open0 is whether a tap in the shade, on the ring and in Peek opens the app.
# run.sh <api> <part>
set -u
mkdir -p e2e-out; code=0; P=com.urujlabs.unplain; D=$P.debug
adb wait-for-device; adb logcat -c; adb shell settings put secure long_press_timeout 500; adb shell settings put global hide_error_dialogs 1
if [ "$2" = move ]; then
# an older build under the old app id, set up and used; then this one beside it, and the move from one to the other. After that the launcher is stopped and the phone restarted
A=app/build/outputs/apk; T="$D.test/androidx.test.runner.AndroidJUnitRunner"; O=com.uruj.launcher; W=$O.debug; mkdir -p e2e-out/shots; note() { echo "$*" | tee -a e2e-out/tests.txt; }
now() { adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb shell cat /sdcard/u.xml; }; pic() { adb exec-out screencap -p > "e2e-out/shots/$1.png"; }
see() { for i in $(seq 25); do X=$(now); grep -q 'resource-id="Apps"' <<<"$X" && grep -q 'Daily' <<<"$X" && ! adb shell dumpsys input_method | grep -q mInputShown=true && { note "ok: $1"; return; }; sleep 2; done; note "FAIL: $1"; code=1; pic "bad-$(tr -dc a-z <<<"$1")"; }
one() { timeout 300 adb shell am instrument -w -e class "com.urujlabs.unplain.$1" $T | tee e2e-out/one.txt; cat e2e-out/one.txt >> e2e-out/tests.txt; grep -q "^OK (" e2e-out/one.txt || { note "FAIL: $1"; code=1; }; rm -rf e2e-out/one; adb pull /sdcard/Android/data/$D/files/shots e2e-out/one >/dev/null 2>&1; for p in e2e-out/one/*; do [ -f "$p" ] && mv "$p" "e2e-out/shots/$F$(basename "$p")"; done; adb shell rm -rf /sdcard/Android/data/$D/files/shots; }
for n in 10 13; do F="from$n-"; adb shell rm -f /sdcard/Download/unplain-backup*
  adb install -r -g -t $A/old$n/app-debug.apk && adb install -r -t $A/old$n/app-debug-androidTest.apk || code=1
  timeout 200 adb shell am instrument -w -e class $O.OldSave $W.test/androidx.test.runner.AndroidJUnitRunner | tee -a e2e-out/tests.txt | grep -q '^OK (' || { note "FAIL: build $n couldn't be set up"; code=1; }; for i in $(seq 8); do adb shell cmd package set-home-activity $W/$O.MainActivity 2>&1 | grep -q Success && break; sleep 4; done; adb uninstall $W.test >/dev/null; adb shell input keyevent HOME; sleep 3; pic "old$n-home"
  adb install -t $A/open/debug/app-open-debug.apk && adb install -t $A/androidTest/open/debug/app-open-debug-androidTest.apk || { note "FAIL: it doesn't install beside build $n"; code=1; }
  adb shell mkdir -p /sdcard/Android/data/$D/files; adb shell cp /sdcard/Android/data/$W/files/old.json /sdcard/Android/data/$D/files/old.json || { adb pull /sdcard/Android/data/$W/files/old.json e2e-out/old$n.json; adb push e2e-out/old$n.json /sdcard/Android/data/$D/files/old.json; }
  for t in a_findsTheOldOne b_bringsTheSetup c_looksAround d_fillsTheSpots e_lettingGo; do one "MoveTest#$t"; done
  adb shell pm list packages | grep -q "package:$W\$" && { note "FAIL: build $n is still there"; code=1; adb uninstall $W; }
  [ $n != 13 ] && { adb uninstall $D; adb uninstall $D.test; } >/dev/null
done; F=""
adb shell cmd package set-home-activity $D/com.urujlabs.unplain.MainActivity; adb shell input keyevent HOME; sleep 2
adb shell am start -W -n $D.test/com.urujlabs.unplain.Typer --es as chat >/dev/null; sleep 3; adb shell am kill $D; sleep 1; adb shell "ps -A | grep -c '$D\$'" | grep -q '^0' && note "it was stopped while away" || note "it was still running while away"; adb shell input keyevent HOME; see "home after Android stopped the launcher, from a chat"; pic after-stop
adb shell am start -W -n $D.test/com.urujlabs.unplain.Typer --es as chat >/dev/null; sleep 2; adb shell am crash $D; sleep 2; adb shell cmd package set-home-activity $D/com.urujlabs.unplain.MainActivity; adb shell input keyevent HOME; see "home after it crashed once" # after a crash Android itself asks again which home to use
again() { sleep 15; adb shell sync; adb reboot; adb wait-for-device; for i in $(seq 90); do [ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ] && break; sleep 2; done; sleep 12; adb shell wm dismiss-keyguard; }
again; see "home after the phone restarted"; one "MoveTest#f_afterTheRestart"
one "RestartTest#a_before"; adb shell input keyevent HOME; again; see "home after another restart"; pic after-restart; adb shell input keyevent HOME; sleep 1; see "and home again"; one "RestartTest#b_after"
adb logcat -d -v time Tour:I TestRunner:I '*:S' > e2e-out/steps.txt; adb logcat -d -v brief AndroidRuntime:E '*:S' > e2e-out/crashes.txt; exit $code
fi
if [ "$2" != release ] && [ "$2" != real ]; then
adb install -r -g app/build/outputs/apk/open/debug/app-open-debug.apk && adb install -r app/build/outputs/apk/androidTest/open/debug/app-open-debug-androidTest.apk
adb shell appops set $D GET_USAGE_STATS allow; adb shell appwidget grantbind --package $D --user 0
case "$2" in day*) C=DayTest; N=3;; tidy*) C=TidyTest; N=3;; nine*) C=NineTest; N=2;; ten0) C="TenTest#a_fuse"; N=1;; ten1) C="TenTest#b_loose,com.urujlabs.unplain.TenTest#c_rewind"; N=1;; eleven0) C="ElevenTest#a_secondsStay,com.urujlabs.unplain.ElevenTest#f_widgetsLeaveRoom"; N=1;; eleven1) C="ElevenTest#b_lock"; N=1;; eleven2) C="ElevenTest#c_edgePanel,com.urujlabs.unplain.ElevenTest#d_theCard"; N=1;; eleven3) C="ElevenTest#e_everythingOpensSomething"; N=1;; twelve0) C="TwelveTest#a_everyWayToPost,com.urujlabs.unplain.TwelveTest#c_whatAndroidDoes"; N=1;; twelve1) C="TwelveTest#b_everyPlace"; N=1;; twelve2) C="TwelveTest#d_pages,com.urujlabs.unplain.TwelveTest#e_workProfile"; N=1;; thirteen0) C="ThirteenTest#a_bubbles"; N=1;; thirteen1) C="ThirteenTest#d_whyItWent,com.urujlabs.unplain.ThirteenTest#b_clearsWhatIsStuck,com.urujlabs.unplain.ThirteenTest#c_saysWhatItIs"; N=1;; thirteen2) C="ThirteenTest#e_ring"; N=1;; thirteen3) C="ThirteenTest#f_howItWent"; N=1;; thirteen4) C="ThirteenTest#g_ringEverywhere"; N=1;; open*) C=OpenTest; N=1;; edge*) C=EdgeTest; N=3; for q in READ_CALENDAR ACCESS_COARSE_LOCATION; do adb shell pm revoke $D android.permission.$q; done;; rush0) C="RushTest#a_fingerOutlivesHome,com.urujlabs.unplain.RushTest#aa_longScreenshots,com.urujlabs.unplain.RushTest#b_sheets"; N=1;; rush1) C="RushTest#c_rushOne,com.urujlabs.unplain.RushTest#e_overAnApp"; N=1;; rush2) C="RushTest#d_rushTwo,com.urujlabs.unplain.RushTest#f_everyTap"; N=1;; *) C=TourTest; N=5;; esac
# a phone that has just started is busy with itself, and Android 16's sometimes stops as a whole then: wait until it is calm
S=$(( ${2//[a-z]/} % N )); for i in $(seq 37); do [ "$(adb shell cat /proc/loadavg | cut -d. -f1)" -lt 4 ] && break; sleep 5; done; echo "calm after $((i * 5 - 5)) s: $(adb shell cat /proc/loadavg)"
ask() { timeout 840 adb shell am instrument -w -e class com.urujlabs.unplain.$C -e numShards $N -e shardIndex $S $D.test/androidx.test.runner.AndroidJUnitRunner | tee e2e-out/tests.txt; }
ask; if grep -q "System has crashed" e2e-out/tests.txt; then echo "THE TEST PHONE ITSELF STOPPED:"; adb wait-for-device; adb logcat -d -b all -v time | grep -iE "watchdog|zygote.*(exit|die|sig)|Fatal signal|init *(: |\().*(received|killed|exited).*(zygote|surfaceflinger|system)|>>> .* <<<" | tail -30 | tee e2e-out/system.txt; cp e2e-out/tests.txt e2e-out/tests-stopped.txt; if ! adb logcat -d -v brief TestRunner:I '*:S' | grep -q "finished:"; then sleep 60; while [ "$(adb shell getprop sys.boot_completed | tr -d '\r')" != 1 ]; do sleep 3; done; echo "before one test had ended, so once more"; ask; fi; fi
adb logcat -d -v brief | grep -i "delete_cache\|silently ignoring" | tail -5 > e2e-out/cache.txt; grep -q '^OK ([1-9]' e2e-out/tests.txt || code=1
adb pull /sdcard/Android/data/$D/files/shots e2e-out/ >/dev/null 2>&1 || true
adb logcat -d -v time Tour:I TestRunner:I '*:S' > e2e-out/steps.txt; adb logcat -d -v brief AndroidRuntime:E '*:S' > e2e-out/crashes.txt; adb logcat -d -v brief DEBUG:F libc:F ActivityManager:E '*:S' | tail -60 >> e2e-out/crashes.txt; grep -q "Process: $D" e2e-out/crashes.txt && code=1
adb uninstall $D >/dev/null; adb uninstall $D.test >/dev/null
exit $code
fi

if [ "$2" = real ]; then
# build 13 as people have it, set up, and the release build of today beside it: the whole move, seen only from the outside
python3 tools/e2e/move.py "$1" app/build/outputs/apk/old13/Unplain-13.apk app/build/outputs/apk/open/release/app-open-release.apk e2e-out/shots | tee e2e-out/tests.txt; code=${PIPESTATUS[0]}
adb logcat -d -v brief AndroidRuntime:E '*:S' > e2e-out/crashes.txt; grep -q "Process: com.uruj" e2e-out/crashes.txt && { echo "FAIL: something stopped"; code=1; }; exit $code
fi
echo "--- the release build ---"; adb logcat -c; python3 tools/e2e/pages.py app/build/outputs/apk/open/release/app-open-release.apk | tee -a e2e-out/release.txt; [ "${PIPESTATUS[0]}" = 0 ] || code=1
home() { for i in 1 2 3 4 5 6 7 8; do adb shell cmd package set-home-activity $P/.MainActivity 2>&1 | grep -q Success && return; sleep 4; done; } # right after starting, Android may refuse for a moment
say() { echo "$*" | tee -a e2e-out/release.txt; }
shot() { adb exec-out screencap -p > "e2e-out/release-$1.png"; }
adb install -r app/build/outputs/apk/open/release/app-open-release.apk || code=1
home; adb shell input keyevent HOME; sleep 6; shot start
front() { adb shell dumpsys activity activities | grep -E 'mResumedActivity|topResumedActivity|ResumedActivity:' | head -1; }
front | grep -q "$P" && say "ok: it is the home screen" || { say "FAIL: not in front: $(front)"; code=1; }
if [ "$1" -ge 26 ]; then
  for i in 1 2; do adb shell am crash $P; sleep 4; home; adb shell input keyevent HOME; sleep 4; done; shot simple
  simple() { for i in 1 2 3 4 5; do adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb shell cat /sdcard/u.xml | grep -q 'Simple home' && return; sleep 3; done; return 1; } # looking fails now and then on a busy phone
  simple && say "ok: two stops in a row bring the simple home" || { say "FAIL: no simple home after two stops"; code=1; }
  adb shell pm clear $P >/dev/null; home; adb logcat -c
fi
adb shell input keyevent HOME; sleep 5
timeout 240 adb shell monkey -p $P --pct-syskeys 0 --pct-appswitch 2 --throttle 60 -s 7 --ignore-security-exceptions 2500 2>&1 | tail -3 | tee -a e2e-out/release.txt
adb logcat -d -v brief AndroidRuntime:E '*:S' > e2e-out/release-crashes.txt; if grep -q "Process: $P" e2e-out/release-crashes.txt; then say "FAIL: stopped during the monkey run"; code=1; else say "ok: no stop during the monkey run"; fi
adb shell cmd statusbar collapse; adb shell am force-stop $P; adb shell input keyevent HOME; sleep 5; shot after
adb shell dumpsys gfxinfo $P reset >/dev/null; sleep 15; F=$(adb shell dumpsys gfxinfo $P | grep -m1 'Total frames rendered' | tr -dc 0-9); say "frames drawn in 15 idle seconds: ${F:-?}"
adb shell dumpsys meminfo $P | grep -E 'TOTAL PSS|TOTAL:' | head -1 | tee -a e2e-out/release.txt
# Google Play's version, put over the open one: the same home, and nothing locked while nothing is sold
adb logcat -c; adb install -r app/build/outputs/apk/play/release/app-play-release.apk || { say "FAIL: Google Play's version doesn't install over it"; code=1; }
home; adb shell input keyevent HOME; sleep 8; shot play; front | grep -q "$P" && say "ok: Google Play's version is the home screen" || { say "FAIL: Google Play's version isn't in front: $(front)"; code=1; }
timeout 120 adb shell monkey -p $P --pct-syskeys 0 --pct-appswitch 2 --throttle 60 -s 11 --ignore-security-exceptions 800 2>&1 | tail -1
adb logcat -d -v brief AndroidRuntime:E '*:S' > e2e-out/play-crashes.txt; if grep -q "Process: $P" e2e-out/play-crashes.txt; then say "FAIL: Google Play's version stopped"; code=1; else say "ok: Google Play's version kept running"; fi
adb shell am force-stop $P; adb shell input keyevent HOME; sleep 5; shot play-after
exit $code
