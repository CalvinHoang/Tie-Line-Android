package com.calvinhoang.tieline.core

import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

data class RoundThermodynamicViolation(
    val ruleId: String,
    val invariantIndex: Int,
    val reactionType: ReactionType,
    val message: String,
    val phaseIds: List<PhaseId>,
    val thermodynamicViolation: ThermodynamicContractViolation? = null,
)
data class LocalInvariantCertificateSummary(
    val invariantIndex: Int,
    val reactionType: ReactionType,
    val temperatureCelsius: Double,
    val orderedPhaseIds: List<PhaseId>,
    val reactantPhaseIds: List<PhaseId>,
    val productPhaseIds: List<PhaseId>,
)
data class RoundThermodynamicAuditResult(
    val valid: Boolean,
    val violations: List<RoundThermodynamicViolation>,
    val certifiedInvariants: List<LocalInvariantCertificateSummary>,
    val scope: String = "local-invariant-realizability",
)
private data class ResolvedInvariant(
    val orderedPhaseIds: List<PhaseId>,
    val orderedCompositions: List<Double>,
    val canonicalReactants: List<PhaseId>,
    val canonicalProducts: List<PhaseId>,
)

private fun samePhaseMultiset(left: List<PhaseId>, right: List<PhaseId>) = left.size == right.size && left.sorted() == right.sorted()
private fun resolveInvariant(invariant: HiddenInvariantSolution, solution: HiddenSolution): Result<ResolvedInvariant> = runCatching {
    require(invariant.expectedAssemblage.size == 3 && invariant.phaseCompositionRoleIds?.size == 3) { "A local Gibbs audit requires exactly three phases with explicit composition-role ownership." }
    val points = solution.points.associate { it.roleId to it.point }
    val located = invariant.expectedAssemblage.map { phaseId -> phaseId to requireNotNull(points[invariant.phaseCompositionRoleIds?.get(phaseId)]) { "At least one invariant phase has no resolvable composition-role point." }.compositionBPercent }.sortedBy { it.second }
    require(located[0].second < located[1].second && located[1].second < located[2].second) { "Invariant phase compositions must be strictly ordered left-interior-right." }
    val orderedIds = located.map { it.first }; val rule = REACTION_RULES.getValue(invariant.reactionType); val interior = listOf(orderedIds[1]); val outer = listOf(orderedIds[0], orderedIds[2])
    ResolvedInvariant(orderedIds, located.map { it.second }, if (rule.interiorCompositionSide == "reactants") interior else outer, if (rule.interiorCompositionSide == "products") interior else outer)
}

private fun localGibbsModels(resolved: ResolvedInvariant, invariantTemperature: Double, halfWindow: Double, compositionStep: Double): List<ThermodynamicPhaseModel> {
    val left = resolved.orderedCompositions.first(); val right = resolved.orderedCompositions.last(); val radius = right - left; val reactants = resolved.canonicalReactants.toSet()
    return resolved.orderedPhaseIds.mapIndexed { index, phaseId ->
        val equilibrium = resolved.orderedCompositions[index]; val leftSteps = floor((equilibrium - left) / compositionStep + 1e-9); val rightSteps = floor((right - equilibrium) / compositionStep + 1e-9)
        ThermodynamicPhaseModel(
            phaseId,
            { composition, temperature ->
                val reducedComposition = (composition - equilibrium) / radius; val reducedTemperature = (temperature - invariantTemperature) / halfWindow
                .25 * reducedComposition * reducedComposition + if (phaseId in reactants) -reducedTemperature else reducedTemperature
            },
            equilibrium - leftSteps * compositionStep,
            equilibrium + rightSteps * compositionStep,
        )
    }
}

private fun auditOneInvariant(puzzle: PuzzleDefinition, solution: HiddenSolution, invariant: HiddenInvariantSolution, index: Int): Pair<List<RoundThermodynamicViolation>, LocalInvariantCertificateSummary?> {
    val resolvedResult = resolveInvariant(invariant, solution)
    if (resolvedResult.isFailure) {
        val message = resolvedResult.exceptionOrNull()?.message.orEmpty()
        return listOf(RoundThermodynamicViolation(if ("strictly ordered" in message) "local-gibbs-composition-invalid" else "local-gibbs-contract-missing", index, invariant.reactionType, message, invariant.expectedAssemblage)) to null
    }
    val resolved = resolvedResult.getOrThrow(); val violations = mutableListOf<RoundThermodynamicViolation>(); val declaredReactants = invariant.reactantPhaseIds.orEmpty(); val declaredProducts = invariant.productPhaseIds.orEmpty()
    if (!samePhaseMultiset(declaredReactants, resolved.canonicalReactants) || !samePhaseMultiset(declaredProducts, resolved.canonicalProducts)) violations += RoundThermodynamicViolation(
        "local-gibbs-reaction-partition", index, invariant.reactionType,
        "${invariant.reactionType} requires ${resolved.canonicalReactants.joinToString(" + ")} -> ${resolved.canonicalProducts.joinToString(" + ")} on cooling; the round declares ${declaredReactants.joinToString(" + ").ifEmpty { "nothing" }} -> ${declaredProducts.joinToString(" + ").ifEmpty { "nothing" }}.", invariant.expectedAssemblage,
    )
    val left = resolved.orderedCompositions.first(); val interior = resolved.orderedCompositions[1]; val right = resolved.orderedCompositions.last(); val step = (right - left) / 100
    val halfWindow = max(.1, min(2.0, (puzzle.temperatureMaxCelsius - puzzle.temperatureMinCelsius) / 100))
    val certificate = createThermodynamicCertificate(
        localGibbsModels(resolved, invariant.temperatureCelsius, halfWindow, step),
        ThermodynamicCertificateOptions(left, right, invariant.temperatureCelsius - halfWindow, invariant.temperatureCelsius + halfWindow, step, halfWindow, 1e-7, false),
    )
    val witness = min(right - step / 2, interior + step / 2)
    val result = compareThermodynamicContract(certificate, ThermodynamicContract(
        fields = listOf(
            ThermodynamicFieldContract("invariant-$index-above", witness, invariant.temperatureCelsius + halfWindow / 2, declaredReactants),
            ThermodynamicFieldContract("invariant-$index-below", witness, invariant.temperatureCelsius - halfWindow / 2, declaredProducts),
        ),
        invariants = listOf(ThermodynamicInvariantContract("invariant-$index", invariant.temperatureCelsius, left, right, resolved.orderedPhaseIds)),
    ))
    result.violations.forEach { violations += RoundThermodynamicViolation("local-gibbs-equilibrium-mismatch", index, invariant.reactionType, it.message, invariant.expectedAssemblage, it) }
    return violations to LocalInvariantCertificateSummary(index, invariant.reactionType, invariant.temperatureCelsius, resolved.orderedPhaseIds, resolved.canonicalReactants, resolved.canonicalProducts)
}

fun auditRoundThermodynamicRealizability(puzzle: PuzzleDefinition, solution: HiddenSolution): RoundThermodynamicAuditResult {
    val violations = mutableListOf<RoundThermodynamicViolation>(); val certified = mutableListOf<LocalInvariantCertificateSummary>()
    solution.invariants.forEachIndexed { index, invariant -> val (items, summary) = auditOneInvariant(puzzle, solution, invariant, index); violations += items; if (summary != null && items.isEmpty()) certified += summary }
    return RoundThermodynamicAuditResult(violations.isEmpty(), violations, certified)
}

