# Known limitations (Phase 1)
- Untested on any device.
- OCR reads Latin script only. Arabic, Japanese, Korean, Chinese, Devanagari OCR not yet added.
- Manual mode only (tap bubble). No auto/region/full-screen modes yet.
- Overlay hidden during capture; protected (FLAG_SECURE) screens will return blank frames.
- Single screen coordinate mapping assumes full-screen overlay aligned with capture; cutout/foldable edge cases untested.
- Models download needs internet once. No Play Billing, no release signing, no AAB yet.
- Debug APK includes arm64-v8a and armeabi-v7a only.
- Build env: 2 GB RAM; R8 release builds need ~5 min and -Xmx1700m. APKs are arm64-v8a only. Minified "preview" build (debug-signed) not runtime-tested; debug build is the safer one.
- Google Drive tool upload limit is 25 MB; APKs are 41 MB (debug) / 33 MB (minified), so delivery needs another route.
