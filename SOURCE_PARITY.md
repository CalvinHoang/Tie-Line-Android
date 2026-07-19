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
| `src/domain/round-thermodynamic-audit.ts` | `core/RoundThermodynamicAudit.kt` | parity review required |
| `src/domain/phase-equilibria-validator.ts` | `core/PhaseEquilibriaAudit.kt` | parity review required |
| `src/domain/generator.ts` | `core/Generator.kt`, temporarily split `core/AdvancedGenerators.kt` | in progress |
| `src/domain/fixtures.ts` | native golden fixture | in progress |
| `src/domain/concepts.ts` | native concepts catalog | pending |
| `src/editor/state.ts` | `core/EditorState.kt` | translated |
| `src/game/validator.ts` | `core/Validator.kt` | translated |
| `src/game/persistence.ts` | `game/Persistence.kt` backed by DataStore | pending |
| `src/canvas/DiagramCanvas.tsx` | native Compose diagram canvas | in progress |
| `src/ui/Controls.tsx` | native Compose controls | pending |
| `src/ui/InstructionStrip.tsx` | native Compose instruction strip | pending |
| `src/ui/ConceptDiagram.tsx` | native Compose concept diagrams | pending |
| `src/app/App.tsx` | native Compose app state/screens | in progress |
| `src/app/styles.css` | Compose theme, tokens, shapes, typography, and responsive layout | pending |

Completion requires a native counterpart for every production module above and a translated assertion for every source test case. A compiling sample or partial family set is not parity.
