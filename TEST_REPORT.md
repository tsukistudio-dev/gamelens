# Test report
Verified (2026-12-03): `gradle :app:testDebugUnitTest` -> GeometryTest 4/4 passed. `assembleDebug` succeeded. aapt2: package com.tsukistudio.gamelens, targetSdk 35, signed with debug key.
NOT verified: everything that needs a device (capture, OCR accuracy, translation, Arabic rendering, overlay alignment, rotation, battery, latency). No device or emulator available in the build environment. No results are claimed.

## 0.1.1
Unit tests 4/4 pass, debug build OK. Device: user installed 0.1.0 on his phone (model/Android version not reported); install, consent and bubble worked, translation did not (Japanese text). 0.1.1 fix NOT yet confirmed on device.

## 0.1.3 — GitHub Actions emulator (API 34, x86_64, KVM)
Run 47011294302 (success): full end-to-end verified. App start -> MediaProjection consent auto-accepted -> CaptureService started (GL: "service started, capture active") -> debug broadcast triggered the bubble-tap path -> screen captured (1080x2400 in 123 ms, not blank) -> ML Kit OCR on synthetic Japanese dialog: script=ja, 3 blocks -> language id ja -> ja->ar translation produced ("إعداد الإخطار" etc.) -> overlay drew Arabic boxes at the right screen positions (screenshot 07-after-wait.png).
Run 47014602532 (success): same e2e pass after overlay readability fix (opaque boxes, clipping, font cap); verified visually in 07-after-wait.png.
Earlier learning: run 47008156668 showed capture service + bubble + virtual display work but the e2e could not find the bubble because uiautomator dump does not include overlay windows; fixed by a debug-only broadcast hook.
PipelineTest 2/2 passed on emulator in all runs. Unit tests pass locally.
NOT verified: Honor 200 Pro / MagicOS behavior (user install of 0.1.3 pending), real game footage, Arabic as OCR source (no ML Kit recognizer; Tesseract planned Phase 4), long sessions, battery.

## 0.2.0 — Auto mode, GitHub Actions emulator (API 34)
Run 47092322546 (success): with NO tap at all, auto mode noticed the synthetic Japanese dialog and translated it ("auto: translated 3" ja->ar); the main settings screen was auto-translated first (13 blocks en->ar). Dedup verified: "auto: text unchanged, skipping" fired when nothing changed. Manual broadcast refresh still works ("manual refresh produced"). Screenshot 06-auto.png shows the overlay up before any manual trigger.
NOT verified: real game footage, MagicOS behavior, battery over long sessions, auto-mode behavior with fast-moving action scenes (diff threshold tuned on static dialogs).

## 0.3.0 fast-scene test (CI run 47104611095, Android 14 emulator, software rendered)
Dialogue cycled every 2 s for ~3.5 min: 15 change detections, 6 translations, 8 text-unchanged skips (dedupe), 1 duplicate. Warm latency change->Arabic 5.6-7.3 s; cold/model-download passes 26-37 s. CPU 150-190% of one core while the scene kept changing. A 2 s cycle outruns a ~6 s OCR pass, so some states are never translated. Found and fixed: Japanese read as Latin garbage on changed scenes. Emulator only; real-device speed unmeasured.

## 0.4.0 region capture (CI run 47112928138)
Region 0,820,1080,990 on the static dialog: 1 block translated (full screen = 3); screenshot 10-region.png shows only the top strip overlaid. The drag UI itself (long-press, rectangle drawing) is NOT exercised in CI: the test sets the region by broadcast. Untested on a real touch screen.

## Real-device check, 0.4.1 (2026-12-05, reported by the user)
Honor 200 Pro, 0.4.1 installed, Princess Connect Re:Dive (JP) in-game menu, landscape. Bubble translated live: お知らせ -> "Notification", データ修復 -> "Data repair", お問い合わせ -> "Contact Us", まとめてダウンロード -> "Collective download". Three of four labels correct; the last is understandable but not idiomatic. This is ML Kit offline MT quality, logged as an observation, not a bug.
Layout observations from the same screenshot (to investigate, not yet reproduced): in landscape two panels ("Notification", "Collective download") span almost the full width and sit left of the dialog buttons instead of over their source labels, and the game's animated background shows through panels because the panel backdrop is the frame captured a moment earlier. Likely causes: OCR merged or mis-boxed button labels, and my 0.4.1 widen-for-long-text rule applying to short labels in landscape.
