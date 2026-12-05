# Real Japanese game capture on 0.2.3 (sourced from e2e.sh when scripts/GAME_DEMO exists).
# The game is 雨音とネムの夜 by LunaHamu (TAC), a free Japanese visual novel with an Android APK.
# The author's page welcomes 実況・配信・紹介 (streaming and introductions). The APK is downloaded fresh from
# the author's itch.io page on every run: it is never committed to this repo and never shipped with GameLens.
cd "$(git rev-parse --show-toplevel)"
adb root >/dev/null 2>&1; sleep 3
adb shell settings put global hide_error_dialogs 1
dismiss_anr() { adb shell dumpsys window windows 2>/dev/null | grep -q "Application Not Responding" && adb shell input tap 210 1104; local xy; xy=$(find_tap "^Wait$") && adb shell input tap $xy; return 0; }

# 1. 0.2.3, built for this emulator's ABI.
./gradlew --no-daemon -q -Pabis=x86_64 :app:assemblePreview > "$OUT/build-preview.txt" 2>&1; tail -3 "$OUT/build-preview.txt"
APK=app/build/outputs/apk/preview/app-preview.apk; ls -la $APK

# 2. Fetch the game from the author's own page (free download, no account).
mkdir -p /tmp/game && cd /tmp/game
curl -sL -A "Mozilla/5.0" -c ck.txt "https://lunahamu.itch.io/amaoto-to-nemu-no-yoru" -o g.html
curl -sL -A "Mozilla/5.0" -b ck.txt -c ck.txt "https://lunahamu.itch.io/amaoto-to-nemu-no-yoru/purchase" -o p.html
CSRF=$(grep -oE 'csrf_token" value="[^"]+"' p.html | head -1 | sed 's/.*value="//;s/"$//')
curl -s -A "Mozilla/5.0" -b ck.txt -c ck.txt -H "X-Requested-With: XMLHttpRequest" --data-urlencode "csrf_token=$CSRF" \
  "https://lunahamu.itch.io/amaoto-to-nemu-no-yoru/download_url" -o d.json
DURL=$(python3 -c "import json;print(json.load(open('d.json'))['url'])")
curl -sL -A "Mozilla/5.0" -b ck.txt -c ck.txt "$DURL" -o dl.html
CSRF2=$(grep -oE 'csrf_token" value="[^"]+"' dl.html | head -1 | sed 's/.*value="//;s/"$//')
UPID=$(python3 - <<'PY'
import re
h = open('/tmp/game/dl.html', errors='replace').read()
best = None
for m in re.finditer(r'upload_id="(\d+)"', h):
    start = max(0, m.start() - 2000)
    chunk = h[start:m.end() + 2000]
    if '.apk' in chunk.lower():
        best = m.group(1)
print(best or '')
PY
)
echo "apk upload id: $UPID"
curl -s -A "Mozilla/5.0" -b ck.txt -c ck.txt -H "X-Requested-With: XMLHttpRequest" --data-urlencode "csrf_token=$CSRF2" \
  "https://lunahamu.itch.io/amaoto-to-nemu-no-yoru/file/$UPID?source=game_download" -o f.json
FURL=$(python3 -c "import json;print(json.load(open('f.json'))['url'])")
curl -sL "$FURL" -o game.apk
ls -la game.apk; file game.apk; SZ=$(stat -c %s game.apk); [ "$SZ" -gt 50000000 ] || { echo "GAME DOWNLOAD FAILED ($SZ bytes)"; exit 1; }
cd "$(git rev-parse --show-toplevel)"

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

# 5. Launch the game. Ren'Py unpacks its assets on first run, so give it time.
adb shell monkey -p $GAMEPKG -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1
sleep 25; shot g-1-launch
sleep 25; shot g-2-unpack
sleep 25; shot g-3-menu

# 6. Ren'Py takes keyboard: Enter starts from the focused menu entry and advances dialogue.
adb shell input keyevent KEYCODE_ENTER; sleep 6; shot g-4-after-enter
for i in 5 6 7 8; do adb shell input keyevent KEYCODE_ENTER; sleep 6; shot g-$i-advance; done

# 7. Record real dialogue with GameLens translating it.
adb logcat -c
adb shell screenrecord --bit-rate 8000000 --time-limit 150 /sdcard/game.mp4 &   # no --size: the game may run landscape
REC=$!
sleep 2
# OCR on this emulator takes about 8 s per frame, so advance dialogue slowly enough for a translation to land.
for i in $(seq 1 9); do adb shell input keyevent KEYCODE_ENTER; sleep 14; done
wait $REC
adb pull /sdcard/game.mp4 "$OUT/game-raw.mp4" >/dev/null 2>&1
shot g-9-final
adb logcat -d -s GL:V > "$OUT/logcat-game.txt"
adb shell wm size reset; adb shell wm density reset
grep -c "auto: translated" "$OUT/logcat-game.txt" | sed 's/^/auto translations: /'
grep -c "Buffer not large enough" "$OUT/logcat-game.txt" | sed 's/^/buffer errors: /'
echo "GAME DEMO DONE"
