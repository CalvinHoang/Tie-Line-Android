# Physical diagram evaluation

The render is not the source of truth. Physics is evaluated on the semantic
T-X graph before it is converted to pixels. Raster checks remain useful for
clipping, contrast and label overlap, but they cannot prove equilibrium.

## Acceptance levels

`evaluatePhysicalDiagram` reports five independent layers:

1. `geometry-topology`
   - every equilibrium boundary has real endpoints;
   - an endpoint inside the diagram cannot dangle with graph degree one;
   - an invariant interior point has two horizontal half-edges plus at least
     one adjoining phase boundary;
   - boundaries cannot cross away from a declared node;
   - every internal segment has two adjacent fields and every frame segment
     has one;
   - extracted faces map one-to-one to declared fields and have finite area.
2. `phase-rule`
   - at fixed pressure a condensed binary system has `F = C - P + 1 = 3 - P`;
   - a one-phase field has `F=2`;
   - a two-phase equilibrium has `F=1`; varying bulk composition within its
     displayed area changes phase fractions, not the equilibrium intensive
     state;
   - a three-phase invariant has `F=0`, exactly three distinct phases and one
     isothermal horizontal;
   - four stable phases are rejected.
3. `phase-model-reaction`
   - crossing an equilibrium curve may not replace every phase at once;
   - invariant participants, reaction direction and phase kinds must match the
     reaction archetype;
   - line compounds remain vertical at one owned composition;
   - solution phases occupy finite domains appropriate to terminal,
     intermediate or complete-range roles;
   - critical and spinodal constructions obey their declared semantics.
4. `local-gibbs-realizability`
   - a synthetic local Gibbs model is constructed around every invariant;
   - the three phases share one supporting tangent at the invariant;
   - the declared reactant assemblage is stable above and the product
     assemblage below on cooling.
5. `global-gibbs-lower-envelope`
   - optional until a single set of Gibbs models is supplied for every phase;
   - multiple interior probes in every extracted field must equal the stable
     assemblage returned by the global lower convex envelope;
   - every invariant span must be supported by the same three phases;
   - a supplied global model is a hard gate: a mismatch rejects rendering.

`acceptedForRendering` means layers 1-4 pass and, when supplied, layer 5 also
passes. `globallyThermodynamic == null` deliberately means “not evaluated,”
not “passed.” The existing local certificates prove that each reaction
archetype is realizable; they do not yet prove that one global Gibbs model
generates the entire complex diagram.

## Generator gate

All generated rounds now pass through `evaluatePhysicalDiagram` before a
renderable round is returned. Physics uses hard gates rather than a weighted
score: a beautiful diagram with one impossible junction or unstable field is
still rejected.

```kotlin
val evaluation = evaluatePhysicalDiagram(puzzle, solution)
require(evaluation.acceptedForRendering)
```

For an externally assessed or CALPHAD-derived phase set:

```kotlin
val evaluation = evaluatePhysicalDiagram(
    puzzle,
    solution,
    globalPhaseModels = phaseModels,
    globalOptions = certificateOptions,
)
require(evaluation.globallyThermodynamic == true)
```

## Energy-first skeleton generation

The stricter future generator should reverse the present workflow:

1. Sample or parameterise `G_phase(x,T)` for every stable and metastable phase.
2. At each temperature, minimize total Gibbs energy subject to mass balance.
   In the current binary implementation this is the lower convex hull of all
   sampled phase Gibbs curves.
3. Record hull contact compositions:
   - one contact at the bulk composition is a one-phase state;
   - two contacts define a common-tangent two-phase tie line;
   - three collinear contacts define an invariant candidate.
4. Track contact branches over temperature. Their `(x,T)` traces are the
   liquidus, solidus, solvus and miscibility boundaries.
5. Detect topology events:
   - branch birth/death or merger;
   - a three-contact temperature (`F=0`);
   - a binodal branch merger with equal first and second derivative conditions
     at a critical point;
   - loss of local curvature for a spinodal guide.
6. Build the semantic graph directly from those samples. Curve fitting may
   smooth the display, but fitted curves must retain the certified endpoints,
   avoid new intersections and stay within a numerical tube around the
   equilibrium samples.
7. Run the same five-layer evaluator after fitting and again after any layout
   transformation.

This makes topology a consequence of the energy model instead of asking an
energy model to justify a hand-authored topology afterward.

## Numerical tolerances

Use separate tolerances for separate meanings:

- logical node equality: composition and temperature tolerance;
- energy support: Gibbs-energy tolerance scaled to the model units;
- common-tangent contact: chemical-potential/slope tolerance;
- curve fitting: maximum normal distance from equilibrium samples;
- raster QA: pixels only, never reused as a thermodynamic tolerance.

All results should record grid spacing and tolerance values. A grid certificate
is evidence at its stated resolution, not an analytic proof. Ambiguous cases
should be refined adaptively around phase changes and rejected if they do not
converge.

## References

- IUPAC Gold Book, “phase rule”:
  https://doi.org/10.1351/goldbook.P04533
- NIST Recommended Practice Guide, condensed phase rule and CALPHAD:
  https://www.metallurgy.nist.gov/reports/recommendedpractice/SP960_15.pdf
- NIST, “Thermodynamic Modeling of Multicomponent Phase Equilibria”:
  https://www.msed.nist.gov/phase/papers/jom/thermo_model.html
