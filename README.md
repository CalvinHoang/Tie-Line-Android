# Tie-Line Android

Native Android port of [Tie-Line](https://github.com/CalvinHoang/Tie-Line), initially based on source commit `4e4e35333a447229e8bd73c66c39a572d17d39e0`.

## Current port status

The first vertical slice is a playable Jetpack Compose version of the golden Easy eutectic diagram. It includes:

- locked phase-diagram geometry on a native Compose Canvas;
- tap-to-label fields with canonical phase ordering;
- label and erase modes;
- undo, clear, timer, three submissions, and semantic validation;
- system light/dark theme support;
- Kotlin unit tests for geometry and validation.

The procedural Normal/Hard grammar, topology and thermodynamic audits, persistence, rules, statistics, onboarding, viewport zoom/pan, and complete accessibility pass remain to be ported.

## Build

Open the repository in Android Studio, or run:

```powershell
.\gradlew.bat test assembleDebug
```

The application currently targets Android 15 (API 35) and supports Android 8.0+ (API 26).

