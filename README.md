# Tie-Line Android

Completely native Kotlin and Jetpack Compose port of [Tie-Line](https://github.com/CalvinHoang/Tie-Line), initially based on source commit `4e4e35333a447229e8bd73c66c39a572d17d39e0`. It does not use WebView, bundled web assets, or a JavaScript runtime.

## Current port status

This repository is an active full-parity port and is not yet feature-complete. The original TypeScript `master` branch is the behavioral, scientific, visual, and test specification.

The currently implemented native foundation includes:

- deterministic Easy/Normal/Hard generation with full-round fixed TypeScript golden fingerprints prepared for combined-suite verification;
- native phase-equilibria, topology, and local thermodynamic validators translated from the source implementation;
- a native Compose Canvas with source-aligned face-label placement, pinch zoom, drag pan, and viewport controls;
- tap-to-label, erase, undo, clear, three scored submissions, continue/reveal, and study-result flows;
- per-difficulty DataStore resume state, lifecycle-aware timing, scored history, streaks, and statistics;
- light/dark/system themes, reduced-motion and left-handed preferences, onboarding, and the full rules catalog;
- TalkBack-labelled controls and diagram field actions;
- Kotlin unit tests, Compose instrumentation tests, emulator QA, lint, and GitHub Actions.

The port is still not a 1:1 release. Exact CSS-to-Compose visual/motion reproduction, a broader scientific invalid-case and generated-seed test matrix, broader golden-seed and Compose gesture coverage, tablet/foldable review, and the remainder of the 109-test TypeScript suite are still in progress. A release must not be described as complete until every item in `PORTING_PLAN.md` passes.

## Build

Open the repository in Android Studio, or run:

```powershell
.\gradlew.bat test lint assembleDebug assembleDebugAndroidTest
```

The application currently targets Android 15 (API 35) and supports Android 8.0+ (API 26).
