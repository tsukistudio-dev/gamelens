# Changelog
## 0.2.5 vc100 (2026-12-05)
Same 0.2.5 code, versionCode 100 instead of 16. Published as its own tag and its own asset filename, GameLens-0.2.5-arm64-vc100.apk, so the 0.2.5 link is not replaced. Reason: an install over an older build on the owner's phone was refused with "app not installed". Nothing in the app changed; the higher versionCode rules out a downgrade refusal and covers any build on that phone carrying a high version code. A signing-key mismatch is not fixed by a versionCode bump, only by uninstalling the installed build.

## 0.2.5 (2026-12-05)
Pro activation works in the shipped build. 0.2.3 and 0.2.4 were compiled without pro.properties, so BuildConfig.GUMROAD_PRODUCT_ID was empty and License.activate() returned NO_PRODUCT: the Pro screen said "License activation is not available in this build yet" and the Activate button did nothing with a valid key. Release builds are now made from the private tree with pro.properties present, and activation was verified end to end on a device with a real Gumroad key (Pro active - unlimited Auto mode). Also fixed: Gumroad answers an unknown or used-up key with HTTP 404, which used to be reported as "No connection - could not verify"; a rejected key now says "That key did not work."

Overlay back to the 0.2.2 look, which the owner asked for after 0.2.4 on his phone. 0.2.4 (8ab43c5) grew every panel to fit an 18sp font, widened long translations to 90% of the screen, pushed panels down to avoid stacking, drew a white 2px rim and filled with flat grey rgb(60,60,72). 0.2.5 restores the 0.2.2 geometry: the box is the source box inset by 4x2 px, the font auto-fits 14sp to 20sp against the box height, text is clipped to the box, 8 px radius, 6 px padding, 1.05 line spacing, no rim, near-black fill. Kept from 0.2.4: the captured frame still backs each panel through a colour matrix that cancels the 20% the 0.8-alpha overlay window always lets through, so the box stays dark instead of showing the Japanese underneath. Limit: the brightest pixels under a box (the glyphs themselves) can still leak at up to 20%, and a long translation in a short box is auto-fitted small or clipped, as in 0.2.2.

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
