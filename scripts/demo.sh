# Marketing demo capture (sourced from e2e.sh when scripts/DEMO_ONLY exists). Real app, real Japanese content, no hooks.
cd "$(git rev-parse --show-toplevel)"
adb root >/dev/null 2>&1; sleep 3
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
# 4. Real Japanese content: official Wikipedia app, Japanese article about a game.
curl -sL -o /tmp/wp.apk https://github.com/wikimedia/apps-android-wikipedia/releases/download/latest/app-alpha-universal-release.apk
adb install -r /tmp/wp.apk 2>&1 | tail -1
URL="https://ja.wikipedia.org/wiki/%E3%83%97%E3%83%AA%E3%83%B3%E3%82%BB%E3%82%B9%E3%82%B3%E3%83%8D%E3%82%AF%E3%83%88!_Re:Dive"
adb shell am start -a android.intent.action.VIEW -d "$URL" -p org.wikipedia.alpha >/dev/null 2>&1; sleep 20; shot d-0-launch
tap "^Skip$|Skip"; sleep 3
adb shell am start -a android.intent.action.VIEW -d "$URL" -p org.wikipedia.alpha >/dev/null 2>&1; sleep 20; tap "Got it"; sleep 1; shot d-1-article
# 5. Start GameLens from its own screen (real consent dialog), then go back to the article.
adb shell input keyevent KEYCODE_HOME; sleep 2
adb shell am start -n $PKG/.MainActivity; sleep 6; shot d-g0-gamelens-main
adb logcat -d -t 80 AndroidRuntime:E ActivityTaskManager:I *:S > "$OUT/logcat-start.txt"
tap "Download language models"; sleep 45; shot d-g1-models
adb shell input swipe 540 1500 540 400 400; sleep 1; shot d-g1b-scrolled
tap "Start translation"; sleep 3; shot d-g2-after-start
tap "Start now|Allow|Share screen|Next"; sleep 2
tap "Start now|Next"; sleep 3
adb shell am start -a android.intent.action.VIEW -d "$URL" -p org.wikipedia.alpha >/dev/null 2>&1
adb logcat -c
sleep 60; shot d-2-warm      # first run downloads the ja and en models; wait it out
adb logcat -d -s GL:V > "$OUT/logcat-warm.txt"
# 6. The clip: scroll to fresh text, tap the bubble, English appears. 1080x1920, real screenrecord, no touches overlay.
adb shell screenrecord --size 1080x1920 --bit-rate 8000000 --time-limit 25 /sdcard/demo.mp4 &
REC=$!
sleep 3
adb shell input swipe 540 1500 540 800 500; sleep 2
adb shell input tap 60 360      # the bubble sits at the left edge
sleep 16
wait $REC
adb pull /sdcard/demo.mp4 "$OUT/demo-raw.mp4" >/dev/null 2>&1
shot d-3-final
adb logcat -d -s GL:V > "$OUT/logcat-demo.txt"
adb shell wm size reset; adb shell wm density reset
echo "DEMO DONE"
