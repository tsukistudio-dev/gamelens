# GameLens Pro spec (proposal)

Engine: all ML Kit on-device, so zero running cost per user. Pro income is nearly all margin (Gumroad ~10% + PayPal payout fee).

Note: the repo is MIT and public, so anyone can build Pro for free. That is acceptable for a tiny tool; the sale is for the signed, convenient build plus support. If he prefers real protection, keep the Pro code in a private repo (decision for him).

## Free
- Manual translate (tap) and Auto mode up to 10 min per session, then Auto pauses (tap to resume).
- Ko-fi link in settings (not a popup).

## Pro (one-time, proposed $3.99; fallback $2.99)
- Auto mode with no session limit.
- Region capture (when built), extra languages, history of last translations.
- No support nag.

## License
- Gumroad product "GameLens Pro" with license keys on tsukistudio.gumroad.com.
- App: Settings > Enter key. Verify once via POST https://api.gumroad.com/v2/licenses/verify (product_id + license_key), cache result locally, re-verify every 30 days, work offline in between.
- Android: sideloaded APK only for now (Google Play needs $25 and a card).
