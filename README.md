<div align="center">

# Tie-Line

### Phase diagram puzzles

A procedurally generated labelling game for binary phase diagrams. Native Kotlin, no ads, no accounts, works offline.

[![Latest release](https://img.shields.io/github/v/release/CalvinHoang/Tie-Line-Android?include_prereleases&label=Release&logo=github)](https://github.com/CalvinHoang/Tie-Line-Android/releases/latest)
[![Downloads](https://img.shields.io/github/downloads/CalvinHoang/Tie-Line-Android/total?label=Downloads&logo=github)](https://github.com/CalvinHoang/Tie-Line-Android/releases)
![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-7F52FF?logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-4285F4?logo=jetpackcompose&logoColor=white)

## Download

[<img src="https://github.com/machiav3lli/oandbackupx/blob/034b226cea5c1b30eb4f6a6f313e4dadcbb0ece4/badge_github.png" alt="Get it on GitHub" height="80">](https://github.com/CalvinHoang/Tie-Line-Android/releases/latest)

*Requires Android 8.0 or higher.*

</div>

## Screenshots

<div align="center">
  <img src="docs/screenshots/1.png" width="30%" />
  <img src="docs/screenshots/2.png" width="30%" />
  <img src="docs/screenshots/3.png" width="30%" />
  <img src="docs/screenshots/4.png" width="30%" />
  <img src="docs/screenshots/5.png" width="30%" />
  <img src="docs/screenshots/6.png" width="30%" />
</div>

## How to play

You get a complete binary phase diagram with every region blank. Pick a phase, tap a field, and name what exists there. Get all the fields right within three submissions to solve the round. Answers are graded on meaning, not spelling or order.

## Features

- Every diagram is procedurally generated. No repeats, no hand-drawn set
- Easy, Normal and Hard, always available. Hard runs 15+ fields with four or more invariant reactions
- Every round is audited against the phase rule, field adjacency and reaction incidence before you see it. Invalid diagrams are never served
- The full condensed-phase concept range: eutectic, peritectic, monotectic, eutectoid, peritectoid, spinodals, consolute points, polymorphism, ordering, line compounds, solid solutions and miscibility gaps
- Tap to label, erase mode, and undo
- Three scored submissions with a running timer, then continue for practice or reveal the solution
- Built-in rules reference with original vector schematics for critical points, transformations and binary diagram families
- Per-difficulty statistics: solves, error-free rounds, best times, recent history and a daily streak
- One saved puzzle per difficulty. Put a Hard diagram down and come back to it
- Pinch zoom, drag pan and zoom controls for tight fields
- Light, dark and system themes, reduced motion, left-handed controls, high contrast, and TalkBack support
- No network permission, no analytics, no account. Everything stays on the device

## Building

```bash
./gradlew assembleDebug
```

Or open the project in Android Studio and run the `app` configuration.

## About

Native Kotlin and Jetpack Compose port of [Tie-Line](https://github.com/CalvinHoang/Tie-Line), the original web version. No WebView, no bundled web assets, no JavaScript runtime. `SOURCE_PARITY.md` tracks per-module parity with the pinned source commit. Bundled font licences are in `licenses/`.
