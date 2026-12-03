# Test report
Verified (2026-12-03): `gradle :app:testDebugUnitTest` -> GeometryTest 4/4 passed. `assembleDebug` succeeded. aapt2: package com.tsukistudio.gamelens, targetSdk 35, signed with debug key.
NOT verified: everything that needs a device (capture, OCR accuracy, translation, Arabic rendering, overlay alignment, rotation, battery, latency). No device or emulator available in the build environment. No results are claimed.

## 0.1.1
Unit tests 4/4 pass, debug build OK. Device: user installed 0.1.0 on his phone (model/Android version not reported); install, consent and bubble worked, translation did not (Japanese text). 0.1.1 fix NOT yet confirmed on device.
