package com.calvinhoang.tieline.ui

import androidx.compose.ui.geometry.Offset
import com.calvinhoang.tieline.core.GeneratedRound
import com.calvinhoang.tieline.core.LogicalPoint
import com.calvinhoang.tieline.core.RealBoundary
import com.calvinhoang.tieline.core.RealPoint
import com.calvinhoang.tieline.core.RealSystem
import com.calvinhoang.tieline.core.formatRealTemperature
import com.calvinhoang.tieline.core.sampleQuadratic
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign

/*
 * Drawing practice model: boards, stroke fitting and grading. Kept free of
 * Compose UI so it can be tested on the JVM.
 */

/**
 * A drawn curve. Sketched strokes keep their ink ([trace], start to end) so
 * copying is graded on what the player actually drew; the quadratic is the
 * editable summary. Bending a curve with its handle drops the ink.
 */
internal data class PracticeCurve(val a: Offset, val control: Offset, val b: Offset, val trace: List<Offset> = emptyList()) {
    fun at(t: Float) = a * ((1-t)*(1-t)) + control * (2*t*(1-t)) + b * (t*t)
    fun through(mid: Offset) = copy(control = mid * 2f - (a + b) * .5f, trace = emptyList())
    fun shape(): List<Offset> = if (trace.size >= 2) trace else (0..32).map { at(it / 32f) }
}

/** A boundary the player must reconstruct, with its true shape as a polyline in unit-board coordinates. */
internal data class PracticeTarget(val a: Offset, val b: Offset, val samples: List<Offset>)

/**
 * Everything the drawing board needs, in unit coordinates: x is composition
 * 0..1 left to right, y is 0 at the top of the temperature window and 1 at
 * the bottom.
 */
internal data class PracticeBoard(
    val id: String,
    val clue: String,
    val anchors: List<Offset>,
    val targets: List<PracticeTarget>,
    val guides: List<List<Offset>>,
    val leftLabel: String,
    val rightLabel: String,
    val compositionLabel: String,
    val ticks: List<Pair<Float, String>>,
)

/** Copying is graded on shape: every inked point within this distance of the true curve, and back. */
internal const val COPY_TOLERANCE = .018f
/** Below this bow a boundary is effectively straight, so its bend direction is not graded. */
private const val VISIBLE_BOW = .02f

internal fun practiceBoardFor(system: RealSystem): PracticeBoard {
    val span = system.temperatureMax - system.temperatureMin
    fun unit(p: RealPoint) = Offset((p.x / 100).toFloat(), (1 - (p.t - system.temperatureMin) / span).toFloat())
    // A branch shorter than a fingertip (a degenerate eutectic hugging an edge) stays a guide.
    fun chord(boundary: RealBoundary) =
        (unit(system.node(boundary.nodeIds.last()).point) - unit(system.node(boundary.nodeIds.first()).point)).getDistance()
    val liquidus = system.boundaries.filter { it.type == "liquidus" && chord(it) >= .06f }
    val targets = liquidus.map { boundary ->
        val samples = boundary.samples.map(::unit).toMutableList()
        // The ends are the exact equilibrium nodes, which is where the player's stroke snaps.
        samples[0] = unit(system.node(boundary.nodeIds.first()).point)
        samples[samples.lastIndex] = unit(system.node(boundary.nodeIds.last()).point)
        PracticeTarget(samples.first(), samples.last(), samples)
    }
    val guides = system.boundaries.filter { it !in liquidus }.map { boundary ->
        boundary.controls.flatMapIndexed { index, control ->
            val a = system.logical(system.node(boundary.nodeIds[index]).point)
            val b = system.logical(system.node(boundary.nodeIds[index + 1]).point)
            sampleQuadratic(a, system.logical(control), b, 16).map { Offset((it.compositionBPercent / 100).toFloat(), (1 - it.temperatureCelsius / 1100).toFloat()) }
        }
    } + system.invariants.map { invariant ->
        listOf(unit(system.node(invariant.nodeIds.first()).point), unit(system.node(invariant.nodeIds.last()).point))
    }
    val unitLabel = system.compositionUnit
    val melts = system.meltingPoints.sortedBy { it.component != system.components[0] }
        .joinToString(" · ") { "${it.component} melts ${formatRealTemperature(it.temperature)}" }
    val reactions = system.invariants.filter { it.phases.contains("L") }.joinToString(" · ") {
        "${it.type.replaceFirstChar(Char::uppercase)} ${formatRealTemperature(it.temperature)} at ${"%.1f".format(java.util.Locale.US, it.compositions[1])} $unitLabel ${system.components[1]}"
    }
    return PracticeBoard(
        id = system.id,
        clue = listOf(melts, reactions).filter { it.isNotBlank() }.joinToString(" · ") +
            ". Reconstruct the ${targets.size} liquidus ${if (targets.size == 1) "curve" else "branches"}.",
        anchors = targets.flatMap { listOf(it.a, it.b) }.distinct(),
        targets = targets,
        guides = guides,
        leftLabel = system.components[0],
        rightLabel = system.components[1],
        compositionLabel = "$unitLabel ${system.components[1]} →",
        ticks = system.temperatureTicks.map { (1 - (it - system.temperatureMin) / span).toFloat() to it.roundToInt().toString() },
    )
}

internal fun practiceBoardFor(round: GeneratedRound): PracticeBoard {
    val solution = round.solution
    fun unit(p: LogicalPoint) = Offset((p.compositionBPercent / 100).toFloat(), (1 - p.temperatureCelsius / 1100).toFloat())
    val points = solution.points.associate { it.roleId to it.point }
    fun samples(index: Int) = solution.curves[index].let { curve ->
        sampleQuadratic(points.getValue(curve.startRoleId), curve.recommendedControl, points.getValue(curve.endRoleId), 24).map(::unit)
    }
    // The simple eutectic round lists its two liquidus branches first.
    val targets = (0..1).map { index -> samples(index).let { PracticeTarget(it.first(), it.last(), it) } }
    val guides = (2 until solution.curves.size).map(::samples) + solution.invariants.map { invariant ->
        listOf(unit(points.getValue(invariant.startRoleId)), unit(points.getValue(invariant.endRoleId)))
    }
    val eutectic = solution.invariants.single()
    val eutecticPoint = points.getValue("eutectic")
    return PracticeBoard(
        id = "generated-${round.seed}",
        clue = "One eutectic at ${eutectic.temperatureCelsius.toInt()} °C and ${eutecticPoint.compositionBPercent.roundToInt()}% B. Two liquidus branches connect the melting points to it.",
        anchors = targets.flatMap { listOf(it.a, it.b) }.distinct(),
        targets = targets,
        guides = guides,
        leftLabel = "Pure A",
        rightLabel = "Pure B",
        compositionLabel = "Composition →",
        ticks = emptyList(),
    )
}

// Composition parameterises these single-valued liquidus branches.
// This also handles a stroke drawn from the eutectic toward a pure component.
internal fun fitPracticeStroke(a: Offset, b: Offset, samples: List<Offset>): PracticeCurve {
    val trace = (listOf(a) + samples + b).let { ink ->
        val step = maxOf(1, ink.size / 48)
        (ink.indices step step).map { ink[it] }.let { if (it.last() != ink.last()) it + ink.last() else it }
    }
    return fitQuadratic(a, b, samples).copy(trace = trace)
}

private fun fitQuadratic(a: Offset, b: Offset, samples: List<Offset>): PracticeCurve {
    val width = b.x - a.x
    if (width == 0f) return PracticeCurve(a, (a + b) * .5f, b)
    var weighted = Offset.Zero
    var total = 0f
    for (p in samples) {
        val t = ((p.x - a.x) / width).coerceIn(0f, 1f)
        val weight = 2*t*(1-t)
        weighted += (p - a*((1-t)*(1-t)) - b*(t*t)) * weight
        total += weight*weight
    }
    return PracticeCurve(a, if (total > .001f) weighted / total else (a+b)*.5f, b)
}

private fun distanceToSegment(p: Offset, a: Offset, b: Offset): Float {
    val ab = b - a
    val length = ab.x * ab.x + ab.y * ab.y
    val t = if (length == 0f) 0f else (((p - a).x * ab.x + (p - a).y * ab.y) / length).coerceIn(0f, 1f)
    return (p - (a + ab * t)).getDistance()
}

private fun distanceToPolyline(p: Offset, line: List<Offset>): Float =
    if (line.size == 1) (p - line[0]).getDistance() else line.zipWithNext().minOf { (a, b) -> distanceToSegment(p, a, b) }

/** Two-sided (Hausdorff) distance between two polylines. */
internal fun shapeDistance(first: List<Offset>, second: List<Offset>): Float =
    maxOf(first.maxOf { distanceToPolyline(it, second) }, second.maxOf { distanceToPolyline(it, first) })

/** Signed largest offset from the chord a→b; positive bows to the left of the direction of travel. */
internal fun signedBow(line: List<Offset>): Float {
    val a = line.first(); val b = line.last(); val chord = b - a
    val length = chord.getDistance()
    if (length == 0f) return 0f
    return line.maxByOrNull { abs((chord.x * (it - a).y - chord.y * (it - a).x) / length) }
        ?.let { (chord.x * (it - a).y - chord.y * (it - a).x) / length } ?: 0f
}

/**
 * A curve bent with its handle is a single quadratic, which cannot follow a
 * shouldered or S-shaped liquidus exactly, so its allowance grows by however
 * far the best single quadratic already misses the real curve.
 */
internal fun copyTolerance(target: PracticeTarget, inked: Boolean): Float {
    if (inked) return COPY_TOLERANCE
    val best = fitQuadratic(target.a, target.b, target.samples)
    val bestError = shapeDistance((0..32).map { best.at(it / 32f) }, target.samples)
    return maxOf(.02f, bestError + .004f)
}

internal fun matchesPracticeCurve(actual: PracticeCurve, target: PracticeTarget, copying: Boolean): Boolean {
    val forward = actual.a == target.a && actual.b == target.b
    if (!forward && !(actual.b == target.a && actual.a == target.b)) return false
    val drawn = actual.shape().let { if (forward) it else it.reversed() }
    // Copying grades the whole shape, so a straight chord fails wherever the real curve bows.
    if (copying) return shapeDistance(drawn, target.samples) <= copyTolerance(target, actual.trace.size >= 2)
    // A liquidus branch must progress monotonically between its two anchors.
    if (actual.control.x !in minOf(actual.a.x, actual.b.x)..maxOf(actual.a.x, actual.b.x) ||
        actual.control.y !in minOf(actual.a.y, actual.b.y)..maxOf(actual.a.y, actual.b.y)) return false
    // Solving from clues accepts any bend, as long as it bends the way the real curve does.
    val targetBow = signedBow(target.samples)
    return abs(targetBow) < VISIBLE_BOW || sign(signedBow((0..32).map { actual.at(it / 32f) }.let { if (forward) it else it.reversed() })) == sign(targetBow)
}
