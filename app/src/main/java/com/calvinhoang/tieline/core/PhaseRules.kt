package com.calvinhoang.tieline.core

data class ReactionRule(
    val type: ReactionType,
    val title: String,
    val coolingEquation: String,
    val reactantKinds: List<String>,
    val productKinds: List<String>,
    val interiorCompositionSide: String,
    val interiorPhaseSelection: String,
)

val REACTION_RULES = mapOf(
    "eutectic" to ReactionRule("eutectic", "Eutectic", "L → α + β", listOf("liquid"), listOf("solid", "solid"), "reactants", "only-liquid"),
    "eutectoid" to ReactionRule("eutectoid", "Eutectoid", "γ → α + β", listOf("solid"), listOf("solid", "solid"), "reactants", "assemblage-middle"),
    "peritectic" to ReactionRule("peritectic", "Peritectic", "L + α → β", listOf("liquid", "solid"), listOf("solid"), "products", "assemblage-middle"),
    "peritectoid" to ReactionRule("peritectoid", "Peritectoid", "α + β → γ", listOf("solid", "solid"), listOf("solid"), "products", "assemblage-middle"),
    "monotectic" to ReactionRule("monotectic", "Monotectic", "L₁ → L₂ + α", listOf("liquid"), listOf("liquid", "solid"), "reactants", "assemblage-middle"),
    "monotectoid" to ReactionRule("monotectoid", "Monotectoid", "α₁ → α₂ + β", listOf("solid"), listOf("solid", "solid"), "reactants", "assemblage-middle"),
    "syntectic" to ReactionRule("syntectic", "Syntectic", "L₁ + L₂ → α", listOf("liquid", "liquid"), listOf("solid"), "products", "only-solid"),
    "catatectic" to ReactionRule("catatectic", "Catatectic (metatectic)", "β → α + L", listOf("solid"), listOf("solid", "liquid"), "reactants", "assemblage-middle"),
    "metatectic" to ReactionRule("metatectic", "Metatectic (catatectic)", "β → α + L", listOf("solid"), listOf("solid", "liquid"), "reactants", "assemblage-middle"),
)

fun thermodynamicKind(phase: PhaseDefinition?): String? = phase?.let { if (it.kind == "liquid") "liquid" else "solid" }
fun samePhaseFamily(a: PhaseDefinition?, b: PhaseDefinition?) = a?.phaseFamilyId != null && a.phaseFamilyId == b?.phaseFamilyId
fun isFixedCompositionPhase(phase: PhaseDefinition?) = phase?.kind == "line-compound" && phase.compositionSiteId != null

data class BoundaryRule(val equilibriumBoundary: Boolean, val permitsSameFamilyTransition: Boolean)
val BOUNDARY_RULES = mapOf(
    "liquidus" to BoundaryRule(true, false), "solidus" to BoundaryRule(true, false), "solvus" to BoundaryRule(true, false),
    "miscibility-gap" to BoundaryRule(true, true), "line-compound" to BoundaryRule(true, false),
    "polymorph-boundary" to BoundaryRule(true, true), "ordering-boundary" to BoundaryRule(true, true),
    "stability-guide" to BoundaryRule(false, true), "phase-boundary" to BoundaryRule(true, false),
)

private val BOUNDARY_ROLES = listOf(
    "liquidus" to setOf("complete-solution-liquidus", "liquidus-alpha", "liquidus-beta", "liquidus-delta-left", "liquidus-delta-right", "liquidus-gamma", "liquidus-gamma-left", "liquidus-gamma-right", "liquidus-left", "liquidus-right"),
    "solidus" to setOf("alpha-solidus", "beta-solidus", "complete-solution-solidus", "gamma-solidus", "solidus-left", "solidus-right"),
    "solvus" to setOf("alpha-solvus", "beta-solvus", "gamma-solvus-left", "gamma-solvus-right", "solvus-left", "solvus-right"),
    "miscibility-gap" to setOf("immiscibility-left", "immiscibility-right", "liquid-immiscibility-left", "liquid-immiscibility-right"),
    "line-compound" to setOf("compound-line-high", "compound-line-low", "compound-line-mid", "delta-line-high", "delta-line-low", "delta-line-mid", "gamma-line-high", "gamma-line-low", "gamma-line-mid", "gamma-product-line"),
    "polymorph-boundary" to setOf("polymorph-solvus-lower", "polymorph-solvus-upper"),
    "ordering-boundary" to setOf("superlattice-left", "superlattice-right"),
    "stability-guide" to setOf("spinodal-left", "spinodal-right"),
)

fun boundaryKindForRole(role: String?): BoundaryKind = role?.let { value -> BOUNDARY_ROLES.find { value in it.second }?.first } ?: "phase-boundary"
fun phaseSetKinds(ids: List<PhaseId>, phaseById: Map<PhaseId, PhaseDefinition>) = ids.map { thermodynamicKind(phaseById[it]) }

