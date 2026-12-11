# Phase status

| Phase | Status |
|---|---|
| 0 Foundation (Gradle, manifest, icon, CI) | Written, not compiled |
| 1 Shell, theme, drawer, screens | Written, not compiled |
| 2 Standard calculator + tests | Written, tests written, not run |
| 3 Scientific calculator + tests | Written, tests written, not run |
| Updater: in-app update check/download/install + signed release workflow | Written, not compiled (needs one-time setup: docs/UPDATING.md) |
| 4–11 Vault, security, import/export, backup, app privacy, release | NOT started |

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
