# Phase status

| Phase | Status |
|---|---|
| 0 Foundation (Gradle, manifest, icon, CI) | Written, not compiled |
| 1 Shell, theme, drawer, screens | Written, not compiled |
| 2 Standard calculator + tests | Written, tests written, not run |
| 3 Scientific calculator + tests | Written, tests written, not run |
| Updater: in-app update check/download/install + signed release workflow | Written, not compiled (needs one-time setup: docs/UPDATING.md) |
| 5a Secret-code gate, separate private dashboard, minimal side menu, auto-lock, screenshot block | Written, not compiled |
| 6a Encrypted Photo/Video/File vault (import, grid, photo viewer, export, delete) | Written, not compiled; encryption logic checked with a Java port |
| 7-ui Premium dashboard: gradient hero with live counts, animated counters, staggered entrance, press animations, soft screen transitions | Written, not compiled |
| 8 Safe Copy: encrypted copy outside the app + recovery code + restore after reinstall (replaces the planned "Backup & Restore") | Written, not compiled; key/recovery logic checked with a Java port |
| 4, 5b, 6b, 7, 9–11 Vault, security, import/export, backup, app privacy, release | NOT started |

## Known limitations of this build
- Vault, Decoy Vault, Security Center, App Privacy, Backup, Storage, Solver: placeholders only (marked "Soon"). No PIN/biometric yet, so no private content exists anywhere in the app.
- History and settings use SharedPreferences (plaintext). Calculator history is not vault data; Phase 4 moves it to Room/DataStore.
- `allowBackup=false` is already set.
- Release build is unminified for now.
- In-app updates need a public release repository and your own signing key (docs/UPDATING.md). The app now has INTERNET permission, used only when you tap "Check for updates".
- Reference screenshots were not available; colours/layout follow the written spec. Adjust `ui/theme/Theme.kt` palette once screenshots are provided.
- Trig results smaller than 1e-14 are shown as 0 (removes floating-point noise like sin(180°)).
- Portrait + scientific keypad open on very short screens makes keys smaller (layout is weight-based, not scrollable).

## Platform reality (unchanged from kit)
An ordinary Android app cannot hide other apps system-wide; App Privacy will be an honest dashboard, never a hiding claim.

## Phase 5a notes (secret-code dashboard)
- Side menu: Calculator, Scientific, History, Settings, About only. No vault entries, no vault name.
- Setup: Settings → "Private space" → Set secret code (4–8 digits). After saving, that section disappears; the code can be changed inside the dashboard.
- Open: type the code in the calculator, press `=`. A wrong number is just a normal calculation (no error, no hint).
- Dashboard closes on: lock button, Back, leaving the app (auto-lock). Rotation does not lock.
- Only a salted PBKDF2 hash of the code is stored (SharedPreferences). A 4–8 digit code is still weak against someone who can copy app data (needs root); Phase 5b moves it behind Android Keystore + biometrics.
- No lockout on wrong guesses yet (a visible lockout would reveal the feature). Phase 5b adds silent throttling.
- Screenshots/screen recording are blocked while the dashboard is open (switch in the dashboard). Turn it off if you need to record a bug.
- Dashboard tiles are still "Soon": no files are stored or encrypted yet.

## Phase 6a notes (encrypted storage)
- Files are copied into app-private storage, encrypted per file with AES-256-GCM (64 KB chunks, random key per file); item names/types/keys are encrypted with a non-exportable Android Keystore key.
- Import is a COPY. Originals are never touched; deleting them is up to you.
- Export writes a DECRYPTED copy to a place you choose; that copy is not protected.
- Uninstalling the app (or clearing its data) destroys the Keystore key, so vault data becomes unrecoverable. Updating in place keeps it. Do not keep the only copy of anything important here until encrypted backup (Phase 8) exists.
- Photos: grid thumbnails + full viewer with pinch zoom. Videos/files: list with export/delete. No in-app video playback yet (6b).
- Delete removes the files but does not securely overwrite flash storage.
- Folder import, tags/search/favourites, decoy vault, biometrics and backup are not built.
- Photo/video pickers use the Android system picker; no storage permissions are requested.

## Premium dashboard notes
- Hero card shows real numbers (photos, videos, files, total encrypted size) with count-up animation and a slow pulsing lock.
- Cards reveal one after another; tiles spring slightly when pressed; moving between dashboard and sections slides softly; opening the dashboard from the calculator cross-fades.
- If system animations are turned off (Android "Remove animations" / animation scale 0), decorative motion is skipped.
- Tiles marked "Soon" are still not implemented.

## Safe Copy notes (data survives uninstall)
- Android erases an app's private storage and its Keystore keys when the app is uninstalled. No app can stop that. Safe Copy therefore keeps an ENCRYPTED copy in a folder you choose and lets you restore it with a recovery code.
- Setup: Dashboard → Safe Copy → choose a folder → write down the 32-character recovery code (shown once, never stored) → confirm.
- The folder holds, per item: <id>.cvd (content, already AES-256-GCM encrypted), <id>.cvt (thumbnail), <id>.cvm (metadata + per-file key sealed with a key derived from the recovery code with PBKDF2, 210,000 iterations) and one recovery.cvk (salt + code check). File names/sizes/count are visible; contents and names of your items are not.
- New items are copied automatically after import. Items deleted in the vault are deleted from the folder. Sync never deletes anything else, and a fresh install can never wipe an existing Safe Copy (a folder that already has one is refused for setup; use Restore).
- Restore after reinstall: install, set a secret code in Settings, open the dashboard, Safe Copy → Restore from an existing Safe Copy → pick the folder → enter the code. Items return; Safe Copy turns on again.
- Not included in the copy: the secret code (set a new one), settings, calculator history.
- If you lose the recovery code, the copy cannot be opened by anyone. If you delete the folder, the copy is gone. Choosing a cloud-synced folder (e.g. Google Drive's provider) also protects against losing the phone, but needs that provider to work with the file picker.
- Works only while the folder is reachable (SD card inserted, cloud account signed in). Problems are shown on the Safe Copy screen.
- Copies happen while the app is open; there is no background service.

## Safe Copy 0.6.1 changes
- Setup now asks you to retype the recovery code from your paper note before it turns on, so a misread character is caught immediately.
- New "Check my recovery code" button (Safe Copy screen, while it is on): verifies the code against the safe folder AND this phone's saved key, without uninstalling.
- Restore now says exactly what is wrong: wrong code / damaged recovery file (with its size, expected 71 bytes) / no Safe Copy in the folder.
- If the code is wrong by exactly one look-alike character (5/S, 2/Z, 8/B, 6/G, 0/D) restore tries the corrections automatically.
- Fixed a possible double-tap race when turning Safe Copy on.

## Hide = move (0.7.0)
- Setting "Delete originals after hiding" (on by default) on every vault section screen.
- Safe order: 1) encrypt the item, 2) read the stored copy back, decrypt and compare its SHA-256 with the original, 3) if Safe Copy is on, copy to the safe folder and wait, 4) only then delete the originals. Any failure keeps the originals.
- Android 11+: gallery photos/videos are deleted through Android's own confirmation dialog ("Allow Calculator to delete N items?"). It cannot be skipped by any app. If you decline, nothing is deleted.
- Files from other folders/providers are deleted through the system file API when the provider allows it; otherwise the app tells you which ones to delete yourself.
- Android 10 and older: a direct delete is tried and normally refused for other apps' files; the originals then stay and you are told.
- With the toggle on, items are chosen with the system document picker (it needs write access); with it off, the Photo Picker is used and originals stay.
- Items you hide are only in the vault afterwards. Turn on Safe Copy first, otherwise uninstalling the app loses them.
- Deleted originals are gone, not moved to the gallery trash (Android's "delete" request is permanent).

## 0.8.0: shorter recovery codes + in-app video playback
### Recovery code: you choose
- Strong code: 32 random letters/digits (as before, recommended). Cannot be guessed.
- Short number code: 6 to 10 digits, either generated by the app or typed by you. Trivial numbers (000000, 123456, repeated blocks, common PINs) are refused.
- Both are used exactly like before: shown once, never stored on the phone, retyped to confirm, can be tested with "Check my recovery code", and restore accepts either kind.
- Honest limit of a short code: whoever gets a copy of your safe folder can try every number offline. To slow that down, short codes use a much heavier key derivation (2,000,000 PBKDF2 rounds, a few seconds on the phone when setting up, checking or restoring). Rough guess with strong hardware: minutes for 6 digits, hours for 8, days to weeks for 10. Use 10 digits and keep the folder private. A copy that was made with the 32-character code stays safe.
- Existing Safe Copies (version 0.6.x/0.7.0) keep working with their old code; new ones record their kind and settings in the recovery file (76 bytes; old files are 71 bytes).
### In-app video playback
- Tap a video in the Video Vault to play it. The encrypted file is decrypted piece by piece while playing and seeking (no plain copy is written to disk).
- Uses the phone's own MediaPlayer, so only formats your phone can play will work; otherwise use Export.
- Playback stops and the dashboard locks when you leave the app.

## 0.9.0: calculator result forms
- Every answer also shows, under the decimal: a **fraction** (mixed number such as 3 1/4 when the value is above 1, otherwise p/q) and the **scientific form** (3.25 × 10⁰). Tap the result for the full list with copy buttons: decimal, mixed number, improper fraction, repeating decimal (1/3 = 0.(3)), scientific, E notation.
- Fractions are computed EXACTLY, not guessed from the decimal: numbers are added/multiplied as real fractions (0.1+0.2 = 3/10, 1÷3+1÷6 = 1/2, √16 = 4, 2^−2 = 1/4, 5! = 120, 200+10% = 220). The exact engine is separate and only adds precision: if it ever disagrees with the decimal engine, it is ignored.
- If the answer cannot be an exact fraction (sin, ln, π, e, √2 ...), a fraction is shown only when a small one (denominator up to 10000) matches the decimal to about 9 digits; it is then marked "≈" when it is only close. π and √2 show no fraction.
- Settings → Result forms: switch the fraction and scientific chips on or off independently.
- New keys in the scientific panel: EXP (1.5 EXP 3 = 1500), 10ˣ, eˣ, x³.
- Limits: after "=", the displayed result is rounded text (12 digits by default), so continuing a calculation from it uses that rounded number (1÷3= then ×3 gives 0.999999999999, as before). Numbers whose exact fraction needs more than ~1200 digits fall back to decimal only.

## 0.10.0: exact answers, memory, and Tools
### Calculator
- After "=" the next key continues from the EXACT last answer, shown as `Ans` (1÷3= then ×3 gives exactly 1, not 0.999999999999). Typing a digit after "=" still starts a new calculation. History stores the real numbers, not the word Ans.
- Scientific panel is now 5 × 5: sin cos tan π e / sin⁻¹ cos⁻¹ tan⁻¹ ln log / √ x² x³ xʸ 1/x / n! |x| EXP 10ˣ eˣ / **Ans MR M+ M− MC**.
- Memory: M+ and M− add/subtract what is on the display (exact when both are exact); MR puts M into the expression; MC clears it. A small "M" shows in the display corner while memory holds a value. Memory and Ans are kept only while the app is running.
### Tools (side menu → Tools)
- **GST**: add GST to an amount or take it out of a GST-inclusive amount; presets 5/12/18/28 % or any rate; shows CGST and SGST halves.
- **Discount**: one or two discounts in a row; final price, amount saved, total discount %.
- **Percent**: X% of Y; X is what % of Y; % change from A to B.
- **EMI**: loan amount, yearly rate, years or months; monthly EMI, total interest, total payment (rounded to paise; 0 % interest handled).
- **Units**: length, weight (incl. quintal, tola), area (acre, hectare, sq ft, gaj), volume, speed, temperature.
- Money uses Indian digit grouping (12,34,567.89). Results are informational; check with your bank/CA for official figures. GST is calculated as a single rate on the amount.
