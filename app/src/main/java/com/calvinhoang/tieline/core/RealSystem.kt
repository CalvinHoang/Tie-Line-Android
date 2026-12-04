package com.calvinhoang.tieline.core

/**
 * Real binary systems computed offline from CALPHAD databases by
 * tools/real-diagrams/build_boards.py and bundled as JSON assets.
 *
 * A board is stored as typed primitives in real units (°C, composition
 * percent of the right-hand component): melting points, invariant reactions,
 * liquidus / solidus / solvus / line-compound boundaries, sampled tie lines,
 * and the phase fields those boundaries enclose. Game modes choose which
 * primitive to hide. The labelling round below hides the field assemblages.
 */
const val REAL_SYSTEM_SCHEMA = "tie-line-real-system/1"
const val REAL_DIFFICULTY_PREFIX = "real:"

fun isRealDifficulty(difficulty: Difficulty) = difficulty.startsWith(REAL_DIFFICULTY_PREFIX)
fun realSystemIdOf(difficulty: Difficulty) = difficulty.removePrefix(REAL_DIFFICULTY_PREFIX)
fun realDifficultyOf(systemId: String): Difficulty = REAL_DIFFICULTY_PREFIX + systemId

data class RealPoint(val x: Double, val t: Double)

data class RealSource(
    val database: String,
    val citation: String,
    val licence: String,
    val url: String?,
    val note: String?,
    val reference: String?,
)

data class RealPhase(
    val id: PhaseId,
    val symbol: String,
    val name: String,
    val kind: PhaseKind,
    val calphad: String,
    val fixedComposition: Double?,
)

data class RealNode(
    val id: String,
    val point: RealPoint,
    val kind: String,
    val component: String? = null,
    val phase: PhaseId? = null,
) {
    val isKnot: Boolean get() = kind == "knot"
}

data class RealMeltingPoint(val component: String, val temperature: Double, val nodeId: String)

data class RealInvariant(
    val id: String,
    val type: ReactionType,
    val temperature: Double,
    /** Phases ordered by composition, left to right; the middle one is the reaction composition. */
    val phases: List<PhaseId>,
    val nodeIds: List<String>,
    val compositions: List<Double>,
    val reactants: List<PhaseId>,
    val products: List<PhaseId>,
)

data class RealBoundary(
    val id: String,
    /** liquidus, solidus, solvus or line-compound. */
    val type: String,
    val phase: PhaseId,
    val field: List<PhaseId>,
    /** Start node, any knots, end node. One quadratic piece joins each consecutive pair. */
    val nodeIds: List<String>,
    val controls: List<RealPoint>,
    /** Equilibrium samples from the CALPHAD calculation, for drawing checks. */
    val samples: List<RealPoint>,
    val compositionSite: String? = null,
)

data class RealTieLine(val phases: List<PhaseId>, val temperature: Double, val compositions: List<Double>)

data class RealField(val phases: List<PhaseId>, val witness: RealPoint)

data class RealSystem(
    val id: String,
    val title: String,
    val components: List<String>,
    val compositionUnit: String,
    val temperatureMin: Double,
    val temperatureMax: Double,
    val temperatureTicks: List<Double>,
    val featured: Boolean,
    val tags: List<String>,
    val source: RealSource,
    val phases: List<RealPhase>,
    val nodes: List<RealNode>,
    val meltingPoints: List<RealMeltingPoint>,
    val invariants: List<RealInvariant>,
    val boundaries: List<RealBoundary>,
    val tieLines: List<RealTieLine>,
    val fields: List<RealField>,
) {
    private val nodeById by lazy { nodes.associateBy { it.id } }
    fun node(id: String): RealNode = requireNotNull(nodeById[id]) { "$id is not a node of $this.id" }

    /** Maps real units onto the board's internal 0–1100 temperature scale. */
    fun logical(point: RealPoint) = LogicalPoint(point.x, (point.t - temperatureMin) / (temperatureMax - temperatureMin) * 1100.0)
    fun celsius(logicalTemperature: Double) = temperatureMin + logicalTemperature / 1100.0 * (temperatureMax - temperatureMin)
}

data class RealSystemSummary(
    val id: String,
    val title: String,
    val components: List<String>,
    val featured: Boolean,
    val fieldCount: Int,
    val tags: List<String>,
    val file: String,
)

// ---------------------------------------------------------------- parsing

@Suppress("UNCHECKED_CAST")
private fun Any?.obj(): Map<String, Any?> = this as Map<String, Any?>
@Suppress("UNCHECKED_CAST")
private fun Any?.arr(): List<Any?> = this as? List<Any?> ?: emptyList()
private fun Any?.num(): Double = (this as Number).toDouble()
private fun Any?.str(): String = this as String
private fun Any?.strings(): List<String> = arr().map { it.str() }
private fun Any?.point(): RealPoint = arr().let { RealPoint(it[0].num(), it[1].num()) }

fun parseRealSystemIndex(text: String): List<RealSystemSummary> {
    val root = MiniJson.parse(text).obj()
    require(root["schema"] == REAL_SYSTEM_SCHEMA) { "Unsupported real-system index ${root["schema"]}" }
    return root["systems"].arr().map { item ->
        val o = item.obj()
        RealSystemSummary(
            o["id"].str(), o["title"].str(), o["components"].strings(), o["featured"] == true,
            o["fieldCount"].num().toInt(), o["tags"].strings(), o["file"].str(),
        )
    }
}

fun parseRealSystem(text: String): RealSystem {
    val root = MiniJson.parse(text).obj()
    require(root["schema"] == REAL_SYSTEM_SCHEMA) { "Unsupported real-system board ${root["schema"]}" }
    val axis = root["axis"].obj()
    val source = root["source"].obj()
    val reference = (root["reference"] as? Map<*, *>)?.get("source") as? String
    return RealSystem(
        id = root["id"].str(),
        title = root["title"].str(),
        components = root["components"].strings(),
        compositionUnit = root["composition"].str(),
        temperatureMin = axis["temperatureMin"].num(),
        temperatureMax = axis["temperatureMax"].num(),
        temperatureTicks = axis["temperatureTicks"].arr().map { it.num() },
        featured = root["featured"] == true,
        tags = root["tags"].strings(),
        source = RealSource(
            source["database"].str(), source["citation"].str(), source["licence"].str(),
            source["url"] as? String, source["note"] as? String, reference,
        ),
        phases = root["phases"].arr().map { item ->
            val o = item.obj()
            RealPhase(o["id"].str(), o["symbol"].str(), o["name"].str(), o["kind"].str(), o["calphad"].str(), (o["fixedComposition"] as? Number)?.toDouble())
        },
        nodes = root["nodes"].arr().map { item ->
            val o = item.obj()
            RealNode(o["id"].str(), RealPoint(o["x"].num(), o["t"].num()), o["kind"].str(), o["component"] as? String, o["phase"] as? String)
        },
        meltingPoints = root["meltingPoints"].arr().map { item ->
            val o = item.obj()
            RealMeltingPoint(o["component"].str(), o["t"].num(), o["node"].str())
        },
        invariants = root["invariants"].arr().map { item ->
            val o = item.obj()
            RealInvariant(
                o["id"].str(), o["type"].str(), o["t"].num(), o["phases"].strings(), o["nodes"].strings(),
                o["compositions"].arr().map { it.num() }, o["reactants"].strings(), o["products"].strings(),
            )
        },
        boundaries = root["boundaries"].arr().map { item ->
            val o = item.obj()
            RealBoundary(
                o["id"].str(), o["type"].str(), o["phase"].str(), o["field"].strings(), o["nodes"].strings(),
                o["controls"].arr().map { it.point() }, o["samples"].arr().map { it.point() }, o["compositionSite"] as? String,
            )
        },
        tieLines = root["tieLines"].arr().map { item ->
            val o = item.obj()
            RealTieLine(o["phases"].strings(), o["t"].num(), o["x"].arr().map { it.num() })
        },
        fields = root["fields"].arr().map { item ->
            val o = item.obj()
            RealField(o["phases"].strings(), o["witness"].point())
        },
    )
}

/** The bundled catalogue. The app installs an asset reader at start-up; tests read the files directly. */
object RealSystemCatalogue {
    @Volatile private var reader: ((String) -> String)? = null
    private val cache = mutableMapOf<String, RealSystem>()
    @Volatile private var indexCache: List<RealSystemSummary>? = null

    fun install(read: (String) -> String) {
        reader = read
        synchronized(cache) { cache.clear() }
        indexCache = null
    }

    private fun read(name: String): String = requireNotNull(reader) { "Real-system assets are not installed." }(name)

    fun index(): List<RealSystemSummary> = indexCache ?: runCatching { parseRealSystemIndex(read("index.json")) }
        .getOrDefault(emptyList()).also { indexCache = it }

    fun system(id: String): RealSystem = synchronized(cache) {
        cache.getOrPut(id) {
            val entry = requireNotNull(index().find { it.id == id }) { "Unknown real system $id" }
            parseRealSystem(read(entry.file))
        }
    }
}

// ---------------------------------------------------------------- labelling round

private fun phaseKindForBoard(phase: RealPhase) = phase.kind

private fun reactionNotation(system: RealSystem, invariant: RealInvariant): String {
    val symbol = system.phases.associate { it.id to it.symbol }
    fun side(ids: List<PhaseId>) = ids.joinToString(" + ") { symbol[it] ?: it }
    return "${side(invariant.reactants)} → ${side(invariant.products)}"
}

fun formatRealTemperature(value: Double): String =
    if (kotlin.math.abs(value - kotlin.math.round(value)) < 0.05) "${kotlin.math.round(value).toInt()} °C" else "${"%.1f".format(java.util.Locale.US, value)} °C"

/** Builds a labelling round: every boundary is drawn and the player names each field. */
fun realSystemRound(system: RealSystem, seed: UInt): GeneratedRound {
    val points = system.nodes.map { HiddenPointSolution(it.id, system.logical(it.point)) }
    val curves = system.boundaries.flatMap { boundary ->
        boundary.controls.mapIndexed { index, control ->
            SolutionCurve(
                startRoleId = boundary.nodeIds[index],
                endRoleId = boundary.nodeIds[index + 1],
                recommendedControl = system.logical(control),
                semanticRole = boundary.type,
                boundaryKind = boundary.type,
                compositionSiteId = boundary.compositionSite,
                fieldBoundary = true,
            )
        }
    }
    val invariants = system.invariants.map { invariant ->
        val (left, middle, right) = invariant.nodeIds
        val logicalTemperature = system.logical(RealPoint(0.0, invariant.temperature)).temperatureCelsius
        HiddenInvariantSolution(
            startRoleId = left, endRoleId = right, interiorRoleIds = listOf(middle),
            temperatureCelsius = logicalTemperature, expectedAssemblage = invariant.phases,
            reactionType = invariant.type,
            reactantPhaseIds = invariant.reactants, productPhaseIds = invariant.products,
            phaseCompositionRoleIds = invariant.phases.zip(invariant.nodeIds).toMap(),
        )
    }
    val fields = system.fields.map { field ->
        val role = field.phases.joinToString("-")
        ExpectedFieldSpec(role, field.phases, witnessPoint = system.logical(field.witness))
    }
    val solution = HiddenSolution("real-${system.id}-${Integer.toHexString(system.boundaries.hashCode())}", points, curves, invariants, fields)
    val phases = system.phases.map { phase ->
        PhaseDefinition(
            id = phase.id, symbol = phase.symbol, name = phase.name, kind = phaseKindForBoard(phase), required = true,
            compositionSiteId = phase.fixedComposition?.let { phase.id },
            fixedCompositionBPercent = phase.fixedComposition,
        )
    }
    val unit = system.compositionUnit
    val headline = system.invariants.firstOrNull()?.let { invariant ->
        val middle = invariant.compositions[1]
        "${REACTION_RULES[invariant.type]?.title ?: invariant.type.replaceFirstChar { it.uppercase() }} " +
            "${formatRealTemperature(invariant.temperature)} at ${"%.1f".format(java.util.Locale.US, middle)} $unit ${system.components[1]}"
    } ?: system.meltingPoints.sortedBy { it.component != system.components[0] }.joinToString(" · ") {
        "${it.component} melts ${formatRealTemperature(it.temperature)}"
    }
    val puzzle = PuzzleDefinition(
        schemaVersion = "tie-line-labels-3",
        id = solution.puzzleId,
        title = system.title,
        compositionMinPercentB = 0.0,
        compositionMaxPercentB = 100.0,
        temperatureMinCelsius = 0.0,
        temperatureMaxCelsius = 1100.0,
        endMemberLabels = EndMemberLabels(system.components[0], system.components[1]),
        intermediateCompositions = emptyList(),
        phases = phases,
        diagramLabels = phases.map { DiagramLabelDefinition(it.id, it.symbol, it.name, listOf(it.id), "global-phase", it.id) },
        pointRoles = system.nodes.map { node ->
            PointRoleDefinition(node.id, node.id, node.kind, when {
                node.point.x == 0.0 -> PlacementConstraint.LeftEdge
                node.point.x == 100.0 -> PlacementConstraint.RightEdge
                node.point.t == system.temperatureMin -> PlacementConstraint.BottomEdge
                else -> PlacementConstraint.FixedTemperature(system.logical(node.point).temperatureCelsius)
            }, true)
        },
        instructions = listOf(
            NumericInstruction("instruction-fields", "Label all ${fields.size} ${system.title} phase fields"),
            NumericInstruction("instruction-clue", headline),
            NumericInstruction("instruction-source", "Computed from ${system.source.database.uppercase()} · $unit ${system.components[1]}"),
        ),
        permittedTools = listOf("label", "erase"),
        requiredCurves = curves.map { RequiredCurveSpec(it.startRoleId, it.endRoleId, it.semanticRole ?: "phase-boundary", it.boundaryKind ?: "phase-boundary", it.compositionSiteId) },
        requiredInvariants = invariants.map {
            RequiredInvariantSpec(it.startRoleId, it.endRoleId, it.interiorRoleIds, it.expectedAssemblage, it.reactionType, null,
                it.reactantPhaseIds, it.productPhaseIds, it.phaseCompositionRoleIds)
        },
        expectedFieldCount = fields.size,
        expectedFields = fields,
        allowExtraGeometryOnSubmit = false,
        temperatureAxis = TemperatureAxis(
            minimumCelsius = system.temperatureMin,
            maximumCelsius = system.temperatureMax,
            ticksCelsius = system.temperatureTicks,
            compositionLabel = "$unit ${system.components[1]}",
        ),
    )
    return GeneratedRound(
        seed = seed,
        difficulty = realDifficultyOf(system.id),
        family = "real-${system.id}",
        puzzle = puzzle,
        solution = solution,
        reactionTypes = system.invariants.map { it.type },
    )
}

/** Human summary of a system's reactions, for menus and review. */
fun realSystemReactions(system: RealSystem): List<String> = system.invariants.map { invariant ->
    "${REACTION_RULES[invariant.type]?.title ?: invariant.type} · ${formatRealTemperature(invariant.temperature)} · ${reactionNotation(system, invariant)}"
}

// ---------------------------------------------------------------- JSON

/** A small strict JSON reader, so the core module stays free of Android and library dependencies. */
internal object MiniJson {
    fun parse(text: String): Any? {
        val reader = Reader(text)
        val value = reader.value()
        reader.skipSpace()
        require(reader.done()) { "Trailing characters at ${reader.position}" }
        return value
    }

    private class Reader(private val text: String) {
        var position = 0
        fun done() = position >= text.length
        fun skipSpace() { while (position < text.length && text[position].isWhitespace()) position++ }
        private fun expect(c: Char) {
            skipSpace()
            require(position < text.length && text[position] == c) { "Expected '$c' at $position" }
            position++
        }

        fun value(): Any? {
            skipSpace()
            require(position < text.length) { "Unexpected end of JSON" }
            return when (val c = text[position]) {
                '{' -> obj()
                '[' -> arr()
                '"' -> string()
                't' -> literal("true", true)
                'f' -> literal("false", false)
                'n' -> literal("null", null)
                else -> if (c == '-' || c.isDigit()) number() else error("Unexpected '$c' at $position")
            }
        }

        private fun literal(word: String, result: Any?): Any? {
            require(text.startsWith(word, position)) { "Expected $word at $position" }
            position += word.length
            return result
        }

        private fun obj(): Map<String, Any?> {
            expect('{')
            val out = LinkedHashMap<String, Any?>()
            skipSpace()
            if (text[position] == '}') { position++; return out }
            while (true) {
                skipSpace()
                val key = string()
                expect(':')
                out[key] = value()
                skipSpace()
                when (text[position++]) {
                    ',' -> continue
                    '}' -> return out
                    else -> error("Expected ',' or '}' at ${position - 1}")
                }
            }
        }

        private fun arr(): List<Any?> {
            expect('[')
            val out = ArrayList<Any?>()
            skipSpace()
            if (text[position] == ']') { position++; return out }
            while (true) {
                out += value()
                skipSpace()
                when (text[position++]) {
                    ',' -> continue
                    ']' -> return out
                    else -> error("Expected ',' or ']' at ${position - 1}")
                }
            }
        }

        private fun string(): String {
            require(text[position] == '"') { "Expected string at $position" }
            position++
            val out = StringBuilder()
            while (true) {
                val c = text[position++]
                when (c) {
                    '"' -> return out.toString()
                    '\\' -> {
                        when (val e = text[position++]) {
                            '"', '\\', '/' -> out.append(e)
                            'b' -> out.append('\b')
                            'f' -> out.append('\u000C')
                            'n' -> out.append('\n')
                            'r' -> out.append('\r')
                            't' -> out.append('\t')
                            'u' -> { out.append(text.substring(position, position + 4).toInt(16).toChar()); position += 4 }
                            else -> error("Bad escape \\$e at ${position - 1}")
                        }
                    }
                    else -> out.append(c)
                }
            }
        }

        private fun number(): Double {
            val start = position
            if (text[position] == '-') position++
            while (position < text.length && (text[position].isDigit() || text[position] in ".eE+-")) position++
            return text.substring(start, position).toDouble()
        }
    }
}
