package com.calvinhoang.tieline.core

import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

data class FieldLabelPlacement(
    val x: Double,
    val y: Double,
    val scale: Double,
    val fits: Boolean,
    val orientation: String,
)

private const val PLACEMENT_EPSILON = 0.001
private fun svgPointInPolygon(point: SvgPoint, polygon: List<SvgPoint>): Boolean {
    var inside = false
    var previous = polygon.lastIndex
    polygon.indices.forEach { index ->
        val a = polygon[index]
        val b = polygon[previous]
        val crosses = (a.y > point.y) != (b.y > point.y) && point.x < ((b.x - a.x) * (point.y - a.y)) / (b.y - a.y).let { if (it == 0.0) PLACEMENT_EPSILON else it } + a.x
        if (crosses) inside = !inside
        previous = index
    }
    return inside
}

private fun svgOrientation(a: SvgPoint, b: SvgPoint, c: SvgPoint) = (b.x - a.x) * (c.y - a.y) - (b.y - a.y) * (c.x - a.x)
private fun svgSegmentsIntersect(a: SvgPoint, b: SvgPoint, c: SvgPoint, d: SvgPoint): Boolean {
    val abC = svgOrientation(a, b, c); val abD = svgOrientation(a, b, d)
    val cdA = svgOrientation(c, d, a); val cdB = svgOrientation(c, d, b)
    return ((abC > PLACEMENT_EPSILON && abD < -PLACEMENT_EPSILON) || (abC < -PLACEMENT_EPSILON && abD > PLACEMENT_EPSILON)) &&
        ((cdA > PLACEMENT_EPSILON && cdB < -PLACEMENT_EPSILON) || (cdA < -PLACEMENT_EPSILON && cdB > PLACEMENT_EPSILON))
}

private fun distanceToSegment(point: SvgPoint, a: SvgPoint, b: SvgPoint): Double {
    val dx = b.x - a.x; val dy = b.y - a.y; val lengthSquared = dx * dx + dy * dy
    if (lengthSquared == 0.0) return hypot(point.x - a.x, point.y - a.y)
    val t = (((point.x - a.x) * dx + (point.y - a.y) * dy) / lengthSquared).coerceIn(0.0, 1.0)
    return hypot(point.x - (a.x + t * dx), point.y - (a.y + t * dy))
}

private fun boundaryClearance(point: SvgPoint, polygon: List<SvgPoint>) =
    polygon.indices.minOf { distanceToSegment(point, polygon[it], polygon[(it + 1) % polygon.size]) }

private fun rectangleFits(point: SvgPoint, halfWidth: Double, halfHeight: Double, polygon: List<SvgPoint>): Boolean {
    val corners = listOf(
        SvgPoint(point.x - halfWidth, point.y - halfHeight), SvgPoint(point.x + halfWidth, point.y - halfHeight),
        SvgPoint(point.x + halfWidth, point.y + halfHeight), SvgPoint(point.x - halfWidth, point.y + halfHeight),
    )
    if (!corners.all { svgPointInPolygon(it, polygon) }) return false
    for (edge in 0..3) for (index in polygon.indices) {
        if (svgSegmentsIntersect(corners[edge], corners[(edge + 1) % 4], polygon[index], polygon[(index + 1) % polygon.size])) return false
    }
    return true
}

private fun bestCandidate(polygon: List<SvgPoint>, halfWidth: Double, halfHeight: Double): SvgPoint? {
    val minX = polygon.minOf { it.x } + halfWidth; val maxX = polygon.maxOf { it.x } - halfWidth
    val minY = polygon.minOf { it.y } + halfHeight; val maxY = polygon.maxOf { it.y } - halfHeight
    if (minX > maxX || minY > maxY) return null
    var best: SvgPoint? = null; var bestClearance = -1.0
    fun consider(point: SvgPoint) {
        if (!rectangleFits(point, halfWidth, halfHeight, polygon)) return
        val clearance = boundaryClearance(point, polygon)
        if (clearance > bestClearance) { best = point; bestClearance = clearance }
    }
    var y = minY
    while (y <= maxY + PLACEMENT_EPSILON) { var x = minX; while (x <= maxX + PLACEMENT_EPSILON) { consider(SvgPoint(x, y)); x += 10 }; y += 10 }
    consider(SvgPoint((minX + maxX) / 2, (minY + maxY) / 2))
    if (best == null) { y = minY; while (y <= maxY + PLACEMENT_EPSILON) { var x = minX; while (x <= maxX + PLACEMENT_EPSILON) { consider(SvgPoint(x, y)); x += 2 }; y += 2 } }
    val coarseBest = best ?: return null
    y = max(minY, coarseBest.y - 10)
    while (y <= min(maxY, coarseBest.y + 10)) { var x = max(minX, coarseBest.x - 10); while (x <= min(maxX, coarseBest.x + 10)) { consider(SvgPoint(x, y)); x += 2 }; y += 2 }
    return best
}

fun fieldLabelPlacement(polygon: List<LogicalPoint>, phaseCount: Int): FieldLabelPlacement {
    val svgPolygon = polygon.map(::logicalToSvg)
    val attempts = buildList {
        add("horizontal" to listOf(1.0, .9, .8, .7, .6))
        if (phaseCount > 1) add("vertical" to listOf(1.0, .9, .8, .7, .6))
        add("horizontal" to listOf(.5, .45, .4, .35, .3, .25, .2, .15, .1))
        if (phaseCount > 1) add("vertical" to listOf(.5, .45, .4, .35, .3, .25, .2, .15, .1))
    }
    attempts.forEach { (orientation, scales) ->
        val baseHalfWidth = if (orientation == "horizontal") if (phaseCount <= 1) 22.0 else 43.0 else 22.0
        val baseHalfHeight = if (orientation == "horizontal") 22.0 else 37.0
        scales.forEach { scale ->
            bestCandidate(svgPolygon, baseHalfWidth * scale + max(1.0, 4 * scale), baseHalfHeight * scale + max(1.0, 3 * scale))?.let {
                return FieldLabelPlacement(it.x, it.y, scale, true, orientation)
            }
        }
    }
    val minX = svgPolygon.minOf { it.x }; val maxX = svgPolygon.maxOf { it.x }
    val minY = svgPolygon.minOf { it.y }; val maxY = svgPolygon.maxOf { it.y }
    var safest = svgPolygon.first(); var clearance = -1.0; var y = minY
    while (y <= maxY) { var x = minX; while (x <= maxX) { val point = SvgPoint(x, y); if (svgPointInPolygon(point, svgPolygon)) { val next = boundaryClearance(point, svgPolygon); if (next > clearance) { safest = point; clearance = next } }; x += 6 }; y += 6 }
    return FieldLabelPlacement(safest.x, safest.y, .1, false, "horizontal")
}

