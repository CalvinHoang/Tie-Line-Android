package com.calvinhoang.tieline.core

import java.util.Locale
import kotlin.math.abs
import kotlin.math.atan2

private data class Vertex(val id: String, val point: LogicalPoint)
private data class Edge(val id: String, val sourceId: String, val a: String, val b: String)
private data class PlanarGraph(val vertices: Map<String, Vertex>, val edges: List<Edge>)
private data class Cycle(val polygon: List<LogicalPoint>, val boundary: List<OrientedBoundaryRef>, val sourceKey: String)

private const val DOMAIN_AREA = 100.0 * 1100.0
private fun keyForPoint(point: LogicalPoint) = String.format(Locale.US, "%.5f:%.5f", point.compositionBPercent, point.temperatureCelsius)

private fun buildPlanarGraph(points: List<PlayerPoint>, geometry: List<PlayerGeometry>): PlanarGraph {
    val vertices = linkedMapOf<String, Vertex>()
    val coordinateToId = mutableMapOf<String, String>()
    val edges = mutableListOf<Edge>()
    fun addVertex(id: String, point: LogicalPoint): String {
        coordinateToId[keyForPoint(point)]?.let { return it }
        vertices[id] = Vertex(id, point)
        coordinateToId[keyForPoint(point)] = id
        return id
    }
    fun addEdge(id: String, sourceId: String, a: String, b: String) { if (a != b) edges += Edge(id, sourceId, a, b) }

    points.forEach { addVertex(it.id, it.point) }
    addVertex("corner-bl", LogicalPoint(0.0, 0.0))
    addVertex("corner-br", LogicalPoint(100.0, 0.0))
    addVertex("corner-tr", LogicalPoint(100.0, 1100.0))
    addVertex("corner-tl", LogicalPoint(0.0, 1100.0))

    geometry.forEach { item ->
        when (item) {
            is QuadraticCurveGeometry -> {
                val start = points.find { it.id == item.startPointId }?.point ?: return@forEach
                val end = points.find { it.id == item.endPointId }?.point ?: return@forEach
                val samples = sampleQuadratic(start, item.control, end, 20)
                val ids = samples.mapIndexed { index, point ->
                    addVertex(when (index) { 0 -> item.startPointId; samples.lastIndex -> item.endPointId; else -> "${item.id}:sample:$index" }, point)
                }
                ids.dropLast(1).forEachIndexed { index, id -> addEdge("${item.id}:$index", item.id, id, ids[index + 1]) }
            }
            is InvariantHorizontalGeometry -> {
                val ids = (listOf(item.startPointId) + item.interiorPointIds + item.endPointId)
                    .filter { vertices.containsKey(it) }.sortedBy { vertices.getValue(it).point.compositionBPercent }
                ids.dropLast(1).forEachIndexed { index, id -> addEdge("${item.id}:$index", item.id, id, ids[index + 1]) }
            }
        }
    }

    data class FrameDefinition(val sourceId: String, val filter: (LogicalPoint) -> Boolean, val selector: (Vertex) -> Double)
    val frames = listOf(
        FrameDefinition("frame-left", { it.compositionBPercent == 0.0 }, { it.point.temperatureCelsius }),
        FrameDefinition("frame-right", { it.compositionBPercent == 100.0 }, { it.point.temperatureCelsius }),
        FrameDefinition("frame-bottom", { it.temperatureCelsius == 0.0 }, { it.point.compositionBPercent }),
        FrameDefinition("frame-top", { it.temperatureCelsius == 1100.0 }, { it.point.compositionBPercent }),
    )
    frames.forEach { frame ->
        val ids = vertices.values.filter { frame.filter(it.point) }.sortedBy(frame.selector).map { it.id }
        ids.dropLast(1).forEachIndexed { index, id -> addEdge("${frame.sourceId}:$index", frame.sourceId, id, ids[index + 1]) }
    }
    return PlanarGraph(vertices, edges)
}

private fun directedKey(edgeId: String, from: String, to: String) = "$edgeId:$from>$to"

fun extractFaces(
    points: List<PlayerPoint>,
    geometry: List<PlayerGeometry>,
    previousCells: List<ExtractedCell> = emptyList(),
): List<ExtractedCell> {
    val fieldGeometry = geometry.filter { it !is QuadraticCurveGeometry || it.fieldBoundary != false }
    val (vertices, edges) = buildPlanarGraph(points, fieldGeometry)
    val incident = mutableMapOf<String, MutableList<Edge>>()
    edges.forEach { edge ->
        incident.getOrPut(edge.a) { mutableListOf() } += edge
        incident.getOrPut(edge.b) { mutableListOf() } += edge
    }
    val visited = mutableSetOf<String>()
    val cycles = mutableListOf<Cycle>()

    edges.forEach { initialEdge ->
        listOf(initialEdge.a to initialEdge.b, initialEdge.b to initialEdge.a).forEach direction@{ (initialFrom, initialTo) ->
            val startKey = directedKey(initialEdge.id, initialFrom, initialTo)
            if (startKey in visited) return@direction
            val polygon = mutableListOf<LogicalPoint>()
            val boundary = mutableListOf<OrientedBoundaryRef>()
            val sourceIds = mutableListOf<String>()
            var edge = initialEdge
            var from = initialFrom
            var to = initialTo
            var closed = false
            for (guard in 0 until edges.size * 2 + 8) {
                val key = directedKey(edge.id, from, to)
                if (key in visited && key != startKey) break
                visited += key
                polygon += vertices.getValue(from).point
                boundary += OrientedBoundaryRef(edge.sourceId, edge.id, if (edge.a == from) "forward" else "reverse")
                sourceIds += edge.sourceId
                val options = incident[to].orEmpty().sortedWith { left, right ->
                    val origin = vertices.getValue(to).point
                    fun angle(candidate: Edge): Double {
                        val other = if (candidate.a == to) candidate.b else candidate.a
                        val point = vertices.getValue(other).point
                        return atan2((point.temperatureCelsius - origin.temperatureCelsius) / 11.0, point.compositionBPercent - origin.compositionBPercent)
                    }
                    angle(left).compareTo(angle(right))
                }
                val reverseIndex = options.indexOfFirst { it.id == edge.id }
                if (reverseIndex < 0 || options.size < 2) break
                val next = options[(reverseIndex - 1 + options.size) % options.size]
                val nextTo = if (next.a == to) next.b else next.a
                from = to
                to = nextTo
                edge = next
                if (directedKey(edge.id, from, to) == startKey) { closed = true; break }
            }
            val area = abs(polygonArea(polygon))
            if (closed && polygon.size >= 3 && area > 1 && area < DOMAIN_AREA - 1) {
                cycles += Cycle(polygon, boundary, sourceIds.distinct().sorted().joinToString("|"))
            }
        }
    }

    val unique = cycles.filterIndexed { index, cycle ->
        val label = polygonLabelPoint(cycle.polygon)
        cycles.indexOfFirst { candidate ->
            candidate.sourceKey == cycle.sourceKey &&
                abs(polygonLabelPoint(candidate.polygon).compositionBPercent - label.compositionBPercent) < 0.01 &&
                abs(polygonLabelPoint(candidate.polygon).temperatureCelsius - label.temperatureCelsius) < 0.1
        } == index
    }
    val nextCells = unique.mapIndexed { index, cycle ->
        ExtractedCell("cell:$index:${cycle.sourceKey}", boundary = cycle.boundary, polygon = cycle.polygon, labelPoint = polygonLabelPoint(cycle.polygon), phaseOrder = emptyList())
    }
    if (previousCells.size != nextCells.size) return nextCells
    return nextCells.map { cell ->
        previousCells.find { pointInPolygon(it.labelPoint, cell.polygon) }?.let { previous ->
            cell.copy(id = previous.id, phaseOrder = previous.phaseOrder)
        } ?: cell
    }
}

