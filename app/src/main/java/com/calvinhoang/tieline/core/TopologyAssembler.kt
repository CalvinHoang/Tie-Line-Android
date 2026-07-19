package com.calvinhoang.tieline.core

import kotlin.math.max

data class CompositionInterval(val minBPercent: Double, val maxBPercent: Double)
data class TopologyPhaseNode(
    val id: String,
    val identityKey: String,
    val state: String,
    val compositionRole: String,
    val compositionInterval: CompositionInterval,
    var phaseFamilyId: String? = null,
    var variantRole: String? = null,
    val reachesTop: Boolean,
    val reachesBottom: Boolean,
)
data class TopologyInvariantNode(
    val id: String,
    val reactionType: ReactionType,
    val temperatureRank: Double,
    val reactantPhaseIds: List<String>,
    val productPhaseIds: List<String>,
    val compositionByPhaseId: Map<String, Double>,
    val compositionOrder: List<String>,
    val interiorPhaseId: String,
)
data class TopologyAdjacencyEdge(val id: String, val kind: String, val phaseAId: String, val phaseBId: String, val invariantId: String? = null)
data class PhaseTopologyGraph(
    val schemaVersion: String = "phase-topology-v1",
    val seed: UInt,
    val phases: List<TopologyPhaseNode>,
    val invariants: List<TopologyInvariantNode>,
    val adjacency: List<TopologyAdjacencyEdge>,
)
data class WeightedInvariantTarget(val type: ReactionType, val weight: Double, val minCount: Int? = null, val maxCount: Int? = null)
data class InvariantCount(val min: Int, val max: Int)
data class TopologyFeatureRequirements(
    val invariantCount: InvariantCount? = null,
    val liquidImmiscibility: Boolean? = null,
    val intermediateSolid: Boolean? = null,
    val polymorphicSolidFamily: Boolean? = null,
    val maxPhaseCount: Int? = null,
)
data class TopologyFeatureContract(val invariantTargets: List<WeightedInvariantTarget>? = null, val required: TopologyFeatureRequirements? = null)
data class TopologyRejection(val code: String, val message: String, val elementIds: List<String> = emptyList())
data class TopologyValidation(val valid: Boolean, val rejections: List<TopologyRejection>)
data class TopologyAssemblyResult(
    val accepted: Boolean,
    val graph: PhaseTopologyGraph? = null,
    val selectedInvariantTypes: List<ReactionType> = emptyList(),
    val rejections: List<TopologyRejection> = emptyList(),
)
data class MotifDescriptor(
    val type: ReactionType,
    val liquidImmiscibility: Boolean,
    val intermediateSolid: Boolean,
    val polymorphicSolidFamily: Boolean,
    val phaseCount: Int,
)

private val REACTION_TYPES = listOf("eutectic", "eutectoid", "peritectic", "peritectoid", "monotectic", "monotectoid", "syntectic", "metatectic")
val MOTIF_ARCHETYPES = mapOf(
    "eutectic" to MotifDescriptor("eutectic", false, false, false, 3),
    "eutectoid" to MotifDescriptor("eutectoid", false, true, false, 4),
    "peritectic" to MotifDescriptor("peritectic", false, true, false, 4),
    "peritectoid" to MotifDescriptor("peritectoid", false, true, false, 4),
    "monotectic" to MotifDescriptor("monotectic", true, false, false, 5),
    "monotectoid" to MotifDescriptor("monotectoid", false, true, true, 4),
    "syntectic" to MotifDescriptor("syntectic", true, true, false, 6),
    "catatectic" to MotifDescriptor("catatectic", false, true, false, 4),
    "metatectic" to MotifDescriptor("metatectic", false, true, false, 4),
)
private const val TOPOLOGY_EPSILON = 1e-7
private fun topologyRejection(code: String, message: String, ids: List<String> = emptyList()) = TopologyRejection(code, message, ids)

/** Mulberry32, matching JavaScript's unsigned 32-bit and Math.imul behavior. */
class SeededRandom(seed: UInt) {
    private var state = seed
    fun next(): Double {
        state += 0x6d2b79f5u
        var value = state
        value = (value xor (value shr 15)) * (value or 1u)
        value = value xor (value + (value xor (value shr 7)) * (value or 61u))
        return ((value xor (value shr 14)).toLong() and 0xffffffffL).toDouble() / 4294967296.0
    }
}

private fun <T> weightedChoice(items: List<Pair<T, Double>>, random: SeededRandom): T? {
    val total = items.sumOf { it.second }
    if (total <= 0) return null
    var cursor = random.next() * total
    items.forEach { (item, weight) -> cursor -= weight; if (cursor < 0) return item }
    return items.lastOrNull()?.first
}

private fun topologyPhase(
    id: String, state: String, role: String, interval: Pair<Double, Double>, reachesTop: Boolean, reachesBottom: Boolean,
    family: String? = null, variant: String? = null,
) = TopologyPhaseNode(id, id, state, role, CompositionInterval(interval.first, interval.second), family, variant, reachesTop, reachesBottom)

private fun topologyInvariant(
    type: String, reactants: List<String>, products: List<String>, ordered: List<Pair<String, Double>>, interior: String,
    temperature: Double = .5, ordinal: Int = 0,
) = TopologyInvariantNode("invariant:$type:$ordinal", type, temperature, reactants, products, ordered.toMap(), ordered.map { it.first }, interior)

private fun topologyEdge(kind: String, a: String, b: String, ordinal: Int, invariantId: String? = null) =
    TopologyAdjacencyEdge("edge:$kind:$ordinal", kind, a, b, invariantId)

private fun adjacencyFor(phases: List<TopologyPhaseNode>, invariants: List<TopologyInvariantNode>): List<TopologyAdjacencyEdge> {
    val result = mutableListOf<TopologyAdjacencyEdge>(); var ordinal = 0; val ids = phases.map { it.id }.toSet()
    if ("L" in ids && "alpha" in ids) result += topologyEdge("thermal-neighbor", "L", "alpha", ordinal++)
    if ("L" in ids && "beta" in ids) result += topologyEdge("thermal-neighbor", "L", "beta", ordinal++)
    if ("alpha" in ids && "beta" in ids) result += topologyEdge("bottom-neighbor", "alpha", "beta", ordinal++)
    invariants.forEach { invariant ->
        val participants = invariant.reactantPhaseIds + invariant.productPhaseIds
        participants.indices.forEach { a -> ((a + 1)..participants.lastIndex).forEach { b -> result += topologyEdge("invariant-coexistence", participants[a], participants[b], ordinal++, invariant.id) } }
    }
    phases.filter { it.state == "liquid" && it.id != "L" }.forEach { result += topologyEdge("miscibility-branch", "L", it.id, ordinal++) }
    phases.filter { it.state == "solid" && result.none { edge -> edge.phaseAId == it.id || edge.phaseBId == it.id } }
        .forEach { result += topologyEdge("thermal-neighbor", "L", it.id, ordinal++) }
    return result
}

private fun makeMotif(type: String, seed: UInt): PhaseTopologyGraph {
    val random = SeededRandom(seed xor 0x9e3779b9u)
    val left = 18 + random.next() * 12; val middle = 44 + random.next() * 12; val right = 70 + random.next() * 12
    val phases = mutableListOf(
        topologyPhase("L", "liquid", "complete-range", 0.0 to 100.0, true, false),
        topologyPhase("alpha", "solid", "a-terminal", 0.0 to middle, false, true),
        topologyPhase("beta", "solid", "b-terminal", middle to 100.0, false, true),
    )
    val node = when (type) {
        "eutectic" -> topologyInvariant(type, listOf("L"), listOf("alpha", "beta"), listOf("alpha" to left, "L" to middle, "beta" to right), "L")
        "eutectoid" -> { phases += topologyPhase("gamma", "solid", "intermediate", middle - 18 to middle + 18, false, false); topologyInvariant(type, listOf("gamma"), listOf("alpha", "beta"), listOf("alpha" to left, "gamma" to middle, "beta" to right), "gamma") }
        "peritectic" -> { phases += topologyPhase("gamma", "solid", "intermediate", middle - 12 to middle + 12, false, false); topologyInvariant(type, listOf("alpha", "L"), listOf("gamma"), listOf("alpha" to left, "gamma" to middle, "L" to right), "gamma") }
        "peritectoid" -> { phases += topologyPhase("gamma", "solid", "intermediate", middle - 14 to middle + 14, false, true); topologyInvariant(type, listOf("alpha", "beta"), listOf("gamma"), listOf("alpha" to left, "gamma" to middle, "beta" to right), "gamma") }
        "monotectic" -> { phases += topologyPhase("L1", "liquid", "intermediate", middle - 12 to middle + 12, false, false, "liquid-solution"); phases += topologyPhase("L2", "liquid", "a-terminal", 0.0 to middle - 4, false, false, "liquid-solution"); topologyInvariant(type, listOf("L1"), listOf("L2", "beta"), listOf("L2" to left, "L1" to middle, "beta" to right), "L1") }
        "monotectoid" -> { phases += topologyPhase("gamma", "solid", "intermediate", middle - 16 to middle + 16, false, false, "solid-solution-1", "parent"); phases.first { it.id == "alpha" }.apply { phaseFamilyId = "solid-solution-1"; variantRole = "product" }; topologyInvariant(type, listOf("gamma"), listOf("alpha", "beta"), listOf("alpha" to left, "gamma" to middle, "beta" to right), "gamma") }
        "syntectic" -> { phases += topologyPhase("L1", "liquid", "a-terminal", 0.0 to middle - 4, false, false, "liquid-solution"); phases += topologyPhase("L2", "liquid", "b-terminal", middle + 4 to 100.0, false, false, "liquid-solution"); phases += topologyPhase("gamma", "solid", "intermediate", middle - 14 to middle + 14, false, true); topologyInvariant(type, listOf("L1", "L2"), listOf("gamma"), listOf("L1" to left, "gamma" to middle, "L2" to right), "gamma") }
        else -> { phases += topologyPhase("gamma", "solid", "intermediate", middle - 14 to middle + 14, false, false); topologyInvariant(type, listOf("gamma"), listOf("alpha", "L"), listOf("alpha" to left, "gamma" to middle, "L" to right), "gamma") }
    }
    return PhaseTopologyGraph(seed = seed, phases = phases, invariants = listOf(node), adjacency = adjacencyFor(phases, listOf(node)))
}

private fun pairKey(a: String, b: String) = listOf(a, b).sorted().joinToString("+")
val EMBEDDABLE_INVARIANT_PAIRS = listOf(
    "eutectic" to "peritectic", "eutectic" to "peritectoid", "eutectic" to "eutectoid", "eutectic" to "monotectoid",
    "eutectic" to "metatectic", "monotectic" to "eutectic", "syntectic" to "eutectic",
)
private val EMBEDDABLE_PAIR_KEYS = EMBEDDABLE_INVARIANT_PAIRS.map { pairKey(it.first, it.second) }.toSet()
private fun combinedFeatures(types: Pair<String, String>): MotifDescriptor {
    val descriptors = listOf(MOTIF_ARCHETYPES.getValue(types.first), MOTIF_ARCHETYPES.getValue(types.second)); val key = pairKey(types.first, types.second)
    return MotifDescriptor(types.first, descriptors.any { it.liquidImmiscibility }, descriptors.any { it.intermediateSolid }, descriptors.any { it.polymorphicSolidFamily }, if (key == pairKey("syntectic", "eutectic")) 6 else if (key == pairKey("monotectic", "eutectic")) 5 else 4)
}

private fun makeCombinedMotifs(types: Pair<String, String>, seed: UInt): PhaseTopologyGraph {
    val key = pairKey(types.first, types.second); require(key in EMBEDDABLE_PAIR_KEYS)
    val random = SeededRandom(seed xor 0x27d4eb2fu); fun jitter() = (random.next() - .5) * 3
    val a = 20 + jitter(); val leftMiddle = 37 + jitter(); val middle = 52 + jitter(); val rightMiddle = 67 + jitter(); val b = 82 + jitter()
    val phases = mutableListOf(
        topologyPhase("L", "liquid", "complete-range", 0.0 to 100.0, true, false), topologyPhase("alpha", "solid", "a-terminal", 0.0 to 60.0, false, true), topologyPhase("beta", "solid", "b-terminal", 40.0 to 100.0, false, true),
    )
    val nodes = mutableListOf<TopologyInvariantNode>()
    when (key) {
        pairKey("eutectic", "peritectic") -> { phases += topologyPhase("gamma", "solid", "intermediate", 32.0 to 72.0, false, false); nodes += topologyInvariant("peritectic", listOf("L", "beta"), listOf("gamma"), listOf("L" to leftMiddle, "gamma" to middle, "beta" to b), "gamma", .7); nodes += topologyInvariant("eutectic", listOf("L"), listOf("alpha", "gamma"), listOf("alpha" to a, "L" to leftMiddle + 5, "gamma" to middle + 2), "L", .3) }
        pairKey("eutectic", "peritectoid") -> { phases += topologyPhase("gamma", "solid", "intermediate", 34.0 to 70.0, false, true); nodes += topologyInvariant("eutectic", listOf("L"), listOf("alpha", "beta"), listOf("alpha" to a, "L" to middle, "beta" to b), "L", .7); nodes += topologyInvariant("peritectoid", listOf("alpha", "beta"), listOf("gamma"), listOf("alpha" to a + 3, "gamma" to middle, "beta" to b - 2), "gamma", .3) }
        pairKey("eutectic", "eutectoid") -> { phases += topologyPhase("gamma", "solid", "intermediate", 34.0 to 72.0, false, false); nodes += topologyInvariant("eutectic", listOf("L"), listOf("alpha", "gamma"), listOf("alpha" to a, "L" to leftMiddle, "gamma" to middle), "L", .7); nodes += topologyInvariant("eutectoid", listOf("gamma"), listOf("alpha", "beta"), listOf("alpha" to a + 3, "gamma" to middle, "beta" to b), "gamma", .3) }
        pairKey("eutectic", "monotectoid") -> { phases += topologyPhase("gamma", "solid", "intermediate", 34.0 to 72.0, false, false, "solid-solution-1", "parent"); phases.first { it.id == "alpha" }.apply { phaseFamilyId = "solid-solution-1"; variantRole = "product" }; nodes += topologyInvariant("eutectic", listOf("L"), listOf("alpha", "gamma"), listOf("alpha" to a, "L" to leftMiddle, "gamma" to middle), "L", .7); nodes += topologyInvariant("monotectoid", listOf("gamma"), listOf("alpha", "beta"), listOf("alpha" to a + 3, "gamma" to middle, "beta" to b), "gamma", .3) }
        pairKey("eutectic", "metatectic") -> { phases += topologyPhase("gamma", "solid", "intermediate", 30.0 to 65.0, false, false); nodes += topologyInvariant("metatectic", listOf("gamma"), listOf("alpha", "L"), listOf("alpha" to a, "gamma" to middle, "L" to rightMiddle), "gamma", .7); nodes += topologyInvariant("eutectic", listOf("L"), listOf("alpha", "beta"), listOf("alpha" to a, "L" to rightMiddle, "beta" to b), "L", .3) }
        pairKey("monotectic", "eutectic") -> { phases += topologyPhase("L1", "liquid", "intermediate", 30.0 to 60.0, false, false, "liquid-solution"); phases += topologyPhase("L2", "liquid", "b-terminal", 55.0 to 100.0, false, false, "liquid-solution"); nodes += topologyInvariant("monotectic", listOf("L1"), listOf("alpha", "L2"), listOf("alpha" to a, "L1" to middle, "L2" to rightMiddle), "L1", .7); nodes += topologyInvariant("eutectic", listOf("L2"), listOf("alpha", "beta"), listOf("alpha" to a, "L2" to rightMiddle, "beta" to b), "L2", .3) }
        else -> { phases += topologyPhase("L1", "liquid", "a-terminal", 0.0 to 48.0, false, false, "liquid-solution"); phases += topologyPhase("L2", "liquid", "b-terminal", 55.0 to 100.0, false, false, "liquid-solution"); phases += topologyPhase("gamma", "solid", "intermediate", 34.0 to 72.0, false, false); nodes += topologyInvariant("syntectic", listOf("L1", "L2"), listOf("gamma"), listOf("L1" to leftMiddle, "gamma" to middle, "L2" to rightMiddle), "gamma", .7); nodes += topologyInvariant("eutectic", listOf("L2"), listOf("gamma", "beta"), listOf("gamma" to middle, "L2" to rightMiddle, "beta" to b), "L2", .3) }
    }
    return PhaseTopologyGraph(seed = seed, phases = phases, invariants = nodes, adjacency = adjacencyFor(phases, nodes))
}

private fun matchesFeatures(descriptor: MotifDescriptor, required: TopologyFeatureRequirements) =
    (required.liquidImmiscibility == null || required.liquidImmiscibility == descriptor.liquidImmiscibility) &&
        (required.intermediateSolid == null || required.intermediateSolid == descriptor.intermediateSolid) &&
        (required.polymorphicSolidFamily == null || required.polymorphicSolidFamily == descriptor.polymorphicSolidFamily)

fun assemblePhaseTopology(contract: TopologyFeatureContract, seed: UInt): TopologyAssemblyResult {
    val required = contract.required ?: TopologyFeatureRequirements()
    contract.invariantTargets?.let { targets -> targets.groupBy { it.type }.values.find { it.size > 1 }?.let { duplicate -> return TopologyAssemblyResult(false, rejections = listOf(topologyRejection("invalid-contract", "Invariant target ${duplicate.first().type} is declared more than once.", listOf(duplicate.first().type)))) } }
    val targets = if (contract.invariantTargets != null) contract.invariantTargets.associateBy { it.type }.toMutableMap() else REACTION_TYPES.associateWith { WeightedInvariantTarget(it, 1.0, 0, 1) }.toMutableMap()
    val mandatory = targets.values.filter { (it.minCount ?: 0) > 0 }
    val defaultCount = if (mandatory.size >= 2) 2 else 1; val count = required.invariantCount ?: InvariantCount(defaultCount, defaultCount)
    if (count.min < 0 || count.max < count.min) return TopologyAssemblyResult(false, rejections = listOf(topologyRejection("invalid-contract", "Invariant-count bounds must be non-negative ordered integers.")))
    if (count.max < 1) return TopologyAssemblyResult(false, rejections = listOf(topologyRejection("no-eligible-motif", "The bounded motif assembler requires one enabled invariant.")))
    if (count.min > 2 || mandatory.size > 2) return TopologyAssemblyResult(false, rejections = listOf(topologyRejection("combination-not-embeddable", "The bounded assembler currently certifies at most two linked invariants.")))
    if (mandatory.size > count.max) return TopologyAssemblyResult(false, rejections = listOf(topologyRejection("invalid-contract", "Mandatory invariant targets exceed the contract's invariant-count maximum.")))
    targets.values.find { !it.weight.isFinite() || it.weight < 0 || (it.minCount ?: 0) > (it.maxCount ?: 1) }?.let { return TopologyAssemblyResult(false, rejections = listOf(topologyRejection("invalid-contract", "Invalid target bounds or weight for ${it.type}.", listOf(it.type)))) }
    val enabled = targets.values.filter { (it.maxCount ?: 1) > 0 && it.weight > 0 }; val random = SeededRandom(seed xor 0xa511e9b3u)
    if (count.min == 2 || mandatory.size == 2) {
        if (mandatory.size == 2 && pairKey(mandatory[0].type, mandatory[1].type) !in EMBEDDABLE_PAIR_KEYS) return TopologyAssemblyResult(false, rejections = listOf(topologyRejection("combination-not-embeddable", "Required motif combination ${mandatory.joinToString(" + ") { it.type }} has no certified topology embedding.")))
        val candidates = EMBEDDABLE_INVARIANT_PAIRS.filter { pair -> enabled.any { it.type == pair.first } && enabled.any { it.type == pair.second } }
            .filter { pair -> mandatory.all { it.type == pair.first || it.type == pair.second } }.filter { matchesFeatures(combinedFeatures(it), required) }
            .filter { required.maxPhaseCount == null || combinedFeatures(it).phaseCount <= required.maxPhaseCount }
            .map { it to (targets.getValue(it.first).weight * targets.getValue(it.second).weight) }
        val selected = weightedChoice(candidates, random) ?: return TopologyAssemblyResult(false, rejections = listOf(topologyRejection("combination-not-embeddable", "No enabled two-invariant combination has a certified shared-phase embedding.")))
        val graph = makeCombinedMotifs(selected, seed); val validation = validatePhaseTopology(graph)
        return if (validation.valid) TopologyAssemblyResult(true, graph, graph.invariants.map { it.reactionType }) else TopologyAssemblyResult(false, rejections = validation.rejections)
    }
    val candidates = enabled.filter { mandatory.isEmpty() || it.type == mandatory.first().type }.filter { matchesFeatures(MOTIF_ARCHETYPES.getValue(it.type), required) }
        .filter { required.maxPhaseCount == null || MOTIF_ARCHETYPES.getValue(it.type).phaseCount <= required.maxPhaseCount }.map { it.type to it.weight }
    val selected = weightedChoice(candidates, random) ?: return TopologyAssemblyResult(false, rejections = listOf(topologyRejection("no-eligible-motif", "No enabled invariant motif satisfies the feature contract.")))
    val graph = makeMotif(selected, seed); val validation = validatePhaseTopology(graph)
    return if (validation.valid) TopologyAssemblyResult(true, graph, listOf(selected)) else TopologyAssemblyResult(false, rejections = validation.rejections)
}

private fun connected(start: String, targets: Set<String>, edges: List<TopologyAdjacencyEdge>): Set<String> {
    val visited = mutableSetOf<String>(); val queue = ArrayDeque(listOf(start))
    while (queue.isNotEmpty()) { val current = queue.removeFirst(); if (!visited.add(current)) continue; edges.forEach { edge -> val next = if (edge.phaseAId == current) edge.phaseBId else if (edge.phaseBId == current) edge.phaseAId else null; if (next != null && next in targets && next !in visited) queue.add(next) } }
    return visited
}

fun validatePhaseTopology(graph: PhaseTopologyGraph): TopologyValidation {
    val rejections = mutableListOf<TopologyRejection>(); val phaseById = mutableMapOf<String, TopologyPhaseNode>(); val identities = mutableSetOf<String>()
    graph.phases.forEach { phase ->
        if (phase.id in phaseById) rejections += topologyRejection("duplicate-id", "Duplicate phase id ${phase.id}.", listOf(phase.id)); phaseById[phase.id] = phase
        if (phase.identityKey.isEmpty() || !identities.add(phase.identityKey)) rejections += topologyRejection("invalid-phase-identity", "Phase identity ${phase.identityKey.ifEmpty { "<empty>" }} is not unique.", listOf(phase.id))
        val interval = phase.compositionInterval
        if (!interval.minBPercent.isFinite() || !interval.maxBPercent.isFinite() || interval.minBPercent < 0 || interval.maxBPercent > 100 || interval.maxBPercent - interval.minBPercent <= TOPOLOGY_EPSILON) rejections += topologyRejection("invalid-composition-interval", "${phase.id} requires a nonzero composition interval within 0-100% B.", listOf(phase.id))
        if (phase.state == "liquid" && phase.reachesBottom) rejections += topologyRejection("liquid-at-bottom", "${phase.id} cannot be stable on the entire low-temperature boundary.", listOf(phase.id))
    }
    val invariantIds = mutableSetOf<String>()
    graph.invariants.forEachIndexed { index, invariant ->
        if (!invariantIds.add(invariant.id)) rejections += topologyRejection("duplicate-id", "Duplicate invariant id ${invariant.id}.", listOf(invariant.id))
        if (!invariant.temperatureRank.isFinite() || invariant.temperatureRank <= 0 || invariant.temperatureRank >= 1 || (index > 0 && graph.invariants[index - 1].temperatureRank <= invariant.temperatureRank + TOPOLOGY_EPSILON)) rejections += topologyRejection("invalid-temperature-order", "Invariant temperatures must be finite, distinct, and listed from high to low temperature.", listOf(invariant.id))
        val participants = invariant.reactantPhaseIds + invariant.productPhaseIds; val unique = participants.toSet(); val rule = REACTION_RULES[invariant.reactionType]
        if (participants.size != 3 || unique.size != 3 || rule == null) { rejections += topologyRejection("invalid-invariant-archetype", "${invariant.id} is not a three-phase binary invariant.", listOf(invariant.id)); return@forEachIndexed }
        val missing = participants.filter { it !in phaseById }; if (missing.isNotEmpty()) { rejections += topologyRejection("undefined-phase", "${invariant.id} references undefined phases: ${missing.joinToString()}.", listOf(invariant.id) + missing); return@forEachIndexed }
        fun kinds(ids: List<String>) = ids.map { phaseById.getValue(it).state }.sorted()
        if (kinds(invariant.reactantPhaseIds) != rule.reactantKinds.sorted() || kinds(invariant.productPhaseIds) != rule.productKinds.sorted()) rejections += topologyRejection("invalid-reaction-ownership", "${invariant.reactionType} reactants/products do not match its cooling archetype.", listOf(invariant.id))
        val oneSide = if (rule.interiorCompositionSide == "reactants") invariant.reactantPhaseIds else invariant.productPhaseIds
        if (oneSide.size != 1 || oneSide.first() != invariant.interiorPhaseId) rejections += topologyRejection("invalid-reaction-ownership", "${invariant.reactionType} assigns the interior composition to the wrong reaction side.", listOf(invariant.id, invariant.interiorPhaseId))
        if (invariant.compositionOrder.size != 3 || invariant.compositionOrder.toSet().size != 3 || invariant.compositionOrder.any { it !in unique } || invariant.compositionOrder[1] != invariant.interiorPhaseId) rejections += topologyRejection("invalid-lever-order", "${invariant.id} must place the one-phase-side composition strictly between the other phases.", listOf(invariant.id))
        else {
            val values = invariant.compositionOrder.map { invariant.compositionByPhaseId[it] ?: Double.NaN }
            if (values.any { !it.isFinite() } || !(values[0] < values[1] - TOPOLOGY_EPSILON && values[1] < values[2] - TOPOLOGY_EPSILON)) rejections += topologyRejection("invalid-lever-order", "${invariant.id} has zero or reversed lever-rule intervals.", listOf(invariant.id))
            participants.forEach { id -> val value = invariant.compositionByPhaseId.getValue(id); val interval = phaseById.getValue(id).compositionInterval; if (value < interval.minBPercent - TOPOLOGY_EPSILON || value > interval.maxBPercent + TOPOLOGY_EPSILON) rejections += topologyRejection("invalid-phase-identity", "$id's invariant composition lies outside its declared stability domain.", listOf(invariant.id, id)) }
        }
        if (invariant.reactionType == "monotectoid") { val parent = phaseById.getValue(invariant.reactantPhaseIds.first()); if (invariant.productPhaseIds.none { parent.phaseFamilyId != null && phaseById[it]?.phaseFamilyId == parent.phaseFamilyId }) rejections += topologyRejection("invalid-phase-identity", "A monotectoid must retain one product in the parent solid-solution family.", listOf(invariant.id)) }
    }
    val adjacencyIds = mutableSetOf<String>(); val degree = graph.phases.associate { it.id to 0 }.toMutableMap()
    graph.adjacency.forEach { edge ->
        if (!adjacencyIds.add(edge.id)) rejections += topologyRejection("duplicate-id", "Duplicate adjacency id ${edge.id}.", listOf(edge.id))
        if (edge.phaseAId == edge.phaseBId || edge.phaseAId !in phaseById || edge.phaseBId !in phaseById) { rejections += topologyRejection("invalid-adjacency", "${edge.id} has invalid phase endpoints.", listOf(edge.id)); return@forEach }
        degree[edge.phaseAId] = degree.getValue(edge.phaseAId) + 1; degree[edge.phaseBId] = degree.getValue(edge.phaseBId) + 1
        if (edge.kind == "invariant-coexistence") { val owner = graph.invariants.find { it.id == edge.invariantId }; val participants = owner?.let { (it.reactantPhaseIds + it.productPhaseIds).toSet() }; if (owner == null || edge.phaseAId !in participants.orEmpty() || edge.phaseBId !in participants.orEmpty()) rejections += topologyRejection("invalid-adjacency", "${edge.id} does not belong to its declared invariant.", listOf(edge.id)) }
    }
    graph.invariants.forEach { invariant -> val participants = (invariant.reactantPhaseIds + invariant.productPhaseIds).toSet(); val coexistence = graph.adjacency.filter { it.kind == "invariant-coexistence" && it.invariantId == invariant.id }; if (connected(participants.first(), participants, coexistence).size != 3) rejections += topologyRejection("invalid-adjacency", "${invariant.id} participants are not connected by coexistence adjacency.", listOf(invariant.id)) }
    degree.filterValues { it == 0 }.keys.forEach { rejections += topologyRejection("orphan-phase", "$it is not connected to any equilibrium field or invariant.", listOf(it)) }
    val liquids = graph.phases.filter { it.state == "liquid" }; val tops = liquids.filter { it.reachesTop }; val liquidIds = liquids.map { it.id }.toSet(); val liquidEdges = graph.adjacency.filter { it.phaseAId in liquidIds && it.phaseBId in liquidIds }
    if (tops.size != 1 || liquids.isEmpty() || connected(tops.firstOrNull()?.id.orEmpty(), liquidIds, liquidEdges).size != liquids.size) rejections += topologyRejection("liquid-top-component", "The graph must have exactly one connected top liquid component.", liquids.map { it.id })
    val intervals = graph.phases.filter { it.state == "solid" && it.reachesBottom }.map { it.compositionInterval }.sortedBy { it.minBPercent }; var covered = if (intervals.isEmpty() || intervals.first().minBPercent > TOPOLOGY_EPSILON) -1.0 else 0.0
    if (covered >= 0) intervals.forEach { interval -> if (interval.minBPercent <= covered + TOPOLOGY_EPSILON) covered = max(covered, interval.maxBPercent) }
    if (covered < 100 - TOPOLOGY_EPSILON) rejections += topologyRejection("solid-bottom-coverage", "Stable solid intervals must cover the complete 0-100% B bottom boundary.")
    return TopologyValidation(rejections.isEmpty(), rejections)
}

