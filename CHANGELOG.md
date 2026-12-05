# Changelog
## Shipping baseline reset to 0.2.0 (2026-12-05)
Owner decision after testing on his Honor 200 Pro: the public v0.2.0 build "works great", so the code under app/ and scripts/ on main is the v0.2.0 tree (commit c902202). Pro (license key, free-tier limit, Ko-fi link), region capture, the 0.4.1 overlay rewrite and the OCR changes are not in this tree. All of it is kept in history: branch `approved-0.4.3-test` holds the 0.4.3-test state (the best test build with the 0.2.0 overlay on the current tree), `prepro-0.2.1-test` holds the first 0.2.0-based test build. Later additions go on top of this tree without touching the translation or overlay. Known gap in 0.2.0: the "Buffer not large enough" crash on static screens in auto mode (fixed in 91dd95f) is not in this tree; not changed on purpose.

## 0.4.3-test (2026-12-05) - APPROVED BASELINE
Current tree with the 0.2.0 overlay renderer: opaque box exactly over each source box, text shrunk to fit. OCR now per line with an inverted second pass, a glossary for common UI labels, and a filter for noisy translations. The tester (the owner) installed it on his Honor 200 Pro and called it the best version so far. Build from this state; do not rebuild on another base. Pre-release asset only (tag v0.2.1-test), not a published release.

## 0.1.0-phase1 (2026-12-03)
Initial functional core: capture service, bubble, OCR, offline translation, overlay, EN/AR UI.

## 0.1.1 (2026-12-03)
First device report: Japanese game text not translated (Latin-only OCR). Added Japanese/Chinese/Korean ML Kit OCR, auto script pick, blank-frame message, visible status and error toasts.

## 0.1.2 (2026-12-03)
Release-style build: non-debuggable, R8-minified, signed with a persistent project key (v1+v2+v3). Fix attempt for 'App not installed' on Honor MagicOS with debug-signed APK.

## 0.1.3 (2026-12-03)
Emulator-verified end-to-end release. On-screen status pill (Translating / downloading models / errors) so first use is not silent. Auto source now downloads Japanese + English models up front. Debug broadcast test hook for CI. Overlay: opaque boxes, text clipped to its box, font capped near reading size.

## 0.2.0 (2026-12-03)
Auto mode (default on): the screen is watched and re-translated only when its content actually changes (downscaled frame diff, 1.5 s cadence, min 2.5 s between OCR runs, 8 s hidden re-check under overlay boxes, text-signature dedup so unchanged text is never re-translated). Manual bubble tap kept as refresh/fallback; app has an Auto toggle. Auto mode runs quietly (no toast spam; status pill still shows model downloads and errors).

## 0.3.0 (2026-12-03)
Free tier: Auto mode runs 10 min per session, then pauses (bubble tap resumes). Pro license key screen (Gumroad verify, 30-day cache, offline in between). Ko-fi link in settings. Auto OCR remembers the winning script and weighs CJK characters (animated scene misread Japanese as Latin).

## 0.4.0 (2026-12-03)
Region capture: long-press the bubble, drag a rectangle; only that area is captured, change-detected and translated (tiny drag = full screen again). Region is saved.

## 0.4.1
Fix: auto capture loop no longer spams "Buffer not large enough for pixels" on static screens (grab() now duplicates/rewinds the image plane buffer and handles row-stride padding row by row).
Overlay (0.4.1): translated text is now on a flat opaque-looking panel. The captured frame is painted back inside each panel with colour compensation for the 0.8 window alpha, so the source text no longer ghosts through. Panels grow to fit the text (min 16sp, 1.25 line spacing, no clipping), RTL text such as Arabic aligns right.
