# GameLens status
Date: 2026-12-03. Current phase: 1 (Functional Core) built and verified end-to-end on an Android 14 emulator in CI (run 47014602532: capture, ja OCR, ja->ar translation, overlay rendering). v0.1.3 published; user device test (Honor 200 Pro) pending.
## Done (compiles, APK builds, 4 unit tests pass)
- Project: Kotlin, Compose + Material 3, Gradle KTS, minSdk 26, target/compile SDK 35.
- MediaProjection consent -> foreground service (type mediaProjection) -> single VirtualDisplay + ImageReader.
- Floating draggable bubble (edge snap, saved position). Tap = translate, tap again = dismiss.
- Hide-and-capture so OCR never reads our own overlay.
- ML Kit Latin OCR, ML Kit language ID, ML Kit offline translation (LRU cache), models download button.
- Overlay: non-touchable full-screen layer (alpha 0.8 per Android 12 touch rule), opaque clipped boxes, StaticLayout text (Arabic shaping/bidi), font capped near reading size. Status pill for translating/model-download/errors.
- Notification with Stop action; UI in English and Arabic (RTL); in-app self-test (OCR + translation).
## Not done / next
Phase 2 done in code: auto mode (0.2.0), free/Pro tiers (0.3.0), region capture (0.4.0). Awaiting on-device feedback.
Phase 2 in progress: auto mode (change detection + throttled re-translation) landed in 0.2.0, on-device confirmation pending. Next: frame dedup tuning, region capture. Phase 2 remainder: (auto, region, full-screen modes, change detection, rotation tuning), Phase 3 (full UI), Phase 4, Phase 5.
## Environment
JDK 17 (~/tools), Gradle 8.9, Android SDK 35 (~/android-sdk), 2 GB RAM / 1 CPU, no device, no emulator.
Build: `JAVA_HOME=~/tools/jdk-17* gradle --no-daemon :app:assembleDebug` (~1-4 min).

**Approved baseline: 0.4.3-test (versionCode 12, commit 3196216).** Owner-approved on his phone on 2026-12-05. Further translation work starts from here.

**Shipping baseline: v0.2.0 (c902202), owner-approved 2026-12-05.** 0.4.3-test work is on branch approved-0.4.3-test.
