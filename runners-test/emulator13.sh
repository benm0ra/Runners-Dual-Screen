#!/bin/bash
# The updater on the Thor's Android version. No Android 13 emulator runs this app's ARM code, so this copy goes without it: the launcher works, games don't.
. runners-test/lib.sh
APK=launcher-only.apk; BT=$ANDROID_HOME/build-tools/35.0.0
cp Runners-Dual-Screen.apk $APK && zip -qd $APK 'lib/*' 'META-INF/*.SF' 'META-INF/*.RSA' 'assets/proton*'
keytool -genkeypair -keystore test.jks -storepass testing -keypass testing -alias k -keyalg RSA -keysize 2048 -validity 30 -dname "CN=Test"
"$BT/zipalign" -f 4 $APK aligned.apk && mv aligned.apk $APK && "$BT/apksigner" sign --ks test.jks --ks-pass pass:testing $APK || exit 1
adb shell wm size 1920x1080; adb shell wm density 400
adb shell settings put global overlay_display_devices 1240x1080/400
adb install -g $APK || exit 1
adb root; adb wait-for-device; adb logcat -G 16M; adb logcat -c
adb shell am start -W -n $P/com.thorgarage.launcher.MainActivity; sleep 25
crashed; ui texts
adb shell "mkdir -p $DATA/files/keep $DATA/no_backup/saves; echo kept > $DATA/no_backup/saves/keep; ls -l $X"
. runners-test/updater.sh
adb shell cat $DATA/no_backup/saves/keep | grep -q kept && say "the app's files are still there" || bad "The update lost something."
crashed; [ -z "$BAD" ]
