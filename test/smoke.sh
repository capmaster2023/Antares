#!/usr/bin/env bash
set -euo pipefail
export PATH="$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/platform-tools:$ANDROID_HOME/emulator:$PATH"
export ANDROID_USER_HOME="$HOME/.android"
export ANDROID_AVD_HOME="$ANDROID_USER_HOME/avd"
mkdir -p "$ANDROID_AVD_HOME"
image='system-images;android-35;google_apis;x86_64'
if [ "${1:-}" = prepare ]; then
sudo setfacl -m "u:$(id -un):rw" /dev/kvm || sudo chown "$(id -u)" /dev/kvm
if ! ldconfig -p | grep libpulse.so.0 >/dev/null; then
    sudo apt-get update -qq
    sudo apt-get install -y --no-install-recommends libpulse0
fi
timeout 210 sdkmanager 'emulator' "$image" > /tmp/sdk.log || { tail /tmp/sdk.log; exit 1; }
echo no | timeout 60 avdmanager create avd -n antares -k "$image" -d pixel_6 -p "$ANDROID_AVD_HOME/antares.avd"
test -s "$ANDROID_AVD_HOME/antares.avd/config.ini"
printf 'avd.ini.encoding=UTF-8\npath=%s/antares.avd\ntarget=android-35\n' "$ANDROID_AVD_HOME" > "$ANDROID_AVD_HOME/antares.ini"
emulator -version
emulator -list-avds | grep -x antares
exit 0
fi
adb start-server
emulator @antares -no-window -no-snapshot -no-audio -no-boot-anim -gpu swiftshader -memory 3000 > /tmp/avd.log 2>&1 &
avd_pid=$!
trap 'tail -30 /tmp/avd.log; timeout 8 adb logcat -d -b crash | tail -50; timeout 8 adb emu kill || true' EXIT
sleep 6
kill -0 "$avd_pid"
timeout 90 adb wait-for-device
for i in {1..80}; do
    kill -0 "$avd_pid"
    [ "$(adb shell getprop sys.boot_completed | tr -d '\r')" = 1 ] && break
    sleep 2
done
adb shell input keyevent 82
adb shell wm dismiss-keyguard || true
timeout 45 adb install build/Antares.apk
timeout 30 adb shell am start -W -n io.antares.browser/.Browser
sleep 7
timeout 20 adb shell uiautomator dump /sdcard/view.xml
adb exec-out cat /sdcard/view.xml > build/view.xml
grep -q 'BOUCLIER' build/view.xml
timeout 30 adb shell am start -W -a android.intent.action.VIEW -d https://example.org/ -n io.antares.browser/.Browser
sleep 6
timeout 20 adb shell uiautomator dump /sdcard/page.xml
adb exec-out cat /sdcard/page.xml > build/page.xml
grep -q 'https://example.org' build/page.xml
adb shell pidof io.antares.browser
# Use actual UI bounds so the test is independent of pixel density.
read -r x y < <(python3 - <<'PYCODE'
import re, xml.etree.ElementTree as ET
node=ET.parse('build/page.xml').find('.//node[@content-desc="Protections"]')
x1,y1,x2,y2=map(int,re.findall(r'\d+',node.attrib['bounds']))
print((x1+x2)//2,(y1+y2)//2)
PYCODE
)
timeout 10 adb shell input swipe "$x" "$y" "$x" "$y" 1100
sleep 3
timeout 20 adb shell uiautomator dump /sdcard/banned.xml
adb exec-out cat /sdcard/banned.xml > build/banned.xml
grep -q 'BOUCLIER' build/banned.xml
timeout 30 adb shell am start -W -a android.intent.action.VIEW -d https://example.org/ -n io.antares.browser/.Browser
sleep 4
timeout 20 adb shell uiautomator dump /sdcard/reopened.xml
adb exec-out cat /sdcard/reopened.xml > build/reopened.xml
grep -q 'BOUCLIER' build/reopened.xml
echo "Session ban prevented a new top-level navigation."
