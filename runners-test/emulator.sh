#!/bin/bash
# Opens the app on an emulator with a simulated second screen the size of the Thor's, waits for the first-run setup,
# then launches a stand-in Windows program the way a person would. It can't show how the game performs: that needs the Thor's own chip.
P=com.winlator.cmod; O=emulator-out; DATA=/data/data/$P; GAME=/sdcard/RunnersDualScreen/games/alpha; mkdir -p $O
say() { echo "== $*"; }
crashed() { adb logcat -d > $O/log.txt; if grep -A25 "FATAL EXCEPTION" $O/log.txt | grep -q "$P"; then grep -A25 "FATAL EXCEPTION" $O/log.txt; exit 1; fi; }
adb shell wm size 1920x1080; adb shell wm density 400
adb shell settings put global overlay_display_devices 1240x1080/400
adb install -g Runners-Dual-Screen.apk || exit 1
adb root; adb wait-for-device; adb logcat -G 16M; adb logcat -c
adb shell am start -W -n $P/com.thorgarage.launcher.MainActivity
sleep 20
adb exec-out screencap -p > $O/top.png
adb shell dumpsys activity activities > $O/activities.txt
grep -q "com.thorgarage.launcher.DashActivity" $O/activities.txt && say "phone opened on the second screen" || echo "::warning::The phone didn't open on the second screen."

say "waiting for the first-run setup"; T=$SECONDS; READY=
while [ $((SECONDS-T)) -lt 900 ]; do
  adb shell "grep -l Night-Runners $DATA/files/imagefs/home/*/.container" 2>/dev/null | grep -q container && { READY=1; break; }
  sleep 10
done
crashed
adb shell "du -sh $DATA/files/imagefs; ls -a $DATA/files/imagefs/home; df -h /data"
[ -n "$READY" ] || { echo "Setup didn't finish in 15 minutes."; grep -i "$P\|winlator\|imagefs" $O/log.txt | tail -60; exit 1; }
adb shell ls $DATA/files/contents/adrenotools/turnip27.0.0 | grep -q "meta.json" && say "Turnip driver unpacked" || { echo "::error::Setup did not unpack the Turnip driver."; exit 1; }
say "setup finished after $((SECONDS-T+20)) seconds"
sleep 20

say "launching the stand-in game"
adb shell am force-stop $P
adb shell mkdir -p $GAME/Night-Runners_Data
adb push fake-game.exe $GAME/Night-Runners.exe
X=$DATA/shared_prefs/garage.xml
adb shell "sed 's#</map>#<string name=\"alpha.exePath\">/storage/emulated/0/RunnersDualScreen/games/alpha/Night-Runners.exe</string></map>#' $X > /data/local/tmp/g.xml && cat /data/local/tmp/g.xml > $X && ls -l $X"
adb logcat -c
adb shell am start -W -n $P/com.thorgarage.launcher.MainActivity; sleep 12
who() { adb shell dumpsys input | grep -A4 "FocusedWindows" | grep -oE "MainActivity|DashActivity|XServerDisplayActivity|<none>" | head -1; }
launched() { adb shell "ls /sdcard/RunnersDualScreen/launch/" 2>/dev/null | grep -q desktop; }
applog() { adb logcat -d --pid="$(adb shell pidof $P | tr -d '\r')" | cut -c1-300 | grep -v "HostConnection\|EGL_emulation\|gralloc" | tail -${1:-60}; }
expect() { local w; w=$(who); if [[ " $2 " == *" $w "* ]]; then say "$1: $w"; else echo "::error::$1: controls are with '$w', expected $2"; BAD=1; fi; }
BAD=
expect "menu, untouched" "MainActivity"
adb shell input -d 1 tap 620 22; sleep 2
expect "menu, after touching the phone" "MainActivity DashActivity"
adb shell input keyevent KEYCODE_DPAD_DOWN; sleep 1; adb exec-out screencap -p > $O/ready.png; adb shell input keyevent KEYCODE_BUTTON_A; sleep 8
if launched; then say "the controller launched the game"; else
  echo "::error::The controller did nothing."; BAD=1; applog 60
  adb shell input -d 0 tap 450 970; sleep 8; launched && say "touch launched the game" || { say "touch did nothing either"; applog 60; }
fi
sleep 5; expect "in game" "XServerDisplayActivity"
adb shell input -d 1 tap 620 22; sleep 2
expect "in game, after touching the phone" "XServerDisplayActivity"
adb shell input -d 1 tap 1085 1020; sleep 2; adb shell input -d 1 tap 600 500; sleep 4
expect "writing a memo" "DashActivity"
adb shell input keyevent KEYCODE_BACK; sleep 2; [ "$(who)" = DashActivity ] && { adb shell input keyevent KEYCODE_BACK; sleep 2; }
expect "after the memo" "XServerDisplayActivity"
RAN=; for i in $(seq 1 24); do sleep 10; adb shell "cat $GAME/it-ran.txt" 2>/dev/null | grep "Windows program ran" && { RAN=1; break; }; done
adb exec-out screencap -p > $O/game.png
crashed
adb shell dumpsys activity activities > $O/activities-game.txt; grep -E "ResumedActivity|topResumed" $O/activities-game.txt
adb shell "cat '/sdcard/RunnersDualScreen/launch/Night-Runners Private Alpha.desktop'"
adb shell ps -A | grep -i "wine\|box64\|\.exe\|$P"
grep -q "XServerDisplayActivity" $O/activities-game.txt || { echo "The game screen never opened."; applog 80; exit 1; }
say "game screen opened"
if [ -n "$RAN" ]; then say "the Windows program ran"; else echo "::warning::The game screen opened, but the Windows program didn't report back. This emulator may not be able to run it."; grep -i "wine\|box64\|fex\|guest\|exec\|winlator" $O/log.txt | tail -80; fi
[ -z "$BAD" ]
