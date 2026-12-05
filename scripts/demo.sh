# Marketing demo capture (sourced from e2e.sh when scripts/DEMO_ONLY exists). Real app, real Japanese content, no hooks.
cd "$(git rev-parse --show-toplevel)"
adb root >/dev/null 2>&1; sleep 3
adb shell settings put global hide_error_dialogs 1
dismiss_anr() { adb shell dumpsys window windows 2>/dev/null | grep -q "Application Not Responding" && adb shell input tap 210 1104; local xy; xy=$(find_tap "^Wait$") && adb shell input tap $xy; return 0; }
# 1. Shipping-code build for this emulator's ABI (release-like preview build, minified), instead of the debug build.
./gradlew --no-daemon -q -Pabis=x86_64 :app:assemblePreview > "$OUT/build-preview.txt" 2>&1; tail -3 "$OUT/build-preview.txt"
APK=app/build/outputs/apk/preview/app-preview.apk; ls -la $APK
adb uninstall $PKG >/dev/null 2>&1
adb install -r $APK 2>&1 | tail -1
adb shell am start -n $PKG/.MainActivity; sleep 5; adb shell am force-stop $PKG; sleep 1
# 2. English target, Japanese source, auto on (the app's own preference file; same values the language pickers set).
UID_APP=$(adb shell stat -c %u /data/data/$PKG | tr -d '\r')
adb shell "cat > /data/data/$PKG/shared_prefs/gamelens.xml" <<'XML'
<?xml version='1.0' encoding='utf-8' standalone='yes' ?>
<map><string name="src">ja</string><string name="tgt">en</string><boolean name="auto" value="true" /></map>
XML
adb shell "chown $UID_APP:$UID_APP /data/data/$PKG/shared_prefs/gamelens.xml; chmod 660 /data/data/$PKG/shared_prefs/gamelens.xml; restorecon -R /data/data/$PKG/shared_prefs"
adb shell setprop persist.sys.locale en-US
adb shell appops set $PKG SYSTEM_ALERT_WINDOW allow
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS
# 3. Phone-like 1080x1920 screen and a clean status bar (system demo mode).
adb shell wm size 1080x1920; adb shell wm density 420; sleep 2
adb shell settings put global sysui_demo_allowed 1
for c in "enter" "clock -e hhmm 1200" "battery -e level 100 -e plugged false" "network -e wifi show -e level 4" "network -e mobile show -e datatype none -e level 4" "notifications -e visible false"; do
  adb shell am broadcast -a com.android.systemui.demo -e command $c >/dev/null 2>&1; done
# 4. Chrome with the first-run screens switched off (real browser, real Japanese websites).
adb shell 'echo "chrome --disable-fre --no-first-run --no-default-browser-check" > /data/local/tmp/chrome-command-line; chmod 755 /data/local/tmp/chrome-command-line'
adb shell am force-stop com.android.chrome
view() { adb shell am start -a android.intent.action.VIEW -d "$1" com.android.chrome >/dev/null 2>&1; }
view "https://ja.wikipedia.org/wiki/%E3%83%A1%E3%82%A4%E3%83%B3%E3%83%9A%E3%83%BC%E3%82%B8"; sleep 15
tap "No thanks|No Thanks"; sleep 2; shot d-0-chrome
# 5. Start GameLens from its own screen (real consent dialog), models first.
adb shell input keyevent KEYCODE_HOME; sleep 2
adb shell am start -n $PKG/.MainActivity; sleep 6
tap "Download language models"; sleep 45
adb shell input swipe 540 1500 540 400 400; sleep 1
tap "Start translation"; sleep 3; shot d-g2-after-start
tap "Start now|Allow|Share screen|Next"; sleep 2
tap "Start now|Next"; sleep 3
view "https://ja.wikipedia.org/wiki/%E3%83%A1%E3%82%A4%E3%83%B3%E3%83%9A%E3%83%BC%E3%82%B8"; sleep 40; shot d-1-warm
# 6. Capture 1: short lines (a Japanese portal front page). Real screenrecord, tap on the real bubble.
adb logcat -c
adb shell screenrecord --size 1080x1920 --bit-rate 8000000 --time-limit 28 /sdcard/demo.mp4 &
REC=$!
sleep 2
view "https://www.yahoo.co.jp/"; sleep 9
adb shell uiautomator dump /sdcard/ui-short.xml >/dev/null 2>&1; adb pull /sdcard/ui-short.xml "$OUT/ui-short.xml" >/dev/null 2>&1
shot d-short-before-tap
adb shell input tap 54 336
sleep 14
wait $REC
adb pull /sdcard/demo.mp4 "$OUT/demo-short-raw.mp4" >/dev/null 2>&1
shot d-short-final
adb logcat -d -s GL:V > "$OUT/logcat-short.txt"
# 7. Capture 2: one short paragraph.
adb logcat -c
view "https://ja.wikipedia.org/wiki/%E5%AF%BF%E5%8F%B8"; sleep 14
adb shell uiautomator dump /sdcard/ui-para.xml >/dev/null 2>&1; adb pull /sdcard/ui-para.xml "$OUT/ui-para.xml" >/dev/null 2>&1
shot d-para-before; sleep 40; shot d-para-final
adb logcat -d -s GL:V > "$OUT/logcat-para.txt"
adb shell wm size reset; adb shell wm density reset
echo "DEMO DONE"
