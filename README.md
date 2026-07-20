# Tie-Line Android

Completely native Kotlin and Jetpack Compose port of [Tie-Line](https://github.com/CalvinHoang/Tie-Line), initially based on source commit `4e4e35333a447229e8bd73c66c39a572d17d39e0`. It does not use WebView, bundled web assets, or a JavaScript runtime.

## Current port status

This repository is an active full-parity port and is not yet feature-complete. The original TypeScript `master` branch is the behavioral, scientific, visual, and test specification.

The currently implemented native foundation includes:

- deterministic Easy/Normal/Hard generation verified bit-for-bit against the pinned TypeScript generator by thirty full-round golden-seed fingerprints in the combined suite;
- native phase-equilibria, topology, and local thermodynamic validators translated from the source implementation;
- a native Compose Canvas with source-aligned face-label placement, pinch zoom, drag pan, and viewport controls;
- tap-to-label, erase, undo, clear, three scored submissions, continue/reveal, and study-result flows;
- per-difficulty DataStore resume state, lifecycle-aware timing, scored history, streaks, and statistics;
- light/dark/system themes, reduced-motion and left-handed preferences, onboarding, and the full rules catalog;
- TalkBack-labelled controls and diagram field actions;
- per-phase diagram label colors matching the source palette in both themes;
- a complete translation of the source's unit-test suite (every TypeScript test case has a Kotlin assertion), plus Compose instrumentation tests, emulator QA, lint, and GitHub Actions.

The port is functionally complete against the pinned source commit; `SOURCE_PARITY.md` records the per-module status and the deliberate platform adaptations (touch-target erase, native motion, and the light theme's typography). Release hardening is not finished: instrumented multi-touch gesture tests, performance profiling, tablet/foldable review, and signing remain, and a release must not be described as complete until every item in `PORTING_PLAN.md` passes.

## Build

Open the repository in Android Studio, or run:

```powershell
.\gradlew.bat test lint assembleDebug assembleDebugAndroidTest
```

The application currently targets Android 15 (API 35) and supports Android 8.0+ (API 26).
