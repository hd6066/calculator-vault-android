# Architecture & Product Specification

## 1. Product vision
Build a polished Android utility called **Calculator**. It must work as a capable everyday calculator and as a privacy-focused personal vault. The calculator experience must look legitimate and remain useful on its own. Vault access must be explicit and user-controlled; do not use deceptive behavior to evade Android protections.

## 2. Final configuration
| Area | Decision |
|---|---|
| Calculator | Both: Standard + Scientific |
| Design | Both: Light + Dark, plus follow-system |
| Vault | Full: apps, files, folders, images, videos |
| Security | Maximum practical, no root |
| Display name | Calculator |
| Platform | Android |
| Development | Claude + Termux + GitHub |

## 3. Calculator features
### Standard
- Addition, subtraction, multiplication, division, percentage
- Decimal input, sign toggle, parentheses, clear/backspace
- Expression preview and result
- Calculation history with search, copy, delete, clear-all
- Locale-aware number formatting; configurable precision
- Keyboard input and accessibility semantics

### Scientific
- sin, cos, tan and inverse functions
- Degree/radian toggle
- log, ln, powers, roots, factorial
- π, e, absolute value, reciprocal
- Parentheses and precedence
- Domain/error handling (division by zero, invalid roots, overflow)
- Clearly defined precision and formatting

## 4. Vault features
### Content types
- Images and videos via Android Photo Picker
- Individual files via ACTION_OPEN_DOCUMENT
- Folder trees via ACTION_OPEN_DOCUMENT_TREE
- Multiple selection and bulk import
- Categories, tags, favorites, sorting, search
- Grid/list views, thumbnails, metadata, file details
- Preview for supported media/document types
- Rename, move between vault folders, duplicate detection
- Export/decrypt to a user-selected destination
- Safe delete with trash/recycle area and restore
- Import progress, cancellation, retry, and storage accounting

### App privacy area
- Show a clear inventory of installed apps only to the extent allowed by Android package visibility.
- Offer app-lock guidance/shortcuts and privacy education.
- Do not claim that an ordinary app can universally hide other apps from Settings, launcher, or all third-party launchers.
- Do not install, disable, suspend, or conceal packages without a supported, user-authorized system role or managed-device policy.
- Do not use root, exploits, deceptive overlays, or Accessibility Service for covert control.

## 5. Security design
- App-private internal storage for encrypted vault payloads.
- Per-installation data encryption key protected by Android Keystore.
- AES-256-GCM (or platform-supported AES-GCM) with unique nonce per encryption.
- Authenticated metadata; versioned encrypted file format.
- BiometricPrompt with device credential fallback.
- PIN/passphrase verifier using a memory-hard KDF where appropriate; never store raw PIN.
- Rate limiting and increasing delay after repeated failed unlock attempts; avoid destructive lockout.
- Auto-lock on app background / configurable inactivity timeout.
- Screenshot protection on sensitive screens (FLAG_SECURE), with user setting if needed.
- Clipboard warnings and avoid copying secrets by default.
- Secure backup/export design: encrypted archive, explicit recovery key, integrity checks.
- Never log PINs, keys, file names, decrypted content, or sensitive URIs.
- Threat model and limitations documented.
- Do not promise protection against a compromised/rooted OS, forensic acquisition, malware, or an unlocked device.

## 6. UX / visual design
- Premium Material 3 interface, refined spacing, typography, elevation and motion.
- Both light and dark themes; follow-system option.
- Calculator home screen with clean keypad, readable expression/result hierarchy.
- Vault dashboard with distinct content tiles: Apps, Files, Folders, Photos, Videos.
- Search, sort, filter, empty states, loading states, permission rationale, error recovery.
- Responsive layouts for phones/tablets; edge-to-edge and gesture navigation.
- Accessible contrast, touch targets, screen-reader labels, scalable text.
- Consistent icons and color tokens; no visual clutter or fake premium controls.

## 7. Technical architecture
Use a modular, testable architecture:
- `app/`: application, navigation, dependency wiring
- `core/designsystem/`: theme, typography, reusable components
- `core/security/`: Keystore, key management, encryption, authentication
- `core/storage/`: SAF, Photo Picker, encrypted import/export
- `core/database/`: Room entities, DAOs, migrations
- `feature/calculator/`: standard/scientific calculator and history
- `feature/vault/`: dashboard, media/file browser, import/export/trash
- `feature/appp privacy/`: permitted app inventory and limitation explanations
- `feature/settings/`: theme, lock, backup, privacy preferences
- `domain/`: use cases and models
- `data/`: repository implementations
- `benchmark/` and `test/`: unit, instrumentation and UI tests

Prefer a single Gradle app module initially if multi-module complexity slows delivery; keep package boundaries clean and extract modules when justified.

## 8. Data model (baseline)
- `VaultItem(id, displayName, mimeType, encryptedPath, originalSize, encryptedSize, createdAt, updatedAt, categoryId, checksum, isFavorite, deletedAt)`
- `VaultFolder(id, name, parentId, createdAt)`
- `Category(id, name, colorToken)`
- `Tag(id, name)` and `VaultItemTag(itemId, tagId)`
- `Calculation(id, expression, result, createdAt, mode, angleUnit)`
- `AppSettings(themeMode, autoLockSeconds, biometricEnabled, screenshotProtection, precision)`
- Store only necessary metadata; consider encrypting sensitive metadata too.

## 9. Import pipeline
1. User selects content through system picker.
2. Validate URI access and file size/type.
3. Stream content; do not load huge files fully into RAM.
4. Encrypt with unique nonce and authenticated metadata.
5. Write atomically to app-private storage.
6. Verify output and checksum.
7. Commit metadata transaction.
8. Release persisted URI permission only when no longer needed.
9. Keep source unchanged unless user separately requests deletion.

## 10. Testing and acceptance
- Unit tests for calculator precedence, scientific functions, rounding and errors.
- Security tests for nonce uniqueness, tamper detection, key invalidation and auth fallback.
- Import tests for large files, interrupted imports, duplicates, permission revocation.
- Room migration tests.
- UI tests for themes, navigation, accessibility and empty/error states.
- Build debug and release variants; run lint and tests.
- No placeholder buttons or fake success states.
- No secrets in repository; `.env`, signing keys and local properties ignored.
- README includes setup, build, permissions, backup/recovery, and platform limitations.

## 11. Release checklist
- App label is Calculator.
- Standard and Scientific modes work.
- Light, Dark and System themes work.
- All supported vault import/export flows work.
- Encrypted payloads remain unreadable without key.
- Authentication and recovery flows are tested.
- No source files are deleted without explicit user action.
- No universal app-hiding claim.
- `./gradlew test`, `./gradlew lint`, and release build pass.
