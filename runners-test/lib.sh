# Shared by the emulator tests.
P=com.winlator.cmod; O=emulator-out; DATA=/data/data/$P; X=$DATA/shared_prefs/garage.xml; mkdir -p $O; BAD=
say() { echo "== $*"; }
bad() { echo "::error::$*"; BAD=1; }
# The Thor's two screens at half size and half density, so the pages look the same but this slow software drawing has a quarter to paint. Android quietly limits "wm size" to twice the emulator's own size, so check that it worked.
two_screens() {
  adb shell settings put secure immersive_mode_confirmations confirmed # Android's one-time "Viewing full screen" tip covers the app
  for k in window_animation transition_animation animator_duration; do adb shell settings put global ${k}_scale 0; done # less to paint
  adb shell wm size 960x540; adb shell wm density 200; adb shell settings put global overlay_display_devices 620x540/200; sleep 2
  adb shell dumpsys window displays | grep -q "cur=960x540 " || { echo "::error::The emulator's main screen isn't 960x540."; adb shell dumpsys window displays | grep -E "init=|cur="; exit 1; }
}
crashed() { adb logcat -d > $O/log.txt; if grep -A25 "FATAL EXCEPTION" $O/log.txt | grep -q "$P"; then grep -A25 "FATAL EXCEPTION" $O/log.txt; exit 1; fi; }
who() { adb shell dumpsys input | grep -A4 "FocusedWindows" | grep -oE "MainActivity|DashActivity|XServerDisplayActivity|<none>" | head -1; }
expect() { local w; w=$(who); if [[ " $2 " == *" $w "* ]]; then say "$1: $w"; else bad "$1: controls are with '$w', expected $2"; fi; }
ui() { python3 runners-test/ui.py "$@"; }
# Waits until the launcher is painted and has the controls, and answers Android's "isn't responding" on the way.
settled() { for i in $(seq 1 20); do [ "$(who)" = MainActivity ] && return; ui wait "launch .*|carry on|find settings that work" 3 > /dev/null; done; }
