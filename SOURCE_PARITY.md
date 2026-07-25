# Source parity ledger

Authoritative source: `CalvinHoang/Tie-Line` `master` at `bb428d4`.

Previously pinned at `4e4e353`. The six commits between those points touched
`src/app/App.tsx`, `src/app/styles.css`, `src/canvas/DiagramCanvas.tsx` and the
Playwright configuration only — no domain module changed — and all three
behavioral changes are translated:

| Upstream commit | Change | Native counterpart |
|---|---|---|
| `b89ae6a` | Remove the paper-grain filter and cache label placement | Grain dropped from `ui/Diagram.kt`; placement cached per field and phase count, validated on polygon identity |
| `5d0dcaf` | Decouple viewport from React state during gestures; defer construction persistence | `game/GameViewModel.kt` debounces persistence 500ms with immediate flushes at navigation and lifecycle boundaries |
| `1401298` | Zoom to 600% for every diagram; drop the line-dash animation | `core/Viewport.kt` returns 6.0 unconditionally; the native canvas never had the dash animation |

This repository is a native Android translation of that source tree. Domain behavior is translated, not redesigned. Android substitutions are limited to React/DOM/CSS/localStorage platform seams: Jetpack Compose, Android Canvas/pointer input, lifecycle APIs, DataStore, and Android accessibility semantics.

| Web source module | Native counterpart | Status |
|---|---|---|
| `src/domain/schema.ts` | `core/Schema.kt` | translated |
| `src/domain/coordinates.ts` | `core/Coordinates.kt` | translated |
| `src/domain/geometry.ts` | `core/Geometry.kt` | translated |
| `src/canvas/face-extraction.ts` | `core/FaceExtraction.kt` | translated |
| `src/canvas/label-placement.ts` | `core/LabelPlacement.kt` | translated |
| `src/domain/phase-rules.ts` | `core/PhaseRules.kt` | translated |
| `src/domain/diagram-notation.ts` | `core/DiagramNotation.kt` | translated |
| `src/domain/phase-identity.ts` | `core/PhaseIdentity.kt` | translated |
| `src/domain/phase-identity-adapter.ts` | `core/PhaseIdentityAdapter.kt` | translated |
| `src/domain/topology-assembler.ts` | `core/TopologyAssembler.kt` | translated |
| `src/domain/thermodynamic-certificate.ts` | `core/ThermodynamicCertificate.kt` | translated |
| `src/domain/round-thermodynamic-audit.ts` | `core/RoundThermodynamicAudit.kt` | translated; valid and deliberately inverted/invalid reactions tested |
| `src/domain/phase-equilibria-validator.ts` | `core/PhaseEquilibriaAudit.kt` | translated, including incidence, notation, phase-family, intermediate-mode, ordering, and spinodal rules; the source invalid-case matrix (degenerate compositions, adjacency, variant domains, reaction ownership, line ownership, liquid notation, catatectic incidence) is asserted in the translated suite |
| `src/domain/generator.ts` | `core/Generator.kt` | translated; all kernel families, the Normal/Hard grammar, and the metatectic decomposition variant are in one module mirroring the source |
| `src/domain/fixtures.ts` | test golden fixture (`GoldenFixture.kt`) and cross-language fixed-seed fingerprints | translated; thirty Easy/Normal/Hard seed fingerprints (including the unsigned 32-bit boundary) verified against the pinned TypeScript generator in the combined suite |
| `src/domain/concepts.ts` | `ui/Rules.kt` | translated |
| `src/editor/state.ts` | `core/EditorState.kt` | translated |
| `src/game/validator.ts` | `core/Validator.kt` | translated |
| `src/game/persistence.ts` | `game/Persistence.kt` backed by DataStore | translated |
| `src/canvas/DiagramCanvas.tsx` | `ui/Diagram.kt` native Compose Canvas | translated for the full reachable game surface (label, erase, pan, pinch zoom), including the board plate, per-phase field tints, solid-solution textures, the spinodal unstable overlay, composition-phase link ticks and their selectable phase glyphs, and the dashed `.is-stability-guide` stroke for curves that bound no field. The source's point/curve/select editor gestures are unreachable in the shipped game: generated puzzles fix `permittedTools` to label/erase, and the erase/select handlers act only on player-created geometry that labelling puzzles never contain. Touch adaptations: erase clears the tapped field's labels instead of one label glyph per click, and the placement grid and curve handles have no native counterpart because no reachable tool shows them. Known delta: the native board maps the viewbox non-uniformly where the source uses `preserveAspectRatio="xMidYMid meet"`, so a tall screen stretches the plot vertically instead of letterboxing it. |
| `src/ui/Controls.tsx` | native Compose controls in `ui/TieLineApp.kt` | translated; the game's full reachable control set (labelling palette, erase, undo, clear, submit, viewport) is implemented. Documented deltas: the phase palette is a dropdown carrying the phase name and position rather than the source's symbol grid, and the undo control is a text button rather than a glyph — both deliberate touch affordances. |
| `src/ui/InstructionStrip.tsx` | `ui/InstructionStrip.kt` | translated; like the source at the pinned commit, the component is not mounted in the game shell |
| `src/ui/ConceptDiagram.tsx` | native Canvas concept diagrams in `ui/Rules.kt` | translated; all twenty-four schematics carry the source's own path data, phase labels and A/B axis labels, and observe its drawing convention: accent marks the taught feature, dashed is reserved for metastable boundaries, hatching marks solid-solution regions, an open circle marks a reaction point and a filled one a critical or consolute point. Reaction content is additionally asserted against the shared reaction registry in the translated suite. Earlier revisions of this port collapsed the twenty-four kinds into ten shared drawings with no labels, which put the wrong geometry on several cards — see `references/MATS2008 Notes.pdf` pages 1–7 for the figures each schematic follows |
| `src/app/App.tsx` | `game/GameViewModel.kt` and native Compose screens | product flow translated, including the deferred construction persistence added in `5d0dcaf`. Documented delta: the statistics panel adds a daily-streak block with no counterpart in the source. |
| `src/app/styles.css` | `ui/Theme.kt` and Compose component styling | dark/light scheme tokens, the full per-phase label palette (including light-theme family overrides and muted "+" separators), the board stroke tokens, and the typography are translated. Courier Prime, STIX Two Text and Geist are vendored under `app/src/main/res/font` with their SIL Open Font Licences in `licenses/`; the source's STIX Two Math is substituted by STIX Two Text, which shares the design but omits the mathematical alphabets the game never uses. The text stroke halo is reproduced with a Compose `Stroke` draw style. Documented delta: CSS keyframe motion uses native Compose equivalents instead of exact reproduction. |

Completion requires a native counterpart for every production module above and a translated assertion for every source test case. A compiling sample or partial family set is not parity.

The cross-language fixture tool at `tools/export-source-golden-seeds.mjs` loads the pinned TypeScript generator directly and produces the SHA-256 fingerprints asserted by `CrossLanguageGoldenSeedTest.kt`. Each fingerprint covers phase metadata, intermediate composition sites, diagram notation, points, curves and controls, semantic boundary metadata, invariant reaction ownership, and expected fields. Current fixtures cover ten seeds per difficulty (thirty total), including the full unsigned 32-bit boundary.

Every test case in the source's unit suite has a translated Kotlin assertion; the Kotlin unit suite is a superset of the source suite. The source's Playwright launch spec corresponds to the Compose instrumentation test.
