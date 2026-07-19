# Source parity ledger

Authoritative source: `CalvinHoang/Tie-Line` `master` at `4e4e35333a447229e8bd73c66c39a572d17d39e0`.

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
| `src/domain/phase-equilibria-validator.ts` | `core/PhaseEquilibriaAudit.kt` | translated, including incidence, notation, phase-family, intermediate-mode, ordering, and spinodal rules; broader invalid-case matrix remains |
| `src/domain/generator.ts` | `core/Generator.kt`, temporarily split `core/AdvancedGenerators.kt` | in progress |
| `src/domain/fixtures.ts` | native golden fixture and cross-language fixed-seed fingerprints | in progress |
| `src/domain/concepts.ts` | `ui/Rules.kt` | translated |
| `src/editor/state.ts` | `core/EditorState.kt` | translated |
| `src/game/validator.ts` | `core/Validator.kt` | translated |
| `src/game/persistence.ts` | `game/Persistence.kt` backed by DataStore | translated |
| `src/canvas/DiagramCanvas.tsx` | `ui/Diagram.kt` native Compose Canvas | viewport and labelling translated; editor gestures remain |
| `src/ui/Controls.tsx` | native Compose controls in `ui/TieLineApp.kt` | labelling controls translated |
| `src/ui/InstructionStrip.tsx` | native Compose instruction strip | pending |
| `src/ui/ConceptDiagram.tsx` | native Canvas concept diagrams in `ui/Rules.kt` | translated schematics; visual audit remains |
| `src/app/App.tsx` | `game/GameViewModel.kt` and native Compose screens | product flow translated; visual audit remains |
| `src/app/styles.css` | `ui/Theme.kt` and Compose component styling | source color tokens translated; exact styling/motion remains |

Completion requires a native counterpart for every production module above and a translated assertion for every source test case. A compiling sample or partial family set is not parity.

The cross-language fixture tool at `tools/export-source-golden-seeds.mjs` loads the pinned TypeScript generator directly and produces the SHA-256 fingerprints asserted by `CrossLanguageGoldenSeedTest.kt`. Each fingerprint covers phase metadata, intermediate composition sites, diagram notation, points, curves and controls, semantic boundary metadata, invariant reaction ownership, and expected fields. Current fixtures cover six Easy, Normal, and Hard seeds, including the full unsigned 32-bit boundary.
