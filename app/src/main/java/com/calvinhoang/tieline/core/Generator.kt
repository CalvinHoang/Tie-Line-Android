package com.calvinhoang.tieline.core

import kotlin.math.floor

typealias Difficulty = String
typealias DiagramFamily = String
typealias GenerationFeature = String
typealias ComposableBinaryFeature = String
typealias BinaryPuzzleFeature = String
typealias BinaryFeatureCounts = Map<BinaryPuzzleFeature, Int>

data class IntermediateScenario(val thermalMode: String, val partialSolubility: Boolean)
data class ThermodynamicCertificateSummary(val scope: String, val certifiedInvariantCount: Int)
data class TopologyCertificateSummary(val schemaVersion: String, val certifiedInvariantTypes: List<String>, val certifiedInvariantCount: Int, val scope: String)
data class GenerationContract(
    val ruleId: String,
    val weight: Double,
    val targetPercent: Double,
    val requiredInvariantTypes: List<ReactionType>,
    val requiredInvariantCounts: Map<ReactionType, Int>,
    val requiredFeatures: List<GenerationFeature>,
)
data class GeneratedRound(
    val seed: UInt,
    val difficulty: Difficulty,
    val family: DiagramFamily,
    val puzzle: PuzzleDefinition,
    val solution: HiddenSolution,
    val reactionTypes: List<String>? = null,
    val featuredFeature: ComposableBinaryFeature? = null,
    val featureCounts: BinaryFeatureCounts? = null,
    val intermediatePhaseCount: Int? = null,
    val criticalPointCount: Int? = null,
    val layoutQualityScore: Double? = null,
    val thermodynamicCertificate: ThermodynamicCertificateSummary? = null,
    val topologyCertificate: TopologyCertificateSummary? = null,
    val generationContract: GenerationContract? = null,
)

fun intermediateScenario(seed: UInt, compoundIndex: Int): IntermediateScenario {
    val thermalSlot = ((seed.toLong() + compoundIndex * 3L) % 8).toInt()
    val mode = when { thermalSlot < 4 -> "congruent"; thermalSlot < 6 -> "incongruent"; thermalSlot == 6 -> "eutectoid"; else -> "peritectoid" }
    val solubilitySlot = ((floor(seed.toDouble() / 8).toLong() * 7 + compoundIndex * 3 + 1) % 10).toInt()
    return IntermediateScenario(mode, solubilitySlot < 3)
}

fun point(compositionBPercent: Double, temperatureCelsius: Double) = LogicalPoint(compositionBPercent, temperatureCelsius)
fun bowedControl(low: LogicalPoint, high: LogicalPoint, sag: Double = .78, lean: Double = .5) = point(
    low.compositionBPercent + (high.compositionBPercent - low.compositionBPercent) * lean,
    low.temperatureCelsius + (high.temperatureCelsius - low.temperatureCelsius) * sag,
)

fun integer(random: SeededRandom, min: Int, max: Int, step: Int = 1): Int {
    val slots = floor((max - min).toDouble() / step).toInt() + 1
    return min + floor(random.next() * slots).toInt() * step
}

data class GeneratedGeometry(val points: List<PlayerPoint>, val geometry: List<PlayerGeometry>)
fun generatedGeometry(solution: HiddenSolution): GeneratedGeometry {
    val points = solution.points.mapIndexed { index, item -> PlayerPoint("point:${item.roleId}", item.roleId, item.point, index) }
    val geometry: List<PlayerGeometry> = solution.curves.mapIndexed { index, curve ->
        QuadraticCurveGeometry(
            "generated-curve:$index", "point:${curve.startRoleId}", "point:${curve.endRoleId}", curve.recommendedControl, "generated",
            curve.boundaryKind ?: boundaryKindForRole(curve.semanticRole), curve.compositionSiteId, curve.semanticRole, curve.fieldBoundary,
        )
    } + solution.invariants.mapIndexed { index, invariant ->
        InvariantHorizontalGeometry("generated-horizontal:$index", "point:${invariant.startRoleId}", "point:${invariant.endRoleId}", invariant.interiorRoleIds.map { "point:$it" }, invariant.temperatureCelsius, emptyList(), "generated")
    }
    return GeneratedGeometry(points, geometry)
}

data class FieldClassification(val role: String, val phases: List<String>, val texture: String? = null)
fun deriveExpectedFields(
    solution: HiddenSolution,
    classify: (LogicalPoint, Set<String>) -> FieldClassification,
    expectedCount: Int? = null,
): List<ExpectedFieldSpec> {
    val generated = generatedGeometry(solution)
    val fields = extractFaces(generated.points, generated.geometry).map { cell ->
        val match = classify(cell.labelPoint, cell.boundary.map { it.geometryId }.toSet())
        ExpectedFieldSpec(match.role, match.phases, witnessPoint = cell.labelPoint, texture = match.texture)
    }
    require(expectedCount == null || fields.size == expectedCount) {
        "${solution.puzzleId} produced ${fields.size} fields (${fields.joinToString { it.role }}); expected $expectedCount."
    }
    return fields
}

private val SUBSCRIPT_DIGITS = mapOf('0' to '₀', '1' to '₁', '2' to '₂', '3' to '₃', '4' to '₄', '5' to '₅', '6' to '₆', '7' to '₇', '8' to '₈', '9' to '₉')
private val GREEK_INTERMEDIATE_SYMBOLS = listOf("γ", "δ", "ε", "ζ", "η", "θ", "κ", "λ", "μ", "ν", "ξ", "ο")
private fun formulaTerms(formula: String): List<Pair<String, Int>> {
    val regex = Regex("([A-Z][a-z]?)(\\d*)")
    val terms = regex.findAll(formula).map { it.groupValues[1] to (it.groupValues[2].takeIf(String::isNotEmpty)?.toInt() ?: 1) }.toList()
    require(terms.isNotEmpty() && terms.joinToString("") { it.first + if (it.second == 1) "" else it.second } == formula) { "End-member label $formula is not a chemical formula." }
    return terms
}
private tailrec fun greatestCommonDivisor(a: Int, b: Int): Int = if (b == 0) a else greatestCommonDivisor(b, a % b)
private fun formulaSubscript(value: Int) = if (value == 1) "" else value.toString().map { SUBSCRIPT_DIGITS.getValue(it) }.joinToString("")

fun intermediateFormula(leftFormula: String, rightFormula: String, index: Int, total: Int): String {
    require(total >= 1 && index in 0 until total) { "Intermediate formula index is outside its composition sequence." }
    val ordered = mutableListOf<String>(); val counts = linkedMapOf<String, Int>()
    fun add(formula: String, multiplier: Int) = formulaTerms(formula).forEach { (element, count) -> if (element !in counts) ordered += element; counts[element] = (counts[element] ?: 0) + count * multiplier }
    add(leftFormula, total - index); add(rightFormula, index + 1)
    val divisor = counts.values.reduce(::greatestCommonDivisor)
    return ordered.joinToString("") { it + formulaSubscript(counts.getValue(it) / divisor) }
}

private fun basePhases(compound: Boolean = false): List<PhaseDefinition> = buildList {
    add(PhaseDefinition("L", "L", "Liquid", "liquid", true))
    add(PhaseDefinition("alpha", "α", "Alpha", "terminal-solid", true))
    if (compound) add(PhaseDefinition("gamma", "γ", "Intermediate compound", "line-compound", true, compositionRole = "intermediate", compositionSiteId = "gamma", fixedCompositionBPercent = 50.0))
    add(PhaseDefinition("beta", "β", "Beta", "terminal-solid", true))
}

private fun requiredInvariantsFor(solution: HiddenSolution): List<RequiredInvariantSpec> = solution.invariants.map { invariant ->
    RequiredInvariantSpec(
        invariant.startRoleId, invariant.endRoleId, invariant.interiorRoleIds, invariant.expectedAssemblage, invariant.reactionType,
        invariant.incidence, invariant.reactantPhaseIds, invariant.productPhaseIds, invariant.phaseCompositionRoleIds, invariant.participantNotation,
    )
}

internal fun preparePuzzle(
    seed: UInt,
    difficulty: Difficulty,
    familyLabel: String,
    rawSolution: HiddenSolution,
    phaseInventory: List<PhaseDefinition> = basePhases(rawSolution.points.any { it.roleId == "gamma" || it.roleId.startsWith("gamma-") }),
    endMembers: EndMemberLabels = EndMemberLabels("A", "B"),
): Pair<PuzzleDefinition, HiddenSolution> {
    val phaseById = phaseInventory.associateBy { it.id }
    val curves = rawSolution.curves.map { it.copy(boundaryKind = it.boundaryKind ?: boundaryKindForRole(it.semanticRole)) }
    val invariants = rawSolution.invariants.map { invariant ->
        val roles = listOf(invariant.startRoleId) + invariant.interiorRoleIds + invariant.endRoleId
        require(roles.size == invariant.expectedAssemblage.size) { "${rawSolution.puzzleId} cannot assign invariant phase compositions." }
        val rule = REACTION_RULES.getValue(invariant.reactionType)
        val interior = when (rule.interiorPhaseSelection) {
            "only-liquid" -> invariant.expectedAssemblage.find { phaseById[it]?.kind == "liquid" }
            "only-solid" -> invariant.expectedAssemblage.find { phaseById[it]?.kind != "liquid" }
            else -> invariant.expectedAssemblage[1]
        } ?: error("Cannot identify interior phase for ${invariant.reactionType}")
        val outer = invariant.expectedAssemblage.filter { it != interior }
        val roleMap = mapOf(outer[0] to roles[0], interior to invariant.interiorRoleIds[0], outer[1] to roles.last())
        invariant.copy(
            phaseCompositionRoleIds = roleMap,
            reactantPhaseIds = if (rule.interiorCompositionSide == "reactants") listOf(interior) else outer,
            productPhaseIds = if (rule.interiorCompositionSide == "products") listOf(interior) else outer,
        )
    }
    var solution = rawSolution.copy(curves = curves, invariants = invariants)
    val fixedGroups = phaseInventory.filter { it.kind == "line-compound" }.groupBy { it.compositionSiteId ?: it.compositionGroupId ?: it.id }.map { (id, phases) ->
        val composition = phases.mapNotNull { it.fixedCompositionBPercent }.distinct().singleOrNull()
            ?: curves.find { it.compositionSiteId == id }?.let { curve -> solution.points.find { it.roleId == curve.startRoleId }?.point?.compositionBPercent }
            ?: invariants.firstNotNullOfOrNull { invariant ->
                val roleId = phases.firstNotNullOfOrNull { phase -> invariant.phaseCompositionRoleIds?.get(phase.id) }
                roleId?.let { role -> solution.points.find { it.roleId == role }?.point?.compositionBPercent }
            }
            ?: error("${solution.puzzleId} has no unique fixed composition for $id")
        Triple(id, phases, composition)
    }.sortedBy { it.third }
    val fixedByPhase = fixedGroups.flatMap { (id, phases, composition) ->
        phases.map { phase -> phase.id to phase.copy(compositionGroupId = phase.compositionGroupId ?: id, compositionSiteId = phase.compositionSiteId ?: id, fixedCompositionBPercent = phase.fixedCompositionBPercent ?: composition) }
    }.toMap()
    val fixedNormalized = phaseInventory.map { fixedByPhase[it.id] ?: it }
    val intermediates = fixedGroups.mapIndexed { index, (id, phases, composition) ->
        IntermediateCompositionDefinition(id, intermediateFormula(endMembers.left, endMembers.right, index, fixedGroups.size), composition, phases.map { it.id })
    }
    val pointByRole = solution.points.associate { it.roleId to it.point }
    fun inferredComposition(phaseId: String): Double? = invariants.firstNotNullOfOrNull { invariant ->
        invariant.phaseCompositionRoleIds?.get(phaseId)?.let(pointByRole::get)?.compositionBPercent
    }
    data class NotationSite(val id: String, val phaseIds: List<String>, val composition: Double)
    val notationSites = buildList {
        fixedGroups.forEach { (id, phases, composition) -> add(NotationSite(id, phases.map { it.id }, composition)) }
        fixedNormalized.filter { it.id !in fixedByPhase && (it.kind == "intermediate-solid-solution" || it.compositionRole == "intermediate") }.forEach { phase ->
            val composition = phase.fixedCompositionBPercent ?: inferredComposition(phase.id)
                ?: solution.expectedFields.find { it.expectedAssemblage == listOf(phase.id) }?.witnessPoint?.compositionBPercent
                ?: error("${solution.puzzleId} cannot position intermediate phase ${phase.id} for notation.")
            add(NotationSite(phase.id, listOf(phase.id), composition))
        }
    }.sortedWith(compareBy<NotationSite> { it.composition }.thenBy { it.id })
    require(notationSites.size <= GREEK_INTERMEDIATE_SYMBOLS.size) { "${solution.puzzleId} exhausted the intermediate Greek symbol sequence." }
    val symbolByPhase = buildMap {
        notationSites.forEachIndexed { index, site -> site.phaseIds.forEachIndexed { variant, phaseId -> put(phaseId, GREEK_INTERMEDIATE_SYMBOLS[index] + "′".repeat(variant)) } }
    }
    val intermediateByPhase = intermediates.flatMap { site -> site.phaseIds.map { it to site } }.toMap()
    val normalizedInventory = fixedNormalized.map { phase ->
        val site = intermediateByPhase[phase.id]; val symbol = symbolByPhase[phase.id]
        if (site == null) if (symbol == null) phase else phase.copy(symbol = symbol)
        else {
            val variant = site.phaseIds.indexOf(phase.id)
            phase.copy(symbol = symbol ?: phase.symbol, name = if (variant == 0) "${site.label} intermediate" else "${site.label} intermediate polymorph ${variant + 1}", compositionSiteId = site.id, fixedCompositionBPercent = site.compositionBPercent)
        }
    }
    var puzzle = PuzzleDefinition(
        schemaVersion = "tie-line-labels-3", id = solution.puzzleId, title = familyLabel,
        compositionMinPercentB = 0.0, compositionMaxPercentB = 100.0, temperatureMinCelsius = 0.0, temperatureMaxCelsius = 1100.0,
        endMemberLabels = endMembers, intermediateCompositions = intermediates, phases = normalizedInventory,
        diagramLabels = normalizedInventory.map { DiagramLabelDefinition(it.id, it.symbol, it.name, listOf(it.id), "global-phase", it.id, it.labelEquivalenceGroup) },
        pointRoles = solution.points.map { (roleId, anchor) ->
            PointRoleDefinition(roleId, roleId, "Generated anchor", when {
                anchor.compositionBPercent == 0.0 -> PlacementConstraint.LeftEdge
                anchor.compositionBPercent == 100.0 -> PlacementConstraint.RightEdge
                anchor.temperatureCelsius == 0.0 -> PlacementConstraint.BottomEdge
                else -> PlacementConstraint.FixedTemperature(anchor.temperatureCelsius)
            }, true)
        },
        instructions = buildList {
            add(NumericInstruction("instruction-fields", "Label all ${solution.expectedFields.size} phase fields"))
            add(NumericInstruction("instruction-mode", "${difficulty.replaceFirstChar { it.uppercase() }} · Seed $seed"))
            if (solution.expectedFields.size >= 16) add(NumericInstruction("instruction-zoom", "Drag to pan; pinch or +/− to zoom"))
        },
        permittedTools = listOf("label", "erase"),
        requiredCurves = curves.map { RequiredCurveSpec(it.startRoleId, it.endRoleId, it.semanticRole ?: "phase-boundary", it.boundaryKind ?: "phase-boundary", it.compositionSiteId) },
        requiredInvariants = requiredInvariantsFor(solution), expectedFieldCount = solution.expectedFields.size,
        expectedFields = solution.expectedFields, allowExtraGeometryOnSubmit = false,
    )
    val notation = applyDiagramNotation(puzzle, solution); puzzle = notation.first; solution = notation.second
    return puzzle to solution
}

fun generateSimpleRound(seed: UInt, difficulty: Difficulty = "easy", degenerate: Boolean = false): GeneratedRound {
    val random = SeededRandom(seed)
    val ex = if (degenerate) if (((seed shr 5) and 1u) == 0u) integer(random, 3, 8) else integer(random, 92, 97) else integer(random, 34, 66)
    val et = integer(random, 470, 640, 10); val leftMelt = integer(random, et + 250, 1050, 10); val rightMelt = integer(random, et + 220, 1030, 10)
    var solution = HiddenSolution(
        "${if (degenerate) "degenerate" else "simple"}-eutectic-v3-$seed",
        listOf(
            HiddenPointSolution("a-melt", point(0.0, leftMelt.toDouble())), HiddenPointSolution("b-melt", point(100.0, rightMelt.toDouble())),
            HiddenPointSolution("left-eut", point(0.0, et.toDouble())), HiddenPointSolution("eutectic", point(ex.toDouble(), et.toDouble())), HiddenPointSolution("right-eut", point(100.0, et.toDouble())),
        ),
        listOf(
            SolutionCurve("a-melt", "eutectic", bowedControl(point(ex.toDouble(), et.toDouble()), point(0.0, leftMelt.toDouble())), "liquidus-left"),
            SolutionCurve("b-melt", "eutectic", bowedControl(point(ex.toDouble(), et.toDouble()), point(100.0, rightMelt.toDouble())), "liquidus-right"),
        ),
        listOf(HiddenInvariantSolution("left-eut", "right-eut", listOf("eutectic"), et.toDouble(), listOf("L", "alpha", "beta"), "eutectic")), emptyList(),
    )
    val fields = deriveExpectedFields(solution, { _, boundaries -> when {
        "frame-top" in boundaries -> FieldClassification("liquid", listOf("L"))
        "frame-bottom" in boundaries -> FieldClassification("alpha-beta", listOf("alpha", "beta"))
        "frame-left" in boundaries -> FieldClassification("liquid-alpha", listOf("L", "alpha"))
        else -> FieldClassification("liquid-beta", listOf("L", "beta"))
    } }, 4)
    solution = solution.copy(expectedFields = fields)
    val (puzzle, normalized) = preparePuzzle(seed, difficulty, if (degenerate) "Degenerate eutectic" else "Simple eutectic", solution)
    return GeneratedRound(seed, difficulty, if (degenerate) "degenerate-eutectic" else "simple-eutectic", puzzle, normalized, listOf("eutectic"))
}

fun generateLimitedRound(seed: UInt, difficulty: Difficulty = "normal"): GeneratedRound {
    val random = SeededRandom(seed); val ex = integer(random, 34, 66); val et = integer(random, 480, 650, 10)
    val ax = if (difficulty == "hard") integer(random, 16, minOf(25, ex - 12)) else integer(random, 7, minOf(22, ex - 18))
    val bx = if (difficulty == "hard") integer(random, maxOf(75, ex + 12), 84) else integer(random, maxOf(78, ex + 18), 93)
    val leftMelt = integer(random, et + 260, 1060, 10); val rightMelt = integer(random, et + 210, 1030, 10)
    var solution = HiddenSolution(
        "$difficulty-limited-eutectic-v3-$seed",
        listOf(
            HiddenPointSolution("a-melt", point(0.0, leftMelt.toDouble())), HiddenPointSolution("b-melt", point(100.0, rightMelt.toDouble())),
            HiddenPointSolution("alpha-eut", point(ax.toDouble(), et.toDouble())), HiddenPointSolution("eutectic", point(ex.toDouble(), et.toDouble())), HiddenPointSolution("beta-eut", point(bx.toDouble(), et.toDouble())),
            HiddenPointSolution("alpha-low", point(0.0, 0.0)), HiddenPointSolution("beta-low", point(100.0, 0.0)),
        ),
        listOf(
            SolutionCurve("a-melt", "eutectic", bowedControl(point(ex.toDouble(), et.toDouble()), point(0.0, leftMelt.toDouble())), "liquidus-left"),
            SolutionCurve("b-melt", "eutectic", bowedControl(point(ex.toDouble(), et.toDouble()), point(100.0, rightMelt.toDouble())), "liquidus-right"),
            SolutionCurve("a-melt", "alpha-eut", bowedControl(point(ax.toDouble(), et.toDouble()), point(0.0, leftMelt.toDouble()), .7), "solidus-left"),
            SolutionCurve("b-melt", "beta-eut", bowedControl(point(bx.toDouble(), et.toDouble()), point(100.0, rightMelt.toDouble()), .7), "solidus-right"),
            SolutionCurve("alpha-low", "alpha-eut", point(ax * .18, et * .54), "solvus-left"),
            SolutionCurve("beta-low", "beta-eut", point(bx + (100 - bx) * .82, et * .54), "solvus-right"),
        ),
        listOf(HiddenInvariantSolution("alpha-eut", "beta-eut", listOf("eutectic"), et.toDouble(), listOf("L", "alpha", "beta"), "eutectic")), emptyList(),
    )
    val rules = listOf(
        Triple("liquid", listOf(0, 1), FieldClassification("liquid", listOf("L"))), Triple("liquid-alpha", listOf(0, 2), FieldClassification("liquid-alpha", listOf("L", "alpha"))),
        Triple("liquid-beta", listOf(1, 3), FieldClassification("liquid-beta", listOf("L", "beta"))), Triple("alpha", listOf(2, 4), FieldClassification("alpha", listOf("alpha"), "partial-solubility")),
        Triple("beta", listOf(3, 5), FieldClassification("beta", listOf("beta"), "partial-solubility")), Triple("alpha-beta", listOf(4, 5), FieldClassification("alpha-beta", listOf("alpha", "beta"))),
    )
    solution = solution.copy(expectedFields = deriveExpectedFields(solution, { _, boundaries -> rules.firstOrNull { rule -> rule.second.all { "generated-curve:$it" in boundaries } }?.third ?: error("Limited field not classified") }, 6))
    val (puzzle, normalized) = preparePuzzle(seed, difficulty, "Limited-solubility eutectic", solution)
    return GeneratedRound(seed, difficulty, "limited-eutectic", puzzle, normalized, listOf("eutectic"))
}

fun generateCompleteSolutionRound(
    seed: UInt,
    difficulty: Difficulty = "normal",
    variant: DiagramFamily = "complete-solid-solution",
): GeneratedRound {
    require(variant in setOf("complete-solid-solution", "maximum-melting", "minimum-melting"))
    val random = SeededRandom(seed xor 0x501d501du); val leftMelt = integer(random, 860, 980, 10); val rightMelt = integer(random, 850, 970, 10)
    val points = mutableListOf<HiddenPointSolution>(); val curves = mutableListOf<SolutionCurve>()
    if (variant == "complete-solid-solution") {
        points += HiddenPointSolution("a-melt", point(0.0, leftMelt.toDouble())); points += HiddenPointSolution("b-melt", point(100.0, rightMelt.toDouble()))
        curves += SolutionCurve("a-melt", "b-melt", point(50.0, maxOf(leftMelt, rightMelt) + 90.0), "complete-solution-liquidus", "liquidus")
        curves += SolutionCurve("a-melt", "b-melt", point(50.0, minOf(leftMelt, rightMelt) - 190.0), "complete-solution-solidus", "solidus")
    } else {
        val x = integer(random, 38, 62); val temperature = if (variant == "maximum-melting") minOf(1090, maxOf(leftMelt, rightMelt) + integer(random, 90, 160, 10)) else minOf(leftMelt, rightMelt) - integer(random, 170, 250, 10)
        points += listOf(HiddenPointSolution("a-melt", point(0.0, leftMelt.toDouble())), HiddenPointSolution("melting-extremum", point(x.toDouble(), temperature.toDouble())), HiddenPointSolution("b-melt", point(100.0, rightMelt.toDouble())))
        val leftX = x / 2.0; val rightX = (x + 100) / 2.0; val leftT = (leftMelt + temperature) / 2.0; val rightT = (rightMelt + temperature) / 2.0
        curves += listOf(
            SolutionCurve("a-melt", "melting-extremum", point(leftX, leftT + 55), "$variant-liquidus-left", "liquidus"),
            SolutionCurve("melting-extremum", "b-melt", point(rightX, rightT + 55), "$variant-liquidus-right", "liquidus"),
            SolutionCurve("a-melt", "melting-extremum", point(leftX, leftT - 55), "$variant-solidus-left", "solidus"),
            SolutionCurve("melting-extremum", "b-melt", point(rightX, rightT - 55), "$variant-solidus-right", "solidus"),
        )
    }
    var solution = HiddenSolution("$difficulty-$variant-v1-$seed", points, curves, emptyList(), emptyList())
    solution = solution.copy(expectedFields = deriveExpectedFields(solution, { _, boundaries ->
        if ("frame-top" in boundaries) FieldClassification("liquid", listOf("L"))
        else {
            val lens = if (variant == "complete-solid-solution") "generated-curve:0" in boundaries && "generated-curve:1" in boundaries
            else ("generated-curve:0" in boundaries && "generated-curve:2" in boundaries) || ("generated-curve:1" in boundaries && "generated-curve:3" in boundaries)
            if (lens) FieldClassification("liquid-solid-solution", listOf("L", "alpha")) else FieldClassification("solid-solution", listOf("alpha"), "complete-solid-solution")
        }
    }, if (variant == "complete-solid-solution") 3 else 4))
    val inventory = listOf(
        PhaseDefinition("L", "L", "Liquid", "liquid", true),
        PhaseDefinition("alpha", "α", "Complete solid solution", "terminal-solid", true, phaseFamilyId = "complete-solution", compositionRole = "complete-range"),
    )
    val title = when (variant) { "maximum-melting" -> "Maximum-melting solid solution"; "minimum-melting" -> "Minimum-melting solid solution"; else -> "Complete solid solution" }
    val (puzzle, normalized) = preparePuzzle(seed, difficulty, title, solution, inventory)
    return GeneratedRound(seed, difficulty, variant, puzzle, normalized)
}

fun generateSolidMiscibilityRound(seed: UInt, difficulty: Difficulty = "normal", includeSpinodal: Boolean = false): GeneratedRound {
    val random = SeededRandom(seed xor 0x5011d6a9u); val leftMelt = integer(random, 900, 1020, 10); val rightMelt = integer(random, 880, 1000, 10)
    val leftX = integer(random, 16, 25); val rightX = integer(random, 75, 84); val criticalX = integer(random, 43, 57); val criticalT = integer(random, 330, 470, 10)
    val points = mutableListOf(
        HiddenPointSolution("a-melt", point(0.0, leftMelt.toDouble())), HiddenPointSolution("b-melt", point(100.0, rightMelt.toDouble())),
        HiddenPointSolution("solid-solvus-left", point(leftX.toDouble(), 0.0)), HiddenPointSolution("solid-consolute", point(criticalX.toDouble(), criticalT.toDouble())), HiddenPointSolution("solid-solvus-right", point(rightX.toDouble(), 0.0)),
    )
    val curves = mutableListOf(
        SolutionCurve("a-melt", "b-melt", point(50.0, maxOf(leftMelt, rightMelt) + 80.0), "complete-solution-liquidus", "liquidus"),
        SolutionCurve("a-melt", "b-melt", point(50.0, minOf(leftMelt, rightMelt) - 180.0), "complete-solution-solidus", "solidus"),
        SolutionCurve("solid-solvus-left", "solid-consolute", bowedControl(point(leftX.toDouble(), 0.0), point(criticalX.toDouble(), criticalT.toDouble()), 1.0, .32), "solid-miscibility-left", "miscibility-gap"),
        SolutionCurve("solid-consolute", "solid-solvus-right", bowedControl(point(rightX.toDouble(), 0.0), point(criticalX.toDouble(), criticalT.toDouble()), 1.0, .32), "solid-miscibility-right", "miscibility-gap"),
    )
    if (includeSpinodal) {
        val innerLeft = leftX + (criticalX - leftX) * .46; val innerRight = rightX - (rightX - criticalX) * .46
        points += HiddenPointSolution("solid-spinodal-left", point(innerLeft, 0.0)); points += HiddenPointSolution("solid-spinodal-right", point(innerRight, 0.0))
        curves += SolutionCurve("solid-spinodal-left", "solid-consolute", bowedControl(point(innerLeft, 0.0), point(criticalX.toDouble(), criticalT.toDouble()), 1.0, .32), "spinodal-left", "stability-guide", fieldBoundary = false)
        curves += SolutionCurve("solid-consolute", "solid-spinodal-right", bowedControl(point(innerRight, 0.0), point(criticalX.toDouble(), criticalT.toDouble()), 1.0, .32), "spinodal-right", "stability-guide", fieldBoundary = false)
    }
    var solution = HiddenSolution("$difficulty-solid-${if (includeSpinodal) "spinodal" else "miscibility-gap"}-v1-$seed", points, curves, emptyList(), emptyList())
    solution = solution.copy(expectedFields = deriveExpectedFields(solution, { label, boundaries -> when {
        "frame-top" in boundaries -> FieldClassification("liquid", listOf("L"))
        "generated-curve:0" in boundaries && "generated-curve:1" in boundaries -> FieldClassification("liquid-solid", listOf("L", "alpha"))
        else -> {
            val sideWidth = if (label.compositionBPercent <= criticalX) criticalX - leftX else rightX - criticalX
            val normalized = if (sideWidth > 0) kotlin.math.abs(label.compositionBPercent - criticalX) / sideWidth else 2.0
            val below = label.compositionBPercent > leftX && label.compositionBPercent < rightX && label.temperatureCelsius < criticalT * (1 - normalized * normalized)
            if (below) FieldClassification("solid-miscibility-gap", listOf("alpha", "beta"), "partial-solubility") else FieldClassification("homogeneous-solid-solution", listOf("alpha"), "partial-solubility")
        }
    } }, 4))
    val inventory = listOf(
        PhaseDefinition("L", "L", "Liquid", "liquid", true),
        PhaseDefinition("alpha", "α₁", "Alpha-rich solid-solution composition", "terminal-solid", true, phaseFamilyId = "solid-solution"),
        PhaseDefinition("beta", "α₂", "Beta-rich solid-solution composition", "terminal-solid", true, phaseFamilyId = "solid-solution"),
    )
    val family = if (includeSpinodal) "solid-spinodal" else "solid-miscibility-gap"
    val (puzzle, normalized) = preparePuzzle(seed, difficulty, if (includeSpinodal) "Solid spinodal inside a miscibility gap" else "Solid miscibility gap", solution, inventory)
    return GeneratedRound(seed, difficulty, family, puzzle, normalized, criticalPointCount = 1)
}

fun generateCompoundRound(seed: UInt, difficulty: Difficulty = "hard"): GeneratedRound {
    val random = SeededRandom(seed); val gx = 50; val e1x = integer(random, 20, gx - 13); val e2x = integer(random, gx + 13, 82)
    val e1t = integer(random, 430, 520, 10); val e2t = e1t + integer(random, 50, 100, 10); val leftMelt = integer(random, e1t + 330, 1050, 10); val rightMelt = integer(random, e2t + 250, 1040, 10)
    val peak = integer(random, maxOf(leftMelt, rightMelt) - 60, 1070, 10)
    var solution = HiddenSolution(
        "$difficulty-compound-eutectic-v3-$seed",
        listOf(
            HiddenPointSolution("a-melt", point(0.0, leftMelt.toDouble())), HiddenPointSolution("b-melt", point(100.0, rightMelt.toDouble())),
            HiddenPointSolution("gamma-peak", point(gx.toDouble(), peak.toDouble())), HiddenPointSolution("gamma-low", point(gx.toDouble(), 0.0)),
            HiddenPointSolution("left-e1", point(0.0, e1t.toDouble())), HiddenPointSolution("e1", point(e1x.toDouble(), e1t.toDouble())), HiddenPointSolution("gamma-e1", point(gx.toDouble(), e1t.toDouble())),
            HiddenPointSolution("gamma-e2", point(gx.toDouble(), e2t.toDouble())), HiddenPointSolution("e2", point(e2x.toDouble(), e2t.toDouble())), HiddenPointSolution("right-e2", point(100.0, e2t.toDouble())),
        ),
        listOf(
            SolutionCurve("a-melt", "e1", bowedControl(point(e1x.toDouble(), e1t.toDouble()), point(0.0, leftMelt.toDouble())), "liquidus-alpha", "liquidus"),
            SolutionCurve("gamma-peak", "e1", bowedControl(point(e1x.toDouble(), e1t.toDouble()), point(gx.toDouble(), peak.toDouble()), 1.0), "liquidus-gamma-left", "liquidus"),
            SolutionCurve("gamma-peak", "e2", bowedControl(point(e2x.toDouble(), e2t.toDouble()), point(gx.toDouble(), peak.toDouble()), 1.0), "liquidus-gamma-right", "liquidus"),
            SolutionCurve("b-melt", "e2", bowedControl(point(e2x.toDouble(), e2t.toDouble()), point(100.0, rightMelt.toDouble())), "liquidus-beta", "liquidus"),
            SolutionCurve("gamma-low", "gamma-e1", point(gx.toDouble(), e1t / 2.0), "compound-line-low", "line-compound", "gamma"),
            SolutionCurve("gamma-e1", "gamma-e2", point(gx.toDouble(), (e1t + e2t) / 2.0), "compound-line-mid", "line-compound", "gamma"),
            SolutionCurve("gamma-e2", "gamma-peak", point(gx.toDouble(), (e2t + peak) / 2.0), "compound-line-high", "line-compound", "gamma"),
        ),
        listOf(
            HiddenInvariantSolution("left-e1", "gamma-e1", listOf("e1"), e1t.toDouble(), listOf("L", "alpha", "gamma"), "eutectic"),
            HiddenInvariantSolution("gamma-e2", "right-e2", listOf("e2"), e2t.toDouble(), listOf("L", "gamma", "beta"), "eutectic"),
        ), emptyList(),
    )
    solution = solution.copy(expectedFields = deriveExpectedFields(solution, { label, boundaries -> when {
        "frame-top" in boundaries -> FieldClassification("liquid", listOf("L"))
        label.compositionBPercent < gx && label.temperatureCelsius < e1t -> FieldClassification("alpha-gamma", listOf("alpha", "gamma"))
        label.compositionBPercent > gx && label.temperatureCelsius < e2t -> FieldClassification("gamma-beta", listOf("gamma", "beta"))
        label.compositionBPercent < gx && label.compositionBPercent < e1x -> FieldClassification("liquid-alpha", listOf("L", "alpha"))
        label.compositionBPercent < gx -> FieldClassification("liquid-gamma-left", listOf("L", "gamma"))
        label.compositionBPercent < e2x -> FieldClassification("liquid-gamma-right", listOf("L", "gamma"))
        else -> FieldClassification("liquid-beta", listOf("L", "beta"))
    } }, 7))
    val inventory = basePhases(true)
    val (puzzle, normalized) = preparePuzzle(seed, difficulty, "Congruently melting compound with two eutectics", solution, inventory)
    return GeneratedRound(seed, difficulty, "compound-double-eutectic", puzzle, normalized, listOf("eutectic", "eutectic"), intermediatePhaseCount = 1)
}

fun generateIncongruentCompoundRound(seed: UInt, difficulty: Difficulty = "easy"): GeneratedRound {
    val random = SeededRandom(seed xor 0x7f4a11u); val gx = 50; val ex = integer(random, 16, gx - 14); val px = integer(random, ex + 7, gx - 6)
    val eutecticT = integer(random, 390, 480, 10); val peritecticT = eutecticT + integer(random, 150, 240, 10); val leftMelt = integer(random, peritecticT + 210, 1040, 10); val rightMelt = integer(random, peritecticT + 170, 1020, 10)
    var solution = HiddenSolution(
        "$difficulty-peritectic-compound-v3-$seed",
        listOf(
            HiddenPointSolution("a-melt", point(0.0, leftMelt.toDouble())), HiddenPointSolution("b-melt", point(100.0, rightMelt.toDouble())),
            HiddenPointSolution("left-eut", point(0.0, eutecticT.toDouble())), HiddenPointSolution("eutectic", point(ex.toDouble(), eutecticT.toDouble())), HiddenPointSolution("gamma-eut", point(gx.toDouble(), eutecticT.toDouble())),
            HiddenPointSolution("gamma-low", point(gx.toDouble(), 0.0)), HiddenPointSolution("gamma-peritectic", point(gx.toDouble(), peritecticT.toDouble())),
            HiddenPointSolution("peritectic", point(px.toDouble(), peritecticT.toDouble())), HiddenPointSolution("right-peritectic", point(100.0, peritecticT.toDouble())),
        ),
        listOf(
            SolutionCurve("a-melt", "eutectic", bowedControl(point(ex.toDouble(), eutecticT.toDouble()), point(0.0, leftMelt.toDouble())), "liquidus-alpha", "liquidus"),
            SolutionCurve("eutectic", "peritectic", bowedControl(point(ex.toDouble(), eutecticT.toDouble()), point(px.toDouble(), peritecticT.toDouble()), .72), "liquidus-gamma", "liquidus"),
            SolutionCurve("peritectic", "b-melt", bowedControl(point(px.toDouble(), peritecticT.toDouble()), point(100.0, rightMelt.toDouble())), "liquidus-beta", "liquidus"),
            SolutionCurve("gamma-low", "gamma-eut", point(gx.toDouble(), eutecticT / 2.0), "compound-line-low", "line-compound", "gamma"),
            SolutionCurve("gamma-eut", "gamma-peritectic", point(gx.toDouble(), (eutecticT + peritecticT) / 2.0), "compound-line-high", "line-compound", "gamma"),
        ),
        listOf(
            HiddenInvariantSolution("left-eut", "gamma-eut", listOf("eutectic"), eutecticT.toDouble(), listOf("L", "alpha", "gamma"), "eutectic"),
            HiddenInvariantSolution("peritectic", "right-peritectic", listOf("gamma-peritectic"), peritecticT.toDouble(), listOf("L", "gamma", "beta"), "peritectic"),
        ), emptyList(),
    )
    solution = solution.copy(expectedFields = deriveExpectedFields(solution, { label, boundaries -> when {
        "frame-top" in boundaries -> FieldClassification("liquid", listOf("L"))
        label.compositionBPercent < gx && label.temperatureCelsius < eutecticT -> FieldClassification("alpha-gamma", listOf("alpha", "gamma"))
        label.compositionBPercent < gx && label.compositionBPercent < ex -> FieldClassification("liquid-alpha", listOf("L", "alpha"))
        label.compositionBPercent < gx -> FieldClassification("liquid-gamma-left", listOf("L", "gamma"))
        label.temperatureCelsius < peritecticT -> FieldClassification("gamma-beta", listOf("gamma", "beta"))
        label.compositionBPercent < px -> FieldClassification("liquid-gamma-right", listOf("L", "gamma"))
        else -> FieldClassification("liquid-beta", listOf("L", "beta"))
    } }, 6))
    val inventory = basePhases(true).map { if (it.id == "gamma") it.copy(intermediateThermalMode = "incongruent") else it }
    val (puzzle, normalized) = preparePuzzle(seed, difficulty, "Incongruent compound with peritectic", solution, inventory)
    return GeneratedRound(seed, difficulty, "peritectic", puzzle, normalized, listOf("eutectic", "peritectic"), intermediatePhaseCount = 1)
}
