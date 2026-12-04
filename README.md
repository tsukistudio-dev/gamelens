# GameLens

Real-time screen translator for Android. Floating button, on-device OCR and translation, Arabic overlay with correct shaping and RTL. Built for games, visual novels and manga.

## Features
- Auto mode: watches the screen and translates when the content changes. The floating button forces an instant refresh.
- Offline: ML Kit OCR and translation run on the phone. No account, no server, no ads.
- Arabic and English UI. Font size follows the original text.
- Does not read its own overlay.

## Install
1. Download the latest APK from Releases: https://github.com/tsukistudio-dev/gamelens/releases/latest
2. Allow install from unknown sources for your browser or file manager.
3. Open GameLens, download the language models once (needs internet), grant the screen capture prompt, then tap the floating button.

Requires Android 8.0+ (tested on Android 14 emulator; real-device reports welcome).

## Privacy
Everything stays on your phone. See PRIVACY.md.

## Support the project
GameLens is free. If it helps you: https://ko-fi.com/tsukistudio

## Build
`gradle :app:assembleDebug` (JDK 17, Android SDK 35).

Made by Tsuki Studio. MIT license.
