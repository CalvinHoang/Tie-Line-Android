# Tie-Line Android

Completely native Kotlin and Jetpack Compose port of [Tie-Line](https://github.com/CalvinHoang/Tie-Line), initially based on source commit `4e4e35333a447229e8bd73c66c39a572d17d39e0`. It does not use WebView, bundled web assets, or a JavaScript runtime.

## Current port status

This repository is an active full-parity port and is not yet feature-complete. The original TypeScript `master` branch is the behavioral, scientific, visual, and test specification.

The currently implemented native foundation includes:

- locked phase-diagram geometry on a native Compose Canvas;
- tap-to-label fields with canonical phase ordering;
- label and erase modes;
- undo, clear, timer, three submissions, and semantic validation;
- system light/dark theme support;
- Kotlin unit tests for geometry and validation.

The procedural Normal/Hard grammar, topology and thermodynamic audits, persistence, rules, statistics, onboarding, viewport zoom/pan, complete accessibility pass, and the remainder of the translated test suite are still in progress. A release must not be described as complete until every item in `PORTING_PLAN.md` passes.

## Build

Open the repository in Android Studio, or run:

```powershell
.\gradlew.bat test assembleDebug
```

The application currently targets Android 15 (API 35) and supports Android 8.0+ (API 26).
