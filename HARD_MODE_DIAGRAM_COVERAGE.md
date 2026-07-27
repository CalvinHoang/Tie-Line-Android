# Hard-mode coverage of the 28 reference-note diagrams

`REFERENCE_NOTE_DIAGRAM_IDS` (`ui/Rules.kt`) lists the 28 constructions
reproduced from reference-note pages 6-12. They are the review catalogue the
player studies. Nothing in the code maps a generated round back to a catalogue
id, so "can hard mode actually produce this diagram?" was previously
unanswered — `GeneratorSourceSuiteParityTest` covers `COMPOSABLE_BINARY_FEATURES`,
a different 28-element list of generator features.

This audit answers it empirically. Each construction was given a structural
detector working on the extracted faces of a generated round (`extractFaces` on
`generatedGeometry`), never on curve or phase names, and every hard seed in
`0u..840u` was scanned — 30 shots at each featured feature, since
`generateRuleComposedRound` selects `COMPOSABLE_BINARY_FEATURES[seed % 28]`.

Detectors that keyed off names were discarded during the audit: several
`semanticRole` strings promise a construction the geometry does not contain
(see "Name-only constructions" below).

## Generator robustness

**No generation failures.** 841/841 hard seeds returned a round, as did the
normal and easy samples. The `error(...)` fallback in
`generateRuleComposedRound` never fired, and no gate in `annotateRound`,
`auditPhaseEquilibria` or `evaluatePhysicalDiagram` rejected a candidate that
the retry loop could not recover from.

## Coverage

14 of the 28 constructions are reachable in hard mode, 4 are partially
reachable, and 10 are not reachable at all.

| # | id | hard-mode verdict | hit rate |
|---|----|-------------------|----------|
| 1 | `simple-eutectic` | reachable as an embedded sub-system only | 799/841 |
| 2 | `subsolidus-polymorphism` | reachable | 30/841 |
| 3 | `supersolidus-polymorphism` | **not reachable** | 0/841 |
| 4 | `congruent-compound` | reachable | 796/841 |
| 5 | `incongruent-compound` | reachable | 372/841 |
| 6 | `upper-stability-limit` | reachable | 212/841 |
| 7 | `lower-stability-limit` | **not reachable** | 0/841 |
| 8 | `bounded-stability` | **not reachable** | 0/841 |
| 9 | `compound-subsolidus-polymorphism` | **not reachable** | 0/841 |
| 10 | `compound-supersolidus-polymorphism` | **not reachable** | 0/841 |
| 11 | `monotectic-disused` | **not reachable** | 0/841 |
| 12 | `complete-solid-solution` | **not reachable** | 0/841 |
| 13 | `maximum-melting` | partial — extremum only | 30/841 |
| 14 | `minimum-melting` | partial — extremum only | 30/841 |
| 15 | `solid-miscibility-gap` | reachable | 76/841 |
| 16 | `superlattice` | reachable | 52/841 |
| 17 | `partial-eutectic` | reachable | 81/841 |
| 18 | `partial-peritectic` | reachable | 30/841 |
| 19 | `partial-eutectoid` | **not reachable in hard** (easy only) | 0/841 |
| 20 | `partial-peritectoid` | **not reachable in any difficulty** | 0/841 |
| 21 | `partial-congruent-compound` | reachable | 333/841 |
| 22 | `partial-incongruent-compound` | reachable | 146/841 |
| 23 | `partial-peritectoid-compound` | partial — reaction yes, layout no | 96/841 |
| 24 | `secondary-solution` | partial — renamed `superlattice` | 30/841 |
| 25 | `liquid-immiscibility-monotectic` | reachable | 30/841 |
| 26 | `liquid-immiscibility-syntectic` | reachable | 120/841 |
| 27 | `metastable-immiscibility` | **not reachable as described** | 0/841 |
| 28 | `liquid-spinodal` | reachable | 30/841 |

### Notes on the partial verdicts

- **1 `simple-eutectic`** — the construction appears as a sub-system of a larger
  diagram in 799 seeds, but the whole-diagram family (L plus exactly two solids
  over one invariant) is 0/841 in hard and 0 in normal. Hard mode always expands
  the kernel to 3-5 intermediates. It is a whole diagram only in easy.
- **13/14 `maximum-melting` / `minimum-melting`** — the interior liquidus-solidus
  tangency survives kernel expansion in all 30 featured seeds, so the *cue*
  ("liquidus and solidus meet at an internal extremum") holds. The *rule* does
  not: the solution spans only the seam sub-range, one lens end is an interior
  seam composition rather than an end member, and the phase participates in a
  eutectic. It is an extremum on a partial terminal solution, not on a
  continuous one.
- **23 `partial-peritectoid-compound`** — the reaction and a finite-width product
  field are generated, but both bounding solvi share both endpoints, so the
  intermediate field is pinched to zero width exactly on the peritectoid
  horizontal, which is where the notes show it being created with width. The
  notes' full layout (one liquid eutectic feeding a central peritectoid, with a
  lower eutectoid joining each terminal solution to the intermediate field) is
  never generated.
- **24 `secondary-solution`** — see below; geometry identical to `superlattice`.

### Why the unreachable ones are unreachable

- **3 `supersolidus-polymorphism`** — `featureKernel` routes it to
  `generateCoupledEutecticPeritectic`, which builds three chemically distinct
  phases with no `phaseFamilyId` and no `temperatureRole`. No polymorph pair
  exists in it at all. The only polymorph-pair kernel,
  `generateSubsolidusPolymorph`, places its transition at 300-400 °C beneath a
  lens whose solidus is ~750-850 °C, so it is structurally always subsolidus.
- **7 `lower-stability-limit`** — every compound vertical the generator emits
  either reaches the bottom edge (`finishComposedKernel` anchors a role at
  `T = 0`) or is a eutectoid parent line closing into a sub-eutectic dome apex
  rather than rising to a melting field. The lower half of the construction
  exists in 268/841 seeds; the upper half never does.
- **8 `bounded-stability`** — a phase capped above by an invariant occurs in
  700/841 seeds and a phase floored above the axis in 369/841, but never the
  same phase: every capped phase runs down to `T = 0`.
- **9/10 compound polymorphism** — `preparePuzzle` supports two phases on one
  `NotationSite`, but no generator ever assigns two phases to one
  `compositionSiteId` / `compositionGroupId`.
- **11 `monotectic-disused`** — `generateSimpleRound(degenerate = true)` pushes
  the eutectic to x in [3,8] or [92,97], never onto the end member, and always
  keeps both liquidus branches, so the single rising melting boundary the
  construction needs never exists.
- **12 `complete-solid-solution`** — `generateCompleteSolutionRound` builds it,
  but `generateRuleComposedRound` always calls `expandReactionKernel` with
  `targetIntermediates >= 1` while these kernels have 0 intermediate
  compositions. So `appendedCount >= 1`, `seamX < 100`, and the solution is
  compressed and converted to a partial terminal solid with a eutectic grafted
  on. `expandReactionKernel` already handles `appendedCount == 0`
  (`seamX = 100.0`); nothing ever asks it to.
- **19 `partial-eutectoid`** — reachable in easy via
  `generateCompleteSolidDecompositionRound`. In hard, every eutectoid comes from
  `generateSolidDecompositionSystem` (zero-width products) or a composed solid
  module whose products are the segment boundary phases.
- **20 `partial-peritectoid`** — the notes' construction (alpha + beta -> beta',
  both reactants terminal solutions, product hugging the B edge) has no
  generator counterpart in any difficulty.
- **27 `metastable-immiscibility`** — see below.

## Name-only constructions

Three catalogue ids are satisfied by a `semanticRole` string rather than by
geometry. `detectBinaryFeatures` counts them, so they look covered.

- **`supersolidus-polymorphism`** — credited from the curve named
  `supersolidus-polymorph-solidus` (`Generator.kt:534`), which is an ordinary
  gamma solidus. 30/841 hard seeds report the feature; 0 contain a polymorph
  pair.
- **`secondary-solution`** — `generateSuperlatticeSolution` differs between its
  two variants only in a curve-role prefix, the family and the title. Point
  roles, coordinates, curve endpoints, control points, field assemblages,
  textures and phase kinds are identical across 60/60 compared seeds, and the
  enclosed phase remains `PhaseDefinition("delta", "α′", "Ordered superlattice",
  …, phaseFamilyId = "ordered-solution")`.
- **`metastable-immiscibility`** — `generateImmiscibleHard(…, metastable = true)`
  changes only two `semanticRole` strings; even the `puzzleId` is unchanged. The
  "metastable" pair is an inner spinodal nested inside a *stable* two-liquid
  field, which is construction 28, not 27. Nothing is hidden or pre-empted:
  a genuinely hidden gap is 0/841.

## Defects found during the audit

### Renamed boundaries silently lose their kind

`boundaryKindForRole` (`PhaseRules.kt:48`) matches exact strings, and
`BOUNDARY_ROLES` registers only `superlattice-left`/`-right` as
`ordering-boundary` and `spinodal-left`/`-right` as `stability-guide`. The
renamed variants (`secondary-solution-*`, `spinodal-*-metastable`) therefore
fall through to `phase-boundary`. Comparing the rules at `PhaseRules.kt:33-34`:

    stability-guide -> BoundaryRule(equilibriumBoundary = false, permitsSameFamilyTransition = true)
    phase-boundary  -> BoundaryRule(equilibriumBoundary = true,  permitsSameFamilyTransition = false)

so a metastable spinodal is classified as an equilibrium boundary that forbids a
same-family transition — inverted on both axes. Consequences:

- `auditSpinodal` (`PhaseEquilibriaAudit.kt:396-400`) finds no `stability-guide`
  curves and silently skips its checks for every metastable-featured round.
- `ordering-boundary` handling at `PhaseIdentityAdapter.kt:115` and
  `PhaseEquilibriaAudit.kt:611` is skipped for every `secondary-solution` round.

### Invariant composition roles are inverted on mirrored rounds

`preparePuzzle` assigns composition roles by `expectedAssemblage` order
(`Generator.kt:146`):

    val roleMap = mapOf(outer[0] to roles[0], interior to invariant.interiorRoleIds[0], outer[1] to roles.last())

`finishComposedKernel` mirrors compositions to `100 - x` and swaps each
invariant's `startRoleId`/`endRoleId` when `((seed shr 4) and 1u) == 1u`, but
leaves `expectedAssemblage` order untouched, and it does this *before* calling
`preparePuzzle`. The two outer phases therefore receive each other's composition
roles. A geometric cross-check (declared role composition against the phase's
own field extent) flags 339/841 hard rounds; every flagged seed has bit 4 set and
no unflagged seed does. Example, seed 20: at the 410 °C eutectic, `gamma` is
mapped to `delta-eutectic-left-0` at x = 50.0 while its own field spans
75.0-100.0.

`reactantPhaseIds` / `productPhaseIds` membership is unaffected — those are the
`interior` and `outer` sets. What is wrong is the per-phase composition-role
attribution and the composition markers derived from it.

It passes the audit because `PhaseEquilibriaAudit.kt:161-163` only checks that
the map is a bijection onto the three ordered roles, never that a phase's
assigned role matches where its field is. The eutectoid ordering check at
`PhaseEquilibriaAudit.kt:166-178` does read the map, but compares an unordered
set of sets, so it is insensitive to the swap.

## Reproducing

`./gradlew testDebugUnitTest` cannot run in a bare checkout without the Android
SDK and a populated dependency cache. `core/` has no Android or Compose imports,
so the generator can be exercised directly on a JVM by compiling
`app/src/main/java/com/calvinhoang/tieline/core/` with any Kotlin 2.0.x compiler
and calling `generateRound(seed, "hard")`; that is how the numbers above were
produced.
