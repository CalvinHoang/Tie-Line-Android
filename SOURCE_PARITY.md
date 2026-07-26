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

This repository is a native Android translation of that source tree. Android substitutions use Jetpack Compose, Android Canvas/pointer input, lifecycle APIs, DataStore, and Android accessibility semantics. Deliberate post-source corrections are listed below rather than being presented as byte-identical parity.

## Deliberate post-source corrections

The pinned source aliases the right-hand complete solid solution to a fixed
intermediate phase when a composed diagram is extended. That phase then owns a
finite terminal field while also carrying a fixed-composition site, and its
seam is drawn as a temperature-invariant vertical boundary. For complete,
maximum-melting and minimum-melting kernels, Android preserves it as a terminal
solid solution, removes the false composition-site metadata, and continues the
field through a bowed solidus above the first appended eutectic and a
temperature-dependent solvus below it. The exact hard seed `2214621214` and a
192-round normal/hard sweep are covered by `ComposedSeamPhysicsTest`.

This correction changes two of the thirty cross-language golden cases (normal
seed 77 and hard seed 21). Their corrected Android hashes are pinned separately
in `CrossLanguageGoldenSeedTest`; the other twenty-eight cases still require
the original TypeScript hashes byte-for-byte.

Because a complete in-progress construction serializes generated geometry,
construction schema version 3 rejects version-2 boards and regenerates the same
saved seed with the corrected seam. Profile, settings and completed-round
history use separate records and are unaffected; compatible version-3 progress
continues to resume normally.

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
| `src/domain/generator.ts` | `core/Generator.kt` | translated; all kernel families, the Normal/Hard grammar, and the metatectic decomposition variant are in one module mirroring the source, with the documented terminal-solution seam correction for complete-solution melting families |
| `src/domain/fixtures.ts` | test golden fixture (`GoldenFixture.kt`) and cross-language fixed-seed fingerprints | translated; thirty Easy/Normal/Hard seed fingerprints (including the unsigned 32-bit boundary) verified against the pinned TypeScript generator in the combined suite |
| `src/domain/concepts.ts` | `ui/Rules.kt` | source concepts retained and expanded from the notes; the visual catalogue presents all 28 page 6–12 diagrams as one numbered, uninterrupted sequence in source order, then continues with the additional reaction and definition cards |
| `src/editor/state.ts` | `core/EditorState.kt` | translated |
| `src/game/validator.ts` | `core/Validator.kt` | translated |
| `src/game/persistence.ts` | `game/Persistence.kt` backed by DataStore | translated; generated construction state is versioned independently so geometry corrections can invalidate only incompatible in-progress boards while preserving the saved seed and all profile/history records |
| `src/canvas/DiagramCanvas.tsx` | `ui/Diagram.kt` native Compose Canvas | translated for the full reachable game surface (label, erase, pan, pinch zoom), including the board plate, per-phase field tints, solid-solution textures, the spinodal unstable overlay, composition-phase link ticks and their selectable phase glyphs, and the dashed `.is-stability-guide` stroke for curves that bound no field. The source's point/curve/select editor gestures are unreachable in the shipped game: generated puzzles fix `permittedTools` to label/erase, and the erase/select handlers act only on player-created geometry that labelling puzzles never contain. Touch adaptations: erase clears the tapped field's labels instead of one label glyph per click, and the placement grid and curve handles have no native counterpart because no reachable tool shows them. Rendering repairs: board text retains source-proportional sizing above native legibility floors (8sp field labels, 11sp axis furniture), and a phase carrying `fixedCompositionBPercent` is given a display-only composition tick when the source omitted its `intermediateCompositions` entry; neither repair mutates puzzle/solution data or validation fingerprints. Known delta: the native board maps the viewbox non-uniformly where the source uses `preserveAspectRatio="xMidYMid meet"`, so a tall screen stretches the plot vertically instead of letterboxing it. |
| `src/ui/Controls.tsx` | native Compose controls in `ui/TieLineApp.kt` | translated; the game's full reachable control set (labelling palette, erase, undo, clear, submit, viewport) is implemented. Documented deltas: the phase palette is a dropdown carrying the phase name and position rather than the source's symbol grid, and the undo control is a text button rather than a glyph — both deliberate touch affordances. |
| `src/ui/InstructionStrip.tsx` | `ui/InstructionStrip.kt` | translated; like the source at the pinned commit, the component is not mounted in the game shell |
| `src/ui/ConceptDiagram.tsx` | native Canvas concept diagrams in `ui/Rules.kt` | translated and expanded; the source schematics retain their own path data, phase labels and A/B axis labels, while additional stability-limit, compound-polymorph, continuous-solution and partial-miscibility variants follow `references/MATS2008 Notes.pdf` pages 6–12. All observe one drawing convention: accent marks the taught feature, dashed is reserved for metastable boundaries, hatching marks solid-solution regions, an open circle marks a reaction point and a filled one a critical or consolute point. Catalogue integrity, exact note order and reaction content are asserted in the translated suite. |
| `src/app/App.tsx` | `game/GameViewModel.kt` and native Compose screens | product flow translated, including the deferred construction persistence added in `5d0dcaf`. Documented delta: the statistics panel adds a daily-streak block with no counterpart in the source. |
| `src/app/styles.css` | `ui/Theme.kt` and Compose component styling | dark/light scheme tokens, the full per-phase label palette (including light-theme family overrides and muted "+" separators), the board stroke tokens, and the typography are translated. Courier Prime, STIX Two Text and Geist are vendored under `app/src/main/res/font` with their SIL Open Font Licences in `licenses/`; the source's STIX Two Math is substituted by STIX Two Text, which shares the design but omits the mathematical alphabets the game never uses. The text stroke halo is reproduced with a Compose `Stroke` draw style. Documented delta: CSS keyframe motion uses native Compose equivalents instead of exact reproduction. |

Completion requires a native counterpart for every production module above and a translated assertion for every source test case. A compiling sample or partial family set is not parity.

The cross-language fixture tool at `tools/export-source-golden-seeds.mjs` loads the pinned TypeScript generator directly and produces the SHA-256 fingerprints asserted by `CrossLanguageGoldenSeedTest.kt`. Each fingerprint covers phase metadata, intermediate composition sites, diagram notation, points, curves and controls, semantic boundary metadata, invariant reaction ownership, and expected fields. Current fixtures cover ten seeds per difficulty (thirty total), including the full unsigned 32-bit boundary. Twenty-eight remain source-identical; the two documented seam-correction cases use separately named Android correction hashes.

Every test case in the source's unit suite has a translated Kotlin assertion; the Kotlin unit suite is a superset of the source suite. The source's Playwright launch spec corresponds to the Compose instrumentation test.
