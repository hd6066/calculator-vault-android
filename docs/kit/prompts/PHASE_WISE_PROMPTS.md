# Claude Phase-wise Development Prompts

Use these prompts in order as a convenient roadmap. They are not hard gates: Claude may work across related phases without waiting for a separate approval after each phase. Keep the project buildable and preserve data throughout.

## Phase 0 — Repository inspection and foundation
Inspect the repository and current Termux environment. Identify existing app/package IDs, Gradle/AGP/Kotlin versions, SDK levels, current files and build status. Do not overwrite existing work blindly. Create a dated backup or Git commit before major changes. Produce a concise implementation map, then establish a clean Kotlin + Compose + Material 3 foundation and verify a debug build.

## Phase 1 — Product shell and premium design system
Implement app name Calculator, navigation, Material 3 design tokens, typography, reusable buttons/cards/dialogs, responsive layouts, light/dark/follow-system themes, accessibility and polished empty/loading/error states. Build the calculator and vault entry points.

## Phase 2 — Standard calculator
Implement expression parsing safely (never use eval), operator precedence, parentheses, percentages, decimal/sign controls, history, copy, clear/backspace, locale formatting and robust errors. Add unit tests.

## Phase 3 — Scientific calculator
Add trigonometric/inverse functions, degree/radian mode, logs, powers, roots, factorial, constants and domain validation. Add tests for edge cases, precision and invalid expressions.

## Phase 4 — Vault foundation and database
Create Room schema, repositories, domain use cases, folder/category/tag models, metadata search, favorites, trash and migrations. Add DataStore settings. Ensure metadata does not leak sensitive content unnecessarily.

## Phase 5 — Maximum-practical security
Design threat model and key lifecycle. Implement Android Keystore-backed key protection, AES-GCM streaming encryption/decryption, unique nonces, authenticated metadata, integrity checks, biometric/device-credential unlock, PIN/passphrase protection if configured, throttling, auto-lock and screenshot protection. Add security tests. Explain recovery and key-loss implications.

## Phase 6 — Import: images, videos and files
Implement Photo Picker and ACTION_OPEN_DOCUMENT imports. Support multi-select, MIME validation, large-file streaming, progress, cancellation, retry, checksum verification and atomic writes. Preserve originals. Implement safe previews for supported types.

## Phase 7 — Folder import and vault organization
Implement ACTION_OPEN_DOCUMENT_TREE, recursive traversal within granted scope, relative path preservation, nested vault folders, move/rename, tags, favorites, sorting, filtering, duplicate detection and storage usage. Handle revoked permissions and partial failures.

## Phase 8 — Export, backup, restore and trash
Implement user-selected export destinations, encrypted backup archive, restore with integrity verification, recovery-key flow, trash/restore/permanent-delete confirmation, and clear warnings. Never overwrite existing files silently.

## Phase 9 — App privacy area (platform-compliant)
Implement permitted installed-app inventory using correct package visibility declarations and Android APIs. Add app privacy guidance and shortcuts where legitimate. Clearly state that universal hiding from Settings/all launchers is not supported for an ordinary app. Do not use root or covert Accessibility tricks.

## Phase 10 — Settings, polish and accessibility
Implement lock timeout, biometric preference, theme, precision, haptics, sound, privacy controls, storage manager, onboarding, permission rationale, accessibility labels, tablet/responsive layouts and refined motion.

## Phase 11 — Quality, performance and release
Run unit/instrumentation/UI tests, lint, dependency checks and debug/release builds. Fix all discovered failures. Test large video imports, process death, revoked URI access, key invalidation, backup restore, dark mode and low storage. Add README, changelog, privacy disclosure, app icon, release configuration and GitHub workflow. Do not commit signing keys or secrets.

## Master prompt for Claude
You are implementing the complete Calculator Android project using the attached project specification and this skill. Read all project documents first. Inspect the repository and preserve existing work. Generate and modify real files, not just instructions. Implement Standard + Scientific calculator, Light + Dark themes, full supported encrypted vault for apps privacy information, files, folders, images and videos, with maximum practical non-root Android security. Build complete working flows, tests and documentation. Run Gradle build/lint/tests and fix errors based on actual output. Do not claim unsupported universal app hiding. Do not leave fake or inert controls. Do not guarantee zero defects; deliver no known build/test failures and disclose any remaining limitation. The project may proceed across phases without a mandatory stop after every phase.
