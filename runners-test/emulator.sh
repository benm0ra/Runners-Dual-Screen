#!/bin/bash
# Opens the app on an emulator with a simulated second screen the size of the Thor's, waits for the first-run setup,
# then launches a stand-in Windows program the way a person would. It can't show how the game performs: that needs the Thor's own chip.
. runners-test/lib.sh
GAME=/sdcard/RunnersDualScreen/games/alpha
two_screens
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
adb shell "sed 's#</map>#<string name=\"alpha.exePath\">/storage/emulated/0/RunnersDualScreen/games/alpha/Night-Runners.exe</string></map>#' $X > /data/local/tmp/g.xml && cat /data/local/tmp/g.xml > $X && ls -l $X"
adb logcat -c
adb shell am start -W -n $P/com.thorgarage.launcher.MainActivity; sleep 12
launched() { adb shell "ls /sdcard/RunnersDualScreen/launch/" 2>/dev/null | grep -q desktop; }
applog() { adb logcat -d --pid="$(adb shell pidof $P | tr -d '\r')" | cut -c1-300 | grep -v "HostConnection\|EGL_emulation\|gralloc" | tail -${1:-60}; }
settled; PID=$(adb shell pidof $P | tr -d "\r")
expect "menu, untouched" "MainActivity"
adb shell input -d 1 tap 310 11; sleep 2
expect "menu, after touching the phone" "MainActivity DashActivity"
adb shell input keyevent KEYCODE_DPAD_DOWN; sleep 1; adb exec-out screencap -p > $O/ready.png; adb shell input keyevent KEYCODE_BUTTON_A
# This emulator can't run the engine's ARM libraries, so the game screen closes by itself after about 9 seconds. Everything is checked before that.
for i in $(seq 1 30); do [ "$(who)" = XServerDisplayActivity ] && break; sleep .3; done
expect "in game" "XServerDisplayActivity"
adb shell input -d 1 tap 310 11; sleep .6
expect "in game, after touching the phone" "XServerDisplayActivity"
adb shell "input -d 1 tap 310 510; sleep .4; input -d 1 tap 300 250"; sleep 1.2
expect "writing a memo" "DashActivity"
adb shell input keyevent KEYCODE_BACK; sleep 1; [ "$(who)" = DashActivity ] && { adb shell input keyevent KEYCODE_BACK; sleep .8; }
expect "after the memo" "XServerDisplayActivity"
sleep 15
adb logcat -d > $O/log.txt; crashed
adb shell "cat '/sdcard/RunnersDualScreen/launch/Night-Runners Private Alpha.desktop'" || BAD=1
grep "Runners \|cmd: \|Process started" $O/log.txt | cut -c1-400
adb shell cat /sdcard/RunnersDualScreen/logs/last-run.txt | head -20 | cut -c1-200 | tee $O/run-log.txt; grep -q "Graphics driver" $O/run-log.txt && say "the run log was written" || { echo "::error::No run log."; BAD=1; }
grep -q "ProcessHelper: Process started" $O/log.txt && say "the engine got as far as starting Windows" || { echo "::error::The engine never started Windows."; BAD=1; }
adb shell dumpsys activity processes | grep -i "anr" | head -5
adb shell "ls $DATA/no_backup/saves/alpha" | grep -q "save.zip" && say "progress was backed up when the game closed" || { echo "::error::No save backup."; adb shell "grep saveNote $X"; BAD=1; }
sleep 10; expect "back in the launcher after the game" "MainActivity DashActivity"

say "finding settings that work"
# Nothing can run here, so every try fails. That shows the search surviving eight restarts, counting them, and ending by itself.
find() { adb shell cat $X | sed 's/&quot;/"/g' | tr '\n' ' ' | grep -oE '"find":\{.*' | head -1; }
tries() { find | grep -oE '"res":"'$1'"' | wc -l; }
adb exec-out screencap -p > $O/find-offer.png
V=$GAME/Night-Runners_Data/StreamingAssets; adb shell "mkdir -p $V && echo video > $V/intro.mp4"
ASIDE=
adb shell input keyevent KEYCODE_BUTTON_A # "Find settings that work" is already chosen
T=$SECONDS; SHOT=; while [ $((SECONDS-T)) -lt 420 ]; do
  [ -z "$SHOT" ] && [ "$(who)" = XServerDisplayActivity ] && { sleep 1; adb exec-out screencap -p > $O/find-game.png; SHOT=1; }
  adb shell ls $V 2>/dev/null | grep -q aside && ASIDE=1
  [ "$(tries failed)" -ge 8 ] && break; sleep 3; done
sleep 12; adb exec-out screencap -p > $O/find-end.png
find | grep -oE '"text":"[^"]*"|"res":"[^"]*"|"why":"[^"]*"' | cut -c1-120
[ "$(tries failed)" = 8 ] && find | grep -q '"on":false' && say "eight tries, then it stopped by itself, after $((SECONDS-T)) seconds" || { echo "::error::The search ran $(tries failed) tries."; find | cut -c1-600; BAD=1; }
expect "after the search" "MainActivity DashActivity"
adb shell "sed 's/&quot;/\"/g' $X" | grep -oE '"tunes":\{"alpha":\{[^}]*\}' | grep -q '"dxvk":"2.3.1"' && say "the settings from before are untouched" || { echo "::error::The search changed the settings."; BAD=1; }
ui wait "copy report" 40 > /dev/null # answers Android's "isn't responding" if it is there
for i in 1 2 3; do adb shell input keyevent KEYCODE_BUTTON_A # Copy report. A slow machine can miss the press
  for j in 1 2 3 4 5; do sleep 2; adb shell ls /sdcard/RunnersDualScreen/logs/report.txt > /dev/null 2>&1 && break 2; done; echo "::warning::No report yet"; ui texts; done; sleep 2
adb shell "grep -c '^Try ' /sdcard/RunnersDualScreen/logs/report.txt" | grep -q 8 && say "the report lists every try" || { echo "::error::The report doesn't list the tries."; BAD=1; }
adb shell "grep -A6 '^Try 1' /sdcard/RunnersDualScreen/logs/report.txt" | cut -c1-200
[ -n "$ASIDE" ] && [ "$(adb shell cat $V/intro.mp4 | tr -d '\r')" = video ] && say "the game's video was set aside for one try and put back" || { echo "::error::The video: aside '$ASIDE'"; adb shell ls -l $V; BAD=1; }
say "stopping a search from the phone"
adb shell am force-stop $P; adb shell am start -W -n $P/com.thorgarage.launcher.MainActivity > /dev/null; sleep 12
[ "$(who)" = MainActivity ] || adb shell input -d 0 tap 350 30
adb shell input keyevent KEYCODE_DPAD_DOWN; sleep 1; adb shell input keyevent KEYCODE_BUTTON_A; sleep 35
adb shell input keyevent KEYCODE_BUTTON_A; for i in $(seq 1 40); do [ "$(who)" = XServerDisplayActivity ] && break; sleep .3; done
sleep 1.5; for i in 1 2 3 4 5 6 7 8; do adb shell input -d 1 tap 310 295; sleep 4; find | grep -q '"on":false' && break; done; sleep 10 # a slow machine can miss the tap
adb exec-out screencap -p > $O/find-stopped.png
[ $(($(tries stopped)+$(tries failed))) = 1 ] && find | grep -q '"on":false' && say "Stop on the phone ended it" || { echo "::error::Stop didn't end the search."; find | cut -c1-600; BAD=1; }
adb logcat -d > $O/log.txt; crashed

adb shell "grep -o 'update.checked[^/]*' $X" | grep -q 'value="[1-9]' && say "it asked the real GitHub page for a newer version" || { echo "::warning::The update check didn't finish. GitHub limits how often its own test machines may ask."; }
APK=Runners-Dual-Screen.apk; . runners-test/updater.sh
adb shell "grep -q alpha.exePath $X && ls $DATA/no_backup/saves/alpha/*save.zip && ls -d $DATA/files/imagefs/home/xuser-1" > /dev/null && say "games, saves and setup are still there" || { echo "::error::The update lost something."; BAD=1; }

say "a part of the game on the phone"
# Nothing draws in the game's window here, but its own background goes through the same copying.
adb shell am force-stop $P; adb shell "sed 's#\(<string name=\"data\">{\)#\1\&quot;part\&quot;:[0.5,0.5,0.4,0.4],#' $X > /data/local/tmp/g.xml && cat /data/local/tmp/g.xml > $X; grep -o 'part[^]]*]' $X | head -2"
adb logcat -c; adb shell am start -W -n $P/com.thorgarage.launcher.MainActivity > /dev/null; sleep 12
ui tap "skip|hide|later|got it" 3 > /dev/null; ui tap "launch private alpha" 10
for i in $(seq 1 24); do sleep .5; adb shell "grep -h 'on the phone' /sdcard/RunnersDualScreen/logs/last-run.txt" | grep . && break; done
adb shell "grep -q 'on the phone works' /sdcard/RunnersDualScreen/logs/last-run.txt" && say "the game's screen was copied to the phone" || { echo "::warning::Nothing was copied to the phone."; who; adb shell "tail -5 /sdcard/RunnersDualScreen/logs/last-run.txt"; adb logcat -d | grep -iE "PixelCopy|chromium.*(rror)" | tail -8 | cut -c1-250; }
# What Windows sends when the game opens a web page: 1, the length, the address. The stand-in game only lives a few seconds, so this keeps asking.
adb shell am force-stop $P; adb shell am start -W -n $P/com.thorgarage.launcher.MainActivity > /dev/null; sleep 12
ui tap "skip|hide|later|got it" 3 > /dev/null; ui tap "launch private alpha" 10
adb shell "for i in 1 2 3 4 5 6 7 8 9 10 11 12 13 14 15 16 17 18 19 20 21 22 23 24 25 26 27 28 29 30; do printf '\\000\\000\\000\\001\\000\\000\\000\\023https://example.com' | nc -w 1 127.0.0.1 20000 2>/dev/null; sleep .3; grep -q 'web page' /sdcard/RunnersDualScreen/logs/last-run.txt && break; done"
adb shell "grep -h 'web page\|Links from' /sdcard/RunnersDualScreen/logs/last-run.txt" | tee $O/web.txt; grep -q "Opened a web page" $O/web.txt && say "the game's web page opened in the real browser" || { echo "::warning::The web page didn't open."; who; adb shell "tail -4 /sdcard/RunnersDualScreen/logs/last-run.txt"; adb logcat -d | grep -E "WineRequestHandler" | tail -6 | cut -c1-250; }
adb exec-out screencap -p > $O/browser.png; adb shell am force-stop com.android.chrome
crashed; sleep 12
say "uninstalling, then installing again"
S=/sdcard/RunnersDualScreen/backup
adb shell am start -W -n $P/com.thorgarage.launcher.MainActivity > /dev/null; sleep 12
adb shell "ls -R $S; cut -c1-300 $S/settings.json"; adb shell "ls $S/alpha/*save.zip && grep -q dxvk $S/settings.json" > /dev/null && say "saves and tunes are also kept outside the app" || { echo "::error::No copy outside the app."; adb shell "grep safe $X"; BAD=1; }
adb shell "grep -q 'itch.key\|itch.iv' $S/settings.json" && { echo "::error::The key is in the copy."; BAD=1; }
adb uninstall $P; adb shell ls $DATA 2>&1 | head -2; adb logcat -c; adb install -g $APK | tail -1
adb shell am start -W -n $P/com.thorgarage.launcher.MainActivity > /dev/null
if ui wait "bring it back" 60; then
  adb exec-out screencap -p > $O/welcome-back.png; ui tap "bring it back" && say "the new install offers to bring everything back"
  for i in $(seq 1 80); do sleep 5; adb shell "grep -q 'safe.waiting' $X" || { adb shell "find $DATA/files/imagefs/home/xuser-1/.wine/drive_c/users -name '*.es3'" 2>/dev/null | grep -q es3 && break; }; done; sleep 5
  adb shell "find $DATA/files/imagefs/home/xuser-1/.wine/drive_c/users -name '*.es3'" | grep es3 && say "progress is back where the game looks for it" || { echo "::error::The progress didn't come back."; adb shell "grep 'safe\|saveNote' $X; ls -R $DATA/no_backup/saves"; adb logcat -d | grep "Runners " | tail; BAD=1; }
  adb shell "grep -q alpha.exePath $X" && say "the game was found again" || { echo "::error::The game wasn't found."; BAD=1; }
  adb shell "cat $S/settings.json" | grep -q '"id"' && adb shell "grep -q safe.id $X" && say "and the copy is kept up to date again" || { echo "::error::The copy wasn't taken over."; BAD=1; }
else echo "::error::The new install didn't offer anything."; ui texts; adb shell "ls -Z $S; grep safe $X"; BAD=1; fi
# This emulator draws in software, so it sometimes takes over 5 seconds to paint a page, and Android calls that a freeze. It's only
# a mistake in the app if the main thread is in the app's own code, not waiting for Android's drawing to finish.
for F in $(adb shell 'ls /data/anr/ 2>/dev/null' | tr -d '\r'); do
  adb shell "grep -m1 'Cmd line' /data/anr/$F" | grep -q "$P" || continue
  adb shell "sed -n '/^\"main\" /,/^\$/p' /data/anr/$F" | cut -c1-170 > $O/freeze.txt
  if grep -qE "at com\.(thorgarage|winlator)\." $O/freeze.txt; then echo "::error::The app froze in its own code: $F"; BAD=1; head -40 $O/freeze.txt
  else echo "::warning::Slow drawing: $F, $(grep -m1 -oE 'HardwareRenderer.n[A-Za-z]+|at [a-z][A-Za-z.]+' $O/freeze.txt)"; fi
done
crashed; [ -z "$BAD" ]
