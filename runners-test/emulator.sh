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
# pretend progress, under a name only the game's app.info knows, to check the backup made when the game closes
adb shell "printf 'Test Maker\nTest Racer\n' > $GAME/Night-Runners_Data/app.info"
H=$(adb shell "ls -d $DATA/files/imagefs/home/xuser-*" | tr -d '\r' | head -1)
adb shell "mkdir -p '$H/.wine/drive_c/users/xuser/AppData/LocalLow/Test Maker/Test Racer' && echo progress > '$H/.wine/drive_c/users/xuser/AppData/LocalLow/Test Maker/Test Racer/SaveFile.es3' && chown -R \$(stat -c %u:%g $DATA/files) '$H/.wine/drive_c/users/xuser/AppData' && restorecon -R '$H/.wine/drive_c/users/xuser/AppData'"
X=$DATA/shared_prefs/garage.xml
adb shell "sed 's#</map>#<string name=\"alpha.exePath\">/storage/emulated/0/RunnersDualScreen/games/alpha/Night-Runners.exe</string></map>#' $X > /data/local/tmp/g.xml && cat /data/local/tmp/g.xml > $X && ls -l $X"
adb logcat -c
adb shell am start -W -n $P/com.thorgarage.launcher.MainActivity; sleep 12
who() { adb shell dumpsys input | grep -A4 "FocusedWindows" | grep -oE "MainActivity|DashActivity|XServerDisplayActivity|<none>" | head -1; }
launched() { adb shell "ls /sdcard/RunnersDualScreen/launch/" 2>/dev/null | grep -q desktop; }
applog() { adb logcat -d --pid="$(adb shell pidof $P | tr -d '\r')" | cut -c1-300 | grep -v "HostConnection\|EGL_emulation\|gralloc" | tail -${1:-60}; }
expect() { local w; w=$(who); if [[ " $2 " == *" $w "* ]]; then say "$1: $w"; else echo "::error::$1: controls are with '$w', expected $2"; BAD=1; fi; }
BAD=
PID=$(adb shell pidof $P | tr -d "\r")
expect "menu, untouched" "MainActivity"
adb shell input -d 1 tap 620 22; sleep 2
expect "menu, after touching the phone" "MainActivity DashActivity"
adb shell input keyevent KEYCODE_DPAD_DOWN; sleep 1; adb exec-out screencap -p > $O/ready.png; adb shell input keyevent KEYCODE_BUTTON_A
# This emulator can't run the engine's ARM libraries, so the game screen closes by itself after about 9 seconds. Everything is checked before that.
for i in $(seq 1 30); do [ "$(who)" = XServerDisplayActivity ] && break; sleep .3; done
expect "in game" "XServerDisplayActivity"
adb shell input -d 1 tap 620 22; sleep .6
expect "in game, after touching the phone" "XServerDisplayActivity"
adb shell "input -d 1 tap 1085 1020; sleep .4; input -d 1 tap 600 500"; sleep 1.2
expect "writing a memo" "DashActivity"
adb shell input keyevent KEYCODE_BACK; sleep 1; [ "$(who)" = DashActivity ] && { adb shell input keyevent KEYCODE_BACK; sleep .8; }
expect "after the memo" "XServerDisplayActivity"
sleep 15
adb logcat -d > $O/log.txt; crashed
adb shell "cat '/sdcard/RunnersDualScreen/launch/Night-Runners Private Alpha.desktop'" || BAD=1
grep "Runners \|cmd: \|Process started" $O/log.txt | cut -c1-400
adb shell cat /sdcard/RunnersDualScreen/logs/last-run.txt | head -20 | cut -c1-200 | tee $O/run-log.txt; grep -q "Graphics driver" $O/run-log.txt && say "the run log was written" || { echo "::error::No run log."; BAD=1; }
grep -q "ProcessHelper: Process started" $O/log.txt && say "the engine got as far as starting Windows" || { echo "::error::The engine never started Windows."; BAD=1; }
adb shell dumpsys activity processes | grep -i "anr" | head -5; grep -i "ANR in $P" $O/log.txt && BAD=1
adb shell "ls $DATA/no_backup/saves/alpha" | grep -q "save.zip" && say "progress was backed up when the game closed" || { echo "::error::No save backup."; adb shell "grep saveNote $X"; BAD=1; }
sleep 10; expect "back in the launcher after the game" "MainActivity DashActivity"
[ -z "$BAD" ]
