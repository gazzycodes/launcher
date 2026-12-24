#!/bin/bash
mkdir -p e2e-out/shots; p() { adb exec-out screencap -p > e2e-out/shots/$1.png; adb shell dumpsys activity activities | grep -iE "ResumedActivity|mWindowingMode=(multi|split)|windowing-mode|topResumed" | sort | uniq -c | head -12 | sed "s/^/$1: /" | tee -a e2e-out/steps.txt; }
A=com.android.settings/.Settings; adb shell am start -W -n $A; sleep 3; p one
C=$(adb shell cmd package resolve-activity --brief -a android.intent.action.SHOW_ALARMS | tail -1); K=$(adb shell cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.APP_CALENDAR | tail -1); echo "$C $K"
adb shell input keyevent HOME; sleep 2; adb shell am start -W -n $A; adb shell am start -W -f 0x10001000 -n $C; sleep 4; p adjacent
adb shell input keyevent HOME; sleep 2; adb shell am start -W -f 0x18001000 -n $K; sleep 4; p adjacentmulti
adb shell input keyevent HOME; sleep 2; adb shell am start -W -n $K; sleep 2; adb shell am start -W --windowingMode 6 -n $C; sleep 4; p mode6
exit 0
