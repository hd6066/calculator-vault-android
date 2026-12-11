# CALCULATOR — Premium Calculator Vault Android Project Kit

This kit contains a complete project brief, architecture, Claude project skill, phase-wise implementation prompts, and Termux/GitHub workflow for an Android app named **Calculator**.

## Final configuration
- Calculator: Both — Standard + Scientific
- Design: Both — Light + Dark themes
- Vault: Full — apps, files, folders, images, videos, with safe import/export and organization
- Security: Maximum practical Android security
- App name: Calculator

## Important Android platform reality
A normal Android app cannot silently or universally hide/disable every other installed app or move arbitrary apps into a private container. Android's package visibility, launcher role, device policy, scoped storage, and OEM restrictions apply. This project must implement only supported, permission-based capabilities:
- **Files/media vault:** copy/import user-selected content into app-private encrypted storage using Android Storage Access Framework and Photo Picker where possible.
- **Folder import:** allow user-selected folder trees through SAF; preserve relative paths.
- **App privacy:** provide an app-lock/launcher shortcut/privacy dashboard and explain limitations. App hiding of other apps is not guaranteed on ordinary non-rooted devices. Do not promise system-wide hiding.
- **No root requirement:** never require root, exploit accessibility, abuse device-admin, or silently intercept other apps.
- **Originals:** do not delete originals after import unless user explicitly chooses a separate delete-original action and confirms it.
- **Recovery:** provide recovery key / secure export flow. Make clear that losing credentials/recovery key can make encrypted data unrecoverable.

## Quality commitment
Claude should generate the complete working implementation, not merely advice or pseudocode. It should aim for production-grade quality, compile frequently, run tests, fix discovered errors, and document any platform limitation. No AI can honestly guarantee zero defects; the acceptance target is no known build/test failures and no unimplemented controls presented as working features.

## Suggested stack
- Kotlin, latest stable Android Gradle Plugin compatible with the installed toolchain
- Jetpack Compose + Material 3
- MVVM / Clean Architecture (pragmatic modular structure)
- Kotlin Coroutines + Flow
- Room for metadata; encrypted file content in app-private storage
- Android Keystore for key protection; AES-GCM for file encryption
- DataStore for preferences
- Android Photo Picker + Storage Access Framework
- BiometricPrompt + device credential fallback
- WorkManager for safe background tasks
- AndroidX Security Crypto only if compatible/current; otherwise implement key wrapping using Keystore primitives and reviewed APIs
- Git + GitHub private repository

Do not hard-code secrets. Do not invent API keys. Pin compatible dependency versions and explain upgrade decisions.
