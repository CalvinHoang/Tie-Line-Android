package com.calvinhoang.tieline.core

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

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
    val inventory = base.puzzle.phases.mapTo(mutableListOf()) { phase ->
        val scaled = phase.copy(fixedCompositionBPercent = phase.fixedCompositionBPercent?.times(xScale))
        when {
            appendedCount == 0 -> scaled
            phase.id == originalRight.id -> scaled.copy(id = seamPhaseId, kind = if (phase.kind == "line-compound" || !originalHasSingle) "line-compound" else "intermediate-solid-solution", compositionGroupId = originalRight.id, compositionSiteId = originalRight.id, fixedCompositionBPercent = seamX)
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
    return finishComposedKernel(seed, difficulty, base, solutionId, topLiquid, seamX, xScale, appendedCount, points, curves, invariants, inventory, segments, boundaries, solidModuleCount, targetIntermediates, random, baseRegions.map { Triple(it.polygon, it.touchesRight, it.field) }, ::remapAssemblage)
}

private fun finishComposedKernel(
    seed: UInt, difficulty: Difficulty, base: GeneratedRound, solutionId: String, topLiquid: String, seamX: Double, xScale: Double, appendedCount: Int,
    points: MutableList<HiddenPointSolution>, curves: MutableList<SolutionCurve>, invariants: MutableList<HiddenInvariantSolution>, inventory: MutableList<PhaseDefinition>,
    segments: MutableList<ComposedSegment>, boundaries: MutableList<BoundaryPhase>, solidModuleCount: Int, targetIntermediates: Int, random: SeededRandom,
    baseRegions: List<Triple<List<LogicalPoint>, Boolean, ExpectedFieldSpec?>>, remapAssemblage: (List<String>) -> List<String>,
): GeneratedRound {
    val usedIds = inventory.map { it.id }.toMutableSet()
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

    boundaries.dropLast(1).filter { !it.partialSolubility }.forEach { boundary ->
        val bottomRole = "${boundary.groupId}-composed-bottom"
        if (points.none { abs(it.point.compositionBPercent - boundary.x) < .001 && it.point.temperatureCelsius == 0.0 }) points += HiddenPointSolution(bottomRole, point(boundary.x, 0.0))
        val boundaryPoints = points.filter { abs(it.point.compositionBPercent - boundary.x) < .001 }.sortedBy { it.point.temperatureCelsius }.distinctBy { it.point.temperatureCelsius }
        for (index in 1 until boundaryPoints.size) {
            val low = boundaryPoints[index - 1]; val high = boundaryPoints[index]; val lineCompound = inventory.find { it.id == boundary.phaseId }?.kind == "line-compound"
            curves += SolutionCurve(low.roleId, high.roleId, point(boundary.x, (low.point.temperatureCelsius + high.point.temperatureCelsius) / 2), "${boundary.groupId}-composed-line-$index", if (lineCompound) "line-compound" else "phase-boundary", if (lineCompound) boundary.groupId else null)
        }
    }

    var solution = HiddenSolution(solutionId, points, curves, invariants, emptyList())
    solution = solution.copy(expectedFields = deriveExpectedFields(solution, { label, edgeList ->
        when {
            "frame-top" in edgeList -> FieldClassification("composed-liquid", listOf(topLiquid))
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
        finalInventory = finalInventory.map { it.copy(fixedCompositionBPercent = it.fixedCompositionBPercent?.let { value -> 100 - value }) }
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
    assertPhaseEquilibria(round.puzzle, round.solution); assertFeaturedFeatureVisibility(round)
    val thermo = auditRoundThermodynamicRealizability(round.puzzle, round.solution)
    require(thermo.valid) { "${round.solution.puzzleId} failed local Gibbs realizability: ${thermo.violations.joinToString { it.message }}" }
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
