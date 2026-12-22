#!/usr/bin/env bash
set -euo pipefail
export PATH="$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/platform-tools:$ANDROID_HOME/emulator:$PATH"
image='system-images;android-35;google_apis;x86_64'
sudo chmod 666 /dev/kvm
sdkmanager 'emulator' "$image" >/dev/null
echo no | avdmanager create avd -n antares -k "$image" -d pixel_6
emulator @antares -no-window -no-snapshot -no-audio -no-boot-anim -gpu swiftshader_indirect -memory 3000 > /tmp/avd.log 2>&1 &
trap 'tail -30 /tmp/avd.log; adb logcat -d -b crash | tail -50; adb emu kill || true' EXIT
adb wait-for-device
until [ "$(adb shell getprop sys.boot_completed | tr -d '\r')" = 1 ]; do sleep 2; done
adb shell input keyevent 82
adb install build/Antares.apk
adb shell am start -W -n io.antares.browser/.Browser
sleep 5
adb shell uiautomator dump /sdcard/view.xml
adb exec-out cat /sdcard/view.xml > build/view.xml
grep -q 'BOUCLIER' build/view.xml
adb shell am start -W -a android.intent.action.VIEW -d https://example.org/ -n io.antares.browser/.Browser
sleep 6
adb shell uiautomator dump /sdcard/page.xml
adb exec-out cat /sdcard/page.xml > build/page.xml
grep -q 'https://example.org' build/page.xml
adb shell pidof io.antares.browser
