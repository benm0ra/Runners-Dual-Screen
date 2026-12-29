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

say "finding settings that work"
# Nothing can run here, so every try fails. That shows the search surviving eight restarts, counting them, and ending by itself.
find() { adb shell cat $X | sed 's/&quot;/"/g' | tr '\n' ' ' | grep -oE '"find":\{.*' | head -1; }
tries() { find | grep -oE '"res":"'$1'"' | wc -l; }
adb exec-out screencap -p > $O/find-offer.png
V=$GAME/Night-Runners_Data/StreamingAssets; adb shell "mkdir -p $V && echo video > $V/intro.mp4"
adb shell settings put global animator_duration_scale 0 # a moving progress bar keeps the screen from being read
ASIDE=
adb shell input keyevent KEYCODE_BUTTON_A # "Find settings that work" is already chosen
T=$SECONDS; SHOT=; while [ $((SECONDS-T)) -lt 420 ]; do
  [ -z "$SHOT" ] && [ "$(who)" = XServerDisplayActivity ] && { sleep 1; adb exec-out screencap -p > $O/find-game.png; adb shell uiautomator dump /sdcard/try.xml > /dev/null 2>&1; adb shell cat /sdcard/try.xml > $O/try.xml 2>/dev/null; SHOT=1; }
  adb shell ls $V 2>/dev/null | grep -q aside && ASIDE=1
  [ "$(tries failed)" -ge 8 ] && break; sleep 3; done
adb shell settings put global animator_duration_scale 1
sleep 12; adb exec-out screencap -p > $O/find-end.png
find | grep -oE '"text":"[^"]*"|"res":"[^"]*"|"why":"[^"]*"' | cut -c1-120
[ "$(tries failed)" = 8 ] && find | grep -q '"on":false' && say "eight tries, then it stopped by itself, after $((SECONDS-T)) seconds" || { echo "::error::The search ran $(tries failed) tries."; find | cut -c1-600; BAD=1; }
grep -oE 'text="[^"]+"[^>]*bounds="[^"]*"' $O/try.xml | sed -E 's/ (resource-id|index|class|package|content-desc|checkable|checked|clickable|enabled|focusable|scrollable|long-clickable|password|selected)="[^"]*"//g' | head
grep -q 'text="Try [1-8] of 8' $O/try.xml && grep -q 'text="Stop looking"' $O/try.xml && say "the loading screen shows the try and a way to stop" || echo "::warning::Couldn't read the loading screen."
expect "after the search" "MainActivity DashActivity"
adb shell "sed 's/&quot;/\"/g' $X" | grep -oE '"tunes":\{"alpha":\{[^}]*\}' | grep -q '"dxvk":"2.3.1"' && say "the settings from before are untouched" || { echo "::error::The search changed the settings."; BAD=1; }
adb shell input keyevent KEYCODE_BUTTON_A; sleep 4 # Copy report
adb shell "grep -c '^Try ' /sdcard/RunnersDualScreen/logs/report.txt" | grep -q 8 && say "the report lists every try" || { echo "::error::The report doesn't list the tries."; BAD=1; }
adb shell "grep -A6 '^Try 1' /sdcard/RunnersDualScreen/logs/report.txt" | cut -c1-200
[ -n "$ASIDE" ] && [ "$(adb shell cat $V/intro.mp4 | tr -d '\r')" = video ] && say "the game's video was set aside for one try and put back" || { echo "::error::The video: aside '$ASIDE'"; adb shell ls -l $V; BAD=1; }
say "stopping a search from the phone"
adb shell am force-stop $P; adb shell am start -W -n $P/com.thorgarage.launcher.MainActivity > /dev/null; sleep 12
[ "$(who)" = MainActivity ] || adb shell input -d 0 tap 700 60
adb shell input keyevent KEYCODE_DPAD_DOWN; sleep 1; adb shell input keyevent KEYCODE_BUTTON_A; sleep 35
adb shell input keyevent KEYCODE_BUTTON_A; for i in $(seq 1 40); do [ "$(who)" = XServerDisplayActivity ] && break; sleep .3; done
sleep 1.5; adb shell input -d 1 tap 620 590; sleep 30
adb exec-out screencap -p > $O/find-stopped.png
[ "$(tries stopped)" = 1 ] && [ "$(tries failed)" = 0 ] && find | grep -q '"on":false' && say "Stop on the phone ended it" || { echo "::error::Stop didn't end the search."; find | cut -c1-600; BAD=1; }
adb logcat -d > $O/log.txt; crashed

say "updating the app from inside"
adb shell "grep -o 'update.checked[^/]*' $X" | grep -q 'value="[1-9]' && say "it asked the real GitHub page for a newer version" || { echo "::error::The update check didn't finish."; adb shell cat $X | cut -c1-600; BAD=1; }
# stands in for a finished download: this same APK, listed as version 9.9
adb shell am force-stop $P
C=/sdcard/Android/data/$P/cache/upstream-update; adb shell mkdir -p $C; adb push Runners-Dual-Screen.apk $C/runners-9.9-alpha.apk > /dev/null
adb shell "chown -R \$(stat -c %u $DATA/files) $C; chmod -R 777 $C" 2>/dev/null
SIZE=$(stat -c %s Runners-Dual-Screen.apk)
adb shell "sed 's#<string name=\"update\">[^<]*</string>##; s#</map>#<string name=\"update\">{\&quot;version\&quot;:\&quot;9.9-alpha\&quot;,\&quot;size\&quot;:$SIZE}</string></map>#' $X > /data/local/tmp/g.xml && cat /data/local/tmp/g.xml > $X"
adb shell appops set $P REQUEST_INSTALL_PACKAGES allow
WAS=$(adb shell dumpsys package $P | grep lastUpdateTime)
adb shell am start -W -n $P/com.thorgarage.launcher.MainActivity > /dev/null; sleep 15
adb shell input -d 0 tap 1805 75; sleep 2; adb exec-out screencap -p > $O/update.png; adb shell input -d 0 tap 1425 492; sleep 10
adb exec-out screencap -p > $O/installer.png
adb shell uiautomator dump /sdcard/ui.xml > /dev/null; adb shell cat /sdcard/ui.xml > $O/ui.xml
B=$(grep -oiE 'text="(update|install)"[^>]*bounds="\[[0-9]+,[0-9]+\]\[[0-9]+,[0-9]+\]"' $O/ui.xml | tail -1 | grep -oE '[0-9]+,[0-9]+' | tr '\n,' '  ')
if [ -n "$B" ]; then set -- $B; say "Android's installer opened"; adb shell input -d 0 tap $((($1+$3)/2)) $((($2+$4)/2)); else
  echo "::error::Android's installer didn't open."; BAD=1; adb shell dumpsys activity activities | grep -E "ResumedActivity|topResumed"; adb shell "ls -l $C; grep -o 'name=\"update\">[^<]*' $X"; grep -oE 'text="[^"]+"' $O/ui.xml | head -20; fi
NOW=$WAS; for i in $(seq 1 24); do sleep 5; NOW=$(adb shell dumpsys package $P | grep lastUpdateTime); [ -n "$NOW" ] && [ "$NOW" != "$WAS" ] && break; done
if [ -n "$NOW" ] && [ "$NOW" != "$WAS" ]; then say "the app was replaced"; else echo "::error::The app wasn't replaced. $NOW"; BAD=1; fi
adb shell am start -W -n $P/com.thorgarage.launcher.MainActivity > /dev/null; sleep 15
expect "after the update" "MainActivity DashActivity"
adb shell "grep -q alpha.exePath $X && ls $DATA/no_backup/saves/alpha/*save.zip && ls -d $DATA/files/imagefs/home/xuser-1" > /dev/null && say "games, saves and setup are still there" || { echo "::error::The update lost something."; BAD=1; }
[ -z "$BAD" ]
