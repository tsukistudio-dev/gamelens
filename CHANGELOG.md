# Changelog
## 0.1.0-phase1 (2026-12-03)
Initial functional core: capture service, bubble, OCR, offline translation, overlay, EN/AR UI.

## 0.1.1 (2026-12-03)
First device report: Japanese game text not translated (Latin-only OCR). Added Japanese/Chinese/Korean ML Kit OCR, auto script pick, blank-frame message, visible status and error toasts.

## 0.1.2 (2026-12-03)
Release-style build: non-debuggable, R8-minified, signed with a persistent project key (v1+v2+v3). Fix attempt for 'App not installed' on Honor MagicOS with debug-signed APK.

## 0.1.3 (2026-12-03)
Emulator-verified end-to-end release. On-screen status pill (Translating / downloading models / errors) so first use is not silent. Auto source now downloads Japanese + English models up front. Debug broadcast test hook for CI. Overlay: opaque boxes, text clipped to its box, font capped near reading size.
