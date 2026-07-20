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
2. **Core parity — complete**
   - Schema, face extraction, label placement, editor reducer, and viewport transforms.
   - Saved-state golden fixture shared with the TypeScript implementation.
3. **Generator parity — complete**
   - All Easy families and the shared Normal/Hard grammar, consolidated in `core/Generator.kt`, including the metatectic decomposition variant.
   - Topology, phase-equilibria, and local thermodynamic audit implementations translated, with the source invalid-case assertion matrix and generated-seed sweeps.
   - Full-round cross-language fingerprints for thirty Easy/Normal/Hard seeds (including the unsigned 32-bit boundary) pass in the combined suite.
   - Every source unit-test case has a translated Kotlin assertion; the Kotlin suite is a superset of the source's 109-test suite.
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
