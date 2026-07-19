package com.calvinhoang.tieline.core

private data class BranchFamily(
    val familyId: String,
    val phaseIds: MutableSet<PhaseId>,
    val globalLabelId: DiagramLabelId,
    val globalSymbol: String,
    val localSymbols: MutableMap<PhaseId, String>,
)

private fun subscript(value: Int) = value.toString().replace("1", "₁").replace("2", "₂").replace("3", "₃")

private fun localSymbolsForInvariant(invariant: HiddenInvariantSolution, phases: List<PhaseDefinition>): Map<PhaseId, String> {
    val byId = phases.associateBy { it.id }
    val notation = invariant.expectedAssemblage.associateWith { byId[it]?.symbol ?: it }.toMutableMap()
    val liquids = invariant.expectedAssemblage.filter { byId[it]?.kind == "liquid" }
    when (invariant.reactionType) {
        "monotectic" -> {
            invariant.reactantPhaseIds?.find { byId[it]?.kind == "liquid" }?.let { notation[it] = "L₁" }
            invariant.productPhaseIds?.find { byId[it]?.kind == "liquid" }?.let { notation[it] = "L₂" }
        }
        "syntectic" -> liquids.forEachIndexed { index, id -> notation[id] = "L${subscript(index + 1)}" }
        "monotectoid" -> {
            val branches = invariant.expectedAssemblage.groupBy { byId[it]?.phaseFamilyId }.filterKeys { it != null }.values.find { it.size > 1 }.orEmpty()
            invariant.reactantPhaseIds?.find { it in branches }?.let { notation[it] = "α₁" }
            invariant.productPhaseIds?.find { it in branches }?.let { notation[it] = "α₂" }
        }
    }
    return notation
}

private fun branchFamilies(invariants: List<HiddenInvariantSolution>, phases: List<PhaseDefinition>): List<BranchFamily> {
    val byId = phases.associateBy { it.id }
    val result = linkedMapOf<String, BranchFamily>()
    invariants.forEach { invariant ->
        val notation = localSymbolsForInvariant(invariant, phases)
        invariant.expectedAssemblage.groupBy { byId[it]?.phaseFamilyId }.filterKeys { it != null }.forEach { (nullableFamilyId, ids) ->
            val familyId = requireNotNull(nullableFamilyId)
            if (ids.size < 2) return@forEach
            val existingGlobal = phases.find { it.phaseFamilyId == familyId && it.id !in ids && !it.symbol.matches(Regex(".*[₁₂₃]$")) }
            val globalSymbol = if (invariant.reactionType == "monotectoid") "α" else existingGlobal?.symbol ?: notation.getValue(ids.first()).replace(Regex("[₁₂₃]$"), "")
            val family = result.getOrPut(familyId) {
                BranchFamily(familyId, mutableSetOf(), existingGlobal?.id ?: "family:$familyId", globalSymbol, mutableMapOf())
            }
            ids.forEach { id -> family.phaseIds += id; family.localSymbols[id] = notation.getValue(id) }
        }
    }
    return result.values.toList()
}

private fun labelIdsForAssemblage(assemblage: List<PhaseId>, families: List<BranchFamily>) = assemblage.map { phaseId ->
    families.find { phaseId in it.phaseIds }?.takeIf { assemblage.size == 1 }?.globalLabelId ?: phaseId
}

private fun labelsFor(phases: List<PhaseDefinition>, families: List<BranchFamily>): List<DiagramLabelDefinition> {
    val branchPhaseIds = families.flatMap { it.phaseIds }.toSet()
    val hiddenGlobalPhaseIds = families.map { it.globalLabelId }.toSet()
    val labels = phases.filter { it.id !in hiddenGlobalPhaseIds || it.id !in branchPhaseIds }.map { phase ->
        val family = families.find { phase.id in it.phaseIds }
        DiagramLabelDefinition(
            phase.id, family?.localSymbols?.get(phase.id) ?: phase.symbol, phase.name, listOf(phase.id),
            if (family != null) "invariant-branch" else "global-phase", phase.id, phase.labelEquivalenceGroup,
        )
    }.toMutableList()
    families.forEach { family ->
        val index = labels.indexOfFirst { it.id == family.globalLabelId }
        val members = family.phaseIds.toList()
        if (index >= 0) labels[index] = labels[index].copy(symbol = family.globalSymbol, phaseIds = (labels[index].phaseIds + members).distinct(), scope = "global-phase")
        else labels += DiagramLabelDefinition(family.globalLabelId, family.globalSymbol, "${family.globalSymbol} solid-solution field", members, "global-phase", members.first())
    }
    return labels
}

fun formatInvariantEquation(invariant: HiddenInvariantSolution, phases: List<PhaseDefinition>): String {
    val notation = invariant.participantNotation ?: localSymbolsForInvariant(invariant, phases)
    fun side(ids: List<PhaseId>?) = ids.orEmpty().joinToString(" + ") { notation[it] ?: it }
    return "${side(invariant.reactantPhaseIds)} → ${side(invariant.productPhaseIds)}"
}

fun applyDiagramNotation(puzzle: PuzzleDefinition, solution: HiddenSolution): Pair<PuzzleDefinition, HiddenSolution> {
    val families = branchFamilies(solution.invariants, puzzle.phases)
    val invariants = solution.invariants.map { it.copy(participantNotation = localSymbolsForInvariant(it, puzzle.phases)) }
    val expectedFields = solution.expectedFields.map { it.copy(expectedLabelIds = labelIdsForAssemblage(it.expectedAssemblage, families)) }
    val primary = invariants.find { it.reactionType != "eutectic" } ?: invariants.firstOrNull()
    val titleBase = puzzle.title.substringBefore(" · ")
    val mappedRequired = puzzle.requiredInvariants.map { required ->
        val asHidden = HiddenInvariantSolution(required.startRoleId, required.endRoleId, required.interiorRoleIds, 0.0, required.expectedAssemblage, required.reactionType, required.incidence, required.reactantPhaseIds, required.productPhaseIds, required.phaseCompositionRoleIds)
        required.copy(participantNotation = localSymbolsForInvariant(asHidden, puzzle.phases))
    }
    val mappedPuzzle = puzzle.copy(
        title = primary?.let { "$titleBase · ${formatInvariantEquation(it, puzzle.phases)}" } ?: titleBase,
        diagramLabels = labelsFor(puzzle.phases, families),
        expectedFields = expectedFields,
        requiredInvariants = mappedRequired,
    )
    return mappedPuzzle to solution.copy(invariants = invariants, expectedFields = expectedFields)
}

fun reactionUsesLocalBranches(type: ReactionType) = type in setOf("monotectic", "monotectoid", "syntectic")

