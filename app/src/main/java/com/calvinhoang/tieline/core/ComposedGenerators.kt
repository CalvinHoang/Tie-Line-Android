package com.calvinhoang.tieline.core

fun generateCatatecticSystem(seed: UInt, difficulty: Difficulty = "normal"): GeneratedRound {
    val random = SeededRandom(seed xor 0xca7a7ec7u)
    val gammaX = 28; val deltaX = 48; val liquidProductX = 58
    val e3x = integer(random, 70, 82); val e1x = integer(random, 10, 18); val e2x = integer(random, 34, 41)
    val e1t = integer(random, 300, 350, 10); val e3t = e1t + integer(random, 60, 100, 10); val catT = e3t + integer(random, 150, 200, 10); val e2t = catT + integer(random, 120, 170, 10)
    val aMelt = integer(random, e2t + 160, 1040, 10); val gammaPeak = integer(random, e2t + 180, 1060, 10); val deltaPeak = integer(random, e2t + 200, 1080, 10); val bMelt = integer(random, e2t + 130, 1020, 10)
    var solution = HiddenSolution(
        "$difficulty-composable-catatectic-v1-$seed",
        listOf(
            HiddenPointSolution("a-melt", point(0.0, aMelt.toDouble())), HiddenPointSolution("gamma-peak", point(gammaX.toDouble(), gammaPeak.toDouble())), HiddenPointSolution("delta-peak", point(deltaX.toDouble(), deltaPeak.toDouble())), HiddenPointSolution("b-melt", point(100.0, bMelt.toDouble())),
            HiddenPointSolution("left-e1", point(0.0, e1t.toDouble())), HiddenPointSolution("e1", point(e1x.toDouble(), e1t.toDouble())), HiddenPointSolution("gamma-e1", point(gammaX.toDouble(), e1t.toDouble())),
            HiddenPointSolution("gamma-e2", point(gammaX.toDouble(), e2t.toDouble())), HiddenPointSolution("e2", point(e2x.toDouble(), e2t.toDouble())), HiddenPointSolution("delta-e2", point(deltaX.toDouble(), e2t.toDouble())),
            HiddenPointSolution("gamma-cat", point(gammaX.toDouble(), catT.toDouble())), HiddenPointSolution("delta-cat", point(deltaX.toDouble(), catT.toDouble())), HiddenPointSolution("liquid-cat", point(liquidProductX.toDouble(), catT.toDouble())),
            HiddenPointSolution("gamma-e3", point(gammaX.toDouble(), e3t.toDouble())), HiddenPointSolution("e3", point(e3x.toDouble(), e3t.toDouble())), HiddenPointSolution("right-e3", point(100.0, e3t.toDouble())), HiddenPointSolution("gamma-low", point(gammaX.toDouble(), 0.0)),
        ),
        listOf(
            SolutionCurve("a-melt", "e1", bowedControl(point(e1x.toDouble(), e1t.toDouble()), point(0.0, aMelt.toDouble())), "liquidus-alpha"),
            SolutionCurve("e1", "gamma-peak", bowedControl(point(e1x.toDouble(), e1t.toDouble()), point(gammaX.toDouble(), gammaPeak.toDouble())), "liquidus-gamma-left"),
            SolutionCurve("gamma-peak", "e2", bowedControl(point(e2x.toDouble(), e2t.toDouble()), point(gammaX.toDouble(), gammaPeak.toDouble())), "liquidus-gamma-right"),
            SolutionCurve("e2", "delta-peak", bowedControl(point(e2x.toDouble(), e2t.toDouble()), point(deltaX.toDouble(), deltaPeak.toDouble())), "liquidus-delta-left"),
            SolutionCurve("delta-peak", "liquid-cat", bowedControl(point(liquidProductX.toDouble(), catT.toDouble()), point(deltaX.toDouble(), deltaPeak.toDouble())), "liquidus-delta-right"),
            SolutionCurve("liquid-cat", "e3", bowedControl(point(e3x.toDouble(), e3t.toDouble()), point(liquidProductX.toDouble(), catT.toDouble()), .72), "catatectic-liquid-product"),
            SolutionCurve("e3", "b-melt", bowedControl(point(e3x.toDouble(), e3t.toDouble()), point(100.0, bMelt.toDouble())), "liquidus-beta"),
            SolutionCurve("gamma-low", "gamma-e1", point(gammaX.toDouble(), e1t / 2.0), "gamma-line-0", "line-compound", "gamma"),
            SolutionCurve("gamma-e1", "gamma-e3", point(gammaX.toDouble(), (e1t + e3t) / 2.0), "gamma-line-1", "line-compound", "gamma"),
            SolutionCurve("gamma-e3", "gamma-cat", point(gammaX.toDouble(), (e3t + catT) / 2.0), "gamma-line-2", "line-compound", "gamma"),
            SolutionCurve("gamma-cat", "gamma-e2", point(gammaX.toDouble(), (catT + e2t) / 2.0), "gamma-line-3", "line-compound", "gamma"),
            SolutionCurve("gamma-e2", "gamma-peak", point(gammaX.toDouble(), (e2t + gammaPeak) / 2.0), "gamma-line-4", "line-compound", "gamma"),
            SolutionCurve("delta-cat", "delta-e2", point(deltaX.toDouble(), (catT + e2t) / 2.0), "delta-line-1", "line-compound", "delta"),
            SolutionCurve("delta-e2", "delta-peak", point(deltaX.toDouble(), (e2t + deltaPeak) / 2.0), "delta-line-2", "line-compound", "delta"),
        ),
        listOf(
            HiddenInvariantSolution("left-e1", "gamma-e1", listOf("e1"), e1t.toDouble(), listOf("L", "alpha", "gamma"), "eutectic", InvariantIncidence(listOf(listOf("L", "alpha"), listOf("L", "gamma")), listOf(listOf("alpha", "gamma")))),
            HiddenInvariantSolution("gamma-e2", "delta-e2", listOf("e2"), e2t.toDouble(), listOf("L", "gamma", "delta"), "eutectic", InvariantIncidence(listOf(listOf("L", "gamma"), listOf("L", "delta")), listOf(listOf("gamma", "delta")))),
            HiddenInvariantSolution("gamma-cat", "liquid-cat", listOf("delta-cat"), catT.toDouble(), listOf("gamma", "delta", "L"), "catatectic", InvariantIncidence(listOf(listOf("gamma", "delta"), listOf("delta", "L")), listOf(listOf("gamma", "L")))),
            HiddenInvariantSolution("gamma-e3", "right-e3", listOf("e3"), e3t.toDouble(), listOf("L", "gamma", "beta"), "eutectic", InvariantIncidence(listOf(listOf("L", "gamma"), listOf("L", "beta")), listOf(listOf("gamma", "beta")))),
        ), emptyList(),
    )
    solution = solution.copy(expectedFields = deriveExpectedFields(solution, { label, boundaries ->
        if ("frame-top" in boundaries) FieldClassification("liquid", listOf("L")) else {
            val x = label.compositionBPercent; val t = label.temperatureCelsius
            when {
                x < gammaX && t < e1t -> FieldClassification("alpha-gamma", listOf("alpha", "gamma"))
                x < gammaX && x < e1x -> FieldClassification("liquid-alpha", listOf("L", "alpha"))
                x < gammaX -> FieldClassification("liquid-gamma-left", listOf("L", "gamma"))
                x < deltaX && t < e3t -> FieldClassification("gamma-beta-left", listOf("gamma", "beta"))
                x < deltaX && t < catT -> FieldClassification("gamma-liquid-left", listOf("gamma", "L"))
                x < deltaX && t < e2t -> FieldClassification("gamma-delta", listOf("gamma", "delta"))
                x < deltaX && x < e2x -> FieldClassification("liquid-gamma-right", listOf("L", "gamma"))
                x < deltaX -> FieldClassification("liquid-delta-left", listOf("L", "delta"))
                x < liquidProductX && t < e3t -> FieldClassification("gamma-beta-mid", listOf("gamma", "beta"))
                x < liquidProductX && t < catT -> FieldClassification("gamma-liquid-right", listOf("gamma", "L"))
                x < liquidProductX -> FieldClassification("liquid-delta-right", listOf("L", "delta"))
                t < e3t -> FieldClassification("gamma-beta-right", listOf("gamma", "beta"))
                else -> FieldClassification("liquid-beta", listOf("L", "beta"))
            }
        }
    }))
    val phases = listOf(
        PhaseDefinition("L", "L", "Liquid", "liquid", true), PhaseDefinition("alpha", "α", "Alpha", "terminal-solid", true),
        PhaseDefinition("gamma", "γ", "First intermediate", "line-compound", true, compositionGroupId = "gamma"),
        PhaseDefinition("delta", "δ", "Catatectic parent", "line-compound", true, compositionGroupId = "delta"),
        PhaseDefinition("beta", "β", "Beta", "terminal-solid", true),
    )
    val (puzzle, normalized) = preparePuzzle(seed, difficulty, "Catatectic reaction kernel", solution, phases)
    return GeneratedRound(seed, difficulty, "rule-composed", puzzle, normalized, listOf("eutectic", "eutectic", "catatectic", "eutectic"), intermediatePhaseCount = 2)
}

fun generateImmiscibleHard(seed: UInt, variant: String = "syntectic", metastable: Boolean = false): GeneratedRound {
    require(variant == "syntectic" || variant == "liquid-spinodal")
    val spinodal = variant == "liquid-spinodal"; val random = SeededRandom(seed xor 0x1a2b7fu); val gx = 50
    val e1x = integer(random, 16, 28); val e2x = integer(random, 74, 86); val domeLeftX = integer(random, 31, 38); val domeRightX = integer(random, 62, 69)
    val rightT = integer(random, 360, 420, 10); val leftT = rightT + integer(random, 50, 90, 10); val synT = leftT + integer(random, 160, 220, 10)
    val peakT = integer(random, synT + 150, 950, 10); val aMelt = integer(random, maxOf(peakT - 20, 900), 1040, 10); val bMelt = integer(random, maxOf(peakT - 40, 880), 1030, 10)
    val points = mutableListOf(
        HiddenPointSolution("a-melt", point(0.0, aMelt.toDouble())), HiddenPointSolution("b-melt", point(100.0, bMelt.toDouble())),
        HiddenPointSolution("left-eut-end", point(0.0, leftT.toDouble())), HiddenPointSolution("left-eutectic", point(e1x.toDouble(), leftT.toDouble())), HiddenPointSolution("gamma-left", point(gx.toDouble(), leftT.toDouble())),
        HiddenPointSolution("gamma-low", point(gx.toDouble(), 0.0)), HiddenPointSolution("gamma-right", point(gx.toDouble(), rightT.toDouble())), HiddenPointSolution("right-eutectic", point(e2x.toDouble(), rightT.toDouble())), HiddenPointSolution("right-eut-end", point(100.0, rightT.toDouble())),
        HiddenPointSolution("dome-left", point(domeLeftX.toDouble(), synT.toDouble())), HiddenPointSolution("dome-peak", point(gx.toDouble(), peakT.toDouble())), HiddenPointSolution("dome-right", point(domeRightX.toDouble(), synT.toDouble())), HiddenPointSolution("gamma-syntectic", point(gx.toDouble(), synT.toDouble())),
    )
    val curves = mutableListOf(
        SolutionCurve("a-melt", "left-eutectic", bowedControl(point(e1x.toDouble(), leftT.toDouble()), point(0.0, aMelt.toDouble())), "liquidus-alpha"),
        SolutionCurve("left-eutectic", "dome-left", bowedControl(point(e1x.toDouble(), leftT.toDouble()), point(domeLeftX.toDouble(), synT.toDouble()), .72), "liquidus-gamma-left"),
        SolutionCurve("dome-right", "right-eutectic", bowedControl(point(e2x.toDouble(), rightT.toDouble()), point(domeRightX.toDouble(), synT.toDouble()), .72), "liquidus-gamma-right"),
        SolutionCurve("right-eutectic", "b-melt", bowedControl(point(e2x.toDouble(), rightT.toDouble()), point(100.0, bMelt.toDouble())), "liquidus-beta"),
        SolutionCurve("dome-left", "dome-peak", bowedControl(point(domeLeftX.toDouble(), synT.toDouble()), point(gx.toDouble(), peakT.toDouble()), 1.0, .32), "immiscibility-left"),
        SolutionCurve("dome-peak", "dome-right", bowedControl(point(domeRightX.toDouble(), synT.toDouble()), point(gx.toDouble(), peakT.toDouble()), 1.0, .32), "immiscibility-right"),
        SolutionCurve("gamma-low", "gamma-right", point(gx.toDouble(), rightT / 2.0), "compound-line-low", compositionSiteId = "gamma"),
        SolutionCurve("gamma-right", "gamma-left", point(gx.toDouble(), (rightT + leftT) / 2.0), "compound-line-mid", compositionSiteId = "gamma"),
        SolutionCurve("gamma-left", "gamma-syntectic", point(gx.toDouble(), (leftT + synT) / 2.0), "compound-line-high", compositionSiteId = "gamma"),
    )
    if (spinodal) {
        val innerLeft = gx - maxOf(2, kotlin.math.round((gx - domeLeftX) * .3).toInt()); val innerRight = gx + maxOf(2, kotlin.math.round((domeRightX - gx) * .3).toInt())
        points += HiddenPointSolution("spinodal-left", point(innerLeft.toDouble(), synT.toDouble())); points += HiddenPointSolution("spinodal-right", point(innerRight.toDouble(), synT.toDouble()))
        val prefix = if (metastable) "spinodal-left-metastable" else "spinodal-left"; val suffix = if (metastable) "spinodal-right-metastable" else "spinodal-right"
        curves += SolutionCurve("spinodal-left", "dome-peak", bowedControl(point(innerLeft.toDouble(), synT.toDouble()), point(gx.toDouble(), peakT.toDouble()), 1.0, .32), prefix, fieldBoundary = false)
        curves += SolutionCurve("dome-peak", "spinodal-right", bowedControl(point(innerRight.toDouble(), synT.toDouble()), point(gx.toDouble(), peakT.toDouble()), 1.0, .32), suffix, fieldBoundary = false)
    }
    var solution = HiddenSolution(
        "hard-$variant-immiscibility-v3-$seed", points, curves,
        listOf(
            HiddenInvariantSolution("left-eut-end", "gamma-left", listOf("left-eutectic"), leftT.toDouble(), listOf("L", "alpha", "gamma"), "eutectic"),
            HiddenInvariantSolution("gamma-right", "right-eut-end", listOf("right-eutectic"), rightT.toDouble(), listOf("L", "gamma", "beta"), "eutectic"),
            HiddenInvariantSolution("dome-left", "dome-right", listOf("gamma-syntectic"), synT.toDouble(), listOf("L1", "L2", "gamma"), "syntectic"),
        ), emptyList(),
    )
    solution = solution.copy(expectedFields = deriveExpectedFields(solution, { label, boundaries -> when {
        "frame-top" in boundaries -> FieldClassification("liquid", listOf("L"))
        "generated-curve:4" in boundaries || "generated-curve:5" in boundaries -> FieldClassification("two-liquid", listOf("L1", "L2"))
        label.compositionBPercent < gx && label.temperatureCelsius < leftT -> FieldClassification("alpha-gamma", listOf("alpha", "gamma"))
        label.compositionBPercent < gx && label.compositionBPercent < e1x -> FieldClassification("liquid-alpha", listOf("L", "alpha"))
        label.compositionBPercent < gx -> FieldClassification("liquid-gamma-left", listOf("L", "gamma"))
        label.temperatureCelsius < rightT -> FieldClassification("gamma-beta", listOf("gamma", "beta"))
        label.compositionBPercent < e2x -> FieldClassification("liquid-gamma-right", listOf("L", "gamma"))
        else -> FieldClassification("liquid-beta", listOf("L", "beta"))
    } }, 8))
    val phases = listOf(
        PhaseDefinition("L", "L", "Homogeneous liquid", "liquid", true, phaseFamilyId = "liquid-solution"),
        PhaseDefinition("L1", "L₁", "Liquid 1", "liquid", true, phaseFamilyId = "liquid-solution"), PhaseDefinition("L2", "L₂", "Liquid 2", "liquid", true, phaseFamilyId = "liquid-solution"),
        PhaseDefinition("alpha", "α", "Alpha", "terminal-solid", true), PhaseDefinition("gamma", "γ", "Intermediate compound", "line-compound", true, compositionSiteId = "gamma", fixedCompositionBPercent = gx.toDouble()), PhaseDefinition("beta", "β", "Beta", "terminal-solid", true),
    )
    val title = if (spinodal) "Liquid immiscibility with spinodal decomposition" else "Liquid immiscibility with syntectic reaction"
    val (puzzle, normalized) = preparePuzzle(seed, "hard", title, solution, phases)
    return GeneratedRound(seed, "hard", variant, puzzle, normalized, listOf("eutectic", "eutectic", "syntectic"), criticalPointCount = if (spinodal) 4 else 3)
}

fun generateCompleteSolidDecompositionRound(seed: UInt, difficulty: Difficulty = "easy", reactionType: String = "eutectoid"): GeneratedRound {
    require(reactionType == "eutectoid" || reactionType == "monotectoid")
    val random = SeededRandom(seed xor if (reactionType == "eutectoid") 0x319bb1u else 0x61ac43u)
    val parentX = integer(random, 44, 56); val leftX = integer(random, 16, parentX - 18); val rightX = integer(random, parentX + 18, 84)
    val invariantT = integer(random, 300, 430, 10); val transusT = invariantT + integer(random, 180, 250, 10)
    val aMelt = integer(random, transusT + 260, 1040, 10); val bMelt = integer(random, transusT + 240, 1020, 10)
    val leftProduct = if (reactionType == "monotectoid") "delta" else "alpha"; val rightProduct = "beta"
    var solution = HiddenSolution(
        "$difficulty-$reactionType-complete-v1-$seed",
        listOf(
            HiddenPointSolution("a-melt", point(0.0, aMelt.toDouble())), HiddenPointSolution("b-melt", point(100.0, bMelt.toDouble())),
            HiddenPointSolution("parent-left", point(0.0, transusT.toDouble())), HiddenPointSolution("parent-right", point(100.0, transusT.toDouble())),
            HiddenPointSolution("left-product-invariant", point(leftX.toDouble(), invariantT.toDouble())), HiddenPointSolution("parent-invariant", point(parentX.toDouble(), invariantT.toDouble())), HiddenPointSolution("right-product-invariant", point(rightX.toDouble(), invariantT.toDouble())),
            HiddenPointSolution("left-product-low", point(0.0, 0.0)), HiddenPointSolution("right-product-low", point(100.0, 0.0)),
        ),
        listOf(
            SolutionCurve("a-melt", "b-melt", point(50.0, minOf(1080.0, maxOf(aMelt, bMelt) + 60.0)), "complete-solution-liquidus", "liquidus"),
            SolutionCurve("a-melt", "b-melt", point(50.0, maxOf(transusT + 80.0, minOf(aMelt, bMelt) - 180.0)), "complete-solution-solidus", "solidus"),
            SolutionCurve("parent-left", "parent-invariant", point(parentX * .42, transusT - 40.0), "$reactionType-parent-left", "solvus"),
            SolutionCurve("parent-invariant", "parent-right", point(parentX + (100 - parentX) * .58, transusT - 40.0), "$reactionType-parent-right", "solvus"),
            SolutionCurve("parent-left", "left-product-invariant", point(leftX * .5, transusT - 75.0), "$reactionType-left-product-upper", "solvus"),
            SolutionCurve("right-product-invariant", "parent-right", point(rightX + (100 - rightX) * .5, transusT - 75.0), "$reactionType-right-product-upper", "solvus"),
            SolutionCurve("left-product-low", "left-product-invariant", point(leftX * .25, invariantT * .5), "$reactionType-product-left", "solvus"),
            SolutionCurve("right-product-invariant", "right-product-low", point(rightX + (100 - rightX) * .75, invariantT * .5), "$reactionType-product-right", "solvus"),
        ),
        listOf(HiddenInvariantSolution("left-product-invariant", "right-product-invariant", listOf("parent-invariant"), invariantT.toDouble(), listOf(leftProduct, "gamma", rightProduct), reactionType)), emptyList(),
    )
    solution = solution.copy(expectedFields = deriveExpectedFields(solution, { _, boundaries -> when {
        "frame-top" in boundaries -> FieldClassification("liquid", listOf("L"))
        listOf(0, 1).all { "generated-curve:$it" in boundaries } -> FieldClassification("liquid-parent", listOf("L", "gamma"))
        listOf(2, 3).all { "generated-curve:$it" in boundaries } -> FieldClassification("parent", listOf("gamma"), "partial-solubility")
        listOf(4, 6).all { "generated-curve:$it" in boundaries } -> FieldClassification("left-product", listOf(leftProduct), "partial-solubility")
        listOf(5, 7).all { "generated-curve:$it" in boundaries } -> FieldClassification("right-product", listOf(rightProduct), "partial-solubility")
        listOf(6, 7).all { "generated-curve:$it" in boundaries } -> FieldClassification("products", listOf(leftProduct, rightProduct))
        listOf(2, 4).all { "generated-curve:$it" in boundaries } -> FieldClassification("left-product-parent", listOf(leftProduct, "gamma"))
        listOf(3, 5).all { "generated-curve:$it" in boundaries } -> FieldClassification("parent-right-product", listOf("gamma", rightProduct))
        else -> error("$reactionType field could not be classified")
    } }, 8))
    val phases = listOf(
        PhaseDefinition("L", "L", "Liquid", "liquid", true),
        if (reactionType == "monotectoid") PhaseDefinition("delta", "α₂", "Product solid solution", "intermediate-solid-solution", true, phaseFamilyId = "alpha-solution") else PhaseDefinition("alpha", "α", "Left product solid solution", "terminal-solid", true),
        PhaseDefinition("gamma", if (reactionType == "monotectoid") "α₁" else "γ", "Parent solid solution", "intermediate-solid-solution", true, phaseFamilyId = if (reactionType == "monotectoid") "alpha-solution" else "parent-solution"),
        PhaseDefinition("beta", "β", "Right product solid solution", "terminal-solid", true),
    )
    val title = "${REACTION_RULES.getValue(reactionType).title} in a complete melting system · ${REACTION_RULES.getValue(reactionType).coolingEquation}"
    val prepared = preparePuzzle(seed, difficulty, title, solution, phases)
    return GeneratedRound(seed, difficulty, reactionType, prepared.first, prepared.second, listOf(reactionType))
}
