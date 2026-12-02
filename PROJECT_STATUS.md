# GameLens status
Date: 2026-12-03. Current phase: 1 (Functional Core) built, NOT device-tested.
## Done (compiles, APK builds, 4 unit tests pass)
- Project: Kotlin, Compose + Material 3, Gradle KTS, minSdk 26, target/compile SDK 35.
- MediaProjection consent -> foreground service (type mediaProjection) -> single VirtualDisplay + ImageReader.
- Floating draggable bubble (edge snap, saved position). Tap = translate, tap again = dismiss.
- Hide-and-capture so OCR never reads our own overlay.
- ML Kit Latin OCR, ML Kit language ID, ML Kit offline translation (LRU cache), models download button.
- Overlay: non-touchable full-screen layer (alpha 0.8), StaticLayout text (Arabic shaping/bidi by Android text engine), auto-fit size.
- Notification with Stop action; UI in English and Arabic (RTL); in-app self-test (OCR + translation).
## Not done / next
Phase 2 (auto, region, full-screen modes, change detection, rotation tuning), Phase 3 (full UI), Phase 4, Phase 5.
## Environment
JDK 17 (~/tools), Gradle 8.9, Android SDK 35 (~/android-sdk), 2 GB RAM / 1 CPU, no device, no emulator.
Build: `JAVA_HOME=~/tools/jdk-17* gradle --no-daemon :app:assembleDebug` (~1-4 min).
