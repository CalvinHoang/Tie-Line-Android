package com.calvinhoang.tieline.core

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

data class ThermodynamicPhaseModel(
    val id: String,
    val gibbsEnergy: (Double, Double) -> Double,
    val compositionMinBPercent: Double? = null,
    val compositionMaxBPercent: Double? = null,
    val fixedCompositionBPercent: Double? = null,
)
data class ThermodynamicCertificateOptions(
    val compositionMinBPercent: Double,
    val compositionMaxBPercent: Double,
    val temperatureMinCelsius: Double,
    val temperatureMaxCelsius: Double,
    val compositionStepBPercent: Double = 2.0,
    val temperatureStepCelsius: Double = 25.0,
    val energyTolerance: Double = 1e-8,
    val includeEquilibriumGrid: Boolean = true,
)
data class EquilibriumState(val phaseId: String, val compositionBPercent: Double, val gibbsEnergy: Double)
data class EquilibriumPoint(
    val compositionBPercent: Double,
    val temperatureCelsius: Double,
    val kind: String,
    val states: List<EquilibriumState>,
    val equilibriumGibbsEnergy: Double,
)
data class ThermodynamicFieldContract(val id: String, val compositionBPercent: Double, val temperatureCelsius: Double, val expectedPhaseIds: List<String>)
data class ThermodynamicInvariantContract(
    val id: String,
    val temperatureCelsius: Double,
    val compositionMinBPercent: Double,
    val compositionMaxBPercent: Double,
    val expectedPhaseIds: List<String>,
)
data class ThermodynamicContract(
    val fields: List<ThermodynamicFieldContract> = emptyList(),
    val invariants: List<ThermodynamicInvariantContract> = emptyList(),
)
data class ThermodynamicContractViolation(
    val code: String,
    val contractId: String,
    val message: String,
    val expectedPhaseIds: List<String>,
    val actualPhaseIds: List<String>,
    val compositionBPercent: Double,
    val temperatureCelsius: Double,
)
data class ThermodynamicContractResult(val accepted: Boolean, val violations: List<ThermodynamicContractViolation>)
data class ThermodynamicCertificate(
    val options: ThermodynamicCertificateOptions,
    val phaseIds: List<String>,
    val equilibria: List<EquilibriumPoint>,
    val equilibriumAt: (Double, Double) -> EquilibriumPoint,
)

private fun inclusiveGrid(minimum: Double, maximum: Double, step: Double): List<Double> = buildList {
    var value = minimum
    while (value < maximum) { add(value); value += step }
    add(maximum)
}

private fun interpolateEnergy(left: EquilibriumState, right: EquilibriumState, composition: Double): Double {
    if (abs(right.compositionBPercent - left.compositionBPercent) < Double.MIN_VALUE) return min(left.gibbsEnergy, right.gibbsEnergy)
    val fraction = (composition - left.compositionBPercent) / (right.compositionBPercent - left.compositionBPercent)
    return left.gibbsEnergy + fraction * (right.gibbsEnergy - left.gibbsEnergy)
}

private fun samplePhases(phases: List<ThermodynamicPhaseModel>, options: ThermodynamicCertificateOptions, temperature: Double): List<EquilibriumState> = buildList {
    phases.forEach { phase ->
        val phaseMin = max(options.compositionMinBPercent, phase.compositionMinBPercent ?: options.compositionMinBPercent)
        val phaseMax = min(options.compositionMaxBPercent, phase.compositionMaxBPercent ?: options.compositionMaxBPercent)
        val compositions = phase.fixedCompositionBPercent?.let(::listOf) ?: inclusiveGrid(phaseMin, phaseMax, options.compositionStepBPercent)
        compositions.filter { it in phaseMin..phaseMax }.forEach { composition ->
            val energy = phase.gibbsEnergy(composition, temperature)
            if (energy.isFinite()) add(EquilibriumState(phase.id, composition, energy))
        }
    }
}.sortedWith(compareBy<EquilibriumState> { it.compositionBPercent }.thenBy { it.gibbsEnergy })

private fun lowestSamplesByComposition(samples: List<EquilibriumState>, tolerance: Double): List<EquilibriumState> {
    val result = mutableListOf<EquilibriumState>(); var index = 0
    while (index < samples.size) {
        val composition = samples[index].compositionBPercent; var end = index + 1
        while (end < samples.size && samples[end].compositionBPercent == composition) end++
        val minimum = samples[index].gibbsEnergy
        result += samples.subList(index, end).first { it.gibbsEnergy <= minimum + tolerance }
        index = end
    }
    return result
}

private fun lowerHull(samples: List<EquilibriumState>, tolerance: Double): List<EquilibriumState> {
    val hull = mutableListOf<EquilibriumState>()
    lowestSamplesByComposition(samples, tolerance).forEach { candidate ->
        while (hull.size >= 2) {
            val a = hull[hull.lastIndex - 1]; val b = hull.last()
            if (b.gibbsEnergy >= interpolateEnergy(a, candidate, b.compositionBPercent) - tolerance) hull.removeAt(hull.lastIndex) else break
        }
        hull += candidate
    }
    return hull
}

private fun supportingStates(samples: List<EquilibriumState>, left: EquilibriumState, right: EquilibriumState, energyTolerance: Double): List<EquilibriumState> {
    val tolerance = max(1e-9, abs(right.compositionBPercent - left.compositionBPercent) * 1e-9)
    val result = mutableListOf<EquilibriumState>()
    samples.filter { sample ->
        sample.compositionBPercent >= left.compositionBPercent - tolerance && sample.compositionBPercent <= right.compositionBPercent + tolerance &&
            abs(sample.gibbsEnergy - interpolateEnergy(left, right, sample.compositionBPercent)) <= energyTolerance
    }.forEach { state ->
        if (result.none { it.phaseId == state.phaseId && abs(it.compositionBPercent - state.compositionBPercent) <= tolerance }) result += state
    }
    return result.sortedWith(compareBy<EquilibriumState> { it.compositionBPercent }.thenBy { it.phaseId })
}

private fun phaseMultisetEqual(expected: List<String>, actual: List<String>) = expected.size == actual.size && expected.sorted() == actual.sorted()

fun createThermodynamicCertificate(
    phases: List<ThermodynamicPhaseModel>,
    options: ThermodynamicCertificateOptions,
): ThermodynamicCertificate {
    require(phases.isNotEmpty()) { "At least one thermodynamic phase model is required." }
    listOf(options.compositionMinBPercent, options.compositionMaxBPercent, options.temperatureMinCelsius, options.temperatureMaxCelsius,
        options.compositionStepBPercent, options.temperatureStepCelsius, options.energyTolerance).forEach { require(it.isFinite()) { "Certificate options must be finite." } }
    require(options.compositionMinBPercent < options.compositionMaxBPercent) { "compositionMinBPercent must be below compositionMaxBPercent." }
    require(options.temperatureMinCelsius <= options.temperatureMaxCelsius) { "temperatureMinCelsius must not exceed temperatureMaxCelsius." }
    require(options.compositionStepBPercent > 0 && options.temperatureStepCelsius > 0) { "Certificate grid steps must be positive." }
    require(options.energyTolerance >= 0) { "energyTolerance must not be negative." }
    val phaseIds = phases.map { it.id }; require(phaseIds.distinct().size == phaseIds.size) { "Thermodynamic phase ids must be unique." }

    val equilibriumAt: (Double, Double) -> EquilibriumPoint = equilibrium@{ composition, temperature ->
        require(composition in options.compositionMinBPercent..options.compositionMaxBPercent) { "Composition $composition is outside the certificate bounds." }
        require(temperature in options.temperatureMinCelsius..options.temperatureMaxCelsius) { "Temperature $temperature is outside the certificate bounds." }
        val samples = samplePhases(phases, options, temperature); val hull = lowerHull(samples, options.energyTolerance)
        require(hull.size >= 2) { "Phase models do not span the certificate composition interval." }
        var left = hull[0]; var right = hull[1]
        for (index in 0 until hull.lastIndex) if (composition in hull[index].compositionBPercent..hull[index + 1].compositionBPercent) { left = hull[index]; right = hull[index + 1]; break }
        require(composition in left.compositionBPercent..right.compositionBPercent) { "No equilibrium support spans composition $composition." }
        var states = supportingStates(samples, left, right, options.energyTolerance)
        val localSingle = states.size >= 2 && states.all { it.phaseId == states.first().phaseId } && right.compositionBPercent - left.compositionBPercent <= options.compositionStepBPercent * 1.01
        if (localSingle) {
            val phase = phases.first { it.id == states.first().phaseId }
            states = listOf(EquilibriumState(phase.id, composition, phase.gibbsEnergy(composition, temperature)))
        }
        EquilibriumPoint(composition, temperature, when (states.size) { 1 -> "one-phase"; 2 -> "two-phase"; else -> "three-phase-or-more" }, states, interpolateEnergy(left, right, composition))
    }
    val equilibria = if (options.includeEquilibriumGrid) inclusiveGrid(options.temperatureMinCelsius, options.temperatureMaxCelsius, options.temperatureStepCelsius).flatMap { temperature ->
        inclusiveGrid(options.compositionMinBPercent, options.compositionMaxBPercent, options.compositionStepBPercent).map { equilibriumAt(it, temperature) }
    } else emptyList()
    return ThermodynamicCertificate(options, phaseIds, equilibria, equilibriumAt)
}

fun compareThermodynamicContract(certificate: ThermodynamicCertificate, contract: ThermodynamicContract): ThermodynamicContractResult {
    val violations = mutableListOf<ThermodynamicContractViolation>()
    contract.fields.forEach { field ->
        val actual = certificate.equilibriumAt(field.compositionBPercent, field.temperatureCelsius).states.map { it.phaseId }
        if (!phaseMultisetEqual(field.expectedPhaseIds, actual)) violations += ThermodynamicContractViolation(
            "field-assemblage-mismatch", field.id, "Field ${field.id} expects ${field.expectedPhaseIds.joinToString(" + ")}, but the Gibbs lower envelope gives ${actual.joinToString(" + ")}.",
            field.expectedPhaseIds, actual, field.compositionBPercent, field.temperatureCelsius,
        )
    }
    contract.invariants.forEach { invariant ->
        if (invariant.compositionMinBPercent >= invariant.compositionMaxBPercent) {
            violations += ThermodynamicContractViolation("invalid-contract", invariant.id, "Invariant ${invariant.id} has an empty or reversed composition span.", invariant.expectedPhaseIds, emptyList(), invariant.compositionMinBPercent, invariant.temperatureCelsius)
        } else listOf(.25, .5, .75).forEach { fraction ->
            val composition = invariant.compositionMinBPercent + fraction * (invariant.compositionMaxBPercent - invariant.compositionMinBPercent)
            val actual = certificate.equilibriumAt(composition, invariant.temperatureCelsius).states.map { it.phaseId }
            if (!phaseMultisetEqual(invariant.expectedPhaseIds, actual)) violations += ThermodynamicContractViolation(
                "invariant-assemblage-mismatch", invariant.id, "Invariant ${invariant.id} is not supported at ${"%.2f".format(composition)}% B: expected ${invariant.expectedPhaseIds.joinToString(" + ")}, Gibbs envelope gives ${actual.joinToString(" + ")}.",
                invariant.expectedPhaseIds, actual, composition, invariant.temperatureCelsius,
            )
        }
    }
    return ThermodynamicContractResult(violations.isEmpty(), violations)
}
