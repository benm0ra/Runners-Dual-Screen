#!/bin/bash
# Opens the app on an emulator with a simulated second screen the size of the Thor's, and fails if it crashes.
# It can't show how the game runs: that needs the Thor's own chip.
set -x
P=com.winlator.cmod; mkdir -p emulator-out
adb shell wm size 1920x1080; adb shell wm density 400
adb shell settings put global overlay_display_devices 1240x1080/400
adb shell getprop ro.product.cpu.abilist
adb install -g Runners-Dual-Screen.apk || exit 1
adb logcat -c
adb shell am start -W -n $P/com.thorgarage.launcher.MainActivity
sleep 20
adb exec-out screencap -p > emulator-out/top.png
D=$(adb shell dumpsys SurfaceFlinger --display-id | grep -oE 'Display [0-9]+' | awk 'NR==2{print $2}')
[ -n "$D" ] && adb exec-out screencap -p -d "$D" > emulator-out/second.png
adb shell dumpsys activity activities > emulator-out/activities.txt
sleep 240 # the first-run setup unpacks about 2 GB
adb exec-out screencap -p > emulator-out/after-setup.png
adb logcat -d > emulator-out/log.txt
grep -q "com.thorgarage.launcher.DashActivity" emulator-out/activities.txt || echo "::warning::The phone didn't open on the second screen."
if grep -A25 "FATAL EXCEPTION" emulator-out/log.txt | grep -q "$P"; then grep -A25 "FATAL EXCEPTION" emulator-out/log.txt; exit 1; fi
adb shell pidof $P || { echo "The app isn't running any more."; exit 1; }
