package com.calvinhoang.tieline.core

/** Schematic Pb-Sn teaching diagram. Composition is mass percent Sn.
 * Eutectic tie line: https://www.metallurgy.nist.gov/phase/solder/pbsn.html
 * Between tabulated anchors the curves are illustrative. The low-temperature
 * tin allotrope is outside this exercise.
 */
fun leadTinRound(seed: UInt): GeneratedRound {
    val points = mapOf(
        "a-melt" to point(0.0, 327.5), "b-melt" to point(100.0, 231.9),
        "alpha-eut" to point(18.91, 182.2), "eutectic" to point(62.13, 182.2),
        "beta-eut" to point(96.59, 182.2),
        "alpha-low" to point(0.0, 0.0), "beta-low" to point(100.0, 0.0),
    )
    val curves = listOf(
        SolutionCurve("a-melt", "eutectic", point(31.0, 273.0), "liquidus-left"),
        SolutionCurve("b-melt", "eutectic", point(81.0, 210.0), "liquidus-right"),
        SolutionCurve("a-melt", "alpha-eut", point(10.0, 264.0), "solidus-left"),
        SolutionCurve("b-melt", "beta-eut", point(98.4, 208.0), "solidus-right"),
        SolutionCurve("alpha-low", "alpha-eut", point(0.5, 110.0), "solvus-left"),
        SolutionCurve("beta-low", "beta-eut", point(99.9, 110.0), "solvus-right"),
    )
    val invariant = HiddenInvariantSolution("alpha-eut", "beta-eut", listOf("eutectic"),
        182.2, listOf("L", "alpha", "beta"), "eutectic")
    val raw = HiddenSolution("reference-pb-sn-v1", points.map { HiddenPointSolution(it.key, it.value) },
        curves, listOf(invariant), emptyList())
    val fields = deriveExpectedFields(raw, { _, edges ->
        fun between(a: Int, b: Int) = "generated-curve:$a" in edges && "generated-curve:$b" in edges
        when {
            between(0, 1) -> FieldClassification("liquid", listOf("L"))
            between(0, 2) -> FieldClassification("liquid-alpha", listOf("L", "alpha"))
            between(1, 3) -> FieldClassification("liquid-beta", listOf("L", "beta"))
            between(2, 4) -> FieldClassification("alpha", listOf("alpha"))
            between(3, 5) -> FieldClassification("beta", listOf("beta"))
            between(4, 5) -> FieldClassification("alpha-beta", listOf("alpha", "beta"))
            else -> error("Unclassified Pb-Sn phase field")
        }
    }, 6)
    val (puzzle, solution) = preparePuzzle(seed, "pb-sn", "Lead-tin (wt% Sn)",
        raw.copy(expectedFields = fields), endMembers = EndMemberLabels("Pb", "Sn"))
    return GeneratedRound(seed, "pb-sn", "lead-tin", puzzle.copy(instructions = listOf(
        NumericInstruction("fields", "Label all six Pb-Sn phase fields"),
        NumericInstruction("clue", "Eutectic at 182.2 °C and 62.13 wt% Sn"),
        NumericInstruction("scale", "Schematic boundaries · Pb-rich α and Sn-rich β"),
    )), solution, listOf("eutectic"))
}
