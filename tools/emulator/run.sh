#!/bin/bash
mkdir -p emu-out
PKG=io.github.abdurazaaqmohammed.MPManager
APK=apk/MP-Manager-Arabic-universal.apk
adb logcat -c
adb install -r -g "$APK" > emu-out/install.txt 2>&1; cat emu-out/install.txt
adb push "$APK" /sdcard/Download/test.apk
adb shell appops set $PKG MANAGE_EXTERNAL_STORAGE allow
adb shell settings put system user_rotation 0
adb shell monkey -p $PKG -c android.intent.category.LAUNCHER 1
sleep 12
python3 tools/emulator/drive.py en
mkdir -p emu-out/en && mv emu-out/*.png emu-out/*.txt emu-out/en/ 2>/dev/null
adb shell am force-stop $PKG
adb shell cmd locale set-app-locales $PKG --locales ar
adb shell monkey -p $PKG -c android.intent.category.LAUNCHER 1
sleep 10
python3 tools/emulator/drive.py ar
mkdir -p emu-out/ar && mv emu-out/*.png emu-out/0*.txt emu-out/ar/ 2>/dev/null
adb logcat -d > emu-out/logcat.txt
grep -c "FATAL EXCEPTION" emu-out/logcat.txt > emu-out/fatal-count.txt
grep -A15 "FATAL EXCEPTION" emu-out/logcat.txt | head -60 > emu-out/fatal.txt
pm=$(adb shell pidof $PKG); echo "pid after run: $pm" > emu-out/alive.txt
exit 0
