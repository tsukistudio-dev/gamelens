#!/usr/bin/env bash
# End-to-end on an emulator: start capture (auto-consent), show a Japanese test screen, tap the bubble, collect evidence.
set -u
PKG=com.tsukistudio.gamelens; OUT=${OUT:-/tmp/e2e}; mkdir -p "$OUT"
shot() { adb exec-out screencap -p > "$OUT/$1.png"; }
find_tap() { # find_tap <regex on text|desc|resource-id>
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml "$OUT/ui.xml" >/dev/null 2>&1
  python3 - "$1" "$OUT/ui.xml" <<'PY'
import re,sys,xml.etree.ElementTree as ET
pat=re.compile(sys.argv[1],re.I)
try: root=ET.parse(sys.argv[2]).getroot()
except Exception: sys.exit(1)
for n in root.iter('node'):
    if any(pat.search(n.get(k) or '') for k in ('text','content-desc','resource-id')):
        m=re.findall(r'\d+',n.get('bounds')); x=(int(m[0])+int(m[2]))//2; y=(int(m[1])+int(m[3]))//2
        print(x,y); sys.exit(0)
sys.exit(1)
PY
}
dismiss_anr() { local xy; xy=$(find_tap "^Wait$") && adb shell input tap $xy; return 0; }
tap() { local xy; for i in 1 2 3 4 5 6 7 8; do dismiss_anr; xy=$(find_tap "$1") && { adb shell input tap $xy; echo "tapped $1 at $xy"; return 0; }; sleep 2; done; echo "NOT FOUND: $1"; return 1; }

adb shell appops set $PKG SYSTEM_ALERT_WINDOW allow
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS
adb shell settings put global window_animation_scale 0; adb shell settings put global transition_animation_scale 0
adb logcat -c
adb shell input keyevent KEYCODE_HOME; sleep 20; dismiss_anr
adb shell am start -n $PKG/.MainActivity; sleep 6; shot 01-main
tap "Start translation"; sleep 3; shot 02-consent
tap "Start now|Allow|Share screen|Next" ; sleep 2; shot 03-after-consent
tap "Start now|Next" ; sleep 3; shot 04-after-consent2
adb shell am start -n $PKG/.TestScreenActivity; sleep 3; shot 05-test-screen
# Auto mode (default on) should notice the new screen and translate it by itself.
sleep 45; shot 06-auto
adb logcat -d -s GL:V > "$OUT/logcat-auto.txt"
grep -q "auto: translated" "$OUT/logcat-auto.txt" && echo "AUTO RESULT: translation produced" || echo "AUTO RESULT: NO auto translation"
# Manual fallback: overlay windows are invisible to `uiautomator dump`, so trigger the bubble-tap path via the debug test hook.
adb shell am broadcast -n $PKG/.TestHooksReceiver; sleep 4; shot 07-just-after-tap
sleep 30; shot 08-after-wait
adb logcat -d -s GL:V GL-TEST:V AndroidRuntime:E > "$OUT/logcat-gl.txt"
adb logcat -d > "$OUT/logcat-full.txt"
echo "---- GL log ----"; cat "$OUT/logcat-gl.txt"
grep -q "auto: translated " "$OUT/logcat-gl.txt" && echo "E2E RESULT: auto translation produced" || { echo "E2E RESULT: NO auto translation"; exit 1; }
grep -q "translated 3\|translated [0-9]" "$OUT/logcat-gl.txt" && echo "E2E RESULT: manual refresh produced" || echo "E2E RESULT: manual refresh not observed (non-fatal)"
