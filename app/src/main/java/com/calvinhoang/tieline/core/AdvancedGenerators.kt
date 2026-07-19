package com.calvinhoang.tieline.core

import kotlin.math.max
import kotlin.math.min

fun generateSubsolidusPolymorph(seed: UInt, difficulty: Difficulty = "normal"): GeneratedRound {
    val random = SeededRandom(seed xor 0x51b50du)
    val aMelt = integer(random, 930, 1040, 10); val bMelt = integer(random, 900, 1020, 10)
    val leftTransition = integer(random, 300, 400, 10); val rightTransition = leftTransition + integer(random, -40, 60, 10)
    val meanTransition = (leftTransition + rightTransition) / 2.0
    var solution = HiddenSolution(
        "$difficulty-subsolidus-polymorph-solution-v1-$seed",
        listOf(
            HiddenPointSolution("a-melt", point(0.0, aMelt.toDouble())), HiddenPointSolution("b-melt", point(100.0, bMelt.toDouble())),
            HiddenPointSolution("polymorph-left", point(0.0, leftTransition.toDouble())), HiddenPointSolution("polymorph-right", point(100.0, rightTransition.toDouble())),
        ),
        listOf(
            SolutionCurve("a-melt", "b-melt", point(50.0, min(1080.0, max(aMelt, bMelt) + 70.0)), "complete-solution-liquidus"),
            SolutionCurve("a-melt", "b-melt", point(50.0, min(aMelt, bMelt) - 190.0), "complete-solution-solidus"),
            SolutionCurve("polymorph-left", "polymorph-right", point(50.0, meanTransition + 85.0), "polymorph-solvus-upper"),
            SolutionCurve("polymorph-left", "polymorph-right", point(50.0, meanTransition - 85.0), "polymorph-solvus-lower"),
        ), emptyList(), emptyList(),
    )
    solution = solution.copy(expectedFields = deriveExpectedFields(solution, { _, boundaries -> when {
        "frame-top" in boundaries -> FieldClassification("liquid", listOf("L"))
        listOf(0, 1).all { "generated-curve:$it" in boundaries } -> FieldClassification("liquid-parent", listOf("L", "gamma"))
        listOf(2, 3).all { "generated-curve:$it" in boundaries } -> FieldClassification("polymorph-coexistence", listOf("gamma", "delta"))
        "frame-bottom" in boundaries -> FieldClassification("low-temperature-polymorph", listOf("delta"), "complete-solid-solution")
        else -> FieldClassification("high-temperature-polymorph", listOf("gamma"), "complete-solid-solution")
    } }, 5))
    val phases = listOf(
        PhaseDefinition("L", "L", "Liquid", "liquid", true),
        PhaseDefinition("gamma", "β", "High-temperature solid solution", "terminal-solid", true, phaseFamilyId = "polymorph", compositionRole = "complete-range", temperatureRole = "high-temperature", labelEquivalenceGroup = "unanchored-complete-solution-polymorphs"),
        PhaseDefinition("delta", "α", "Low-temperature solid solution", "terminal-solid", true, phaseFamilyId = "polymorph", compositionRole = "complete-range", temperatureRole = "low-temperature", labelEquivalenceGroup = "unanchored-complete-solution-polymorphs"),
    )
    val (puzzle, normalized) = preparePuzzle(seed, difficulty, "Subsolidus polymorphism in a complete solid solution", solution, phases)
    return GeneratedRound(seed, difficulty, "subsolidus-polymorph", puzzle, normalized)
}

fun generateSuperlatticeSolution(seed: UInt, difficulty: Difficulty = "normal", variant: String = "superlattice"): GeneratedRound {
    require(variant == "superlattice" || variant == "secondary-solution")
    val random = SeededRandom(seed xor 0x29c6e3u)
    val aMelt = integer(random, 930, 1040, 10); val bMelt = integer(random, 900, 1020, 10)
    val leftX = integer(random, 20, 32); val rightX = integer(random, 68, 80); val criticalX = integer(random, leftX + 14, rightX - 14); val orderT = integer(random, 300, 440, 10)
    val prefix = if (variant == "superlattice") "superlattice" else "secondary-solution"
    var solution = HiddenSolution(
        "$difficulty-$variant-complete-solution-v2-$seed",
        listOf(
            HiddenPointSolution("a-melt", point(0.0, aMelt.toDouble())), HiddenPointSolution("b-melt", point(100.0, bMelt.toDouble())),
            HiddenPointSolution("order-left", point(leftX.toDouble(), 0.0)), HiddenPointSolution("order-critical", point(criticalX.toDouble(), orderT.toDouble())), HiddenPointSolution("order-right", point(rightX.toDouble(), 0.0)),
        ),
        listOf(
            SolutionCurve("a-melt", "b-melt", point(50.0, min(1080.0, max(aMelt, bMelt) + 70.0)), "complete-solution-liquidus"),
            SolutionCurve("a-melt", "b-melt", point(50.0, min(aMelt, bMelt) - 190.0), "complete-solution-solidus"),
            SolutionCurve("order-left", "order-critical", bowedControl(point(leftX.toDouble(), 0.0), point(criticalX.toDouble(), orderT.toDouble()), 1.0, .32), "$prefix-left"),
            SolutionCurve("order-critical", "order-right", bowedControl(point(rightX.toDouble(), 0.0), point(criticalX.toDouble(), orderT.toDouble()), 1.0, .32), "$prefix-right"),
        ), emptyList(), emptyList(),
    )
    solution = solution.copy(expectedFields = deriveExpectedFields(solution, { label, boundaries -> when {
        "frame-top" in boundaries -> FieldClassification("liquid", listOf("L"))
        listOf(0, 1).all { "generated-curve:$it" in boundaries } -> FieldClassification("liquid-disordered-solution", listOf("L", "gamma"))
        listOf(2, 3).all { "generated-curve:$it" in boundaries } && label.temperatureCelsius < orderT -> FieldClassification("ordered-superlattice", listOf("delta"), "ordered-solid-solution")
        else -> FieldClassification("disordered-solid-solution", listOf("gamma"), "complete-solid-solution")
    } }, 4))
    val phases = listOf(
        PhaseDefinition("L", "L", "Liquid", "liquid", true),
        PhaseDefinition("gamma", "α", "Disordered solid solution", "terminal-solid", true, phaseFamilyId = "ordered-solution"),
        PhaseDefinition("delta", "α′", "Ordered superlattice", "terminal-solid", true, phaseFamilyId = "ordered-solution"),
    )
    val family = if (variant == "superlattice") "superlattice" else "secondary-solid-solution"
    val title = if (variant == "superlattice") "Superlattice ordering in a complete solid solution" else "Secondary solid-solution field"
    val (puzzle, normalized) = preparePuzzle(seed, difficulty, title, solution, phases)
    return GeneratedRound(seed, difficulty, family, puzzle, normalized, criticalPointCount = 1)
}

fun generateCoupledEutecticPeritectic(seed: UInt, difficulty: Difficulty = "normal"): GeneratedRound {
    val random = SeededRandom(seed xor 0x73a1f9u)
    val eutT = integer(random, 380, 470, 10); val perT = eutT + integer(random, 150, 220, 10)
    val alphaEutX = integer(random, 10, 18); val eutX = integer(random, alphaEutX + 8, 32); val gammaEutX = integer(random, eutX + 10, 46)
    val liquidPerX = integer(random, gammaEutX + 2, 52); val gammaPerX = integer(random, liquidPerX + 8, 64); val betaPerX = integer(random, gammaPerX + 18, 88)
    val aMelt = integer(random, perT + 270, 1050, 10); val bMelt = integer(random, perT + 210, 1020, 10)
    var solution = HiddenSolution(
        "$difficulty-coupled-eutectic-peritectic-v1-$seed",
        listOf(
            HiddenPointSolution("a-melt", point(0.0, aMelt.toDouble())), HiddenPointSolution("b-melt", point(100.0, bMelt.toDouble())),
            HiddenPointSolution("alpha-eutectic", point(alphaEutX.toDouble(), eutT.toDouble())), HiddenPointSolution("eutectic", point(eutX.toDouble(), eutT.toDouble())), HiddenPointSolution("gamma-eutectic", point(gammaEutX.toDouble(), eutT.toDouble())),
            HiddenPointSolution("liquid-peritectic", point(liquidPerX.toDouble(), perT.toDouble())), HiddenPointSolution("gamma-peritectic", point(gammaPerX.toDouble(), perT.toDouble())), HiddenPointSolution("beta-peritectic", point(betaPerX.toDouble(), perT.toDouble())),
            HiddenPointSolution("alpha-low", point(max(2, alphaEutX - 8).toDouble(), 0.0)), HiddenPointSolution("gamma-left-low", point((gammaEutX - 6).toDouble(), 0.0)),
            HiddenPointSolution("gamma-right-low", point((gammaPerX + 6).toDouble(), 0.0)), HiddenPointSolution("beta-low", point(min(96, betaPerX + 7).toDouble(), 0.0)),
        ),
        listOf(
            SolutionCurve("a-melt", "eutectic", bowedControl(point(eutX.toDouble(), eutT.toDouble()), point(0.0, aMelt.toDouble())), "liquidus-alpha"),
            SolutionCurve("eutectic", "liquid-peritectic", bowedControl(point(eutX.toDouble(), eutT.toDouble()), point(liquidPerX.toDouble(), perT.toDouble()), .72), "liquidus-gamma"),
            SolutionCurve("liquid-peritectic", "b-melt", bowedControl(point(liquidPerX.toDouble(), perT.toDouble()), point(100.0, bMelt.toDouble())), "liquidus-beta"),
            SolutionCurve("a-melt", "alpha-eutectic", bowedControl(point(alphaEutX.toDouble(), eutT.toDouble()), point(0.0, aMelt.toDouble()), .7), "alpha-solidus"),
            SolutionCurve("gamma-eutectic", "gamma-peritectic", point((gammaEutX + gammaPerX) / 2.0, (eutT + perT) / 2.0), "supersolidus-polymorph-solidus"),
            SolutionCurve("b-melt", "beta-peritectic", bowedControl(point(betaPerX.toDouble(), perT.toDouble()), point(100.0, bMelt.toDouble()), .7), "beta-solidus"),
            SolutionCurve("alpha-low", "alpha-eutectic", point(alphaEutX * .5, eutT * .5), "alpha-solvus"),
            SolutionCurve("gamma-left-low", "gamma-eutectic", point(gammaEutX - 3.0, eutT * .5), "gamma-solvus-left"),
            SolutionCurve("gamma-peritectic", "gamma-right-low", point(gammaPerX + 3.0, perT * .5), "gamma-solvus-right"),
            SolutionCurve("beta-peritectic", "beta-low", point((betaPerX + min(96, betaPerX + 7)) / 2.0, perT * .5), "beta-solvus"),
        ),
        listOf(
            HiddenInvariantSolution("alpha-eutectic", "gamma-eutectic", listOf("eutectic"), eutT.toDouble(), listOf("L", "alpha", "gamma"), "eutectic"),
            HiddenInvariantSolution("liquid-peritectic", "beta-peritectic", listOf("gamma-peritectic"), perT.toDouble(), listOf("L", "gamma", "delta"), "peritectic"),
        ), emptyList(),
    )
    solution = solution.copy(expectedFields = deriveExpectedFields(solution, { _, boundaries -> when {
        "frame-top" in boundaries -> FieldClassification("liquid", listOf("L"))
        listOf(0, 3).all { "generated-curve:$it" in boundaries } -> FieldClassification("liquid-alpha", listOf("L", "alpha"))
        listOf(1, 4).all { "generated-curve:$it" in boundaries } -> FieldClassification("liquid-intermediate", listOf("L", "gamma"))
        listOf(2, 5).all { "generated-curve:$it" in boundaries } -> FieldClassification("liquid-beta", listOf("L", "delta"))
        listOf(3, 6).all { "generated-curve:$it" in boundaries } -> FieldClassification("alpha", listOf("alpha"), "partial-solubility")
        listOf(6, 7).all { "generated-curve:$it" in boundaries } -> FieldClassification("alpha-gamma", listOf("alpha", "gamma"))
        listOf(7, 8).all { "generated-curve:$it" in boundaries } -> FieldClassification("gamma", listOf("gamma"), "partial-solubility")
        listOf(8, 9).all { "generated-curve:$it" in boundaries } -> FieldClassification("gamma-beta", listOf("gamma", "delta"))
        else -> FieldClassification("beta", listOf("delta"), "partial-solubility")
    } }, 9))
    val phases = listOf(
        PhaseDefinition("L", "L", "Liquid", "liquid", true), PhaseDefinition("alpha", "α", "A-rich terminal solid solution", "terminal-solid", true, compositionRole = "a-terminal"),
        PhaseDefinition("gamma", "γ", "Intermediate solid solution", "intermediate-solid-solution", true, compositionRole = "intermediate"),
        PhaseDefinition("delta", "β", "B-rich terminal solid solution", "terminal-solid", true, compositionRole = "b-terminal"),
    )
    val (puzzle, normalized) = preparePuzzle(seed, difficulty, "Coupled eutectic-peritectic system", solution, phases)
    return GeneratedRound(seed, difficulty, "coupled-eutectic-peritectic", puzzle, normalized, listOf("eutectic", "peritectic"))
}

fun generatePeritectoidSystem(seed: UInt, difficulty: Difficulty = "normal"): GeneratedRound {
    val random = SeededRandom(seed xor 0xa9137du); val eutX = integer(random, 38, 62); val gammaX = 50
    val perT = integer(random, 330, 470, 10); val eutT = integer(random, perT + 180, 760, 10); val leftMelt = integer(random, eutT + 210, 1040, 10); val rightMelt = integer(random, eutT + 190, 1020, 10)
    var solution = HiddenSolution(
        "$difficulty-peritectoid-system-v4-$seed",
        listOf(
            HiddenPointSolution("a-melt", point(0.0, leftMelt.toDouble())), HiddenPointSolution("b-melt", point(100.0, rightMelt.toDouble())),
            HiddenPointSolution("left-eutectic", point(0.0, eutT.toDouble())), HiddenPointSolution("eutectic", point(eutX.toDouble(), eutT.toDouble())), HiddenPointSolution("right-eutectic", point(100.0, eutT.toDouble())),
            HiddenPointSolution("left-peritectoid", point(0.0, perT.toDouble())), HiddenPointSolution("gamma-peritectoid", point(gammaX.toDouble(), perT.toDouble())), HiddenPointSolution("right-peritectoid", point(100.0, perT.toDouble())), HiddenPointSolution("gamma-low", point(gammaX.toDouble(), 0.0)),
        ),
        listOf(
            SolutionCurve("a-melt", "eutectic", bowedControl(point(eutX.toDouble(), eutT.toDouble()), point(0.0, leftMelt.toDouble())), "liquidus-alpha"),
            SolutionCurve("b-melt", "eutectic", bowedControl(point(eutX.toDouble(), eutT.toDouble()), point(100.0, rightMelt.toDouble())), "liquidus-beta"),
            SolutionCurve("gamma-low", "gamma-peritectoid", point(gammaX.toDouble(), perT * .5), "gamma-product-line", compositionSiteId = "gamma"),
        ),
        listOf(
            HiddenInvariantSolution("left-eutectic", "right-eutectic", listOf("eutectic"), eutT.toDouble(), listOf("L", "alpha", "beta"), "eutectic"),
            HiddenInvariantSolution("left-peritectoid", "right-peritectoid", listOf("gamma-peritectoid"), perT.toDouble(), listOf("alpha", "gamma", "beta"), "peritectoid"),
        ), emptyList(),
    )
    solution = solution.copy(expectedFields = deriveExpectedFields(solution, { label, boundaries -> when {
        "frame-top" in boundaries -> FieldClassification("liquid", listOf("L"))
        label.temperatureCelsius > eutT -> if (label.compositionBPercent < eutX) FieldClassification("liquid-alpha", listOf("L", "alpha")) else FieldClassification("liquid-beta", listOf("L", "beta"))
        label.temperatureCelsius > perT -> FieldClassification("alpha-beta", listOf("alpha", "beta"))
        label.compositionBPercent < gammaX -> FieldClassification("alpha-gamma", listOf("alpha", "gamma"))
        else -> FieldClassification("gamma-beta", listOf("gamma", "beta"))
    } }, 6))
    val phases = listOf(
        PhaseDefinition("L", "L", "Liquid", "liquid", true), PhaseDefinition("alpha", "α", "Alpha", "terminal-solid", true),
        PhaseDefinition("gamma", "γ", "Intermediate product", "line-compound", true, compositionSiteId = "gamma", fixedCompositionBPercent = gammaX.toDouble()),
        PhaseDefinition("beta", "β", "Beta", "terminal-solid", true),
    )
    val (puzzle, normalized) = preparePuzzle(seed, difficulty, "Complete eutectic system with peritectoid · α + β → γ", solution, phases)
    return GeneratedRound(seed, difficulty, "peritectoid", puzzle, normalized, listOf("eutectic", "peritectoid"), intermediatePhaseCount = 1)
}

fun generateSolidDecompositionSystem(seed: UInt, difficulty: Difficulty = "normal", reactionType: String = "eutectoid"): GeneratedRound {
    require(reactionType == "eutectoid" || reactionType == "monotectoid")
    val random = SeededRandom(seed xor if (reactionType == "eutectoid") 0xe071ec7u else 0x6d0ec7u)
    val parentX = integer(random, 38, 62); val eutX = integer(random, 32, 68); val reactionT = integer(random, 260, 360, 10)
    val apexT = reactionT + integer(random, 90, 140, 10); val eutT = apexT + integer(random, 150, 220, 10); val leftMelt = integer(random, eutT + 210, 1040, 10); val rightMelt = integer(random, eutT + 190, 1020, 10)
    val parentId = if (reactionType == "eutectoid") "gamma" else "alpha1"; val leftId = if (reactionType == "eutectoid") "alpha" else "alpha2"
    var solution = HiddenSolution(
        "$difficulty-composable-$reactionType-v1-$seed",
        listOf(
            HiddenPointSolution("a-melt", point(0.0, leftMelt.toDouble())), HiddenPointSolution("b-melt", point(100.0, rightMelt.toDouble())),
            HiddenPointSolution("left-eutectic", point(0.0, eutT.toDouble())), HiddenPointSolution("eutectic", point(eutX.toDouble(), eutT.toDouble())), HiddenPointSolution("right-eutectic", point(100.0, eutT.toDouble())),
            HiddenPointSolution("left-decomposition", point(0.0, reactionT.toDouble())), HiddenPointSolution("$parentId-decomposition", point(parentX.toDouble(), reactionT.toDouble())), HiddenPointSolution("right-decomposition", point(100.0, reactionT.toDouble())), HiddenPointSolution("$parentId-apex", point(parentX.toDouble(), apexT.toDouble())),
        ),
        listOf(
            SolutionCurve("a-melt", "eutectic", bowedControl(point(eutX.toDouble(), eutT.toDouble()), point(0.0, leftMelt.toDouble())), "liquidus-left"),
            SolutionCurve("b-melt", "eutectic", bowedControl(point(eutX.toDouble(), eutT.toDouble()), point(100.0, rightMelt.toDouble())), "liquidus-right"),
            SolutionCurve("left-decomposition", "$parentId-apex", point(parentX - 14.0, apexT - 20.0), "$reactionType-left-boundary"),
            SolutionCurve("$parentId-apex", "right-decomposition", point(parentX + 14.0, apexT - 20.0), "$reactionType-right-boundary"),
            SolutionCurve("$parentId-decomposition", "$parentId-apex", point(parentX.toDouble(), (reactionT + apexT) / 2.0), "$parentId-parent-line"),
        ),
        listOf(
            HiddenInvariantSolution("left-eutectic", "right-eutectic", listOf("eutectic"), eutT.toDouble(), listOf("L", leftId, "beta"), "eutectic", InvariantIncidence(listOf(listOf("L", leftId), listOf("L", "beta")), listOf(listOf(leftId, "beta")))),
            HiddenInvariantSolution("left-decomposition", "right-decomposition", listOf("$parentId-decomposition"), reactionT.toDouble(), listOf(leftId, parentId, "beta"), reactionType, InvariantIncidence(listOf(listOf(leftId, parentId), listOf(parentId, "beta")), listOf(listOf(leftId, "beta")))),
        ), emptyList(),
    )
    solution = solution.copy(expectedFields = deriveExpectedFields(solution, { label, boundaries -> when {
        "frame-top" in boundaries -> FieldClassification("liquid", listOf("L"))
        label.temperatureCelsius > eutT -> if (label.compositionBPercent < eutX) FieldClassification("liquid-left", listOf("L", leftId)) else FieldClassification("liquid-right", listOf("L", "beta"))
        "generated-curve:4" in boundaries -> if (label.compositionBPercent < parentX) FieldClassification("$reactionType-left-parent", listOf(leftId, parentId)) else FieldClassification("$reactionType-parent-right", listOf(parentId, "beta"))
        else -> FieldClassification("$reactionType-products", listOf(leftId, "beta"))
    } }))
    val family = if (reactionType == "monotectoid") "alpha-solution" else null
    val phases = listOf(
        PhaseDefinition("L", "L", "Liquid", "liquid", true), PhaseDefinition(leftId, "α", if (reactionType == "monotectoid") "Low-temperature alpha composition" else "Alpha", "terminal-solid", true, phaseFamilyId = family),
        PhaseDefinition(parentId, "γ", if (reactionType == "monotectoid") "Parent alpha composition" else "Parent intermediate", "line-compound", true, compositionGroupId = parentId, phaseFamilyId = family),
        PhaseDefinition("beta", "β", "Beta", "terminal-solid", true),
    )
    val (puzzle, normalized) = preparePuzzle(seed, difficulty, "$reactionType decomposition kernel", solution, phases)
    return GeneratedRound(seed, difficulty, "rule-composed", puzzle, normalized, listOf("eutectic", reactionType), intermediatePhaseCount = 1)
}

fun generateMonotecticRound(seed: UInt, difficulty: Difficulty = "normal"): GeneratedRound {
    val random = SeededRandom(seed xor 0x4d0e7cu)
    val domeLeftX = 0; val parentLiquidX = integer(random, 62, 72); val domePeakX = integer(random, 30, parentLiquidX - 14)
    val invariantT = integer(random, 460, 590, 10); val eutecticT = invariantT - integer(random, 170, 230, 10); val eutecticX = integer(random, 28, 42)
    val betaMeltT = integer(random, eutecticT + 70, invariantT - 60, 10); val domePeakT = invariantT + integer(random, 170, 250, 10)
    val alphaMeltT = integer(random, max(domePeakT + 80, 880), 1050, 10)
    var solution = HiddenSolution(
        "$difficulty-monotectic-v3-$seed",
        listOf(
            HiddenPointSolution("dome-left", point(domeLeftX.toDouble(), invariantT.toDouble())), HiddenPointSolution("dome-peak", point(domePeakX.toDouble(), domePeakT.toDouble())),
            HiddenPointSolution("monotectic", point(parentLiquidX.toDouble(), invariantT.toDouble())), HiddenPointSolution("alpha-invariant", point(100.0, invariantT.toDouble())),
            HiddenPointSolution("alpha-melt", point(100.0, alphaMeltT.toDouble())), HiddenPointSolution("beta-melt", point(0.0, betaMeltT.toDouble())),
            HiddenPointSolution("beta-eutectic", point(0.0, eutecticT.toDouble())), HiddenPointSolution("lower-eutectic", point(eutecticX.toDouble(), eutecticT.toDouble())), HiddenPointSolution("alpha-eutectic", point(100.0, eutecticT.toDouble())),
        ),
        listOf(
            SolutionCurve("dome-left", "dome-peak", bowedControl(point(domeLeftX.toDouble(), invariantT.toDouble()), point(domePeakX.toDouble(), domePeakT.toDouble()), 1.0, .35), "liquid-immiscibility-left"),
            SolutionCurve("dome-peak", "monotectic", bowedControl(point(parentLiquidX.toDouble(), invariantT.toDouble()), point(domePeakX.toDouble(), domePeakT.toDouble()), 1.0, .35), "liquid-immiscibility-right"),
            SolutionCurve("monotectic", "alpha-melt", bowedControl(point(parentLiquidX.toDouble(), invariantT.toDouble()), point(100.0, alphaMeltT.toDouble())), "liquidus-alpha"),
            SolutionCurve("beta-melt", "lower-eutectic", bowedControl(point(eutecticX.toDouble(), eutecticT.toDouble()), point(0.0, betaMeltT.toDouble())), "liquidus-beta"),
        ),
        listOf(
            HiddenInvariantSolution("dome-left", "alpha-invariant", listOf("monotectic"), invariantT.toDouble(), listOf("L2", "L1", "alpha"), "monotectic", InvariantIncidence(listOf(listOf("L1", "L2"), listOf("L", "alpha")), listOf(listOf("L2", "alpha")))),
            HiddenInvariantSolution("beta-eutectic", "alpha-eutectic", listOf("lower-eutectic"), eutecticT.toDouble(), listOf("L2", "beta", "alpha"), "eutectic"),
        ), emptyList(),
    )
    solution = solution.copy(expectedFields = deriveExpectedFields(solution, { label, boundaries -> when {
        "frame-top" in boundaries -> FieldClassification("liquid", listOf("L"))
        listOf(0, 1).all { "generated-curve:$it" in boundaries } -> FieldClassification("liquid-immiscibility", listOf("L1", "L2"))
        "frame-bottom" in boundaries -> FieldClassification("beta-alpha", listOf("beta", "alpha"))
        listOf(3).all { "generated-curve:$it" in boundaries } && label.compositionBPercent < eutecticX -> FieldClassification("liquid2-beta", listOf("L2", "beta"))
        label.temperatureCelsius < invariantT -> FieldClassification("liquid2-alpha", listOf("L2", "alpha"))
        else -> FieldClassification("liquid-alpha", listOf("L", "alpha"))
    } }, 6))
    val phases = listOf(
        PhaseDefinition("L", "L", "Liquid", "liquid", true, phaseFamilyId = "liquid"),
        PhaseDefinition("L1", "L₁", "Parent liquid", "liquid", true, phaseFamilyId = "liquid"),
        PhaseDefinition("L2", "L₂", "Product liquid", "liquid", true, phaseFamilyId = "liquid"),
        PhaseDefinition("beta", "β", "Beta", "terminal-solid", true), PhaseDefinition("alpha", "α", "Alpha", "terminal-solid", true),
    )
    val (puzzle, normalized) = preparePuzzle(seed, difficulty, "Monotectic system", solution, phases)
    return GeneratedRound(seed, difficulty, "monotectic", puzzle, normalized, listOf("monotectic", "eutectic"), criticalPointCount = 3)
}
