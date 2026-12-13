# Calculator (Phases 0–3)

Android calculator with a premium dark warm-brown UI, built with Kotlin + Jetpack Compose + Material 3.
The encrypted vault (Phases 4+) is planned; its menu entries are marked **Soon** and open an honest placeholder.

## What works in this build
- Standard + scientific calculator on one screen (scientific keypad expands; always visible in landscape)
- Safe expression parser (no eval): precedence, parentheses, implicit multiplication, `%`, `!`, `^`, √, trig + inverse, ln/log, π, e, |x|, 1/x, x²
- Degrees/Radians, live result preview, error messages (divide by zero, domain errors, overflow)
- Calculation history (search, copy, delete, clear all) – persisted locally
- Right-side navigation drawer opened by the three-dot button (16 destinations, grouped)
- Settings: theme (System/Light/Dark), angle unit, precision, haptics, menu subtitle
- Back navigation: closes drawer → returns to calculator → exits

## Safe Copy (vault survives uninstall)
Dashboard → Safe Copy. See `docs/PHASE_STATUS.md` ("Safe Copy notes").

## Updates
Settings → App updates. One-time setup and release routine: `docs/UPDATING.md`.

## Build
Termux cannot reliably run the Android SDK. Use GitHub Actions (`.github/workflows/android.yml`):
1. Push this folder to a **private** GitHub repo.
2. Actions → "Android CI" builds, runs unit tests and uploads `app-debug.apk`.

Local (Android Studio / machine with SDK): `gradle wrapper --gradle-version 8.7` once, then
`./gradlew test assembleDebug`. The wrapper JAR is not included on purpose (could not be generated offline).

## Not yet verified
This code was written without access to the Android SDK/Gradle, so it has **not been compiled or run**.
See `docs/PHASE_STATUS.md`. Please send back any build error output and it will be fixed.

Original project kit (spec, prompts, skill): `docs/kit/`.
