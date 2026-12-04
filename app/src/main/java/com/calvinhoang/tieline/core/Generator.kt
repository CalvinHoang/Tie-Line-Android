package com.calvinhoang.tieline.core

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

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
private val GREEK_INTERMEDIATE_SYMBOLS = listOf("γ", "δ", "ε", "ζ", "η", "θ", "ι", "κ", "λ", "μ", "ν", "ξ", "ο")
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
    if (compound) add(PhaseDefinition("gamma", "γ", "Intermediate compound", "line-compound", true, compositionSiteId = "gamma", fixedCompositionBPercent = 50.0))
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
        phases.map { phase -> phase.id to phase.copy(compositionSiteId = phase.compositionSiteId ?: id, fixedCompositionBPercent = phase.fixedCompositionBPercent ?: composition) }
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
        curves += SolutionCurve("a-melt", "b-melt", point(50.0, maxOf(leftMelt, rightMelt) + 90.0), "complete-solution-liquidus")
        curves += SolutionCurve("a-melt", "b-melt", point(50.0, minOf(leftMelt, rightMelt) - 190.0), "complete-solution-solidus")
    } else {
        val x = integer(random, 38, 62); val temperature = if (variant == "maximum-melting") minOf(1090, maxOf(leftMelt, rightMelt) + integer(random, 90, 160, 10)) else minOf(leftMelt, rightMelt) - integer(random, 170, 250, 10)
        points += listOf(HiddenPointSolution("a-melt", point(0.0, leftMelt.toDouble())), HiddenPointSolution("melting-extremum", point(x.toDouble(), temperature.toDouble())), HiddenPointSolution("b-melt", point(100.0, rightMelt.toDouble())))
        val leftX = x / 2.0; val rightX = (x + 100) / 2.0; val leftT = (leftMelt + temperature) / 2.0; val rightT = (rightMelt + temperature) / 2.0
        curves += listOf(
            SolutionCurve("a-melt", "melting-extremum", point(leftX, leftT + 55), "$variant-liquidus-left"),
            SolutionCurve("melting-extremum", "b-melt", point(rightX, rightT + 55), "$variant-liquidus-right"),
            SolutionCurve("a-melt", "melting-extremum", point(leftX, leftT - 55), "$variant-solidus-left"),
            SolutionCurve("melting-extremum", "b-melt", point(rightX, rightT - 55), "$variant-solidus-right"),
        )
    }
    var solution = HiddenSolution("$difficulty-$variant-v1-$seed", points, curves, emptyList(), emptyList())
    solution = solution.copy(expectedFields = deriveExpectedFields(solution, { _, boundaries ->
        if ("frame-top" in boundaries) FieldClassification("liquid", listOf("L"))
        else {
            val lens = if (variant == "complete-solid-solution") "generated-curve:0" in boundaries && "generated-curve:1" in boundaries
            else ("generated-curve:0" in boundaries && "generated-curve:2" in boundaries) || ("generated-curve:1" in boundaries && "generated-curve:3" in boundaries)
            if (lens) FieldClassification("liquid-solid-solution", listOf("L", "alpha")) else FieldClassification("solid-solution", listOf("alpha"), "partial-solubility")
        }
    }, if (variant == "complete-solid-solution") 3 else 4))
    val inventory = listOf(
        PhaseDefinition("L", "L", "Liquid", "liquid", true),
        PhaseDefinition("alpha", "α", "Complete solid solution", "terminal-solid", true),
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
        SolutionCurve("solid-solvus-left", "solid-consolute", bowedControl(point(leftX.toDouble(), 0.0), point(criticalX.toDouble(), criticalT.toDouble()), 1.0, .32), "solid-miscibility-left"),
        SolutionCurve("solid-consolute", "solid-solvus-right", bowedControl(point(rightX.toDouble(), 0.0), point(criticalX.toDouble(), criticalT.toDouble()), 1.0, .32), "solid-miscibility-right"),
    )
    if (includeSpinodal) {
        val innerLeft = leftX + (criticalX - leftX) * .46; val innerRight = rightX - (rightX - criticalX) * .46
        points += HiddenPointSolution("solid-spinodal-left", point(innerLeft, 0.0)); points += HiddenPointSolution("solid-spinodal-right", point(innerRight, 0.0))
        curves += SolutionCurve("solid-spinodal-left", "solid-consolute", bowedControl(point(innerLeft, 0.0), point(criticalX.toDouble(), criticalT.toDouble()), 1.0, .32), "solid-spinodal-left", fieldBoundary = false)
        curves += SolutionCurve("solid-consolute", "solid-spinodal-right", bowedControl(point(innerRight, 0.0), point(criticalX.toDouble(), criticalT.toDouble()), 1.0, .32), "solid-spinodal-right", fieldBoundary = false)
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
        PhaseDefinition("alpha", "α₁", "Alpha-rich solid-solution composition", "terminal-solid", true),
        PhaseDefinition("beta", "α₂", "Beta-rich solid-solution composition", "terminal-solid", true),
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
    val inventory = basePhases(true)
    val (puzzle, normalized) = preparePuzzle(seed, difficulty, "Incongruent compound with peritectic", solution, inventory)
    return GeneratedRound(seed, difficulty, "peritectic", puzzle, normalized, listOf("eutectic", "peritectic"), intermediatePhaseCount = 1)
}

// --- Advanced kernel families (ported from the same src/domain/generator.ts) ---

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
        "$difficulty-monotectic-v4-$seed",
        listOf(
            HiddenPointSolution("dome-left", point(domeLeftX.toDouble(), invariantT.toDouble())), HiddenPointSolution("dome-peak", point(domePeakX.toDouble(), domePeakT.toDouble())),
            HiddenPointSolution("monotectic", point(parentLiquidX.toDouble(), invariantT.toDouble())), HiddenPointSolution("alpha-invariant", point(100.0, invariantT.toDouble())),
            HiddenPointSolution("alpha-melt", point(100.0, alphaMeltT.toDouble())), HiddenPointSolution("beta-melt", point(0.0, betaMeltT.toDouble())),
            HiddenPointSolution("beta-eutectic", point(0.0, eutecticT.toDouble())), HiddenPointSolution("lower-eutectic", point(eutecticX.toDouble(), eutecticT.toDouble())), HiddenPointSolution("alpha-eutectic", point(100.0, eutecticT.toDouble())),
        ),
        listOf(
            SolutionCurve("dome-left", "dome-peak", bowedControl(point(domeLeftX.toDouble(), invariantT.toDouble()), point(domePeakX.toDouble(), domePeakT.toDouble()), 1.0, .32), "liquid-immiscibility-left"),
            SolutionCurve("dome-peak", "monotectic", bowedControl(point(parentLiquidX.toDouble(), invariantT.toDouble()), point(domePeakX.toDouble(), domePeakT.toDouble()), 1.0, .32), "liquid-immiscibility-right"),
            SolutionCurve("monotectic", "alpha-melt", bowedControl(point(parentLiquidX.toDouble(), invariantT.toDouble()), point(100.0, alphaMeltT.toDouble())), "liquidus-alpha"),
            SolutionCurve("beta-melt", "lower-eutectic", bowedControl(point(eutecticX.toDouble(), eutecticT.toDouble()), point(0.0, betaMeltT.toDouble()), .72), "liquidus-beta"),
        ),
        listOf(
            HiddenInvariantSolution("dome-left", "alpha-invariant", listOf("monotectic"), invariantT.toDouble(), listOf("L2", "L1", "alpha"), "monotectic", InvariantIncidence(listOf(listOf("L1", "L2"), listOf("L", "alpha")), listOf(listOf("L2", "alpha")))),
            HiddenInvariantSolution("beta-eutectic", "alpha-eutectic", listOf("lower-eutectic"), eutecticT.toDouble(), listOf("L2", "beta", "alpha"), "eutectic"),
        ), emptyList(),
    )
    solution = solution.copy(expectedFields = deriveExpectedFields(solution, { label, boundaries -> when {
        "frame-top" in boundaries -> FieldClassification("liquid", listOf("L"))
        listOf(0, 1).all { "generated-curve:$it" in boundaries } -> FieldClassification("L1-L2", listOf("L1", "L2"))
        "frame-bottom" in boundaries -> FieldClassification("beta-alpha", listOf("beta", "alpha"))
        listOf(3).all { "generated-curve:$it" in boundaries } && label.compositionBPercent < eutecticX -> FieldClassification("L2-beta", listOf("L2", "beta"))
        label.temperatureCelsius < invariantT -> FieldClassification("L2-alpha", listOf("L2", "alpha"))
        else -> FieldClassification("L-alpha", listOf("L", "alpha"))
    } }, 6))
    val phases = listOf(
        PhaseDefinition("L", "L", "Homogeneous liquid", "liquid", true, phaseFamilyId = "liquid-solution"),
        PhaseDefinition("L1", "L₁", "Parent liquid", "liquid", true, phaseFamilyId = "liquid-solution"),
        PhaseDefinition("L2", "L₂", "Second liquid", "liquid", true, phaseFamilyId = "liquid-solution"),
        PhaseDefinition("beta", "β", "Beta", "terminal-solid", true), PhaseDefinition("alpha", "α", "Alpha", "terminal-solid", true),
    )
    val (puzzle, normalized) = preparePuzzle(seed, difficulty, "Liquid immiscibility with monotectic reaction", solution, phases)
    return GeneratedRound(seed, difficulty, "monotectic", puzzle, normalized, listOf("monotectic", "eutectic"), criticalPointCount = 3)
}

// --- Composed kernel families (ported from the same src/domain/generator.ts) ---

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
    require(reactionType == "eutectoid" || reactionType == "monotectoid" || reactionType == "metatectic")
    val random = SeededRandom(seed xor when (reactionType) { "eutectoid" -> 0x319bb1u; "monotectoid" -> 0x61ac43u; else -> 0x7e21d9u })
    val parentX = integer(random, 44, 56); val leftX = integer(random, 16, parentX - 18); val rightX = integer(random, parentX + 18, 84)
    val invariantT = integer(random, 300, 430, 10); val transusT = invariantT + integer(random, 180, 250, 10)
    val aMelt = integer(random, transusT + 260, 1040, 10); val bMelt = integer(random, transusT + 240, 1020, 10)
    val leftProduct = if (reactionType == "monotectoid") "delta" else "alpha"; val rightProduct = if (reactionType == "metatectic") "L" else "beta"
    val points = mutableListOf(
        HiddenPointSolution("a-melt", point(0.0, aMelt.toDouble())), HiddenPointSolution("b-melt", point(100.0, bMelt.toDouble())),
        HiddenPointSolution("parent-left", point(0.0, transusT.toDouble())), HiddenPointSolution("parent-right", point(100.0, transusT.toDouble())),
        HiddenPointSolution("left-product-invariant", point(leftX.toDouble(), invariantT.toDouble())), HiddenPointSolution("parent-invariant", point(parentX.toDouble(), invariantT.toDouble())), HiddenPointSolution("right-product-invariant", point(rightX.toDouble(), invariantT.toDouble())),
        HiddenPointSolution("left-product-low", point(0.0, 0.0)), HiddenPointSolution("right-product-low", point(100.0, 0.0)),
    )
    val curves = mutableListOf(
        SolutionCurve("a-melt", "b-melt", point(50.0, minOf(1080.0, maxOf(aMelt, bMelt) + 60.0)), "complete-solution-liquidus", "liquidus"),
        SolutionCurve("a-melt", "b-melt", point(50.0, maxOf(transusT + 80.0, minOf(aMelt, bMelt) - 180.0)), "complete-solution-solidus", "solidus"),
        SolutionCurve("parent-left", "parent-invariant", point(parentX * .42, transusT - 40.0), "$reactionType-parent-left", "solvus"),
        SolutionCurve("parent-invariant", "parent-right", point(parentX + (100 - parentX) * .58, transusT - 40.0), "$reactionType-parent-right", "solvus"),
        SolutionCurve("parent-left", "left-product-invariant", point(leftX * .5, transusT - 75.0), "$reactionType-left-product-upper", "solvus"),
        SolutionCurve("right-product-invariant", "parent-right", point(rightX + (100 - rightX) * .5, transusT - 75.0), "$reactionType-right-product-upper", "solvus"),
        SolutionCurve("left-product-low", "left-product-invariant", point(leftX * .25, invariantT * .5), "$reactionType-product-left", "solvus"),
        SolutionCurve("right-product-invariant", "right-product-low", point(rightX + (100 - rightX) * .75, invariantT * .5), "$reactionType-product-right", "solvus"),
    )
    val invariants = mutableListOf(
        HiddenInvariantSolution("left-product-invariant", "right-product-invariant", listOf("parent-invariant"), invariantT.toDouble(), listOf(leftProduct, "gamma", rightProduct), reactionType),
    )
    if (reactionType == "metatectic") {
        val eutT = invariantT - integer(random, 120, 180, 10)
        val eutX = integer(random, parentX + 8, rightX - 6)
        val alphaX = maxOf(4, leftX - 6)
        val betaMeltT = integer(random, eutT + 50, invariantT - 40, 10)
        points.removeAll { it.roleId == "right-product-low" }
        points += listOf(
            HiddenPointSolution("alpha-lower-eutectic", point(alphaX.toDouble(), eutT.toDouble())),
            HiddenPointSolution("lower-eutectic", point(eutX.toDouble(), eutT.toDouble())),
            HiddenPointSolution("beta-lower-eutectic", point(100.0, eutT.toDouble())),
            HiddenPointSolution("beta-melt", point(100.0, betaMeltT.toDouble())),
        )
        while (curves.size > 6) curves.removeAt(curves.size - 1)
        curves += listOf(
            SolutionCurve("left-product-low", "alpha-lower-eutectic", point(alphaX * .25, eutT * .5), "metatectic-alpha-solvus-low", "solvus"),
            SolutionCurve("alpha-lower-eutectic", "left-product-invariant", point((alphaX + leftX) / 2.0, (eutT + invariantT) / 2.0), "metatectic-alpha-solvus-high", "solvus"),
            SolutionCurve("right-product-invariant", "lower-eutectic", bowedControl(point(eutX.toDouble(), eutT.toDouble()), point(rightX.toDouble(), invariantT.toDouble()), .72), "metatectic-liquidus-alpha", "liquidus"),
            SolutionCurve("beta-melt", "lower-eutectic", bowedControl(point(eutX.toDouble(), eutT.toDouble()), point(100.0, betaMeltT.toDouble()), .72), "metatectic-liquidus-beta", "liquidus"),
        )
        invariants += HiddenInvariantSolution("alpha-lower-eutectic", "beta-lower-eutectic", listOf("lower-eutectic"), eutT.toDouble(), listOf("L", "alpha", "beta"), "eutectic")
    }
    var solution = HiddenSolution("$difficulty-$reactionType-complete-v1-$seed", points, curves, invariants, emptyList())
    solution = solution.copy(expectedFields = deriveExpectedFields(solution, { _, boundaries -> when {
        "frame-top" in boundaries -> FieldClassification("liquid", listOf("L"))
        listOf(0, 1).all { "generated-curve:$it" in boundaries } -> FieldClassification("liquid-parent", listOf("L", "gamma"))
        listOf(2, 3).all { "generated-curve:$it" in boundaries } -> FieldClassification("parent", listOf("gamma"), "partial-solubility")
        reactionType == "metatectic" -> when {
            listOf(4, 7).all { "generated-curve:$it" in boundaries } -> FieldClassification("left-product", listOf("alpha"), "partial-solubility")
            listOf(7, 8).all { "generated-curve:$it" in boundaries } -> FieldClassification("metatectic-products", listOf("alpha", "L"))
            listOf(5, 8).all { "generated-curve:$it" in boundaries } -> FieldClassification("reentrant-liquid", listOf("L"))
            "generated-curve:9" in boundaries && "frame-right" in boundaries -> FieldClassification("liquid-beta", listOf("L", "beta"))
            "generated-curve:6" in boundaries && "frame-bottom" in boundaries -> FieldClassification("alpha-beta", listOf("alpha", "beta"))
            listOf(2, 4).all { "generated-curve:$it" in boundaries } -> FieldClassification("left-product-parent", listOf("alpha", "gamma"))
            listOf(3, 5).all { "generated-curve:$it" in boundaries } -> FieldClassification("parent-right-product", listOf("gamma", "L"))
            else -> error("Metatectic field could not be classified.")
        }
        listOf(4, 6).all { "generated-curve:$it" in boundaries } -> FieldClassification("left-product", listOf(leftProduct), "partial-solubility")
        listOf(5, 7).all { "generated-curve:$it" in boundaries } -> FieldClassification("right-product", listOf(rightProduct), "partial-solubility")
        listOf(6, 7).all { "generated-curve:$it" in boundaries } -> FieldClassification("products", listOf(leftProduct, rightProduct))
        listOf(2, 4).all { "generated-curve:$it" in boundaries } -> FieldClassification("left-product-parent", listOf(leftProduct, "gamma"))
        listOf(3, 5).all { "generated-curve:$it" in boundaries } -> FieldClassification("parent-right-product", listOf("gamma", rightProduct))
        else -> error("$reactionType field could not be classified")
    } }, if (reactionType == "metatectic") 10 else 8))
    val phases = listOf(
        PhaseDefinition("L", "L", "Liquid", "liquid", true),
        if (reactionType == "monotectoid") PhaseDefinition("delta", "α₂", "Product solid solution", "intermediate-solid-solution", true, phaseFamilyId = "alpha-solution") else PhaseDefinition("alpha", "α", "Left product solid solution", "terminal-solid", true),
        PhaseDefinition("gamma", if (reactionType == "monotectoid") "α₁" else "γ", "Parent solid solution", "intermediate-solid-solution", true, phaseFamilyId = if (reactionType == "monotectoid") "alpha-solution" else "parent-solution"),
        PhaseDefinition("beta", "β", "Right product solid solution", "terminal-solid", true),
    )
    val title = "${REACTION_RULES.getValue(reactionType).title} in a complete melting system · ${REACTION_RULES.getValue(reactionType).coolingEquation}"
    val prepared = preparePuzzle(seed, difficulty, title, solution, phases)
    return GeneratedRound(seed, difficulty, reactionType, prepared.first, prepared.second, solution.invariants.map { it.reactionType })
}

// --- Rule-composed grammar and public entry points (ported from the same src/domain/generator.ts) ---

val COMPOSABLE_INVARIANT_TYPES = listOf("eutectic", "peritectic", "eutectoid", "peritectoid", "catatectic", "monotectic", "monotectoid", "syntectic")
val COMPOSABLE_BINARY_FEATURES = COMPOSABLE_INVARIANT_TYPES + listOf(
    "liquid-spinodal", "solid-spinodal", "consolute-point", "subsolidus-polymorphism", "supersolidus-polymorphism", "superlattice",
    "congruent-melting", "degenerate-eutectic", "simple-eutectic", "congruent-compound", "incongruent-compound", "compound-stability",
    "complete-solid-solution", "maximum-melting", "minimum-melting", "solid-miscibility-gap", "partial-miscibility", "secondary-solution",
    "liquid-immiscibility", "metastable-immiscibility",
)
private val SPATIAL_HARD_FEATURES = setOf(
    "liquid-spinodal", "solid-spinodal", "consolute-point", "subsolidus-polymorphism", "supersolidus-polymorphism", "superlattice",
    "complete-solid-solution", "maximum-melting", "minimum-melting", "solid-miscibility-gap", "partial-miscibility", "secondary-solution",
    "liquid-immiscibility", "metastable-immiscibility",
)
private val COMPOSED_SOLID_IDS = listOf("gamma", "delta", "epsilon", "zeta", "eta", "theta", "kappa", "lambda", "mu", "nu", "xi", "omicron")

private data class ComposedSegment(val index: Int, val leftX: Double, val rightX: Double, val leftPhaseId: String, val rightPhaseId: String, val eutecticX: Double, val eutecticT: Double)
private data class ComposedSolidModule(
    val segmentIndex: Int, val reactionType: String, val parentPhaseId: String, val parentX: Double, val temperature: Double,
    val verticalCurveId: String? = null, val partialSolubility: Boolean, val fieldCurveIds: Pair<String, String>? = null,
)
private data class BoundaryPhase(
    val x: Double, val phaseId: String, val groupId: String, val peakRoleId: String?, val thermalMode: String,
    val partialSolubility: Boolean, val halfWidth: Double, var leftEndpointRole: String? = null, var rightEndpointRole: String? = null,
    var fieldCurveIds: Pair<String, String>? = null,
)

private fun featureKernel(seed: UInt, difficulty: Difficulty, feature: String): GeneratedRound = when (feature) {
    "eutectic", "simple-eutectic" -> generateSimpleRound(seed)
    "peritectic", "incongruent-compound", "compound-stability" -> generateIncongruentCompoundRound(seed, difficulty)
    "eutectoid", "monotectoid" -> generateSolidDecompositionSystem(seed, difficulty, feature)
    "peritectoid" -> generatePeritectoidSystem(seed, difficulty)
    "catatectic" -> generateCatatecticSystem(seed, difficulty)
    "monotectic" -> generateMonotecticRound(seed, difficulty)
    "syntectic", "liquid-immiscibility" -> generateImmiscibleHard(seed, "syntectic")
    "liquid-spinodal" -> generateImmiscibleHard(seed, "liquid-spinodal")
    "metastable-immiscibility" -> generateImmiscibleHard(seed, "liquid-spinodal", true)
    "solid-spinodal" -> generateSolidMiscibilityRound(seed, difficulty, true)
    "solid-miscibility-gap", "consolute-point" -> generateSolidMiscibilityRound(seed, difficulty, false)
    "subsolidus-polymorphism" -> generateSubsolidusPolymorph(seed, difficulty)
    "supersolidus-polymorphism" -> generateCoupledEutecticPeritectic(seed, difficulty)
    "superlattice" -> generateSuperlatticeSolution(seed, difficulty)
    "secondary-solution" -> generateSuperlatticeSolution(seed, difficulty, "secondary-solution")
    "partial-miscibility" -> generateLimitedRound(seed, difficulty)
    "complete-solid-solution", "maximum-melting", "minimum-melting" -> generateCompleteSolutionRound(seed, difficulty, feature)
    "degenerate-eutectic" -> generateSimpleRound(seed, degenerate = true)
    "congruent-melting", "congruent-compound" -> generateCompoundRound(seed, difficulty)
    else -> if (((seed shr 6) and 1u) == 0u) generateMonotecticRound(seed, difficulty) else generateImmiscibleHard(seed, "syntectic")
}

private fun expandReactionKernel(base: GeneratedRound, seed: UInt, difficulty: Difficulty, targetIntermediates: Int, solidModuleCount: Int): GeneratedRound {
    val random = SeededRandom(seed xor 0xc06ed5edu)
    val baseIntermediateCount = base.puzzle.intermediateCompositions.size
    val appendedCount = max(0, targetIntermediates - baseIntermediateCount)
    val evenKernelShare = (baseIntermediateCount + 1.0) / (targetIntermediates + 1.0) * 100.0
    val minimumKernelShare = if (base.family == "degenerate-eutectic") 42.0 else if (difficulty == "hard" && base.family == "limited-eutectic") 40.0 else 0.0
    val seamX = if (appendedCount == 0) 100.0 else max(evenKernelShare, minimumKernelShare)
    val xScale = seamX / 100.0
    fun scale(value: LogicalPoint) = point(value.compositionBPercent * xScale, value.temperatureCelsius)
    val baseDiagram = generatedGeometry(base.solution)
    data class BaseRegion(val polygon: List<LogicalPoint>, val touchesRight: Boolean, val field: ExpectedFieldSpec?)
    val baseRegions = extractFaces(baseDiagram.points, baseDiagram.geometry).map { cell ->
        BaseRegion(cell.polygon, cell.boundary.any { it.geometryId == "frame-right" }, base.solution.expectedFields.find { sameLogicalPoint(it.witnessPoint, cell.labelPoint) })
    }
    val topLiquid = base.solution.expectedFields.find { field -> field.expectedAssemblage.size == 1 && base.puzzle.phases.find { it.id == field.expectedAssemblage[0] }?.kind == "liquid" }?.expectedAssemblage?.first()
        ?: error("${base.solution.puzzleId} has no single high-temperature liquid phase.")
    val rightSolidId = baseRegions.find { region -> region.touchesRight && region.field?.expectedAssemblage?.size == 1 && base.puzzle.phases.find { it.id == region.field.expectedAssemblage[0] }?.kind != "liquid" }?.field?.expectedAssemblage?.first()
    val originalRight = base.puzzle.phases.find { it.id == rightSolidId } ?: base.puzzle.phases.lastOrNull { it.kind != "liquid" }
        ?: error("${base.solution.puzzleId} has no right-hand solid phase.")
    val usedIds = base.puzzle.phases.map { it.id }.toMutableSet()
    fun takeSolidId(): String = COMPOSED_SOLID_IDS.find { it !in usedIds }?.also(usedIds::add) ?: error("The reaction grammar exhausted its intermediate phase identifiers.")
    val seamPhaseId = if (appendedCount > 0) takeSolidId() else originalRight.id
    val rightTerminalId = if (appendedCount > 0 && "beta" in usedIds) "right-terminal-beta" else "beta"
    if (appendedCount > 0) usedIds += rightTerminalId
    fun remapId(id: String) = if (appendedCount > 0 && id == originalRight.id) seamPhaseId else id
    fun remapAssemblage(ids: List<String>) = ids.map(::remapId)

    val points = base.solution.points.mapTo(mutableListOf()) { it.copy(point = scale(it.point)) }
    val curves = base.solution.curves.mapTo(mutableListOf()) { it.copy(recommendedControl = scale(it.recommendedControl)) }
    val invariants = base.solution.invariants.mapTo(mutableListOf()) { invariant -> invariant.copy(
        expectedAssemblage = remapAssemblage(invariant.expectedAssemblage),
        incidence = invariant.incidence?.let { InvariantIncidence(it.above.map(::remapAssemblage), it.below.map(::remapAssemblage)) },
    ) }
    val solutionId = "$difficulty-rule-composed-v1-$seed"
    val originalHasSingle = base.solution.expectedFields.any { it.expectedAssemblage == listOf(originalRight.id) }
    val seamIsTerminalSolution = appendedCount > 0 &&
        originalHasSingle &&
        originalRight.kind != "line-compound" &&
        base.family in setOf("complete-solid-solution", "maximum-melting", "minimum-melting") &&
        originalRight.phaseFamilyId == null &&
        originalRight.labelEquivalenceGroup == null
    val inventory = base.puzzle.phases.mapTo(mutableListOf()) { phase ->
        val scaled = phase.copy(fixedCompositionBPercent = phase.fixedCompositionBPercent?.times(xScale))
        when {
            appendedCount == 0 -> scaled
            phase.id == originalRight.id && seamIsTerminalSolution -> scaled.copy(
                id = seamPhaseId,
                kind = "terminal-solid",
                compositionGroupId = null,
                compositionSiteId = null,
                fixedCompositionBPercent = null,
                compositionRole = "a-terminal",
                partialSolubility = true,
            )
            phase.id == originalRight.id -> scaled.copy(
                id = seamPhaseId,
                kind = if (phase.kind == "line-compound" || !originalHasSingle) {
                    "line-compound"
                } else {
                    "intermediate-solid-solution"
                },
                compositionGroupId = originalRight.id,
                compositionSiteId = originalRight.id,
                fixedCompositionBPercent = seamX,
            )
            originalRight.compositionGroupId != null && phase.compositionGroupId == originalRight.compositionGroupId -> scaled.copy(compositionGroupId = originalRight.id)
            else -> scaled
        }
    }
    val segments = mutableListOf<ComposedSegment>(); val boundaries = mutableListOf<BoundaryPhase>()
    if (appendedCount > 0) {
        val seamPeak = points.filter { abs(it.point.compositionBPercent - seamX) < .001 }.maxByOrNull { it.point.temperatureCelsius }
            ?: error("$solutionId cannot find the scaled kernel seam.")
        boundaries += BoundaryPhase(seamX, seamPhaseId, originalRight.id, seamPeak.roleId, "congruent", false, 0.0)
        for (boundaryIndex in 1..appendedCount) {
            val final = boundaryIndex == appendedCount; val x = seamX + boundaryIndex.toDouble() / appendedCount * (100 - seamX)
            val phaseId = if (final) rightTerminalId else takeSolidId(); val groupId = if (final) "right-terminal" else phaseId
            val scenario = intermediateScenario(seed, boundaryIndex); val partial = !final && scenario.partialSolubility
            val mode = if (!final && scenario.thermalMode == "incongruent" && boundaries.lastOrNull()?.thermalMode != "incongruent") "incongruent" else "congruent"
            val peakRole = if (mode == "congruent") if (final) "b-melt-composed" else "$groupId-peak-composed" else null
            if (peakRole != null) points += HiddenPointSolution(peakRole, point(x, integer(random, 900, 1050, 10).toDouble()))
            val halfWidth = if (partial) min(3.5, (100 - seamX) / appendedCount * .14) else 0.0
            boundaries += BoundaryPhase(x, phaseId, groupId, peakRole, mode, partial, halfWidth)
            inventory += if (final) PhaseDefinition(phaseId, "β", "Beta", "terminal-solid", true) else PhaseDefinition(
                phaseId, "γ", "${if (mode == "incongruent") "Incongruently" else "Congruently"} melting intermediate",
                if (partial) "intermediate-solid-solution" else "line-compound", true, compositionGroupId = if (partial) null else groupId,
                compositionRole = "intermediate", intermediateThermalMode = mode, partialSolubility = partial,
            )
        }
        var segmentIndex = 0
        while (segmentIndex < appendedCount) {
            val left = boundaries[segmentIndex]; val right = boundaries[segmentIndex + 1]
            var eutT = integer(random, 340, 510, 10).toDouble(); val occupied = points.filter { abs(it.point.compositionBPercent - left.x) < .001 }.map { it.point.temperatureCelsius }.toSet()
            while (eutT in occupied) eutT += 5
            val eutX = left.x + (right.x - left.x) * integer(random, 38, 62) / 100.0
            val leftRole = "${left.groupId}-eutectic-right-$segmentIndex"; val eutRole = "composed-eutectic-$segmentIndex"; val rightRole = "${right.groupId}-eutectic-left-$segmentIndex"
            points += listOf(HiddenPointSolution(leftRole, point(left.x + left.halfWidth, eutT)), HiddenPointSolution(eutRole, point(eutX, eutT)), HiddenPointSolution(rightRole, point(right.x - right.halfWidth, eutT)))
            left.rightEndpointRole = leftRole; right.leftEndpointRole = rightRole
            val leftPeak = left.peakRoleId ?: error("$solutionId placed adjacent incongruent fillers."); val leftPoint = points.first { it.roleId == leftPeak }.point
            curves += SolutionCurve(leftPeak, eutRole, bowedControl(point(eutX, eutT), point(left.x, leftPoint.temperatureCelsius)), "composed-liquidus-left-$segmentIndex")
            invariants += HiddenInvariantSolution(leftRole, rightRole, listOf(eutRole), eutT, listOf(topLiquid, left.phaseId, right.phaseId), "eutectic", InvariantIncidence(listOf(listOf(topLiquid, left.phaseId), listOf(topLiquid, right.phaseId)), listOf(listOf(left.phaseId, right.phaseId))))
            segments += ComposedSegment(segmentIndex, left.x, right.x, left.phaseId, right.phaseId, eutX, eutT)
            if (right.thermalMode == "incongruent") {
                val anchor = boundaries.getOrNull(segmentIndex + 2) ?: error("$solutionId cannot terminate an incongruent filler."); val anchorPeak = anchor.peakRoleId ?: error("$solutionId cannot terminate an incongruent filler.")
                val perT = eutT + integer(random, 140, 230, 10); val liquidX = eutX + (right.x - eutX) * .62
                val liquidRole = "composed-peritectic-liquid-$segmentIndex"; val productRole = "${right.groupId}-peritectic-$segmentIndex"; val anchorRole = "${anchor.groupId}-peritectic-left-$segmentIndex"
                points += listOf(HiddenPointSolution(liquidRole, point(liquidX, perT)), HiddenPointSolution(productRole, point(right.x + right.halfWidth, perT)), HiddenPointSolution(anchorRole, point(anchor.x - anchor.halfWidth, perT)))
                right.rightEndpointRole = productRole; anchor.leftEndpointRole = anchorRole
                curves += SolutionCurve(eutRole, liquidRole, bowedControl(point(eutX, eutT), point(liquidX, perT), .72), "composed-liquidus-incongruent-$segmentIndex")
                curves += SolutionCurve(liquidRole, anchorPeak, bowedControl(point(liquidX, perT), points.first { it.roleId == anchorPeak }.point), "composed-liquidus-anchor-$segmentIndex")
                invariants += HiddenInvariantSolution(liquidRole, anchorRole, listOf(productRole), perT, listOf(topLiquid, right.phaseId, anchor.phaseId), "peritectic")
                segments += ComposedSegment(segmentIndex + 1, right.x, anchor.x, right.phaseId, anchor.phaseId, liquidX, perT)
                segmentIndex += 2
            } else {
                val rightPeak = right.peakRoleId ?: error("$solutionId has no right liquidus anchor."); val rightPoint = points.first { it.roleId == rightPeak }.point
                curves += SolutionCurve(rightPeak, eutRole, bowedControl(point(eutX, eutT), point(right.x, rightPoint.temperatureCelsius)), "composed-liquidus-right-$segmentIndex")
                segmentIndex++
            }
        }
    }
    return finishComposedKernel(
        seed, difficulty, base, solutionId, topLiquid, seamX, xScale, appendedCount,
        seamIsTerminalSolution, points, curves, invariants, inventory, segments,
        boundaries, solidModuleCount, targetIntermediates, random,
        baseRegions.map { Triple(it.polygon, it.touchesRight, it.field) },
        ::remapAssemblage, usedIds,
    )
}

private fun finishComposedKernel(
    seed: UInt, difficulty: Difficulty, base: GeneratedRound, solutionId: String, topLiquid: String, seamX: Double, xScale: Double, appendedCount: Int,
    seamIsTerminalSolution: Boolean,
    points: MutableList<HiddenPointSolution>, curves: MutableList<SolutionCurve>, invariants: MutableList<HiddenInvariantSolution>, inventory: MutableList<PhaseDefinition>,
    segments: MutableList<ComposedSegment>, boundaries: MutableList<BoundaryPhase>, solidModuleCount: Int, targetIntermediates: Int, random: SeededRandom,
    baseRegions: List<Triple<List<LogicalPoint>, Boolean, ExpectedFieldSpec?>>, remapAssemblage: (List<String>) -> List<String>,
    usedIds: MutableSet<String>,
): GeneratedRound {
    fun takeSolidId(): String = COMPOSED_SOLID_IDS.find { it !in usedIds }?.also(usedIds::add) ?: error("The reaction grammar exhausted its intermediate phase identifiers.")
    val modules = mutableListOf<ComposedSolidModule>()
    val requested = min(appendedCount, solidModuleCount)
    val available = segments.sortedWith { _, _ -> if (random.next() < .5) -1 else 1 }.take(requested)
    available.forEachIndexed { moduleIndex, segment ->
        val reaction = if (((seed.toLong() + moduleIndex) % 2) == 0L) "eutectoid" else "peritectoid"
        val partial = intermediateScenario(seed, targetIntermediates + moduleIndex).partialSolubility
        val parentId = takeSolidId(); val parentX = (segment.leftX + segment.rightX) / 2.0
        val temperature = max(110.0, segment.eutecticT - integer(random, 150, 220, 10)); val apexT = segment.eutecticT - 45
        val leftRole = "composed-$reaction-left-$moduleIndex"; val parentRole = "$parentId-$reaction-$moduleIndex"; val rightRole = "composed-$reaction-right-$moduleIndex"
        points += listOf(HiddenPointSolution(leftRole, point(segment.leftX, temperature)), HiddenPointSolution(parentRole, point(parentX, temperature)), HiddenPointSolution(rightRole, point(segment.rightX, temperature)))
        var vertical: String? = null; var fieldCurves: Pair<String, String>? = null
        if (reaction == "peritectoid") {
            val lowRole = "$parentId-low-$moduleIndex"; points += HiddenPointSolution(lowRole, point(parentX, 0.0))
            if (partial) {
                val halfWidth = min(3.5, (segment.rightX - segment.leftX) * .16); val first = "generated-curve:${curves.size}"
                curves += SolutionCurve(lowRole, parentRole, point(parentX - halfWidth, temperature / 2), "$parentId-peritectoid-solvus-left", "solvus")
                curves += SolutionCurve(lowRole, parentRole, point(parentX + halfWidth, temperature / 2), "$parentId-peritectoid-solvus-right", "solvus")
                fieldCurves = first to "generated-curve:${curves.lastIndex}"
            } else {
                vertical = "generated-curve:${curves.size}"; curves += SolutionCurve(lowRole, parentRole, point(parentX, temperature / 2), "$parentId-peritectoid-product-line", "line-compound", parentId)
            }
        } else {
            val apexRole = "$parentId-apex-$moduleIndex"; points += HiddenPointSolution(apexRole, point(parentX, apexT))
            curves += SolutionCurve(leftRole, apexRole, point(parentX - (segment.rightX - segment.leftX) * .18, apexT - 12), "$reaction-left-boundary-$moduleIndex")
            curves += SolutionCurve(apexRole, rightRole, point(parentX + (segment.rightX - segment.leftX) * .18, apexT - 12), "$reaction-right-boundary-$moduleIndex")
            if (partial) {
                val halfWidth = min(3.5, (segment.rightX - segment.leftX) * .16); val first = "generated-curve:${curves.size}"
                curves += SolutionCurve(parentRole, apexRole, point(parentX - halfWidth, (temperature + apexT) / 2), "$parentId-$reaction-solvus-left", "solvus")
                curves += SolutionCurve(parentRole, apexRole, point(parentX + halfWidth, (temperature + apexT) / 2), "$parentId-$reaction-solvus-right", "solvus")
                fieldCurves = first to "generated-curve:${curves.lastIndex}"
            } else {
                vertical = "generated-curve:${curves.size}"; curves += SolutionCurve(parentRole, apexRole, point(parentX, (temperature + apexT) / 2), "$parentId-$reaction-parent-line", "line-compound", parentId)
            }
        }
        val decomposition = reaction != "peritectoid"
        val incidence = if (decomposition) InvariantIncidence(listOf(listOf(segment.leftPhaseId, parentId), listOf(parentId, segment.rightPhaseId)), listOf(listOf(segment.leftPhaseId, segment.rightPhaseId)))
            else InvariantIncidence(listOf(listOf(segment.leftPhaseId, segment.rightPhaseId)), listOf(listOf(segment.leftPhaseId, parentId), listOf(parentId, segment.rightPhaseId)))
        invariants += HiddenInvariantSolution(leftRole, rightRole, listOf(parentRole), temperature, listOf(segment.leftPhaseId, parentId, segment.rightPhaseId), reaction, incidence)
        inventory += PhaseDefinition(parentId, "γ", "$reaction intermediate${if (partial) " solid solution" else ""}", if (partial) "intermediate-solid-solution" else "line-compound", true, compositionGroupId = if (partial) null else parentId, compositionRole = "intermediate", intermediateThermalMode = reaction, partialSolubility = partial)
        modules += ComposedSolidModule(segment.index, reaction, parentId, parentX, temperature, vertical, partial, fieldCurves)
    }

    data class SeamCurve(
        val id: String,
        val start: LogicalPoint,
        val control: LogicalPoint,
        val end: LogicalPoint,
        val rightAssemblage: List<String>,
    )
    val seamCurves = mutableListOf<SeamCurve>()
    if (seamIsTerminalSolution) {
        val boundary = boundaries.first()
        val endpointRole = boundary.rightEndpointRole
            ?: error("$solutionId cannot terminate its seam solution at the first eutectic.")
        val peakRole = boundary.peakRoleId
            ?: error("$solutionId cannot melt its seam solution congruently.")
        val endpoint = points.first { it.roleId == endpointRole }.point
        val peak = points.first { it.roleId == peakRole }.point
        val width = min(3.5, (100 - seamX) / appendedCount * .14)
        val lowRole = "${boundary.groupId}-terminal-solvus-low"
        val low = point(seamX - width, 0.0)
        points += HiddenPointSolution(lowRole, low)

        fun addSeamCurve(
            startRole: String,
            endRole: String,
            start: LogicalPoint,
            control: LogicalPoint,
            end: LogicalPoint,
            semanticRole: String,
            boundaryKind: String,
            rightAssemblage: List<String>,
        ) {
            val id = "generated-curve:${curves.size}"
            curves += SolutionCurve(startRole, endRole, control, semanticRole, boundaryKind)
            seamCurves += SeamCurve(id, start, control, end, rightAssemblage)
        }

        addSeamCurve(
            lowRole,
            endpointRole,
            low,
            point(seamX - width * .65, endpoint.temperatureCelsius * .5),
            endpoint,
            "${boundary.groupId}-terminal-solvus",
            "solvus",
            listOf(boundary.phaseId, segments.first().rightPhaseId),
        )
        addSeamCurve(
            endpointRole,
            peakRole,
            endpoint,
            point(seamX - width * .45, (endpoint.temperatureCelsius + peak.temperatureCelsius) * .5),
            peak,
            "${boundary.groupId}-terminal-solidus",
            "solidus",
            listOf(topLiquid, boundary.phaseId),
        )
    }

    boundaries.filter { it.partialSolubility }.forEach { boundary ->
        val leftRole = boundary.leftEndpointRole ?: error("$solutionId cannot bound partial-solubility phase ${boundary.phaseId}.")
        val rightRole = boundary.rightEndpointRole ?: error("$solutionId cannot bound partial-solubility phase ${boundary.phaseId}.")
        val leftPoint = points.first { it.roleId == leftRole }.point; val rightPoint = points.first { it.roleId == rightRole }.point
        val leftLow = "${boundary.groupId}-partial-low-left"; val rightLow = "${boundary.groupId}-partial-low-right"
        points += listOf(HiddenPointSolution(leftLow, point(boundary.x - boundary.halfWidth, 0.0)), HiddenPointSolution(rightLow, point(boundary.x + boundary.halfWidth, 0.0)))
        if (boundary.thermalMode == "congruent") {
            val peakRole = boundary.peakRoleId ?: error("$solutionId has no congruent peak for ${boundary.phaseId}."); val peak = points.first { it.roleId == peakRole }.point
            curves += SolutionCurve(peakRole, leftRole, bowedControl(leftPoint, peak, .72), "${boundary.groupId}-solidus-left", "solidus")
            curves += SolutionCurve(peakRole, rightRole, bowedControl(rightPoint, peak, .72), "${boundary.groupId}-solidus-right", "solidus")
        } else curves += SolutionCurve(leftRole, rightRole, point(boundary.x, (leftPoint.temperatureCelsius + rightPoint.temperatureCelsius) / 2), "${boundary.groupId}-incongruent-solidus", "solidus")
        val first = "generated-curve:${curves.size}"
        curves += SolutionCurve(leftLow, leftRole, point(boundary.x - boundary.halfWidth * .7, leftPoint.temperatureCelsius * .5), "${boundary.groupId}-solvus-left", "solvus")
        curves += SolutionCurve(rightRole, rightLow, point(boundary.x + boundary.halfWidth * .7, rightPoint.temperatureCelsius * .5), "${boundary.groupId}-solvus-right", "solvus")
        boundary.fieldCurveIds = first to "generated-curve:${curves.lastIndex}"
    }

    boundaries.dropLast(1).filter { !it.partialSolubility && !(seamIsTerminalSolution && it === boundaries.first()) }.forEach { boundary ->
        val bottomRole = "${boundary.groupId}-composed-bottom"
        if (points.none { abs(it.point.compositionBPercent - boundary.x) < .001 && it.point.temperatureCelsius == 0.0 }) points += HiddenPointSolution(bottomRole, point(boundary.x, 0.0))
        val boundaryPoints = points.filter { abs(it.point.compositionBPercent - boundary.x) < .001 }.sortedBy { it.point.temperatureCelsius }.distinctBy { it.point.temperatureCelsius }
        for (index in 1 until boundaryPoints.size) {
            val low = boundaryPoints[index - 1]; val high = boundaryPoints[index]; val lineCompound = inventory.find { it.id == boundary.phaseId }?.kind == "line-compound"
            curves += SolutionCurve(low.roleId, high.roleId, point(boundary.x, (low.point.temperatureCelsius + high.point.temperatureCelsius) / 2), "${boundary.groupId}-composed-line-$index", if (lineCompound) "line-compound" else "phase-boundary", if (lineCompound) boundary.groupId else null)
        }
    }

    fun curveXAtTemperature(curve: SeamCurve, temperature: Double): Double {
        val span = curve.end.temperatureCelsius - curve.start.temperatureCelsius
        val t = if (span == 0.0) 0.0 else ((temperature - curve.start.temperatureCelsius) / span).coerceIn(0.0, 1.0)
        val inverse = 1 - t
        return inverse * inverse * curve.start.compositionBPercent +
            2 * inverse * t * curve.control.compositionBPercent +
            t * t * curve.end.compositionBPercent
    }

    var solution = HiddenSolution(solutionId, points, curves, invariants, emptyList())
    solution = solution.copy(expectedFields = deriveExpectedFields(solution, { label, edgeList ->
        val seamCurve = seamCurves.firstOrNull { it.id in edgeList }
        when {
            "frame-top" in edgeList -> FieldClassification("composed-liquid", listOf(topLiquid))
            seamCurve != null && label.compositionBPercent > curveXAtTemperature(seamCurve, label.temperatureCelsius) + .001 ->
                FieldClassification("seam-${seamCurve.id.substringAfterLast(':')}", seamCurve.rightAssemblage)
            appendedCount == 0 || label.compositionBPercent < seamX - .001 -> {
                val local = point(label.compositionBPercent / xScale, label.temperatureCelsius)
                val field = baseRegions.find { pointInPolygon(local, it.first) }?.third ?: error("$solutionId cannot map a kernel field at ${local.compositionBPercent}, ${local.temperatureCelsius}.")
                FieldClassification("kernel-${field.role}", remapAssemblage(field.expectedAssemblage), field.texture)
            }
            else -> {
                val partialBoundary = boundaries.find { it.fieldCurveIds?.let { pair -> pair.first in edgeList && pair.second in edgeList } == true }
                if (partialBoundary != null) FieldClassification("${partialBoundary.groupId}-partial-solid-solution", listOf(partialBoundary.phaseId), "partial-solubility")
                else {
                    val segment = segments.find { label.compositionBPercent >= it.leftX - .001 && label.compositionBPercent <= it.rightX + .001 } ?: segments.last()
                    if (label.temperatureCelsius > segment.eutecticT) {
                        if (label.compositionBPercent < segment.eutecticX) FieldClassification("segment-${segment.index}-liquid-left", listOf(topLiquid, segment.leftPhaseId))
                        else FieldClassification("segment-${segment.index}-liquid-right", listOf(topLiquid, segment.rightPhaseId))
                    } else {
                        val module = modules.find { it.segmentIndex == segment.index }
                        when {
                            module?.fieldCurveIds?.let { it.first in edgeList && it.second in edgeList } == true -> FieldClassification("segment-${segment.index}-${module.parentPhaseId}", listOf(module.parentPhaseId), "partial-solubility")
                            module?.reactionType == "peritectoid" && label.temperatureCelsius < module.temperature -> if (label.compositionBPercent < module.parentX) FieldClassification("segment-${segment.index}-left-product", listOf(segment.leftPhaseId, module.parentPhaseId)) else FieldClassification("segment-${segment.index}-right-product", listOf(module.parentPhaseId, segment.rightPhaseId))
                            module != null && module.reactionType != "peritectoid" && ((module.verticalCurveId != null && module.verticalCurveId in edgeList) || module.fieldCurveIds?.let { it.first in edgeList || it.second in edgeList } == true) -> if (label.compositionBPercent < module.parentX) FieldClassification("segment-${segment.index}-left-parent", listOf(segment.leftPhaseId, module.parentPhaseId)) else FieldClassification("segment-${segment.index}-parent-right", listOf(module.parentPhaseId, segment.rightPhaseId))
                            else -> FieldClassification("segment-${segment.index}-solid-pair", listOf(segment.leftPhaseId, segment.rightPhaseId))
                        }
                    }
                }
            }
        }
    }))
    var finalInventory = inventory.toList()
    if (((seed shr 4) and 1u) == 1u) {
        solution = solution.copy(
            points = solution.points.map { it.copy(point = point(100 - it.point.compositionBPercent, it.point.temperatureCelsius)) },
            curves = solution.curves.map { it.copy(recommendedControl = point(100 - it.recommendedControl.compositionBPercent, it.recommendedControl.temperatureCelsius)) },
            invariants = solution.invariants.map { it.copy(startRoleId = it.endRoleId, endRoleId = it.startRoleId) },
            expectedFields = solution.expectedFields.map { it.copy(witnessPoint = point(100 - it.witnessPoint.compositionBPercent, it.witnessPoint.temperatureCelsius)) },
        )
        finalInventory = finalInventory.map { phase ->
            phase.copy(
                fixedCompositionBPercent = phase.fixedCompositionBPercent?.let { value -> 100 - value },
                compositionRole = when (phase.compositionRole) {
                    "a-terminal" -> "b-terminal"
                    "b-terminal" -> "a-terminal"
                    else -> phase.compositionRole
                },
            )
        }
    }
    val title = "${if (difficulty == "hard") "Large" else "Composed"} rule-generated binary system"
    val prepared = preparePuzzle(seed, difficulty, title, solution, finalInventory)
    return GeneratedRound(seed, difficulty, "rule-composed", prepared.first, prepared.second)
}

fun generateRuleComposedRound(seed: UInt, difficulty: Difficulty): GeneratedRound {
    require(difficulty == "normal" || difficulty == "hard")
    val featured = COMPOSABLE_BINARY_FEATURES[(seed % COMPOSABLE_BINARY_FEATURES.size.toUInt()).toInt()]
    val kernel = featureKernel(seed, difficulty, featured)
    val target = if (difficulty == "hard") { if (featured in SPATIAL_HARD_FEATURES) 3 else 4 + ((seed shr 3) and 1u).toInt() }
        else max(kernel.puzzle.intermediateCompositions.size, 1 + ((seed shr 3) and 1u).toInt())
    val desiredModules = if (difficulty == "hard" && featured !in SPATIAL_HARD_FEATURES) 2 else 1
    var lastViolations = "no candidate was audited"
    for (moduleCount in desiredModules downTo 0) {
        val candidate = expandReactionKernel(kernel, seed, difficulty, target, moduleCount)
        val adapted = applyDiagramNotation(candidate.puzzle, candidate.solution)
        val inferred = inferPhaseIdentityInputs(adapted.first, adapted.second).inferredFacts
        val phaseKind = adapted.first.phases.associate { it.id to it.kind }; val familyCounts = adapted.first.phases.mapNotNull { it.phaseFamilyId }.groupingBy { it }.eachCount()
        val preserve = adapted.first.phases.filter { it.temperatureRole != null || (it.phaseFamilyId != null && familyCounts.getOrDefault(it.phaseFamilyId, 0) > 1) }.map { it.id }.toSet()
        val terminalNames = inferred.filter { it.touchesA != it.touchesB && phaseKind[it.sourceKey] != "liquid" }.associate { it.sourceKey to if (it.touchesA) "A-rich" else "B-rich" }
        val terminalSymbols = inferred.filter { it.touchesA != it.touchesB && phaseKind[it.sourceKey] != "liquid" && it.sourceKey !in preserve }.associate { it.sourceKey to if (it.touchesA) "α" else "β" }
        val identityPuzzle = adapted.first.copy(phases = adapted.first.phases.map { it.copy(name = terminalNames[it.id] ?: it.name, symbol = terminalSymbols[it.id] ?: it.symbol) })
        val notated = applyDiagramNotation(identityPuzzle, candidate.solution)
        val normalized = candidate.copy(puzzle = notated.first, solution = notated.second, featuredFeature = featured)
        val audit = auditPhaseEquilibria(normalized.puzzle, normalized.solution)
        if (audit.valid) return normalized
        lastViolations = audit.violations.joinToString { "${it.ruleId}[${it.elementIds.joinToString("|")}]: ${it.message}" }
    }
    error("$difficulty seed $seed could not satisfy the $featured feature grammar ($lastViolations).")
}

val BINARY_PUZZLE_FEATURES = listOf(
    "eutectic-point", "eutectoid-point", "monotectic-point", "monotectoid-point", "catatectic-point", "liquid-spinodal", "solid-spinodal", "consolute-point",
    "peritectic-point", "peritectoid-point", "syntectic-point", "subsolidus-polymorphism", "supersolidus-polymorphism", "superlattice",
    "congruent-melting", "degenerate-eutectic", "simple-eutectic", "congruent-compound", "incongruent-compound", "compound-stability",
    "complete-solid-solution", "maximum-melting", "minimum-melting", "solid-miscibility-gap", "partial-miscibility", "secondary-solution",
    "liquid-immiscibility", "metastable-immiscibility",
)
private val REACTION_FEATURE_IDS = mapOf(
    "eutectic" to "eutectic-point", "peritectic" to "peritectic-point", "eutectoid" to "eutectoid-point", "peritectoid" to "peritectoid-point",
    "catatectic" to "catatectic-point", "monotectoid" to "monotectoid-point", "monotectic" to "monotectic-point", "syntectic" to "syntectic-point",
)

fun detectBinaryFeatures(puzzle: PuzzleDefinition, solution: HiddenSolution): BinaryFeatureCounts {
    val counts = BINARY_PUZZLE_FEATURES.associateWith { 0 }.toMutableMap()
    solution.invariants.forEach { invariant -> REACTION_FEATURE_IDS[invariant.reactionType]?.let { counts[it] = counts.getValue(it) + 1 } }
    val pointByRole = solution.points.associate { it.roleId to it.point }; val roles = solution.points.map { it.roleId }; val semantics = solution.curves.map { it.semanticRole.orEmpty() }
    fun has(fragment: String) = semantics.any { fragment in it }
    val simple = solution.invariants.filter { it.reactionType == "eutectic" && setOf(it.startRoleId, it.endRoleId).containsAll(listOf("left-eut", "right-eut")) }
    counts["simple-eutectic"] = simple.size
    counts["degenerate-eutectic"] = simple.count { invariant ->
        val start = pointByRole[invariant.startRoleId]; val end = pointByRole[invariant.endRoleId]; val interior = pointByRole[invariant.interiorRoleIds.first()]
        if (start == null || end == null || interior == null || end.compositionBPercent == start.compositionBPercent) false else {
            val ratio = (interior.compositionBPercent - start.compositionBPercent) / (end.compositionBPercent - start.compositionBPercent); ratio <= .1 || ratio >= .9
        }
    }
    if (has("liquid-immiscibility") || has("immiscibility-left")) counts["liquid-immiscibility"] = 1
    if (has("spinodal") && (has("liquid-immiscibility") || has("immiscibility"))) counts["liquid-spinodal"] = 1
    if (has("metastable")) counts["metastable-immiscibility"] = 1
    if (has("solid-spinodal")) counts["solid-spinodal"] = 1
    if (has("solid-miscibility")) counts["solid-miscibility-gap"] = 1
    if (roles.any { it == "dome-peak" || it == "solid-consolute" }) counts["consolute-point"] = counts.getValue("consolute-point") + 1
    if (has("complete-solution") || has("maximum-melting") || has("minimum-melting")) counts["complete-solid-solution"] = 1
    if (has("subsolidus-polymorph") || has("polymorph-solvus")) counts["subsolidus-polymorphism"] = 1
    if (has("supersolidus-polymorph")) counts["supersolidus-polymorphism"] = 1
    if (has("superlattice")) counts["superlattice"] = 1
    if (has("solvus") && !has("solid-miscibility")) counts["partial-miscibility"] = max(1, counts.getValue("partial-miscibility"))
    if (has("secondary-solution")) counts["secondary-solution"] = 1
    if (has("maximum-melting")) counts["maximum-melting"] = 1
    if (has("minimum-melting")) counts["minimum-melting"] = 1
    val compound = has("compound-line"); val peritectic = solution.invariants.any { it.reactionType == "peritectic" }; val catatectic = solution.invariants.any { it.reactionType == "catatectic" }
    if (compound && roles.any { it.endsWith("-peak") }) { counts["congruent-melting"] = 1; counts["congruent-compound"] = 1 }
    if (compound && peritectic) counts["incongruent-compound"] = 1
    if (compound && (peritectic || catatectic)) counts["compound-stability"] = 1
    require(puzzle.phases.none { Regex("\\bgas\\b", RegexOption.IGNORE_CASE).containsMatchIn("${it.id} ${it.name} ${it.symbol}") }) { "${solution.puzzleId} introduced a gas phase into the condensed T-X feature audit." }
    return counts
}

private fun assertFeaturedFeatureVisibility(round: GeneratedRound) {
    if (round.difficulty != "hard" || round.featuredFeature != "partial-miscibility") return
    val points = round.solution.points.associate { it.roleId to it.point }
    val spans = round.solution.curves.filter { it.semanticRole == "solvus-left" || it.semanticRole == "solvus-right" }.map { curve ->
        val start = points[curve.startRoleId]; val end = points[curve.endRoleId]; if (start == null || end == null) 0.0 else abs(end.compositionBPercent - start.compositionBPercent)
    }
    val terminalFields = round.solution.expectedFields.filter { field -> field.texture == "partial-solubility" && field.expectedAssemblage.size == 1 && round.puzzle.phases.find { it.id == field.expectedAssemblage[0] }?.intermediateThermalMode == null }
    require(spans.size == 2 && spans.none { it < 6 } && terminalFields.size == 2) { "${round.solution.puzzleId} does not give both partial-solubility terminal fields enough visible composition width." }
}

private fun annotateRound(input: GeneratedRound): GeneratedRound {
    val identity = if (input.family == "rule-composed") applyDiagramNotation(input.puzzle, input.solution) else adaptPhaseIdentities(input.puzzle, input.solution).let { it.puzzle to it.solution }
    var round = input.copy(puzzle = identity.first, solution = identity.second)
    val invariantTypes = round.solution.invariants.map { it.reactionType }.distinct(); val topologyTypes = invariantTypes.map { if (it == "catatectic") "metatectic" else it }
    val topology = if (invariantTypes.isEmpty() || invariantTypes.size > 2) null else assemblePhaseTopology(
        TopologyFeatureContract(topologyTypes.map { WeightedInvariantTarget(it, 1.0, 1, 1) }, TopologyFeatureRequirements(invariantCount = InvariantCount(invariantTypes.size, invariantTypes.size))), round.seed,
    )
    require(topology?.accepted != false) { "${round.solution.puzzleId} failed topology assembly: ${topology?.rejections?.joinToString { it.message }}" }
    val physical = evaluatePhysicalDiagram(round.puzzle, round.solution)
    require(physical.acceptedForRendering) {
        "${round.solution.puzzleId} failed the physical diagram gate: ${
            physical.layers.filter { it.status == PhysicalEvalStatus.Fail }
                .flatMap { layer -> layer.findings.map { "${layer.id}: $it" } }
                .joinToString()
        }"
    }
    assertFeaturedFeatureVisibility(round)
    val thermo = physical.localThermodynamicAudit
    val diagram = generatedGeometry(round.solution); val cells = extractFaces(diagram.points, diagram.geometry); val minimumArea = cells.minOf { kotlin.math.abs(polygonArea(it.polygon)) }
    require(minimumArea >= 35 && minimumArea.isFinite()) { "${round.solution.puzzleId} failed the minimum-field-area layout check." }
    val topCells = cells.filter { cell -> cell.boundary.any { it.geometryId == "frame-top" } }; require(topCells.size == 1) { "${round.solution.puzzleId} must have one connected field along the complete high-temperature edge." }
    val topField = round.solution.expectedFields.find { sameLogicalPoint(it.witnessPoint, topCells[0].labelPoint) }; val topPhase = topField?.takeIf { it.expectedAssemblage.size == 1 }?.let { field -> round.puzzle.phases.find { it.id == field.expectedAssemblage[0] } }
    require(topField?.expectedAssemblage?.firstOrNull() == "L" && topPhase?.kind == "liquid" && topPhase.symbol == "L") { "${round.solution.puzzleId} must begin with the homogeneous L field at the top edge." }
    val intermediateCount = round.puzzle.intermediateCompositions.size + round.puzzle.phases.count { it.kind == "intermediate-solid-solution" }
    val invariantRoles = round.solution.invariants.flatMap { it.interiorRoleIds }.toSet()
    val extraCritical = round.solution.points.count { it.roleId !in invariantRoles && it.roleId in setOf("critical", "dome-peak", "order-critical", "solid-consolute", "melting-extremum") }
    val reactions = round.solution.invariants.map { it.reactionType }.toMutableSet().also { if (round.family in setOf("liquid-spinodal", "subsolidus-polymorph", "supersolidus-polymorph", "superlattice")) it += round.family }
    round = round.copy(
        reactionTypes = reactions.toList(), featureCounts = detectBinaryFeatures(round.puzzle, round.solution), intermediatePhaseCount = intermediateCount,
        criticalPointCount = invariantRoles.size + extraCritical, layoutQualityScore = min(100.0, kotlin.math.round(minimumArea / 4)),
        thermodynamicCertificate = ThermodynamicCertificateSummary(thermo.scope, thermo.certifiedInvariants.size),
        topologyCertificate = if (round.solution.invariants.isEmpty()) null else TopologyCertificateSummary("phase-topology-v1", invariantTypes, round.solution.invariants.size, "generated-diagram"),
    )
    return round
}

private data class EasyRule(val id: String, val generator: (UInt) -> GeneratedRound, val invariantTypes: List<String>, val invariantCounts: Map<String, Int>, val features: List<String>)
private val EASY_RULES = listOf(
    EasyRule("compound-double-eutectic", { generateCompoundRound(it, "easy") }, listOf("eutectic"), mapOf("eutectic" to 2), listOf("compound")),
    EasyRule("peritectic", { generateIncongruentCompoundRound(it, "easy") }, listOf("eutectic", "peritectic"), mapOf("eutectic" to 1, "peritectic" to 1), listOf("compound")),
    EasyRule("limited-eutectic", { generateLimitedRound(it, "easy") }, listOf("eutectic"), mapOf("eutectic" to 1), listOf("partial-solubility")),
    EasyRule("simple-eutectic", { generateSimpleRound(it) }, listOf("eutectic"), mapOf("eutectic" to 1), emptyList()),
    EasyRule("peritectoid", { generatePeritectoidSystem(it, "easy") }, listOf("eutectic", "peritectoid"), mapOf("eutectic" to 1, "peritectoid" to 1), listOf("intermediate-phase")),
    EasyRule("subsolidus-polymorph", { generateSubsolidusPolymorph(it, "easy") }, emptyList(), emptyMap(), listOf("polymorphism")),
    EasyRule("eutectoid", { generateCompleteSolidDecompositionRound(it, "easy", "eutectoid") }, listOf("eutectoid"), mapOf("eutectoid" to 1), listOf("partial-solubility")),
)

fun generateRound(rawSeed: UInt, difficulty: Difficulty = "normal"): GeneratedRound {
    if (isRealDifficulty(difficulty)) return realSystemRound(RealSystemCatalogue.system(realSystemIdOf(difficulty)), rawSeed)
    if (difficulty == "normal" || difficulty == "hard") {
        val round = annotateRound(generateRuleComposedRound(rawSeed, difficulty)); val counts = round.solution.invariants.groupingBy { it.reactionType }.eachCount(); val types = counts.keys.toList()
        return round.copy(generationContract = GenerationContract(if (difficulty == "hard") "large-binary-hard" else "rule-composed-normal", 1.0, 100.0, types, counts, emptyList()))
    }
    require(difficulty == "easy")
    val rule = EASY_RULES[(rawSeed % EASY_RULES.size.toUInt()).toInt()]; val round = annotateRound(rule.generator(rawSeed)); val actual = round.solution.invariants.groupingBy { it.reactionType }.eachCount()
    require(actual == rule.invariantCounts) { "${round.solution.puzzleId} does not realize generation rule ${rule.id}'s invariant contract." }
    return round.copy(generationContract = GenerationContract(rule.id, 1.0, 100.0 / EASY_RULES.size, rule.invariantTypes, rule.invariantCounts, rule.features))
}

fun generateEutecticRound(seed: UInt) = annotateRound(generateLimitedRound(seed))
fun createPuzzleSeed(): UInt = kotlin.random.Random.nextInt().toUInt()
