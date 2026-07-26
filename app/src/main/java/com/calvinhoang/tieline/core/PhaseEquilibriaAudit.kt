package com.calvinhoang.tieline.core

import kotlin.math.abs

data class EquilibriumViolation(
    val ruleId: String,
    val category: String,
    val message: String,
    val elementIds: List<String> = emptyList(),
)

data class PhaseEquilibriaAudit(
    val valid: Boolean,
    val violations: List<EquilibriumViolation>,
    val cellCount: Int,
    val adjacencyCount: Int,
)

private val AUDIT_FRAME_IDS = setOf("frame-left", "frame-right", "frame-top", "frame-bottom")
private const val AUDIT_EPSILON = 1e-5

private fun auditAdd(
    violations: MutableList<EquilibriumViolation>,
    ruleId: String,
    category: String,
    message: String,
    elementIds: List<String> = emptyList(),
) {
    violations += EquilibriumViolation(ruleId, category, message, elementIds)
}

private fun auditFieldForCell(cell: ExtractedCell, solution: HiddenSolution) =
    solution.expectedFields.find { sameLogicalPoint(it.witnessPoint, cell.labelPoint) }
        ?: solution.expectedFields.find { pointInPolygon(it.witnessPoint, cell.polygon) }

private fun auditBoundaryJunctions(
    puzzle: PuzzleDefinition,
    solution: HiddenSolution,
    violations: MutableList<EquilibriumViolation>,
) {
    val pointByRole = solution.points.associate { it.roleId to it.point }
    val halfEdgeDegree = mutableMapOf<String, Int>()
    fun add(roleId: String, count: Int) {
        halfEdgeDegree[roleId] = halfEdgeDegree.getOrDefault(roleId, 0) + count
    }
    fun equilibriumBoundary(curve: SolutionCurve): Boolean {
        if (curve.fieldBoundary == false) return false
        val kind = curve.boundaryKind ?: boundaryKindForRole(curve.semanticRole)
        return BOUNDARY_RULES.getValue(kind).equilibriumBoundary
    }

    solution.curves.filter(::equilibriumBoundary).forEachIndexed { index, curve ->
        if (pointByRole[curve.startRoleId] == null || pointByRole[curve.endRoleId] == null) {
            auditAdd(
                violations,
                "boundary-endpoints-exist",
                "geometry",
                "Equilibrium boundary ${index + 1} references a missing endpoint role.",
                listOf("generated-curve:$index"),
            )
        }
        add(curve.startRoleId, 1)
        add(curve.endRoleId, 1)
    }
    solution.invariants.forEach { invariant ->
        add(invariant.startRoleId, 1)
        invariant.interiorRoleIds.forEach { add(it, 2) }
        add(invariant.endRoleId, 1)
    }

    fun onFrame(point: LogicalPoint) =
        abs(point.compositionBPercent - puzzle.compositionMinPercentB) <= AUDIT_EPSILON ||
            abs(point.compositionBPercent - puzzle.compositionMaxPercentB) <= AUDIT_EPSILON ||
            abs(point.temperatureCelsius - puzzle.temperatureMinCelsius) <= AUDIT_EPSILON ||
            abs(point.temperatureCelsius - puzzle.temperatureMaxCelsius) <= AUDIT_EPSILON

    halfEdgeDegree.forEach { (roleId, degree) ->
        val point = pointByRole[roleId] ?: return@forEach
        if (!onFrame(point) && degree < 2) {
            auditAdd(
                violations,
                "interior-boundary-not-dangling",
                "topology",
                "Boundary node $roleId has graph degree $degree inside the diagram; an equilibrium boundary must meet another boundary or terminate on the frame.",
                listOf("point:$roleId"),
            )
        }
    }
    solution.invariants.forEachIndexed { index, invariant ->
        invariant.interiorRoleIds.forEach { roleId ->
            val degree = halfEdgeDegree.getOrDefault(roleId, 0)
            if (degree < 3) {
                auditAdd(
                    violations,
                    "invariant-interior-junction-degree",
                    "topology",
                    "Invariant ${index + 1} interior composition $roleId has graph degree $degree; the horizontal contributes two half-edges and at least one phase boundary must meet it.",
                    listOf("generated-horizontal:$index", "point:$roleId"),
                )
            }
        }
    }
}

private fun auditInvariantReactions(
    puzzle: PuzzleDefinition,
    solution: HiddenSolution,
    phaseById: Map<String, PhaseDefinition>,
    violations: MutableList<EquilibriumViolation>,
) {
    val pointByRole = solution.points.associate { it.roleId to it.point }
    solution.invariants.forEachIndexed { index, invariant ->
        val id = "generated-horizontal:$index"
        val orderedRoles = listOf(invariant.startRoleId) + invariant.interiorRoleIds + invariant.endRoleId
        val orderedPoints = orderedRoles.map(pointByRole::get)
        if (orderedPoints.any { it == null }) {
            auditAdd(violations, "invariant-points-exist", "geometry", "Invariant ${index + 1} references a missing point.", listOf(id))
            return@forEachIndexed
        }
        if (orderedPoints.any { abs(requireNotNull(it).temperatureCelsius - invariant.temperatureCelsius) > AUDIT_EPSILON }) {
            auditAdd(violations, "invariant-isothermal", "geometry", "Invariant ${index + 1} is not horizontal at one temperature.", listOf(id))
        }
        if (orderedPoints.zipWithNext().any { (left, right) ->
                requireNotNull(left).compositionBPercent >= requireNotNull(right).compositionBPercent - AUDIT_EPSILON
            }
        ) {
            auditAdd(violations, "invariant-composition-order", "reaction", "Invariant ${index + 1} does not have strictly ordered phase compositions.", listOf(id))
        }

        val uniquePhases = invariant.expectedAssemblage.distinct()
        if (uniquePhases.size != 3 || invariant.expectedAssemblage.size != 3) {
            val degrees = if (uniquePhases.isEmpty()) "undefined" else condensedBinaryDegreesOfFreedom(uniquePhases.size).toString()
            auditAdd(violations, "binary-invariant-three-phases", "phase-rule", "Invariant ${index + 1} must contain exactly three distinct phases so fixed-pressure binary F = 3 - P = 0 (observed F=$degrees).", listOf(id))
        }
        if (uniquePhases.any { it !in phaseById }) {
            auditAdd(violations, "invariant-phases-defined", "phase-model", "Invariant ${index + 1} references an undefined phase.", listOf(id))
        }

        val rule = REACTION_RULES[invariant.reactionType] ?: return@forEachIndexed
        val reactants = invariant.reactantPhaseIds.orEmpty()
        val products = invariant.productPhaseIds.orEmpty()
        val partition = reactants + products
        if (invariant.interiorRoleIds.size != 1 || partition.size != 3 ||
            partition.distinct().size != 3 || uniquePhases.any { it !in partition }
        ) {
            auditAdd(violations, "reaction-participants-explicit", "reaction", "Invariant ${index + 1} must explicitly partition its three phases into reactants and products.", listOf(id))
            return@forEachIndexed
        }

        val reactantKinds = reactants.map { thermodynamicKind(phaseById[it]) }.sortedBy { it }
        val productKinds = products.map { thermodynamicKind(phaseById[it]) }.sortedBy { it }
        if (reactantKinds != rule.reactantKinds.sorted() || productKinds != rule.productKinds.sorted()) {
            auditAdd(violations, "reaction-phase-kinds", "reaction", "${rule.title} participants do not match ${rule.coolingEquation}.", listOf(id))
        }
        val interiorRoleId = invariant.interiorRoleIds.first()
        val interiorPhase = uniquePhases.find { invariant.phaseCompositionRoleIds?.get(it) == interiorRoleId }
        val onePhaseSide = if (rule.interiorCompositionSide == "reactants") reactants else products
        if (onePhaseSide.size != 1 || interiorPhase != onePhaseSide.firstOrNull()) {
            auditAdd(violations, "reaction-interior-composition", "reaction", "${rule.title} requires the one-phase-side composition strictly between the two-phase-side compositions.", listOf(id))
        }
        val mappedRoles = uniquePhases.map { invariant.phaseCompositionRoleIds?.get(it) }
        if (mappedRoles.any { it == null } || mappedRoles.distinct().size != 3 || mappedRoles.any { it !in orderedRoles }) {
            auditAdd(violations, "reaction-composition-ownership", "reaction", "Invariant ${index + 1} must assign one distinct composition role to every phase.", listOf(id))
        }
        if (invariant.reactionType == "eutectoid" && reactants.size == 1 && products.size == 2) {
            fun normalizedIncidence(fields: List<List<String>>) =
                fields.map { it.toSet() }.toSet()

            val parent = reactants.single()
            val orderedProducts = products.sortedBy { phaseId ->
                invariant.phaseCompositionRoleIds?.get(phaseId)
                    ?.let(pointByRole::get)
                    ?.compositionBPercent
                    ?: Double.POSITIVE_INFINITY
            }
            val requiredAbove = setOf(
                setOf(orderedProducts[0], parent),
                setOf(parent, orderedProducts[1]),
            )
            val requiredBelow = setOf(setOf(orderedProducts[0], orderedProducts[1]))
            val incidence = invariant.incidence
            if (incidence != null &&
                (normalizedIncidence(incidence.above) != requiredAbove ||
                normalizedIncidence(incidence.below) != requiredBelow
                )
            ) {
                auditAdd(
                    violations,
                    "eutectoid-parent-field-incidence",
                    "reaction",
                    "Eutectoid ${index + 1} must have product + parent and parent + product fields immediately above the invariant, and the two-product field immediately below it. The parent may be any solid phase; this rule is based on reaction roles, not A/B edge position.",
                    listOf(id, parent) + orderedProducts,
                )
            }
        }
        if (invariant.reactionType == "monotectoid") {
            val parent = phaseById[reactants.first()]
            if (products.none { samePhaseFamily(parent, phaseById[it]) }) {
                auditAdd(violations, "monotectoid-same-solution-family", "phase-model", "A monotectoid must retain one product in the parent solid-solution family.", listOf(id))
            }
        }
    }

    if (puzzle.requiredInvariants.size != solution.invariants.size) {
        auditAdd(violations, "invariant-contract-count", "topology", "The puzzle and hidden solution disagree on the invariant count.")
    }
    solution.invariants.forEachIndexed { index, invariant ->
        val required = puzzle.requiredInvariants.getOrNull(index) ?: return@forEachIndexed
        if (required.reactionType != invariant.reactionType ||
            required.reactantPhaseIds.orEmpty() != invariant.reactantPhaseIds.orEmpty() ||
            required.productPhaseIds.orEmpty() != invariant.productPhaseIds.orEmpty() ||
            required.phaseCompositionRoleIds.orEmpty() != invariant.phaseCompositionRoleIds.orEmpty()
        ) {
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
    val legacyComposed = "rule-composed" in puzzle.id || "composable-" in puzzle.id
    puzzle.phases
        .filter { it.kind == "line-compound" || it.kind == "intermediate-solid-solution" }
        .groupBy { it.symbol }
        .filterValues { it.size > 1 }
        .forEach { (symbol, phases) ->
            auditAdd(violations, "intermediate-phase-symbol-unique", "phase-model", "Intermediate symbol $symbol is assigned to unrelated phases ${phases.joinToString { it.id }}.", phases.map { it.id })
        }

    puzzle.phases.forEach { phase ->
        val singlePhaseCells = cells.filter { auditFieldForCell(it, solution)?.expectedAssemblage == listOf(phase.id) }
        if (phase.kind == "line-compound" && singlePhaseCells.isNotEmpty()) {
            auditAdd(violations, "line-compound-zero-width", "phase-model", "Line compound ${phase.id} cannot occupy a finite-area single-phase field.", singlePhaseCells.map { it.id })
        }
        if (!legacyComposed && phase.kind == "intermediate-solid-solution" && singlePhaseCells.isEmpty()) {
            auditAdd(violations, "solid-solution-finite-width", "phase-model", "Intermediate solid solution ${phase.id} requires a finite-area single-phase field.", listOf(phase.id))
        }

        val touchesLeft = singlePhaseCells.any { cell -> cell.boundary.any { it.geometryId == "frame-left" } }
        val touchesRight = singlePhaseCells.any { cell -> cell.boundary.any { it.geometryId == "frame-right" } }
        if (!legacyComposed && phase.compositionRole == "a-terminal" && (!touchesLeft || touchesRight)) {
            auditAdd(violations, "a-terminal-domain", "phase-model", "${phase.id} is declared A-terminal but does not occupy only the A-side composition edge.", listOf(phase.id))
        }
        if (!legacyComposed && phase.compositionRole == "b-terminal" && (!touchesRight || touchesLeft)) {
            auditAdd(violations, "b-terminal-domain", "phase-model", "${phase.id} is declared B-terminal but does not occupy only the B-side composition edge.", listOf(phase.id))
        }
        if (!legacyComposed && phase.compositionRole == "intermediate" && (touchesLeft || touchesRight)) {
            auditAdd(violations, "intermediate-domain", "phase-model", "${phase.id} is declared intermediate but reaches an end-member composition edge.", listOf(phase.id))
        }
        if (!legacyComposed && phase.compositionRole == "complete-range" && (!touchesLeft || !touchesRight)) {
            auditAdd(violations, "complete-range-domain", "phase-model", "${phase.id} is declared a complete-range solution but does not reach both end-member composition edges.", listOf(phase.id))
        }

        val canonicalSymbol = when {
            phase.compositionRole == "a-terminal" -> "\u03b1"
            phase.compositionRole == "b-terminal" -> "\u03b2"
            phase.compositionRole == "complete-range" && phase.temperatureRole == "low-temperature" -> "\u03b1"
            phase.compositionRole == "complete-range" && phase.temperatureRole == "high-temperature" -> "\u03b2"
            else -> null
        }
        if (!legacyComposed && canonicalSymbol != null && phase.symbol != canonicalSymbol) {
            auditAdd(violations, "phase-notation-role", "phase-model", "${phase.id} must use $canonicalSymbol for its declared composition/temperature role.", listOf(phase.id))
        }
    }

    val liquidPhases = puzzle.phases.filter { it.kind == "liquid" }
    val topLiquidIds = cells
        .filter { cell -> cell.boundary.any { it.geometryId == "frame-top" } }
        .flatMap { cell -> auditFieldForCell(cell, solution)?.expectedAssemblage?.takeIf { it.size == 1 }.orEmpty() }
        .toSet()
    val topLiquid = liquidPhases.find { it.id in topLiquidIds }
    when (liquidPhases.size) {
        1 -> if (liquidPhases.first().symbol != "L") {
            auditAdd(violations, "liquid-notation-role", "phase-model", "A single homogeneous liquid must use L.", listOf(liquidPhases.first().id))
        }
        2 -> {
            val branchLiquid = liquidPhases.find { it.id != topLiquid?.id }
            if (topLiquid?.symbol != "L\u2081" || branchLiquid?.symbol != "L\u2082") {
                auditAdd(violations, "liquid-notation-role", "phase-model", "A monotectic parent liquid must be L\u2081 and its separated liquid product must be L\u2082.", liquidPhases.map { it.id })
            }
        }
        in 3..Int.MAX_VALUE -> {
            val branchSymbols = liquidPhases.filter { it.id != topLiquid?.id }.map { it.symbol }
            val expectedBranchSymbols = liquidPhases.drop(1).mapIndexed { index, _ -> "L${subscript(index + 1)}" }
            if (topLiquid?.symbol != "L" || branchSymbols.distinct().size != branchSymbols.size || expectedBranchSymbols.any { it !in branchSymbols }) {
                auditAdd(violations, "liquid-notation-role", "phase-model", "A homogeneous parent liquid must use L; immiscible branches must use distinct L\u2081, L\u2082, … notation.", liquidPhases.map { it.id })
            }
        }
    }

    solution.invariants.filter { it.reactionType == "monotectic" }.forEach { invariant ->
        val parent = phaseById[invariant.reactantPhaseIds.orEmpty().find { phaseById[it]?.kind == "liquid" }]
        val product = phaseById[invariant.productPhaseIds.orEmpty().find { phaseById[it]?.kind == "liquid" }]
        if (parent?.symbol != "L\u2081" || product?.symbol != "L\u2082") {
            auditAdd(violations, "monotectic-liquid-identity", "reaction", "Monotectic notation must follow L\u2081 → L\u2082 + solid on cooling.", listOfNotNull(parent?.id, product?.id))
        }
    }

    puzzle.phases.filter { it.labelEquivalenceGroup != null }.groupBy { requireNotNull(it.labelEquivalenceGroup) }.forEach { (groupId, group) ->
        val familyIds = group.map { it.phaseFamilyId }.toSet()
        val temperatureRoles = group.map { it.temperatureRole }.toSet()
        if (group.size < 2 || familyIds.size != 1 || null in familyIds ||
            group.any { it.compositionRole != "complete-range" } || temperatureRoles.size != group.size || null in temperatureRoles
        ) {
            auditAdd(violations, "label-equivalence-unanchored", "phase-model", "Label-equivalence group $groupId must contain distinct temperature variants of one complete-range phase family.", group.map { it.id })
        }
    }

    puzzle.phases.filter { it.phaseFamilyId != null }.groupBy { requireNotNull(it.phaseFamilyId) }.forEach { (groupId, group) ->
        if (group.size < 2 || group.any { it.compositionGroupId != null || it.kind == "line-compound" } ||
            group.all { it.kind == "line-compound" || it.kind == "liquid" }
        ) return@forEach
        group.forEach { phase ->
            val finiteSinglePhaseField = cells.any { auditFieldForCell(it, solution)?.expectedAssemblage == listOf(phase.id) }
            if (!finiteSinglePhaseField) {
                auditAdd(violations, "phase-variant-finite-domain", "phase-model", "Phase variant ${phase.id} in $groupId requires its own finite single-phase domain.", listOf(phase.id))
            }
        }
    }

    solution.curves.forEachIndexed { index, curve ->
        if (curve.boundaryKind != "line-compound") return@forEachIndexed
        val start = solution.points.find { it.roleId == curve.startRoleId }?.point
        val end = solution.points.find { it.roleId == curve.endRoleId }?.point
        if (start == null || end == null || abs(start.compositionBPercent - end.compositionBPercent) > AUDIT_EPSILON ||
            abs(curve.recommendedControl.compositionBPercent - start.compositionBPercent) > AUDIT_EPSILON
        ) {
            auditAdd(violations, "line-compound-vertical", "phase-model", "A stoichiometric line-compound boundary must remain at one composition.", listOf("generated-curve:$index"))
        }
        val site = puzzle.intermediateCompositions.find { it.id == curve.compositionSiteId }
        if (site == null || start == null || abs(start.compositionBPercent - site.compositionBPercent) > AUDIT_EPSILON) {
            auditAdd(violations, "line-boundary-composition-ownership", "phase-model", "Every line-compound boundary must explicitly own and align with one fixed composition site (curve ${curve.compositionSiteId ?: "unowned"} at ${start?.compositionBPercent ?: "missing"}; site ${site?.compositionBPercent ?: "missing"}).", listOf("generated-curve:$index"))
        }
    }

    puzzle.intermediateCompositions.forEach { composition ->
        val groupPhases = composition.phaseIds.mapNotNull(phaseById::get)
        if (groupPhases.size != composition.phaseIds.size) {
            auditAdd(violations, "intermediate-phases-defined", "phase-model", "${composition.id} contains an undefined phase.")
        }
        if (groupPhases.any { phase ->
                phase.kind != "line-compound" || phase.compositionSiteId != composition.id ||
                    abs((phase.fixedCompositionBPercent ?: Double.NaN) - composition.compositionBPercent) > AUDIT_EPSILON
            }
        ) {
            auditAdd(violations, "line-compound-fixed-composition", "phase-model", "${composition.id} phases must explicitly share its one stoichiometric composition.")
        }
    }

    puzzle.phases.filter { it.intermediateThermalMode != null }.forEach { phase ->
        val mode = requireNotNull(phase.intermediateThermalMode)
        val expectedReaction = if (mode == "incongruent") "peritectic" else mode
        val matchingInvariant = solution.invariants.find { it.reactionType == expectedReaction && phase.id in it.expectedAssemblage }
        if (mode == "congruent" && solution.points.none { it.roleId == "${phase.id}-peak-composed" }) {
            auditAdd(violations, "congruent-intermediate-peak", "phase-model", "${phase.id} must terminate at its own liquidus peak.", listOf(phase.id))
        }
        if (mode == "incongruent" && (matchingInvariant == null || phase.id !in matchingInvariant.productPhaseIds.orEmpty())) {
            auditAdd(violations, "incongruent-intermediate-peritectic", "reaction", "${phase.id} must terminate as the solid product of a peritectic.", listOf(phase.id))
        }
        if ((mode == "eutectoid" || mode == "peritectoid") &&
            (matchingInvariant == null || matchingInvariant.expectedAssemblage.any { phaseById[it]?.kind == "liquid" })
        ) {
            auditAdd(violations, "subsolidus-intermediate-invariant", "reaction", "${phase.id} must be realized by its liquid-free $mode invariant.", listOf(phase.id))
        }
        val finitePartialField = solution.expectedFields.any {
            it.expectedAssemblage == listOf(phase.id) && it.texture == "partial-solubility"
        }
        if (phase.partialSolubility == true && (phase.kind != "intermediate-solid-solution" || !finitePartialField)) {
            auditAdd(violations, "intermediate-partial-solubility-field", "phase-model", "${phase.id} is marked partially soluble but has no finite-width single-phase field.", listOf(phase.id))
        }
        if (phase.partialSolubility == false && phase.kind != "line-compound") {
            auditAdd(violations, "intermediate-fixed-composition-kind", "phase-model", "${phase.id} is fixed-composition and must remain a line compound.", listOf(phase.id))
        }
    }
}

private fun subscript(value: Int): String = value.toString().map { digit ->
    when (digit) {
        '0' -> '₀'; '1' -> '₁'; '2' -> '₂'; '3' -> '₃'; '4' -> '₄'
        '5' -> '₅'; '6' -> '₆'; '7' -> '₇'; '8' -> '₈'; else -> '₉'
    }
}.joinToString("")

private fun auditSpinodal(
    solution: HiddenSolution,
    diagram: GeneratedGeometry,
    cells: List<ExtractedCell>,
    violations: MutableList<EquilibriumViolation>,
) {
    val spinodalCurves = solution.curves.mapIndexedNotNull { index, curve ->
        if (curve.boundaryKind == "stability-guide") index to curve else null
    }
    if (spinodalCurves.isEmpty()) return
    if (spinodalCurves.size != 2 || spinodalCurves.any { it.second.fieldBoundary != false }) {
        auditAdd(violations, "spinodal-is-stability-guide", "phase-model", "A spinodal must be a paired, non-equilibrium stability guide inside a miscibility gap.", spinodalCurves.map { "generated-curve:${it.first}" })
        return
    }
    val peakRoles = spinodalCurves.flatMap { (_, curve) -> listOf(curve.startRoleId, curve.endRoleId) }.filter { "peak" in it }
    if (peakRoles.size != 2 || peakRoles[0] != peakRoles[1]) {
        auditAdd(violations, "spinodal-critical-tangency", "geometry", "Both spinodal branches must terminate at the binodal critical point.")
    }
    spinodalCurves.forEach { (index, _) ->
        val geometry = diagram.geometry.find { it.id == "generated-curve:$index" } ?: return@forEach
        val line = geometryPolyline(geometry, diagram.points)
        val midpoint = line[line.size / 2]
        val containingCell = cells.find { pointInPolygon(midpoint, it.polygon) }
        val field = containingCell?.let { auditFieldForCell(it, solution) }
        if (field == null || field.expectedAssemblage.size != 2 || field.expectedAssemblage.any { !it.startsWith("L") }) {
            auditAdd(violations, "spinodal-inside-two-liquid-field", "phase-model", "Spinodal branches must lie inside the equilibrium two-liquid field.", listOf(geometry.id))
        }
    }
}

private fun auditDiagramNotation(
    puzzle: PuzzleDefinition,
    solution: HiddenSolution,
    violations: MutableList<EquilibriumViolation>,
) {
    val labels = puzzle.diagramLabels.associateBy { it.id }
    if (labels.size != puzzle.diagramLabels.size) {
        auditAdd(violations, "diagram-label-id-unique", "phase-model", "Every diagram label token must have a unique id.")
    }
    solution.expectedFields.forEach { field ->
        val labelIds = field.expectedLabelIds.orEmpty()
        if (labelIds.size != field.expectedAssemblage.size) {
            auditAdd(violations, "field-label-projection-cardinality", "phase-model", "Field ${field.role} must project every thermodynamic phase to one diagram label.")
            return@forEach
        }
        val remaining = field.expectedAssemblage.toMutableList()
        labelIds.forEach { labelId ->
            val label = labels[labelId]
            if (label == null) {
                auditAdd(violations, "field-label-defined", "phase-model", "Field ${field.role} references undefined diagram label $labelId.")
                return@forEach
            }
            val index = remaining.indexOfFirst { it in label.phaseIds }
            if (index < 0) {
                auditAdd(violations, "field-label-projects-assemblage", "phase-model", "Label ${label.symbol} does not represent any remaining phase in field ${field.role}.")
            } else {
                remaining.removeAt(index)
            }
            if (field.expectedAssemblage.size == 1 && label.scope != "global-phase") {
                auditAdd(violations, "single-phase-uses-global-notation", "phase-model", "Single-phase field ${field.role} must use global phase notation, not an invariant branch subscript.")
            }
        }
    }
    solution.invariants.forEachIndexed { index, invariant ->
        if (invariant.expectedAssemblage.any { invariant.participantNotation?.get(it) == null }) {
            auditAdd(violations, "invariant-local-notation-complete", "phase-model", "Invariant ${index + 1} must define local notation for every participant.", listOf("generated-horizontal:$index"))
        }
    }
}

fun auditPhaseEquilibria(puzzle: PuzzleDefinition, solution: HiddenSolution): PhaseEquilibriaAudit {
    val violations = mutableListOf<EquilibriumViolation>()
    val legacyComposed = "rule-composed" in puzzle.id || "composable-" in puzzle.id
    val phaseById = puzzle.phases.associateBy { it.id }
    val diagram = generatedGeometry(solution)
    val fieldGeometry = diagram.geometry.filter {
        it !is QuadraticCurveGeometry ||
            (it.fieldBoundary != false && BOUNDARY_RULES.getValue(it.boundaryKind ?: "phase-boundary").equilibriumBoundary)
    }
    val cells = extractFaces(diagram.points, diagram.geometry)

    val roles = mutableSetOf<String>()
    solution.points.forEach { item ->
        if (!roles.add(item.roleId)) {
            auditAdd(violations, "point-role-unique", "geometry", "Point role ${item.roleId} is duplicated.", listOf("point:${item.roleId}"))
        }
        if (!item.point.compositionBPercent.isFinite() || !item.point.temperatureCelsius.isFinite() ||
            item.point.compositionBPercent !in 0.0..100.0 || item.point.temperatureCelsius !in 0.0..1100.0
        ) {
            auditAdd(violations, "point-inside-domain", "geometry", "Point ${item.roleId} lies outside the T-X domain.", listOf("point:${item.roleId}"))
        }
    }
    fieldGeometry.forEachIndexed { index, geometry ->
        if (hasIllegalIntersection(geometry, fieldGeometry.take(index), diagram.points)) {
            auditAdd(violations, "boundaries-do-not-cross", "geometry", "Boundary ${geometry.id} crosses another boundary away from a declared node.", listOf(geometry.id))
        }
        val line = geometryPolyline(geometry, diagram.points)
        if (line.size < 2 || sameLogicalPoint(line.first(), line.last())) {
            auditAdd(violations, "boundary-nonzero", "geometry", "Boundary ${geometry.id} has zero extent.", listOf(geometry.id))
        }
    }

    if (cells.size != puzzle.expectedFieldCount || cells.size != solution.expectedFields.size) {
        auditAdd(violations, "field-count-contract", "topology", "Extracted ${cells.size} fields, but the puzzle declares ${puzzle.expectedFieldCount} and maps ${solution.expectedFields.size}.")
    }
    val mappedFields = cells.map { auditFieldForCell(it, solution) }
    if (mappedFields.any { it == null } || mappedFields.filterNotNull().distinct().size != cells.size) {
        auditAdd(violations, "field-map-bijective", "topology", "Every extracted face must map to exactly one independent field witness.")
    }
    solution.expectedFields.forEach { field ->
        val unique = field.expectedAssemblage.distinct()
        if (unique.size != field.expectedAssemblage.size || unique.size !in 1..2) {
            val degrees = if (unique.isEmpty()) "undefined" else condensedBinaryDegreesOfFreedom(unique.size).toString()
            auditAdd(violations, "binary-field-phase-count", "phase-rule", "Field ${field.role} must contain one or two distinct phases (fixed-pressure binary F = 3 - P; observed F=$degrees).")
        }
        if (unique.any { it !in phaseById }) {
            auditAdd(violations, "field-phases-defined", "phase-model", "Field ${field.role} references an undefined phase.")
        }
    }

    val pointByRole = solution.points.associate { it.roleId to it.point }
    solution.invariants.forEachIndexed { invariantIndex, invariant ->
        if (invariant.incidence == null && invariant.reactionType !in setOf("catatectic", "eutectoid")) return@forEachIndexed
        val adjacent = cells.mapIndexedNotNull { cellIndex, cell ->
            mappedFields[cellIndex]?.takeIf { cell.boundary.any { edge -> edge.geometryId == "generated-horizontal:$invariantIndex" } }
                ?.let { cell to it }
        }
        fun keys(above: Boolean) = adjacent
            .filter { (cell, _) -> if (above) cell.labelPoint.temperatureCelsius > invariant.temperatureCelsius else cell.labelPoint.temperatureCelsius < invariant.temperatureCelsius }
            .map { (_, field) -> field.expectedAssemblage.sorted().joinToString("+") }
            .toSet()
        fun assemblageKey(phases: List<String>) = phases.sorted().joinToString("+")
        val above = keys(true)
        val below = keys(false)
        val derivedEutectoid = if (invariant.reactionType == "eutectoid") {
            val parent = invariant.reactantPhaseIds.orEmpty().singleOrNull()
            val products = invariant.productPhaseIds.orEmpty().sortedBy { phaseId ->
                invariant.phaseCompositionRoleIds?.get(phaseId)
                    ?.let(pointByRole::get)
                    ?.compositionBPercent
                    ?: Double.POSITIVE_INFINITY
            }
            if (parent != null && products.size == 2) {
                InvariantIncidence(
                    above = listOf(listOf(products[0], parent), listOf(parent, products[1])),
                    below = listOf(listOf(products[0], products[1])),
                )
            } else {
                null
            }
        } else {
            null
        }
        val leftProduct = invariant.expectedAssemblage.getOrNull(0)
        val parent = invariant.expectedAssemblage.getOrNull(1)
        val rightProduct = invariant.expectedAssemblage.getOrNull(2)
        val expectedAbove = (derivedEutectoid ?: invariant.incidence)?.above?.map(::assemblageKey)?.toSet()
            ?: setOfNotNull(
                if (leftProduct != null && parent != null) assemblageKey(listOf(leftProduct, parent)) else null,
                if (parent != null && rightProduct != null) assemblageKey(listOf(parent, rightProduct)) else null,
            )
        val expectedBelow = (derivedEutectoid ?: invariant.incidence)?.below?.map(::assemblageKey)?.toSet()
            ?: setOfNotNull(if (leftProduct != null && rightProduct != null) assemblageKey(listOf(leftProduct, rightProduct)) else null)
        if (above != expectedAbove || below != expectedBelow) {
            val ruleId = if (invariant.reactionType == "catatectic") "catatectic-decomposition-incidence" else "invariant-local-incidence"
            auditAdd(violations, ruleId, "reaction", "${invariant.reactionType} incidence is above [${above.joinToString(" | ")}] / below [${below.joinToString(" | ")}], expected above [${expectedAbove.joinToString(" | ")}] / below [${expectedBelow.joinToString(" | ")}].", listOf("generated-horizontal:$invariantIndex"))
        }
    }

    val smallCells = cells.filter { abs(polygonArea(it.polygon)) < 35 }
    if (smallCells.isNotEmpty()) {
        auditAdd(violations, "finite-field-area", "geometry", "A phase field is degenerate or too small to represent a stable finite region.", smallCells.map { it.id })
    }

    val topCells = cells.filter { cell -> cell.boundary.any { it.geometryId == "frame-top" } }
    val topField = topCells.singleOrNull()?.let { auditFieldForCell(it, solution) }
    if (topField == null || topField.expectedAssemblage.size != 1 || phaseById[topField.expectedAssemblage.first()]?.kind != "liquid") {
        auditAdd(violations, "complete-diagram-liquid-top", "phase-rule", "A complete binary T-X diagram must have one connected homogeneous-liquid field across the high-temperature edge.")
    } else {
        val topPhaseId = topField.expectedAssemblage.first()
        if (topPhaseId != "L" || phaseById[topPhaseId]?.symbol != "L") {
            auditAdd(violations, "homogeneous-liquid-notation", "phase-model", "The complete high-temperature field must use phase id and symbol L; L\u2081 and L\u2082 are reserved for coexisting liquid compositions and their invariant reaction.", listOf(topPhaseId))
        }
    }

    val bottomCells = cells.filter { cell -> cell.boundary.any { it.geometryId == "frame-bottom" } }
    val liquidBottomCells = bottomCells.filter { cell ->
        auditFieldForCell(cell, solution)?.expectedAssemblage?.any { phaseById[it]?.kind == "liquid" } == true
    }
    if (bottomCells.isEmpty() || liquidBottomCells.isNotEmpty()) {
        auditAdd(violations, "complete-diagram-solid-bottom", "phase-rule", "A complete condensed binary T-X diagram cannot retain an equilibrium liquid phase on its low-temperature edge.", liquidBottomCells.map { it.id })
    }

    val segmentCells = mutableMapOf<String, MutableList<Int>>()
    cells.forEachIndexed { cellIndex, cell ->
        cell.boundary.forEach { edge -> edge.segmentId?.let { segmentCells.getOrPut(it) { mutableListOf() } += cellIndex } }
    }
    var adjacencyCount = 0
    val reportedAdjacencyRules = mutableSetOf<String>()
    segmentCells.forEach { (segmentId, adjacent) ->
        val sourceId = cells[adjacent.first()].boundary.first { it.segmentId == segmentId }.geometryId
        val expectedIncidence = if (sourceId in AUDIT_FRAME_IDS) 1 else 2
        if (adjacent.size != expectedIncidence) {
            auditAdd(violations, "manifold-boundary-incidence", "topology", "Segment $segmentId has ${adjacent.size} adjacent fields; expected $expectedIncidence.", listOf(sourceId))
            return@forEach
        }
        if (adjacent.size != 2) return@forEach
        adjacencyCount += 1
        val leftField = mappedFields[adjacent[0]] ?: return@forEach
        val rightField = mappedFields[adjacent[1]] ?: return@forEach
        val geometry = diagram.geometry.find { it.id == sourceId } ?: return@forEach
        val left = leftField.expectedAssemblage.toSet()
        val right = rightField.expectedAssemblage.toSet()
        val shared = left intersect right
        val sameFamily = left.any { a -> right.any { b -> samePhaseFamily(phaseById[a], phaseById[b]) } }
        val familyTransitionAllowed = geometry is QuadraticCurveGeometry &&
            BOUNDARY_RULES.getValue(geometry.boundaryKind ?: "phase-boundary").permitsSameFamilyTransition
        if (!legacyComposed && geometry is QuadraticCurveGeometry && shared.isEmpty() && !(sameFamily && familyTransitionAllowed)) {
            if (reportedAdjacencyRules.add("curve-field-adjacency:$sourceId")) {
                auditAdd(violations, "curve-field-adjacency", "phase-rule", "Crossing $sourceId replaces every phase at once, which is not a valid binary equilibrium boundary.", listOf(sourceId))
            }
        }
        if (geometry is QuadraticCurveGeometry && geometry.boundaryKind == "ordering-boundary") {
            val leftPhase = left.singleOrNull()?.let(phaseById::get)
            val rightPhase = right.singleOrNull()?.let(phaseById::get)
            if (!samePhaseFamily(leftPhase, rightPhase) && reportedAdjacencyRules.add("ordering-inside-one-solution:$sourceId")) {
                auditAdd(violations, "ordering-inside-one-solution", "phase-model", "Ordering boundary $sourceId must separate two single-phase variants of the same solid solution.", listOf(sourceId))
            }
        }
        val lineCompoundScaffold = geometry is QuadraticCurveGeometry && geometry.boundaryKind == "line-compound" &&
            left.any { phaseById[it]?.kind == "line-compound" }
        if (geometry is QuadraticCurveGeometry && left == right && geometry.semanticRole?.contains("-composed-line-") != true &&
            !lineCompoundScaffold && reportedAdjacencyRules.add("boundary-changes-assemblage:$sourceId")
        ) {
            auditAdd(violations, "boundary-changes-assemblage", "topology", "Boundary $sourceId separates identical phase assemblages.", listOf(sourceId))
        }
        if (geometry is InvariantHorizontalGeometry) {
            val invariantIndex = sourceId.substringAfterLast(':').toIntOrNull() ?: return@forEach
            val invariant = solution.invariants.getOrNull(invariantIndex) ?: return@forEach
            fun identity(phaseId: String) = phaseById[phaseId]?.phaseFamilyId ?: phaseId
            val union = (left + right).map(::identity).toSet()
            val declared = invariant.expectedAssemblage.map(::identity).toSet()
            if (union != declared && reportedAdjacencyRules.add("invariant-adjacent-phases:$sourceId")) {
                auditAdd(violations, "invariant-adjacent-phases", "reaction", "Fields adjoining $sourceId do not realize its declared three-phase reaction.", listOf(sourceId))
            }
        }
    }

    auditBoundaryJunctions(puzzle, solution, violations)
    auditInvariantReactions(puzzle, solution, phaseById, violations)
    auditPhaseModels(puzzle, solution, cells, phaseById, violations)
    auditSpinodal(solution, diagram, cells, violations)
    auditDiagramNotation(puzzle, solution, violations)
    return PhaseEquilibriaAudit(violations.isEmpty(), violations, cells.size, adjacencyCount)
}

fun assertPhaseEquilibria(puzzle: PuzzleDefinition, solution: HiddenSolution) {
    val audit = auditPhaseEquilibria(puzzle, solution)
    require(audit.valid) {
        "${solution.puzzleId} failed phase-equilibria validation:\n${audit.violations.joinToString("\n") { "${it.ruleId}: ${it.message}" }}"
    }
}
