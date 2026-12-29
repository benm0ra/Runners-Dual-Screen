# Installs an update the way a person would. Expects lib.sh, a running emulator and the APK in $APK.
say "updating the app from inside"
C=/sdcard/Android/data/$P/cache/upstream-update; INSTALLER="update|install"
installed() { adb shell dumpsys package $P | grep -m1 lastUpdateTime | tr -d '\r'; }
where() { adb shell dumpsys activity activities | grep -E "ResumedActivity|topResumed" | sort -u; adb shell dumpsys window | grep -E "mCurrentFocus|mFocusedApp" | sort -u; }
stuck() { bad "$1"; ui texts; where; adb shell "ls -l $C; grep -o 'name=\"update[^/]*' $X"; adb logcat -d | grep -iE "START u0|ActivityTaskManager|PackageInstaller|Runners |$P" | grep -v 'ConnectivityService\|NetworkFactory\|PhoneSwitcher' | tail -40 | cut -c1-420; }
launcher() { adb shell am start -W -n $P/com.thorgarage.launcher.MainActivity > /dev/null; }
# stands in for a finished download: this same APK, listed as version 9.9
adb shell am force-stop $P
# Pushing it straight there would label the file in a way that the app isn't allowed to read, so copy it on the device.
adb push "$APK" /data/local/tmp/next.apk > /dev/null; adb shell "mkdir -p $C; cp /data/local/tmp/next.apk $C/runners-9.9-alpha.apk; rm /data/local/tmp/next.apk"
adb shell "chown -R \$(stat -c %u $DATA/files) $C; chmod -R 777 $C" 2>/dev/null
SIZE=$(stat -c %s "$APK")
adb shell "sed 's#<string name=\"update\">[^<]*</string>##; s#</map>#<string name=\"update\">{\&quot;version\&quot;:\&quot;9.9-alpha\&quot;,\&quot;size\&quot;:$SIZE}</string></map>#' $X > /data/local/tmp/g.xml && cat /data/local/tmp/g.xml > $X"
adb shell appops set $P REQUEST_INSTALL_PACKAGES default
WAS=$(installed); adb logcat -c
launcher; sleep 12
adb shell ls -lZ $C; ui texts; where
ui tap "skip|hide|later|got it" 3 > /dev/null # a question about the last run, or setup
ui tap "setup.*" && ui tap "install it" || stuck "The update card isn't there."

if ui wait "allow from this source" 20; then
  say "Android asks to allow installs from this app"
  ui tap "allow from this source"; sleep 3; adb shell appops get $P REQUEST_INSTALL_PACKAGES
  adb shell pidof $P > /dev/null && say "allowing it left the app running" || say "allowing it closed the app"
  adb shell input -d 0 keyevent KEYCODE_BACK
  if ui wait "$INSTALLER" 40; then say "back in the app, the installer opened by itself"; else stuck "Allowing installs didn't carry on to the installer."; fi
else stuck "Android didn't ask to allow installs."; adb shell appops set $P REQUEST_INSTALL_PACKAGES allow; fi

ui tap cancel; sleep 4
if ui wait "install it" 20 || { ui tap "setup.*" 5 && ui wait "install it" 10; }; then say "cancelled: back in the launcher, and the update can still be installed"; else stuck "Cancelling the installer didn't lead back to the launcher."; fi
[ "$(installed)" = "$WAS" ] || bad "Cancelling installed it anyway."

ui tap "install it"
if ui wait "$INSTALLER" 40; then
  say "Android's installer opened"; ui texts
  # writing a memo on the phone hands the controls back to the launcher afterwards, which must not cover the installer
  adb shell "input -d 1 tap 1085 1020; sleep 1; input -d 1 tap 600 500; sleep 2; input -d 1 keyevent KEYCODE_BACK; sleep 1; input -d 1 keyevent KEYCODE_BACK"; sleep 3
  where | grep Resumed | grep -qi installer && say "using the phone leaves the installer open" || stuck "Using the phone closed the installer."
  adb shell input -d 0 tap 960 380 # the dialog's title, so the main screen is the one being read again
  ui wait "$INSTALLER" 10 || { ui tap "install it"; ui wait "$INSTALLER" 30; }
  ui tap "$INSTALLER"
else stuck "Android's installer didn't open."; fi
NOW=$WAS; for i in $(seq 1 60); do sleep 3; NOW=$(installed); [ -n "$NOW" ] && [ "$NOW" != "$WAS" ] && break; done
if [ -n "$NOW" ] && [ "$NOW" != "$WAS" ]; then say "the app was replaced:$WAS ->$NOW"; else stuck "The app wasn't replaced. $NOW"; fi
if ui tap open 20; then say "the installer offers to open the new version"; else ui texts; where; echo "The installer closed without offering to open the app."; launcher; fi
sleep 15; ui wait "setup.*" 20 && say "the app starts again" || stuck "The app didn't start after the update."
expect "after the update" "MainActivity DashActivity"
