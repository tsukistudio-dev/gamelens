# 0.2.3 fix check (sourced from e2e.sh when scripts/FIX_CHECK exists).
# a) the "Downloading language models" pill must not appear once the models are on the device
# b) no "Buffer not large enough for pixels" on a busy page (NHK News Web Easy)
# c) boxes must follow a page change instead of staying on the old page
cd "$(git rev-parse --show-toplevel)"
adb root >/dev/null 2>&1; sleep 3
adb shell settings put global hide_error_dialogs 1
dismiss_anr() { adb shell dumpsys window windows 2>/dev/null | grep -q "Application Not Responding" && adb shell input tap 210 1104; local xy; xy=$(find_tap "^Wait$") && adb shell input tap $xy; return 0; }

./gradlew --no-daemon -q -Pabis=x86_64 :app:assemblePreview > "$OUT/build-preview.txt" 2>&1; tail -3 "$OUT/build-preview.txt"
APK=app/build/outputs/apk/preview/app-preview.apk; ls -la $APK
adb uninstall $PKG >/dev/null 2>&1
adb install -r $APK 2>&1 | tail -1
adb shell am start -n $PKG/.MainActivity; sleep 5; adb shell am force-stop $PKG; sleep 1
UID_APP=$(adb shell stat -c %u /data/data/$PKG | tr -d '\r')
adb shell "cat > /data/data/$PKG/shared_prefs/gamelens.xml" <<'XML'
<?xml version='1.0' encoding='utf-8' standalone='yes' ?>
<map><string name="src">ja</string><string name="tgt">en</string><boolean name="auto" value="true" /></map>
XML
adb shell "chown $UID_APP:$UID_APP /data/data/$PKG/shared_prefs/gamelens.xml; chmod 660 /data/data/$PKG/shared_prefs/gamelens.xml; restorecon -R /data/data/$PKG/shared_prefs"
adb shell appops set $PKG SYSTEM_ALERT_WINDOW allow
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS
adb shell wm size 1080x1920; adb shell wm density 420; sleep 2
adb shell 'echo "chrome --disable-fre --no-first-run --no-default-browser-check" > /data/local/tmp/chrome-command-line; chmod 755 /data/local/tmp/chrome-command-line'
adb shell am force-stop com.android.chrome
view() { adb shell am start -a android.intent.action.VIEW -d "$1" com.android.chrome >/dev/null 2>&1; }

# Start the app, download the models once, grant capture.
view "https://ja.wikipedia.org/wiki/%E3%83%A1%E3%82%A4%E3%83%B3%E3%83%9A%E3%83%BC%E3%82%B8"; sleep 15
tap "No thanks|No Thanks"; sleep 2
adb shell input keyevent KEYCODE_HOME; sleep 2
adb shell am start -n $PKG/.MainActivity; sleep 6
tap "Download language models"; sleep 45
adb shell input swipe 540 1500 540 400 400; sleep 1
tap "Start translation"; sleep 3
tap "Start now|Allow|Share screen|Next"; sleep 2
tap "Start now|Next"; sleep 3

# A. Warm-up on wikipedia: the models are on the device from here on.
adb logcat -c
view "https://ja.wikipedia.org/wiki/%E5%AF%BF%E5%8F%B8"; sleep 35
shot v-a-warm
adb logcat -d -s GL:V > "$OUT/logcat-a-warm.txt"

# B. Busy page, the one that crashed: NHK News Web Easy.
view "https://news.web.nhk/news/easy/"; sleep 80
shot v-b-nhk
adb logcat -d -s GL:V > "$OUT/logcat-b-nhk.txt"

# C. Page change under the overlay: the boxes must move to the new page.
adb shell input swipe 540 1400 540 900 400; sleep 2
view "https://ja.wikipedia.org/wiki/%E5%AF%BF%E5%8F%B8"; sleep 3; shot v-c-3s
sleep 12; shot v-c-15s
adb logcat -d -s GL:V > "$OUT/logcat-c-change.txt"

adb shell wm size reset; adb shell wm density reset
python3 - "$OUT" <<'PY'
import os, re, sys
out = sys.argv[1]
def read(n):
    p = os.path.join(out, n)
    return open(p, errors='replace').read() if os.path.exists(p) else ''
warm, nhk, chg = read('logcat-a-warm.txt'), read('logcat-b-nhk.txt'), read('logcat-c-change.txt')
allog = warm + nhk + chg
def c(s, pat): return len(re.findall(pat, s))
pill = c(allog, r'status: Downloading language models')
caps = c(allog, r'grab: \d+x\d+')
buf  = c(allog, r'Buffer not large enough')
short= c(allog, r'grab: short frame buffer')
fail = c(allog, r'grab failed')
trans= c(allog, r'auto: translated')
skip = c(chg, r'text unchanged, skipping')
errs = c(allog, r'status: Error:')
print(f"CHECK a pill_after_models={pill} captures={caps} -> {'PASS' if pill == 0 else 'FAIL'}")
print(f"CHECK b buffer_errors={buf} short_buffers={short} grab_failures={fail} status_errors={errs} -> {'PASS' if buf == 0 else 'FAIL'}")
print(f"CHECK c translations={trans} unchanged_skips_during_page_change={skip}")
print(f"INFO nhk_translations={c(nhk, r'auto: translated')} nhk_captures={c(nhk, r'grab: ')}")
PY
echo "FIX CHECK DONE"
