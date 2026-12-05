# Real Japanese game capture on 0.2.3 (sourced from e2e.sh when scripts/GAME_DEMO exists).
# The game is 雨音とネムの夜 by LunaHamu (TAC), a free Japanese visual novel with an Android APK.
# The author's page welcomes 実況・配信・紹介 (streaming and introductions). The APK is downloaded fresh from
# the author's itch.io page on every run: it is never committed to this repo and never shipped with GameLens.
ROOT=$(git rev-parse --show-toplevel)
cd "$ROOT" || exit 1
adb root >/dev/null 2>&1; sleep 3
adb shell settings put global hide_error_dialogs 1
adb shell settings put secure immersive_mode_confirmations confirmed   # no "Viewing full screen" hint in the capture
dismiss_anr() { adb shell dumpsys window windows 2>/dev/null | grep -q "Application Not Responding" && adb shell input tap 210 1104; local xy; xy=$(find_tap "^Wait$") && adb shell input tap $xy; return 0; }

# 1. 0.2.3, built for this emulator's ABI.
./gradlew --no-daemon -q -Pabis=x86_64 :app:assemblePreview > "$OUT/build-preview.txt" 2>&1; tail -3 "$OUT/build-preview.txt"
APK=$ROOT/app/build/outputs/apk/preview/app-preview.apk; ls -la $APK

# 2. Fetch the game from the author's own page (free download, no account).
mkdir -p /tmp/game
curl -sL -A "Mozilla/5.0" -c /tmp/game/ck.txt "https://lunahamu.itch.io/amaoto-to-nemu-no-yoru" -o /tmp/game/g.html
curl -sL -A "Mozilla/5.0" -b /tmp/game/ck.txt -c /tmp/game/ck.txt "https://lunahamu.itch.io/amaoto-to-nemu-no-yoru/purchase" -o /tmp/game/p.html
CSRF=$(grep -oE 'csrf_token" value="[^"]+"' /tmp/game/p.html | head -1 | sed 's/.*value="//;s/"$//')
curl -s -A "Mozilla/5.0" -b /tmp/game/ck.txt -c /tmp/game/ck.txt -H "X-Requested-With: XMLHttpRequest" --data-urlencode "csrf_token=$CSRF" \
  "https://lunahamu.itch.io/amaoto-to-nemu-no-yoru/download_url" -o /tmp/game/d.json
DURL=$(python3 -c "import json;print(json.load(open('/tmp/game/d.json'))['url'])")
curl -sL -A "Mozilla/5.0" -b /tmp/game/ck.txt -c /tmp/game/ck.txt "$DURL" -o /tmp/game/dl.html
CSRF2=$(grep -oE 'csrf_token" value="[^"]+"' /tmp/game/dl.html | head -1 | sed 's/.*value="//;s/"$//')
UPID=$(python3 - <<'PY'
import re
h = open('/tmp/game/dl.html', errors='replace').read()
best = None
for m in re.finditer(r'upload_id="(\d+)"', h):
    if '.apk' in h[max(0, m.start() - 2000):m.end() + 2000].lower():
        best = m.group(1)
print(best or '')
PY
)
echo "apk upload id: $UPID"
curl -s -A "Mozilla/5.0" -b /tmp/game/ck.txt -c /tmp/game/ck.txt -H "X-Requested-With: XMLHttpRequest" --data-urlencode "csrf_token=$CSRF2" \
  "https://lunahamu.itch.io/amaoto-to-nemu-no-yoru/file/$UPID?source=game_download" -o /tmp/game/f.json
FURL=$(python3 -c "import json;print(json.load(open('/tmp/game/f.json'))['url'])")
curl -sL "$FURL" -o /tmp/game/game.apk
ls -la /tmp/game/game.apk
SZ=$(stat -c %s /tmp/game/game.apk); [ "$SZ" -gt 50000000 ] || { echo "GAME DOWNLOAD FAILED ($SZ bytes)"; exit 1; }

# 3. Install the game and GameLens, then the app's own preference file: Japanese -> English, auto on.
adb uninstall $PKG >/dev/null 2>&1
adb install -r /tmp/game/game.apk 2>&1 | tail -1
GAMEPKG=$(adb shell pm list packages -3 | sed 's/package://' | tr -d '\r' | grep -v gamelens | head -1)
echo "game package: $GAMEPKG"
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
adb shell settings put global sysui_demo_allowed 1
for c in "enter" "clock -e hhmm 1200" "battery -e level 100 -e plugged false" "network -e wifi show -e level 4" "network -e mobile show -e datatype none -e level 4" "notifications -e visible false"; do
  adb shell am broadcast -a com.android.systemui.demo -e command $c >/dev/null 2>&1; done

# 4. Start GameLens: models, consent, overlay running.
adb shell am start -n $PKG/.MainActivity; sleep 6
tap "Download language models"; sleep 45
adb shell input swipe 540 1500 540 400 400; sleep 1
tap "Start translation"; sleep 3; shot g-0-app
tap "Start now|Allow|Share screen|Next"; sleep 2
tap "Start now|Next"; sleep 3

# 5. Launch the game. It is landscape, and Ren'Py unpacks its assets on first run.
tr_count() { adb logcat -d -s GL:V 2>/dev/null | grep -c "auto: translated"; }
wait_translation() {  # wait_translation <count-before> <timeout-seconds>
  local before=$1 t=$2 i=0
  while [ "$i" -lt "$t" ]; do
    sleep 1; i=$((i+1))
    [ "$(tr_count)" -gt "$before" ] && { sleep 3; return 0; }
  done
  return 1
}
advance() { adb shell input keyevent KEYCODE_ENTER; sleep 1; adb shell input tap 1750 150; }

adb logcat -c
adb shell monkey -p $GAMEPKG -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1
sleep 30; shot g-1-launch
tap "Got it"; sleep 2
wait_translation 0 40; shot g-2-menu          # the title menu with the curated glossary live
# Ren'Py draws its own menu, so uiautomator cannot see the buttons. Measured on a 1920x1080 frame:
# スタート is at (555, 947), ロード at (810, 947).
adb shell input tap 555 947; sleep 8
adb shell input keyevent KEYCODE_ENTER; sleep 3    # accept the default protagonist name if it is asked
adb shell input keyevent KEYCODE_ENTER; sleep 2
wait_translation "$(tr_count)" 40; shot g-3-first-line

# 5b. Tap-through check, run while the game is in dialogue so a tap really advances the line.
#     The tap lands in the dialogue box area, the worst case for the overlay blocking input.
TB=$(tr_count)
adb shell input tap 960 950
if wait_translation "$TB" 30; then
  echo "TAPTHROUGH OK: a tap reached the game with the boxes up"
else
  echo "TAPTHROUGH BLOCKED: the tap did not advance the line"
fi

# 6. Record. Advance only once the new English has landed, then hold a beat, so no line ever shows the
#    previous translation on top of it. OCR takes about 8 s per pass on this emulator.
adb logcat -c
adb shell screenrecord --bit-rate 8000000 --time-limit 150 /sdcard/game.mp4 &
REC=$!
sleep 2
for i in $(seq 1 6); do
  before=$(tr_count)
  advance
  wait_translation "$before" 40 || echo "line $i: no new translation"
done
wait $REC
adb pull /sdcard/game.mp4 "$OUT/game-raw.mp4" >/dev/null 2>&1
shot g-9-final
adb logcat -d -s GL:V > "$OUT/logcat-game.txt"
adb shell wm size reset; adb shell wm density reset
grep -c "auto: translated" "$OUT/logcat-game.txt" | sed 's/^/auto translations: /'
grep -c "Buffer not large enough" "$OUT/logcat-game.txt" | sed 's/^/buffer errors: /'
echo "GAME DEMO DONE"
