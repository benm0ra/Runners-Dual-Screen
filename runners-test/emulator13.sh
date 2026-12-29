#!/bin/bash
# The updater on the Thor's Android version. No Android 13 emulator runs this app's ARM code, so this copy has a stand-in for it
# and starts with setup already marked as finished: the launcher works, games don't.
. runners-test/lib.sh
APK=launcher-only.apk; BT=$ANDROID_HOME/build-tools/35.0.0
cp Runners-Dual-Screen.apk $APK && zip -qd $APK 'lib/*' 'META-INF/*.SF' 'META-INF/*.RSA' 'assets/proton*'
NDK=$(ls -d ${ANDROID_NDK_LATEST_HOME:-$ANDROID_HOME/ndk/*} | tail -1); mkdir -p lib/x86_64
echo '#include <jni.h>
JNIEXPORT jstring JNICALL Java_com_winlator_cmod_core_GPUInformation_getRenderer(JNIEnv *e, jclass c, jstring d, jobject x) { return (*e)->NewStringUTF(e, "none"); }' > stub.c
"$NDK/toolchains/llvm/prebuilt/linux-x86_64/bin/x86_64-linux-android28-clang" -shared -fPIC stub.c -o lib/x86_64/libwinlator.so && zip -q0 $APK lib/x86_64/libwinlator.so || exit 1
keytool -genkeypair -keystore test.jks -storepass testing -keypass testing -alias k -keyalg RSA -keysize 2048 -validity 30 -dname "CN=Test"
"$BT/zipalign" -p -f 4 $APK aligned.apk && mv aligned.apk $APK && "$BT/apksigner" sign --ks test.jks --ks-pass pass:testing $APK || exit 1
two_screens
adb root; adb wait-for-device; sleep 3
# Android is busy for a while after its first start, and on a slow test machine even its own System UI stops responding then.
for i in $(seq 1 24); do [ "$(adb shell cat /proc/loadavg | cut -d. -f1)" -lt 3 ] && break; sleep 10; done
adb install --no-incremental -g $APK || exit 1 # an incremental one is undone when adb restarts
adb logcat -G 16M; adb logcat -c
V=$(grep -oE 'LATEST_VERSION = [0-9]+' app/src/main/java/com/winlator/cmod/xenvironment/ImageFsInstaller.java | grep -oE '[0-9]+')
adb shell "mkdir -p $DATA/files/imagefs/.winlator $DATA/files/imagefs/home/xuser-1; echo $V > $DATA/files/imagefs/.winlator/.img_version
  echo '{\"id\":1,\"name\":\"Night-Runners\"}' > $DATA/files/imagefs/home/xuser-1/.container; chown -R \$(stat -c %u:%g $DATA) $DATA/files; restorecon -R $DATA/files"
adb shell am start -W -n $P/com.thorgarage.launcher.MainActivity; sleep 25
crashed; ui texts
adb shell "mkdir -p $DATA/no_backup/saves; echo kept > $DATA/no_backup/saves/keep; ls -l $X"
. runners-test/updater.sh
adb shell cat $DATA/no_backup/saves/keep | grep -q kept && say "the app's files are still there" || bad "The update lost something."
crashed; [ -z "$BAD" ]
