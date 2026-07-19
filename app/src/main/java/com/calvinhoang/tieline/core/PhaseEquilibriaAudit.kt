package com.calvinhoang.tieline.core

import kotlin.math.abs

data class EquilibriumViolation(val ruleId: String, val category: String, val message: String, val elementIds: List<String> = emptyList())
data class PhaseEquilibriaAudit(val valid: Boolean, val violations: List<EquilibriumViolation>, val cellCount: Int, val adjacencyCount: Int)

private val AUDIT_FRAME_IDS = setOf("frame-left", "frame-right", "frame-top", "frame-bottom")
private const val AUDIT_EPSILON = 1e-5
private fun auditAdd(list: MutableList<EquilibriumViolation>, rule: String, category: String, message: String, ids: List<String> = emptyList()) {
    list += EquilibriumViolation(rule, category, message, ids)
}
private fun auditFieldForCell(cell: ExtractedCell, solution: HiddenSolution) =
    solution.expectedFields.find { sameLogicalPoint(it.witnessPoint, cell.labelPoint) } ?: solution.expectedFields.find { pointInPolygon(it.witnessPoint, cell.polygon) }

private fun auditInvariantReactions(
    puzzle: PuzzleDefinition,
    solution: HiddenSolution,
    phaseById: Map<String, PhaseDefinition>,
    violations: MutableList<EquilibriumViolation>,
) {
    val pointByRole = solution.points.associate { it.roleId to it.point }
    solution.invariants.forEachIndexed { index, invariant ->
        val id = "generated-horizontal:$index"; val orderedRoles = listOf(invariant.startRoleId) + invariant.interiorRoleIds + invariant.endRoleId
        val ordered = orderedRoles.map { pointByRole[it] }
        if (ordered.any { it == null }) { auditAdd(violations, "invariant-points-exist", "geometry", "Invariant ${index + 1} references a missing point.", listOf(id)); return@forEachIndexed }
        if (ordered.any { abs(requireNotNull(it).temperatureCelsius - invariant.temperatureCelsius) > AUDIT_EPSILON }) auditAdd(violations, "invariant-isothermal", "geometry", "Invariant ${index + 1} is not horizontal at one temperature.", listOf(id))
        if (ordered.zipWithNext().any { (a, b) -> requireNotNull(a).compositionBPercent >= requireNotNull(b).compositionBPercent - AUDIT_EPSILON }) auditAdd(violations, "invariant-composition-order", "reaction", "Invariant ${index + 1} does not have strictly ordered phase compositions.", listOf(id))
        val unique = invariant.expectedAssemblage.distinct()
        if (unique.size != 3 || invariant.expectedAssemblage.size != 3) auditAdd(violations, "binary-invariant-three-phases", "phase-rule", "Invariant ${index + 1} must contain exactly three distinct phases.", listOf(id))
        if (unique.any { it !in phaseById }) auditAdd(violations, "invariant-phases-defined", "phase-model", "Invariant ${index + 1} references an undefined phase.", listOf(id))
        val rule = REACTION_RULES[invariant.reactionType] ?: return@forEachIndexed
        val reactants = invariant.reactantPhaseIds.orEmpty(); val products = invariant.productPhaseIds.orEmpty(); val partition = reactants + products
        if (invariant.interiorRoleIds.size != 1 || partition.size != 3 || partition.distinct().size != 3 || unique.any { it !in partition }) {
            auditAdd(violations, "reaction-participants-explicit", "reaction", "Invariant ${index + 1} must explicitly partition its three phases into reactants and products.", listOf(id)); return@forEachIndexed
        }
        val reactantKinds = reactants.map { thermodynamicKind(phaseById[it]) }.sortedBy { it }; val productKinds = products.map { thermodynamicKind(phaseById[it]) }.sortedBy { it }
        if (reactantKinds != rule.reactantKinds.sorted() || productKinds != rule.productKinds.sorted()) auditAdd(violations, "reaction-phase-kinds", "reaction", "${rule.title} participants do not match ${rule.coolingEquation}.", listOf(id))
        val interiorRole = invariant.interiorRoleIds.first(); val interiorPhase = unique.find { invariant.phaseCompositionRoleIds?.get(it) == interiorRole }
        val oneSide = if (rule.interiorCompositionSide == "reactants") reactants else products
        if (oneSide.size != 1 || interiorPhase != oneSide.first()) auditAdd(violations, "reaction-interior-composition", "reaction", "${rule.title} requires the one-phase-side composition strictly between the two-phase-side compositions.", listOf(id))
        val mappedRoles = unique.map { invariant.phaseCompositionRoleIds?.get(it) }
        if (mappedRoles.any { it == null } || mappedRoles.distinct().size != 3 || mappedRoles.any { it !in orderedRoles }) auditAdd(violations, "reaction-composition-ownership", "reaction", "Invariant ${index + 1} must assign one distinct composition role to every phase.", listOf(id))
        if (invariant.reactionType == "monotectoid") {
            val parent = phaseById[reactants.first()]
            if (products.none { samePhaseFamily(parent, phaseById[it]) }) auditAdd(violations, "monotectoid-same-solution-family", "phase-model", "A monotectoid must retain one product in the parent solid-solution family.", listOf(id))
        }
    }
    if (puzzle.requiredInvariants.size != solution.invariants.size) auditAdd(violations, "invariant-contract-count", "topology", "The puzzle and hidden solution disagree on the invariant count.")
    solution.invariants.forEachIndexed { index, invariant ->
        puzzle.requiredInvariants.getOrNull(index)?.let { required ->
            if (required.reactionType != invariant.reactionType || required.reactantPhaseIds.orEmpty() != invariant.reactantPhaseIds.orEmpty() || required.productPhaseIds.orEmpty() != invariant.productPhaseIds.orEmpty() || required.phaseCompositionRoleIds.orEmpty() != invariant.phaseCompositionRoleIds.orEmpty())
                auditAdd(violations, "invariant-contract-meaning", "topology", "Puzzle invariant ${index + 1} disagrees with the hidden reaction definition.", listOf("generated-horizontal:$index"))
        }
    }
}

private fun auditPhaseModels(
    puzzle: PuzzleDefinition,
    solution: HiddenSolution,
    cells: List<ExtractedCell>,
    phaseById: Map<String, PhaseDefinition>,
    violations: MutableList<EquilibriumViolation>,
) {
    val legacy = "rule-composed" in puzzle.id || "composable-" in puzzle.id
    puzzle.phases.filter { it.kind in setOf("line-compound", "intermediate-solid-solution") }.groupBy { it.symbol }.filterValues { it.size > 1 }.forEach { (symbol, phases) ->
        auditAdd(violations, "intermediate-phase-symbol-unique", "phase-model", "Intermediate symbol $symbol is assigned to unrelated phases ${phases.joinToString { it.id }}.", phases.map { it.id })
    }
    puzzle.phases.forEach { phase ->
        val single = cells.filter { auditFieldForCell(it, solution)?.expectedAssemblage == listOf(phase.id) }
        if (phase.kind == "line-compound" && single.isNotEmpty()) auditAdd(violations, "line-compound-zero-width", "phase-model", "Line compound ${phase.id} cannot occupy a finite-area single-phase field.", single.map { it.id })
        if (!legacy && phase.kind == "intermediate-solid-solution" && single.isEmpty()) auditAdd(violations, "solid-solution-finite-width", "phase-model", "Intermediate solid solution ${phase.id} requires a finite-area single-phase field.", listOf(phase.id))
        val left = single.any { cell -> cell.boundary.any { it.geometryId == "frame-left" } }; val right = single.any { cell -> cell.boundary.any { it.geometryId == "frame-right" } }
        if (!legacy && phase.compositionRole == "a-terminal" && (!left || right)) auditAdd(violations, "a-terminal-domain", "phase-model", "${phase.id} is declared A-terminal but does not occupy only the A-side composition edge.", listOf(phase.id))
        if (!legacy && phase.compositionRole == "b-terminal" && (!right || left)) auditAdd(violations, "b-terminal-domain", "phase-model", "${phase.id} is declared B-terminal but does not occupy only the B-side composition edge.", listOf(phase.id))
        if (!legacy && phase.compositionRole == "intermediate" && (left || right)) auditAdd(violations, "intermediate-domain", "phase-model", "${phase.id} is declared intermediate but reaches an end-member composition edge.", listOf(phase.id))
        if (!legacy && phase.compositionRole == "complete-range" && (!left || !right)) auditAdd(violations, "complete-range-domain", "phase-model", "${phase.id} is declared a complete-range solution but does not reach both end-member composition edges.", listOf(phase.id))
    }
    val liquids = puzzle.phases.filter { it.kind == "liquid" }
    val topIds = cells.filter { cell -> cell.boundary.any { it.geometryId == "frame-top" } }.mapNotNull { cell -> auditFieldForCell(cell, solution)?.expectedAssemblage?.singleOrNull() }.toSet()
    val topLiquid = liquids.find { it.id in topIds }
    if (liquids.size == 1 && liquids.first().symbol != "L") auditAdd(violations, "liquid-notation-role", "phase-model", "A single homogeneous liquid must use L.", listOf(liquids.first().id))
    if (liquids.size == 2) { val branch = liquids.find { it.id != topLiquid?.id }; if (topLiquid?.symbol != "L₁" || branch?.symbol != "L₂") auditAdd(violations, "liquid-notation-role", "phase-model", "A monotectic parent liquid must be L₁ and its separated liquid product must be L₂.", liquids.map { it.id }) }
    puzzle.phases.filter { it.labelEquivalenceGroup != null }.groupBy { it.labelEquivalenceGroup!! }.forEach { (id, group) ->
        val families = group.map { it.phaseFamilyId }.toSet(); val temperatures = group.map { it.temperatureRole }.toSet()
        if (group.size < 2 || families.size != 1 || null in families || group.any { it.compositionRole != "complete-range" } || temperatures.size != group.size || null in temperatures) auditAdd(violations, "label-equivalence-unanchored", "phase-model", "Label-equivalence group $id must contain distinct temperature variants of one complete-range phase family.", group.map { it.id })
    }
    solution.curves.forEachIndexed { index, curve -> if (curve.boundaryKind == "line-compound") {
        val start = solution.points.find { it.roleId == curve.startRoleId }?.point; val end = solution.points.find { it.roleId == curve.endRoleId }?.point
        if (start == null || end == null || abs(start.compositionBPercent - end.compositionBPercent) > AUDIT_EPSILON || abs(curve.recommendedControl.compositionBPercent - start.compositionBPercent) > AUDIT_EPSILON) auditAdd(violations, "line-compound-vertical", "phase-model", "A stoichiometric line-compound boundary must remain at one composition.", listOf("generated-curve:$index"))
        val site = puzzle.intermediateCompositions.find { it.id == curve.compositionSiteId }
        if (site == null || start == null || abs(start.compositionBPercent - site.compositionBPercent) > AUDIT_EPSILON) auditAdd(violations, "line-boundary-composition-ownership", "phase-model", "Every line-compound boundary must explicitly own and align with one fixed composition site.", listOf("generated-curve:$index"))
    } }
    puzzle.intermediateCompositions.forEach { composition ->
        val phases = composition.phaseIds.mapNotNull { phaseById[it] }
        if (phases.size != composition.phaseIds.size) auditAdd(violations, "intermediate-phases-defined", "phase-model", "${composition.id} contains an undefined phase.")
        if (phases.any { it.kind != "line-compound" || it.compositionSiteId != composition.id || abs((it.fixedCompositionBPercent ?: Double.NaN) - composition.compositionBPercent) > AUDIT_EPSILON }) auditAdd(violations, "line-compound-fixed-composition", "phase-model", "${composition.id} phases must explicitly share its one stoichiometric composition.")
    }
}

private fun auditNotation(puzzle: PuzzleDefinition, solution: HiddenSolution, violations: MutableList<EquilibriumViolation>) {
    val labels = puzzle.diagramLabels.associateBy { it.id }
    if (labels.size != puzzle.diagramLabels.size) auditAdd(violations, "diagram-label-id-unique", "phase-model", "Every diagram label token must have a unique id.")
    solution.expectedFields.forEach { field ->
        val labelIds = field.expectedLabelIds.orEmpty()
        if (labelIds.size != field.expectedAssemblage.size) auditAdd(violations, "field-label-projection-cardinality", "phase-model", "Field ${field.role} must project every thermodynamic phase to one diagram label.")
        else {
            val remaining = field.expectedAssemblage.toMutableList()
            labelIds.forEach { id -> val label = labels[id]; if (label == null) auditAdd(violations, "field-label-defined", "phase-model", "Field ${field.role} references undefined diagram label $id.") else { val index = remaining.indexOfFirst { it in label.phaseIds }; if (index < 0) auditAdd(violations, "field-label-projects-assemblage", "phase-model", "Label ${label.symbol} does not represent field ${field.role}.") else remaining.removeAt(index); if (field.expectedAssemblage.size == 1 && label.scope != "global-phase") auditAdd(violations, "single-phase-uses-global-notation", "phase-model", "Single-phase field ${field.role} must use global phase notation.") } }
        }
    }
    solution.invariants.forEachIndexed { index, invariant -> if (invariant.expectedAssemblage.any { invariant.participantNotation?.get(it) == null }) auditAdd(violations, "invariant-local-notation-complete", "phase-model", "Invariant ${index + 1} must define local notation for every participant.", listOf("generated-horizontal:$index")) }
}

fun auditPhaseEquilibria(puzzle: PuzzleDefinition, solution: HiddenSolution): PhaseEquilibriaAudit {
    val violations = mutableListOf<EquilibriumViolation>(); val legacy = "rule-composed" in puzzle.id || "composable-" in puzzle.id; val phaseById = puzzle.phases.associateBy { it.id }
    val diagram = generatedGeometry(solution); val fieldGeometry = diagram.geometry.filter { it !is QuadraticCurveGeometry || (it.fieldBoundary != false && BOUNDARY_RULES.getValue(it.boundaryKind ?: "phase-boundary").equilibriumBoundary) }
    val cells = extractFaces(diagram.points, diagram.geometry)
    val roles = mutableSetOf<String>(); solution.points.forEach { item ->
        if (!roles.add(item.roleId)) auditAdd(violations, "point-role-unique", "geometry", "Point role ${item.roleId} is duplicated.", listOf("point:${item.roleId}"))
        if (!item.point.compositionBPercent.isFinite() || !item.point.temperatureCelsius.isFinite() || item.point.compositionBPercent !in 0.0..100.0 || item.point.temperatureCelsius !in 0.0..1100.0) auditAdd(violations, "point-inside-domain", "geometry", "Point ${item.roleId} lies outside the T-X domain.", listOf("point:${item.roleId}"))
    }
    fieldGeometry.forEachIndexed { index, geometry ->
        if (hasIllegalIntersection(geometry, fieldGeometry.take(index), diagram.points)) auditAdd(violations, "boundaries-do-not-cross", "geometry", "Boundary ${geometry.id} crosses another boundary away from a declared node.", listOf(geometry.id))
        val line = geometryPolyline(geometry, diagram.points); if (line.size < 2 || sameLogicalPoint(line.first(), line.last())) auditAdd(violations, "boundary-nonzero", "geometry", "Boundary ${geometry.id} has zero extent.", listOf(geometry.id))
    }
    if (cells.size != puzzle.expectedFieldCount || cells.size != solution.expectedFields.size) auditAdd(violations, "field-count-contract", "topology", "Extracted ${cells.size} fields, but the puzzle declares ${puzzle.expectedFieldCount} and maps ${solution.expectedFields.size}.")
    val mapped = cells.map { auditFieldForCell(it, solution) }
    if (mapped.any { it == null } || mapped.filterNotNull().distinct().size != cells.size) auditAdd(violations, "field-map-bijective", "topology", "Every extracted face must map to exactly one independent field witness.")
    solution.expectedFields.forEach { field -> val unique = field.expectedAssemblage.distinct(); if (unique.size != field.expectedAssemblage.size || unique.size !in 1..2) auditAdd(violations, "binary-field-phase-count", "phase-rule", "Field ${field.role} must contain one or two distinct phases."); if (unique.any { it !in phaseById }) auditAdd(violations, "field-phases-defined", "phase-model", "Field ${field.role} references an undefined phase.") }
    val small = cells.filter { abs(polygonArea(it.polygon)) < 35 }; if (small.isNotEmpty()) auditAdd(violations, "finite-field-area", "geometry", "A phase field is degenerate or too small to represent a stable finite region.", small.map { it.id })
    val topCells = cells.filter { cell -> cell.boundary.any { it.geometryId == "frame-top" } }; val topField = topCells.singleOrNull()?.let { auditFieldForCell(it, solution) }
    if (topField?.expectedAssemblage?.singleOrNull()?.let { phaseById[it]?.kind } != "liquid") auditAdd(violations, "complete-diagram-liquid-top", "phase-rule", "A complete binary T-X diagram must have one connected homogeneous-liquid field across the high-temperature edge.")
    else { val topId = topField.expectedAssemblage.first(); if (topId != "L" || phaseById[topId]?.symbol != "L") auditAdd(violations, "homogeneous-liquid-notation", "phase-model", "The complete high-temperature field must use phase id and symbol L.", listOf(topId)) }
    val bottomCells = cells.filter { cell -> cell.boundary.any { it.geometryId == "frame-bottom" } }; val liquidBottom = bottomCells.filter { cell -> auditFieldForCell(cell, solution)?.expectedAssemblage?.any { phaseById[it]?.kind == "liquid" } == true }
    if (bottomCells.isEmpty() || liquidBottom.isNotEmpty()) auditAdd(violations, "complete-diagram-solid-bottom", "phase-rule", "A complete condensed binary T-X diagram cannot retain an equilibrium liquid phase on its low-temperature edge.", liquidBottom.map { it.id })
    val segmentCells = mutableMapOf<String, MutableList<Int>>(); cells.forEachIndexed { cellIndex, cell -> cell.boundary.forEach { edge -> edge.segmentId?.let { segmentCells.getOrPut(it) { mutableListOf() } += cellIndex } } }
    var adjacencyCount = 0; val reported = mutableSetOf<String>()
    segmentCells.forEach { (segmentId, adjacent) ->
        val sourceId = cells[adjacent.first()].boundary.first { it.segmentId == segmentId }.geometryId; val expected = if (sourceId in AUDIT_FRAME_IDS) 1 else 2
        if (adjacent.size != expected) { auditAdd(violations, "manifold-boundary-incidence", "topology", "Segment $segmentId has ${adjacent.size} adjacent fields; expected $expected.", listOf(sourceId)); return@forEach }
        if (adjacent.size != 2) return@forEach; adjacencyCount++
        val leftField = mapped[adjacent[0]] ?: return@forEach; val rightField = mapped[adjacent[1]] ?: return@forEach; val geometry = diagram.geometry.find { it.id == sourceId } ?: return@forEach
        val left = leftField.expectedAssemblage.toSet(); val right = rightField.expectedAssemblage.toSet(); val shared = left intersect right
        val sameFamily = left.any { a -> right.any { b -> samePhaseFamily(phaseById[a], phaseById[b]) } }
        val familyAllowed = geometry is QuadraticCurveGeometry && BOUNDARY_RULES.getValue(geometry.boundaryKind ?: "phase-boundary").permitsSameFamilyTransition
        if (!legacy && geometry is QuadraticCurveGeometry && shared.isEmpty() && !(sameFamily && familyAllowed) && reported.add("adj:$sourceId")) auditAdd(violations, "curve-field-adjacency", "phase-rule", "Crossing $sourceId replaces every phase at once.", listOf(sourceId))
        val lineCompoundScaffold = geometry is QuadraticCurveGeometry && geometry.boundaryKind == "line-compound" && left.any { phaseById[it]?.kind == "line-compound" }
        if (geometry is QuadraticCurveGeometry && left == right && geometry.semanticRole?.contains("-composed-line-") != true && !lineCompoundScaffold && reported.add("same:$sourceId")) auditAdd(violations, "boundary-changes-assemblage", "topology", "Boundary $sourceId separates identical phase assemblages.", listOf(sourceId))
    }
    auditInvariantReactions(puzzle, solution, phaseById, violations); auditPhaseModels(puzzle, solution, cells, phaseById, violations); auditNotation(puzzle, solution, violations)
    return PhaseEquilibriaAudit(violations.isEmpty(), violations, cells.size, adjacencyCount)
}

fun assertPhaseEquilibria(puzzle: PuzzleDefinition, solution: HiddenSolution) {
    val audit = auditPhaseEquilibria(puzzle, solution)
    require(audit.valid) { "${solution.puzzleId} failed phase-equilibria validation:\n${audit.violations.joinToString("\n") { "${it.ruleId}: ${it.message}" }}" }
}
