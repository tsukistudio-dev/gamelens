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
