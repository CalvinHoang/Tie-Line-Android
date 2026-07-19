package com.calvinhoang.tieline.core

import java.text.Normalizer

typealias CompositionContract = String

data class PhaseRelationship(val kind: String, val baseSourceKey: String)
data class SemanticPhaseRecord(
    val sourceKey: String,
    val state: String,
    val compositionContract: CompositionContract? = null,
    val temperatureContract: PhaseTemperatureRole? = null,
    val familyKey: String? = null,
    val formulaLabel: String? = null,
    val relationship: PhaseRelationship? = null,
    val required: Boolean? = null,
)

data class InferredPhaseFacts(
    val sourceKey: String,
    val touchesA: Boolean,
    val touchesB: Boolean,
    val compositionCentroidBPercent: Double,
    val compositionSiteId: String? = null,
    val fixedCompositionBPercent: Double? = null,
    val temperatureRole: PhaseTemperatureRole? = null,
    val derivativeOf: String? = null,
    val liquidRole: String? = null,
    val visibleNotationAnchor: Boolean? = null,
)

data class PhaseIdentityIssue(val ruleId: String, val phaseKeys: List<String>, val message: String)
class PhaseIdentityError(val issues: List<PhaseIdentityIssue>) : IllegalArgumentException(issues.joinToString(" ") { it.message })

data class DerivedPhaseIdentity(
    val id: PhaseId,
    val sourceKey: String,
    val symbol: String,
    val name: String,
    val kind: PhaseKind,
    val required: Boolean,
    val phaseFamilyId: String,
    val compositionRole: PhaseCompositionRole?,
    val temperatureRole: PhaseTemperatureRole?,
    val labelEquivalenceGroup: String?,
    val compositionSiteId: String?,
    val fixedCompositionBPercent: Double?,
    val inferredCompositionRole: String,
) {
    fun toPhaseDefinition() = PhaseDefinition(
        id, symbol, name, kind, required, phaseFamilyId = phaseFamilyId, compositionRole = compositionRole,
        temperatureRole = temperatureRole, labelEquivalenceGroup = labelEquivalenceGroup,
        compositionSiteId = compositionSiteId, fixedCompositionBPercent = fixedCompositionBPercent,
    )
}

data class PhaseIdentityPlan(
    val phases: List<DerivedPhaseIdentity>,
    val phaseIdBySourceKey: Map<String, PhaseId>,
    val answerAutomorphisms: List<Map<PhaseId, PhaseId>>,
)

private data class WorkingPhase(
    val semantic: SemanticPhaseRecord,
    val facts: InferredPhaseFacts,
    val id: String,
    val compositionRole: String,
    var familyId: String,
    val domainKey: String,
    var symbol: String? = null,
    var equivalenceGroup: String? = null,
)

private val INTERMEDIATE_SYMBOLS = listOf("γ", "δ", "ε", "ζ", "η", "θ", "ι", "κ", "λ", "μ", "ν", "ξ", "ο", "π", "ρ", "σ", "τ", "υ", "φ", "χ", "ψ", "ω")
private fun slug(value: String): String = Normalizer.normalize(value, Normalizer.Form.NFKD).lowercase()
    .replace(Regex("[^a-z0-9]+"), "-").trim('-')
private fun prime(symbol: String, count: Int = 1) = symbol + "′".repeat(count)
private fun <T> identityPermutations(items: List<T>): List<List<T>> = if (items.size < 2) listOf(items) else items.flatMapIndexed { index, item ->
    identityPermutations(items.filterIndexed { candidate, _ -> candidate != index }).map { listOf(item) + it }
}

private fun inferredCompositionRole(semantic: SemanticPhaseRecord, facts: InferredPhaseFacts): String = when {
    semantic.state == "liquid" -> "liquid"
    facts.compositionSiteId != null || facts.fixedCompositionBPercent != null -> "fixed-composition"
    facts.touchesA && facts.touchesB -> "complete-range"
    facts.touchesA -> "a-terminal"
    facts.touchesB -> "b-terminal"
    else -> "intermediate"
}

private fun derivedKind(phase: WorkingPhase): PhaseKind = when {
    phase.semantic.state == "liquid" -> "liquid"
    phase.semantic.state == "line-compound" -> "line-compound"
    phase.compositionRole == "intermediate" -> "intermediate-solid-solution"
    else -> "terminal-solid"
}

private fun derivedName(phase: WorkingPhase): String {
    val semantic = phase.semantic
    val prefix = when (phase.facts.temperatureRole) { "low-temperature" -> "Low-temperature "; "high-temperature" -> "High-temperature "; else -> "" }
    return when {
        semantic.state == "liquid" && phase.symbol == "L" -> "Homogeneous liquid"
        semantic.state == "liquid" && phase.facts.liquidRole in setOf("homogeneous-parent", "monotectic-parent") -> "Parent liquid"
        semantic.state == "liquid" -> "Immiscible liquid ${phase.symbol?.replace("L", "").orEmpty()}".trim()
        semantic.relationship?.kind == "ordered-derivative" -> "Ordered ${semantic.formulaLabel ?: "solid solution"}"
        semantic.relationship?.kind == "polymorph" -> "$prefix${semantic.formulaLabel ?: "solid"} polymorph".trim()
        phase.compositionRole == "a-terminal" -> "${prefix}A-rich terminal solid solution".trim()
        phase.compositionRole == "b-terminal" -> "${prefix}B-rich terminal solid solution".trim()
        phase.compositionRole == "complete-range" -> "${prefix}complete-range solid solution".trim()
        phase.compositionRole == "fixed-composition" -> "$prefix${semantic.formulaLabel ?: "Intermediate"} compound".trim()
        else -> "${prefix}Intermediate solid solution".trim()
    }
}

private fun domainKeyFor(role: String, facts: InferredPhaseFacts, id: String) = when (role) {
    "fixed-composition" -> "site:${slug(facts.compositionSiteId ?: facts.fixedCompositionBPercent.toString())}"
    "intermediate" -> "intermediate:$id"
    else -> role
}

private fun sameDomain(a: WorkingPhase, b: WorkingPhase) = a.compositionRole == b.compositionRole && a.domainKey == b.domainKey
private fun identityIssue(ruleId: String, keys: List<String>, message: String) = PhaseIdentityIssue(ruleId, keys, message)

fun derivePhaseIdentity(semanticPhases: List<SemanticPhaseRecord>, inferredFacts: List<InferredPhaseFacts>): PhaseIdentityPlan {
    val issues = mutableListOf<PhaseIdentityIssue>()
    val factsByKey = inferredFacts.associateBy { it.sourceKey }
    val semanticByKey = semanticPhases.associateBy { it.sourceKey }
    if (semanticByKey.size != semanticPhases.size) issues += identityIssue("duplicate-semantic-key", emptyList(), "Every semantic phase must have a unique source key.")
    if (factsByKey.size != inferredFacts.size) issues += identityIssue("duplicate-inferred-key", emptyList(), "Every inferred phase record must have a unique source key.")

    val idOwners = mutableMapOf<String, String>()
    val working = mutableListOf<WorkingPhase>()
    semanticPhases.forEach { semantic ->
        val facts = factsByKey[semantic.sourceKey]
        if (facts == null) { issues += identityIssue("missing-inferred-facts", listOf(semantic.sourceKey), "No independently inferred facts exist for ${semantic.sourceKey}."); return@forEach }
        if (!facts.compositionCentroidBPercent.isFinite() || facts.compositionCentroidBPercent !in 0.0..100.0) issues += identityIssue("invalid-composition-centroid", listOf(semantic.sourceKey), "${semantic.sourceKey} has an invalid inferred composition centroid.")
        val id = slug(semantic.sourceKey)
        if (id.isEmpty()) issues += identityIssue("invalid-stable-id", listOf(semantic.sourceKey), "${semantic.sourceKey} cannot form a stable phase id.")
        idOwners[id]?.let { issues += identityIssue("stable-id-collision", listOf(it, semantic.sourceKey), "$it and ${semantic.sourceKey} normalize to the same stable id.") }
        idOwners[id] = semantic.sourceKey
        val role = inferredCompositionRole(semantic, facts)
        if (semantic.state != "liquid" && semantic.compositionContract == null) issues += identityIssue("missing-composition-contract", listOf(semantic.sourceKey), "${semantic.sourceKey} must declare a composition contract.")
        else if (semantic.state != "liquid" && semantic.compositionContract != role) issues += identityIssue("composition-contract-mismatch", listOf(semantic.sourceKey), "${semantic.sourceKey} declares ${semantic.compositionContract} but geometry implies $role.")
        if (semantic.state == "line-compound" && role != "fixed-composition") issues += identityIssue("line-compound-not-fixed", listOf(semantic.sourceKey), "${semantic.sourceKey} is a line compound without one fixed composition site.")
        if (role == "fixed-composition" && (facts.compositionSiteId == null || facts.fixedCompositionBPercent == null)) issues += identityIssue("incomplete-fixed-site", listOf(semantic.sourceKey), "${semantic.sourceKey} needs both a site id and a fixed composition.")
        if (semantic.temperatureContract != facts.temperatureRole) issues += identityIssue("temperature-contract-mismatch", listOf(semantic.sourceKey), "${semantic.sourceKey}'s declared and inferred temperature roles disagree.")
        val declaredBase = semantic.relationship?.baseSourceKey
        if (declaredBase != facts.derivativeOf) issues += identityIssue("derivative-contract-mismatch", listOf(semantic.sourceKey), "${semantic.sourceKey}'s declared and inferred derivative relationships disagree.")
        val familySeed = semantic.familyKey ?: declaredBase ?: semantic.sourceKey
        working += WorkingPhase(semantic, facts, id, role, "family-${slug(familySeed)}", domainKeyFor(role, facts, id))
    }
    factsByKey.keys.filter { it !in semanticByKey }.forEach { issues += identityIssue("orphan-inferred-facts", listOf(it), "Inferred facts for $it have no semantic phase record.") }

    val bySource = working.associateBy { it.semantic.sourceKey }
    working.forEach { phase ->
        val relationship = phase.semantic.relationship ?: return@forEach
        val base = bySource[relationship.baseSourceKey]
        if (base == null) { issues += identityIssue("missing-derivative-base", listOf(phase.semantic.sourceKey), "${phase.semantic.sourceKey}'s base phase does not exist."); return@forEach }
        if (!sameDomain(phase, base)) issues += identityIssue("derivative-domain-mismatch", listOf(base.semantic.sourceKey, phase.semantic.sourceKey), "${phase.semantic.sourceKey} must occupy the same composition domain as ${base.semantic.sourceKey}.")
        if (phase.semantic.familyKey != null && base.semantic.familyKey != null && phase.semantic.familyKey != base.semantic.familyKey) issues += identityIssue("derivative-family-mismatch", listOf(base.semantic.sourceKey, phase.semantic.sourceKey), "${phase.semantic.sourceKey} and its base must share one phase family.")
        phase.familyId = base.familyId
    }
    working.filter { it.compositionRole == "fixed-composition" }.groupBy { it.domainKey }.values.forEach { group ->
        if (group.map { it.facts.fixedCompositionBPercent }.toSet().size != 1) issues += identityIssue("fixed-site-misalignment", group.map { it.semantic.sourceKey }, "All fixed-composition polymorphs at one site must align at exactly one composition.")
    }
    if (issues.isNotEmpty()) throw PhaseIdentityError(issues)

    val liquids = working.filter { it.compositionRole == "liquid" }
    val parents = liquids.filter { it.facts.liquidRole == "homogeneous-parent" }
    if (liquids.size > 1 && parents.size != 1) throw PhaseIdentityError(listOf(identityIssue("ambiguous-liquid-parent", liquids.map { it.semantic.sourceKey }, "A multi-liquid diagram must identify exactly one homogeneous parent liquid from the top field.")))
    val branches = liquids.filter { it.facts.liquidRole != "homogeneous-parent" }.sortedBy { it.facts.compositionCentroidBPercent }
    when {
        liquids.isEmpty() -> Unit
        liquids.size == 1 -> liquids.first().symbol = "L"
        liquids.size == 2 -> { parents.first().symbol = "L₁"; branches.first().symbol = "L₂" }
        else -> {
            parents.first().symbol = "L"
            val parent = branches.find { it.facts.liquidRole == "monotectic-parent" }
            val product = branches.find { it.facts.liquidRole == "monotectic-product" }
            if ((parent == null) != (product == null)) throw PhaseIdentityError(listOf(identityIssue("incomplete-monotectic-liquid-pair", branches.map { it.semantic.sourceKey }, "Monotectic liquid notation requires both a parent and a product liquid.")))
            parent?.symbol = "L₁"; product?.symbol = "L₂"
            val available = listOf("L₁", "L₂", "L₃").filter { symbol -> branches.none { it.symbol == symbol } }
            branches.filter { it.symbol == null }.forEachIndexed { index, phase -> phase.symbol = available[index] }
        }
    }

    val nonDerivatives = working.filter { it.compositionRole != "liquid" && it.semantic.relationship == null }
    val domains = nonDerivatives.groupBy { it.domainKey }
    val hasTerminals = domains.values.any { it.first().compositionRole in setOf("a-terminal", "b-terminal") }
    val intermediateDomains = domains.entries.filter { (_, group) -> group.first().compositionRole in setOf("intermediate", "fixed-composition") || (hasTerminals && group.first().compositionRole == "complete-range") }
        .sortedBy { it.value.first().facts.compositionCentroidBPercent }
    if (intermediateDomains.size > INTERMEDIATE_SYMBOLS.size) throw PhaseIdentityError(listOf(identityIssue("notation-space-exhausted", emptyList(), "There are more intermediate phase sites than available Greek symbols.")))
    val intermediateSymbols = intermediateDomains.mapIndexed { index, entry -> entry.key to INTERMEDIATE_SYMBOLS[index] }.toMap()
    domains.forEach { (domain, group) ->
        val role = group.first().compositionRole
        val baseSymbol = when { role == "a-terminal" -> "α"; role == "b-terminal" -> "β"; role == "complete-range" && !hasTerminals -> "α"; else -> intermediateSymbols.getValue(domain) }
        if (role == "complete-range" && group.size == 2) {
            val low = group.find { it.facts.temperatureRole == "low-temperature" }; val high = group.find { it.facts.temperatureRole == "high-temperature" }
            if (low == null || high == null || low.familyId != high.familyId) throw PhaseIdentityError(listOf(identityIssue("ambiguous-complete-range-variants", group.map { it.semantic.sourceKey }, "Two complete-range phases must be low/high polymorphs of one family.")))
            low.symbol = baseSymbol; high.symbol = if (hasTerminals) prime(baseSymbol) else "β"
        } else if (group.size > 1) {
            val low = group.find { it.facts.temperatureRole == "low-temperature" }; val high = group.find { it.facts.temperatureRole == "high-temperature" }
            if (group.size != 2 || low == null || high == null || low.familyId != high.familyId || group.any { it.compositionRole != "fixed-composition" }) throw PhaseIdentityError(listOf(identityIssue("ambiguous-domain-identities", group.map { it.semantic.sourceKey }, "Multiple unrelated phases claim composition domain $domain.")))
            low.symbol = baseSymbol; high.symbol = prime(baseSymbol)
        } else group.first().symbol = baseSymbol
    }

    working.filter { it.semantic.relationship != null }.groupBy { it.semantic.relationship!!.baseSourceKey }.forEach { (baseKey, children) ->
        val base = bySource.getValue(baseKey)
        if (base.symbol == null || children.size > 1) throw PhaseIdentityError(listOf(identityIssue("ambiguous-derivative-notation", listOf(baseKey) + children.map { it.semantic.sourceKey }, "A base phase may have only one directly derived notation variant.")))
        children.first().symbol = prime(base.symbol!!)
    }

    val interchangeable = mutableListOf<List<WorkingPhase>>()
    working.groupBy { "${it.familyId}|${it.domainKey}" }.values.forEach { group ->
        val role = group.first().compositionRole
        val allowed = group.size > 1 && role in setOf("complete-range", "fixed-composition") && group.all {
            it.semantic.relationship == null && it.facts.derivativeOf == null && it.facts.visibleNotationAnchor != true && it.facts.temperatureRole != null
        } && group.map { it.facts.temperatureRole }.toSet().size == group.size
        if (allowed) {
            val groupId = "unanchored-${slug(group.first().familyId)}-${slug(group.first().domainKey)}"
            group.forEach { it.equivalenceGroup = groupId }
            interchangeable += group
        }
    }

    val definitions = working.map { phase ->
        DerivedPhaseIdentity(
            phase.id, phase.semantic.sourceKey, requireNotNull(phase.symbol), derivedName(phase), derivedKind(phase), phase.semantic.required ?: true,
            phase.familyId, when (phase.compositionRole) { "liquid" -> null; "fixed-composition" -> "intermediate"; else -> phase.compositionRole },
            phase.facts.temperatureRole, phase.equivalenceGroup, phase.facts.compositionSiteId, phase.facts.fixedCompositionBPercent, phase.compositionRole,
        )
    }
    var automorphisms: List<Map<PhaseId, PhaseId>> = listOf(definitions.associate { it.id to it.id })
    interchangeable.forEach { group ->
        val ids = group.map { it.id }
        automorphisms = automorphisms.flatMap { base -> identityPermutations(ids).map { permutation -> base + ids.mapIndexed { index, id -> id to permutation[index] } } }
    }
    return PhaseIdentityPlan(definitions, working.associate { it.semantic.sourceKey to it.id }, automorphisms)
}

