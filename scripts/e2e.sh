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
# Store shots 2+3 (Japanese -> English), taken before capture starts so no overlay is on the app UI.
adb shell am force-stop $PKG; sleep 1
adb shell am broadcast -n $PKG/.TestHooksReceiver --es source ja --es target en --ez setonly true >/dev/null
adb shell am start -n $PKG/.MainActivity; sleep 6; shot store-2-main
tap "Japanese|From"; sleep 2; shot store-3-language-pair
adb shell input keyevent KEYCODE_BACK; sleep 1
adb shell am broadcast -n $PKG/.TestHooksReceiver --es source auto --es target ar --ez setonly true >/dev/null
adb shell am force-stop $PKG; sleep 1
adb shell am start -n $PKG/.MainActivity; sleep 5
tap "Start translation"; sleep 3; shot 02-consent
tap "Start now|Allow|Share screen|Next" ; sleep 2; shot 03-after-consent
tap "Start now|Next" ; sleep 3; shot 04-after-consent2
if [ -f "$(dirname "$0")/MENU_ONLY" ]; then
  HOOK="adb shell am broadcast -n $PKG/.TestHooksReceiver"
  $HOOK --ez auto false --es source ja --es target en --ez setonly true >/dev/null
  adb shell wm size 2400x1080; adb shell wm density 420; sleep 2
  adb shell am start -n $PKG/.TestScreenActivity --ez menu true; sleep 4; shot menu-0-before; adb logcat -c
  $HOOK >/dev/null; sleep 30; shot menu-1a; sleep 30; shot menu-1-translated
  adb logcat -d -s GL:V > "$OUT/logcat-menu.txt"; adb shell wm size reset; adb shell wm density reset
  echo "MENU ONLY DONE"; exit 0
fi
adb shell am start -n $PKG/.TestScreenActivity; sleep 3; shot 05-test-screen
# Auto mode (default on) should notice the new screen and translate it by itself.
sleep 45; shot 06-auto
adb logcat -d -s GL:V > "$OUT/logcat-auto.txt"
grep -q "auto: translated" "$OUT/logcat-auto.txt" && echo "AUTO RESULT: translation produced" || echo "AUTO RESULT: NO auto translation"
# Manual fallback: overlay windows are invisible to `uiautomator dump`, so trigger the bubble-tap path via the debug test hook.
adb shell am broadcast -n $PKG/.TestHooksReceiver; sleep 4; shot 07-just-after-tap
sleep 30; shot 08-after-wait
# Phase C: fast-changing scene (dialogue cycles every 2 s). Measures auto-mode latency, duplicates and CPU, records a demo clip.
adb shell am start -n $PKG/.TestScreenActivity --ez anim true; sleep 2
adb logcat -c; PHASE_START=00:00:00
adb shell screenrecord --time-limit 30 /sdcard/gl-auto.mp4 &
REC=$!
for i in 1 2 3; do sleep 18; adb shell top -b -n 1 2>/dev/null | grep -i gamelens >> "$OUT/cpu.txt"; done
wait $REC
adb pull /sdcard/gl-auto.mp4 "$OUT/auto-demo.mp4" >/dev/null 2>&1
adb logcat -d -s GL:V > "$OUT/logcat-anim.txt"
python3 - "$PHASE_START" "$OUT/logcat-anim.txt" "$OUT/METRICS.txt" <<'PY'
import re,sys
def ts(s):
    h,m,rest=s.split(':'); return int(h)*3600+int(m)*60+float(rest)
start_s=ts(sys.argv[1]); lines=open(sys.argv[2]).read().splitlines()
det=[];tr=[];unchanged=0
for ln in lines:
    m=re.search(r'(\d\d:\d\d:\d\d\.\d+).*GL\s+:\s+(.*)',ln)
    if not m: continue
    t=ts(m.group(1))
    if t<start_s: continue
    msg=m.group(2)
    if msg.startswith('auto: change detected'): det.append(t)
    elif msg.startswith('auto: translated'): tr.append((t,msg))
    elif 'text unchanged' in msg: unchanged+=1
lat=[]
for t,_ in tr:
    prev=[d for d in det if d<=t]
    if prev: lat.append(t-prev[-1])
sigs=[msg for _,msg in tr]; dups=len(sigs)-len(set(sigs))
out=[f"anim-phase translations: {len(tr)}",f"text-unchanged skips: {unchanged}",f"duplicate sig translations: {dups}",
     f"latencies (change-detected -> translated, s): {[round(x,1) for x in lat]}",
     f"avg latency: {round(sum(lat)/len(lat),1) if lat else 'n/a'} s"]
open(sys.argv[3],'w').write('\n'.join(out)+'\n')
print('\n'.join(out))
if len(tr)<3: sys.exit(1)
PY
METRICS_OK=$?
shot 09-anim
# Phase D: region capture. Static dialog, region = top strip only; manual trigger must translate fewer blocks than the full screen.
adb shell am start -n $PKG/.TestScreenActivity; sleep 3
adb shell am broadcast -n $PKG/.TestHooksReceiver --es region "0,820,1080,990" --ez setonly true >/dev/null
adb logcat -c; sleep 3
adb shell am broadcast -n $PKG/.TestHooksReceiver >/dev/null; sleep 45; shot 10-region
adb logcat -d -s GL:V > "$OUT/logcat-region.txt"
adb shell am broadcast -n $PKG/.TestHooksReceiver --es region "" --ez setonly true >/dev/null
REG_N=$(grep -o "translated [0-9]*" "$OUT/logcat-region.txt" | tail -1 | grep -o "[0-9]*$")
echo "region translated blocks: ${REG_N:-none} (full screen = 3)"
# Phase E: English as target language, on the dialog screen and on a visual-novel style screen.
adb shell am broadcast -n $PKG/.TestHooksReceiver --es target en --ez setonly true >/dev/null
adb shell am start -n $PKG/.TestScreenActivity; sleep 3; adb logcat -c
adb shell am broadcast -n $PKG/.TestHooksReceiver >/dev/null; sleep 50; shot 11-english-dialog
adb shell am start -n $PKG/.TestScreenActivity --ez vn true; sleep 3
adb shell am broadcast -n $PKG/.TestHooksReceiver >/dev/null; sleep 50; shot 12-english-vn
adb logcat -d -s GL:V > "$OUT/logcat-english.txt"
# Phase F: store shot 1: Japanese notification cards (mock screen) translated to English.
adb shell am start -n $PKG/.TestScreenActivity --ez notif true >/dev/null; sleep 3; adb logcat -c
adb shell am broadcast -n $PKG/.TestHooksReceiver >/dev/null; sleep 40; shot store-1-notification
adb logcat -d -s GL:V > "$OUT/logcat-store.txt"
# Phase M: MANUAL mode (auto off), real apps, real Japanese content. Nothing is translated until the hook "taps the bubble".
HOOK="adb shell am broadcast -n $PKG/.TestHooksReceiver"
$HOOK --ez auto false --ez setonly true >/dev/null; $HOOK --ez clear true >/dev/null; sleep 2
URL="https://ja.wikipedia.org/wiki/%E3%83%97%E3%83%AA%E3%83%B3%E3%82%BB%E3%82%B9%E3%82%B3%E3%83%8D%E3%82%AF%E3%83%88!_Re:Dive"
adb root >/dev/null 2>&1; sleep 3
adb shell 'echo "chrome --disable-fre --no-first-run --no-default-browser-check" > /data/local/tmp/chrome-command-line; chmod 755 /data/local/tmp/chrome-command-line' 2>&1 | head -2
adb shell am force-stop com.android.chrome
adb shell am start -a android.intent.action.VIEW -d "$URL" com.android.chrome 2>&1 | tail -1
sleep 25; shot m-0-chrome-popup-no-overlay
tap "No thanks|No Thanks" ; sleep 3; shot m-1-chrome-popup-dismissed; adb logcat -c
$HOOK >/dev/null; sleep 45; shot m-2-chrome-translated-manual
$HOOK --ez clear true >/dev/null; adb shell input swipe 540 1700 540 700 400; sleep 3
$HOOK >/dev/null; sleep 45; shot m-3-chrome-scrolled-manual
adb logcat -d -s GL:V > "$OUT/logcat-chrome-manual.txt"
# Official Wikipedia Android app (wikimedia GitHub release APK, no Play).
$HOOK --ez clear true >/dev/null
curl -sL -o /tmp/wp.apk https://github.com/wikimedia/apps-android-wikipedia/releases/download/latest/app-alpha-universal-release.apk
ls -la /tmp/wp.apk; adb install -r /tmp/wp.apk 2>&1 | tail -2
adb shell am start -a android.intent.action.VIEW -d "$URL" -p org.wikipedia.alpha 2>&1 | tail -1
sleep 20; shot w-0-launch
tap "^Skip$|Skip" ; sleep 3
adb shell am start -a android.intent.action.VIEW -d "$URL" -p org.wikipedia.alpha 2>&1 | tail -1
sleep 20; shot w-1-article-before; adb logcat -c
$HOOK >/dev/null; sleep 45; shot w-2-translated-manual
$HOOK --ez clear true >/dev/null; adb shell input swipe 540 1700 540 900 400; sleep 3
$HOOK >/dev/null; sleep 45; shot w-3-scrolled-manual
adb logcat -d -s GL:V > "$OUT/logcat-wiki-manual.txt"
$HOOK --ez clear true --ez auto true >/dev/null
adb shell am broadcast -n $PKG/.TestHooksReceiver --es target ar --ez setonly true >/dev/null
grep "translated" "$OUT/logcat-english.txt" | cut -c1-200
adb logcat -d -s GL:V GL-TEST:V AndroidRuntime:E > "$OUT/logcat-gl.txt"
adb logcat -d > "$OUT/logcat-full.txt"
echo "---- GL log ----"; cat "$OUT/logcat-gl.txt"
grep -q "auto: translated " "$OUT/logcat-gl.txt" && echo "E2E RESULT: auto translation produced" || { echo "E2E RESULT: NO auto translation"; exit 1; }
grep -q "translated 3\|translated [0-9]" "$OUT/logcat-gl.txt" && echo "E2E RESULT: manual refresh produced" || echo "E2E RESULT: manual refresh not observed (non-fatal)"
{ [ -n "${REG_N:-}" ] && [ "$REG_N" -ge 1 ] && [ "$REG_N" -lt 3 ] && echo "E2E RESULT: region capture OK" || echo "E2E RESULT: region capture NOT confirmed"; }
[ "$METRICS_OK" = 0 ] && echo "E2E RESULT: anim auto-mode OK (>=3 translations)" || { echo "E2E RESULT: anim auto-mode FAILED"; exit 1; }
