# Porting plan

Source baseline: `CalvinHoang/Tie-Line` `master` at `4e4e35333a447229e8bd73c66c39a572d17d39e0`.

## Native-only constraint

This is a completely native Android implementation. Production code must use Kotlin and Jetpack Compose with Android-native persistence, lifecycle, accessibility, and input handling. WebView, bundled web assets, JavaScript runtimes, and hybrid wrappers are not acceptable parity mechanisms.

## Parity contract

The Android app should preserve the web release's scientific and game contract:

- seeded difficulty families and feature budgets;
- generated topology and hidden semantic answer;
- geometry, phase-equilibria, and thermodynamic audits;
- deterministic face extraction and contained label placement;
- canonical visual phase ordering and order-independent validation;
- three scored submissions, continuation/reveal flow, timer, and statistics;
- one resumable puzzle per difficulty;
- rules content, theme, reduced motion, handedness, and accessibility.

Android-native adaptations are expected for lifecycle persistence, system back, touch gestures, typography, safe areas, and responsive phone/tablet layout.

## Delivery slices

1. **Golden Easy slice — complete**
   - Native Compose shell and Canvas.
   - Locked eutectic geometry.
   - Tap-to-label, erase, undo, clear, timer, and semantic submit.
   - Geometry and validation unit tests.
2. **Core parity**
   - Complete: schema, face extraction, label placement, editor reducer, and viewport transforms.
   - In progress: saved-state fixtures shared with the TypeScript implementation.
3. **Generator parity**
   - Port Easy families, then the shared Normal/Hard grammar.
   - Complete: topology, phase-equilibria, and local thermodynamic audit implementations are translated.
   - In progress: expand the source invalid-case assertion matrix and generated-seed sweep.
   - In progress: full-round cross-language fingerprints are generated for the initial six-seed Easy/Normal/Hard fixture set; final combined-suite verification is pending.
4. **Product shell**
   - Complete: home/resume flow, onboarding, rules catalog, settings, statistics, and reveal/continue/new/study flow.
   - Complete: DataStore persistence and lifecycle-safe timer.
5. **Release hardening**
   - TalkBack semantics, dynamic text, reduced motion, left-handed controls, phone/tablet layouts.
   - In progress: TalkBack semantics, dynamic text, reduced motion, left-handed controls, and phone/tablet layouts.
   - Complete: initial Compose instrumentation suite, API 35 emulator QA, and GitHub Actions.
   - Pending: instrumented multi-touch gesture tests, performance profiling, and signing.

## Decisions needed before release, not before porting

- Final Android application ID (currently `com.calvinhoang.tieline`).
- Play Store name/icon/signing ownership.
- Whether a given seed must produce pixel-identical geometry across web and Android, or only equivalent deterministic Android output. The port currently plans strict golden-seed parity where practical.
- Whether web statistics/saves ever need migration; the current assumption is a fresh, offline Android profile.
