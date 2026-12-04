package com.calvinhoang.tieline.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.calvinhoang.tieline.core.LogicalPoint
import com.calvinhoang.tieline.core.leadTinRound
import com.calvinhoang.tieline.core.generateSimpleRound
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.platform.LocalConfiguration
import kotlin.math.roundToInt

internal data class PracticeCurve(val a: Offset, val control: Offset, val b: Offset) {
    fun at(t: Float) = a * ((1-t)*(1-t)) + control * (2*t*(1-t)) + b * (t*t)
    fun through(mid: Offset) = copy(control = mid * 2f - (a + b) * .5f)
}

private val curvesSaver = listSaver<List<PracticeCurve>, Float>(
    save = { curves -> curves.flatMap { listOf(it.a.x, it.a.y, it.control.x, it.control.y, it.b.x, it.b.y) } },
    restore = { values -> values.chunked(6).map { PracticeCurve(Offset(it[0], it[1]), Offset(it[2], it[3]), Offset(it[4], it[5])) } },
)

private fun LogicalPoint.unitPoint(top: Double) = Offset((compositionBPercent / 100).toFloat(), (1 - temperatureCelsius / top).toFloat())

// Composition parameterises these single-valued liquidus branches.
// This also handles a stroke drawn from the eutectic toward a pure component.
internal fun fitPracticeStroke(a: Offset, b: Offset, samples: List<Offset>): PracticeCurve {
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

internal fun matchesPracticeCurve(actual: PracticeCurve, target: PracticeCurve, copying: Boolean): Boolean {
    val forward = actual.a == target.a && actual.b == target.b
    if (!forward && !(actual.b == target.a && actual.a == target.b)) return false
    // A simple eutectic branch must progress monotonically between its two anchors.
    if (actual.control.x !in minOf(actual.a.x, actual.b.x)..maxOf(actual.a.x, actual.b.x) ||
        actual.control.y !in minOf(actual.a.y, actual.b.y)..maxOf(actual.a.y, actual.b.y)) return false
    return !copying || (1..9).all {
        val t = it / 10f
        (actual.at(t) - target.at(if (forward) t else 1-t)).getDistance() < .055f
    }
}

@Composable
internal fun DrawingPractice(onExit: () -> Unit) {
    BackHandler(onBack = onExit)
    var copy by rememberSaveable { mutableStateOf(true) }
    var sketch by rememberSaveable { mutableStateOf(true) }
    var round by rememberSaveable { mutableIntStateOf(0) }
    val seed = (if (copy) 7u else 71u) + round.toUInt()
    var leadTin by rememberSaveable { mutableStateOf(false) }
    val solution = remember(seed, leadTin) {
        if (leadTin) leadTinRound(seed).solution else generateSimpleRound(seed).solution
    }
    val top = if (leadTin) 350.0 else 1100.0
    val points = remember(solution) { solution.points.associate { it.roleId to it.point.unitPoint(top) } }
    val allCurves = remember(solution) { solution.curves.map {
        PracticeCurve(points.getValue(it.startRoleId), it.recommendedControl.unitPoint(top), points.getValue(it.endRoleId))
    } }
    val reference = allCurves.take(2)
    val anchors = remember(reference) { reference.flatMap { listOf(it.a, it.b) }.distinct() }
    val eut = points.getValue("eutectic")
    var curves by rememberSaveable(seed, leadTin, stateSaver = curvesSaver) { mutableStateOf(emptyList()) }
    var pending by remember(seed, leadTin, sketch) { mutableStateOf<Offset?>(null) }
    var ink by remember(seed, leadTin, sketch) { mutableStateOf(emptyList<Offset>()) }
    var editing by remember(seed, leadTin, sketch) { mutableIntStateOf(-1) }
    var preview by remember(seed, leadTin, sketch) { mutableStateOf<PracticeCurve?>(null) }
    var message by rememberSaveable(seed, leadTin) { mutableStateOf("") }
    val history = remember(seed, leadTin) { mutableStateListOf<List<PracticeCurve>>() }
    fun commit(next: List<PracticeCurve>) {
        history.add(curves)
        curves = next
        message = ""
    }
    val color = MaterialTheme.colorScheme.onSurface
    val accent = MaterialTheme.colorScheme.primary
    val guide = MaterialTheme.colorScheme.outline
    val compact = LocalConfiguration.current.screenHeightDp < 540
    val page = if (compact) Modifier.verticalScroll(rememberScrollState()) else Modifier
    Column(Modifier.fillMaxSize().systemBarsPadding().then(page).padding(horizontal = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onExit) { Text("Back") }
            Text("Drawing practice", style = MaterialTheme.typography.titleLarge)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(copy, { copy = true }, { Text("Copy reference") })
            FilterChip(!copy, { copy = false }, { Text("Solve from clues") })
        }
        FilterChip(leadTin, { leadTin = !leadTin }, { Text("Lead–tin reference") })
        if (leadTin) Text("Pb–Sn · 182.2 °C · 62.13 wt% Sn. Reconstruct the two liquidus branches on the schematic.")
        else Text("One eutectic at ${solution.invariants.single().temperatureCelsius.toInt()} °C and ${(eut.x*100).roundToInt()}% B. Two liquidus branches connect the melting points to it.")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(sketch, { sketch = true }, { Text("Sketch") })
            FilterChip(!sketch, { sketch = false }, { Text("Place & bend") })
        }
        Text(if (sketch) "Draw between dots. Drag a curve’s centre handle to refine it."
             else if (pending == null) "Tap two dots, then pull the centre handle to bend the line."
             else "Tap the other endpoint.")
        Text("Temperature ↑", style = MaterialTheme.typography.labelSmall)
        val plotHeight = if (compact) Modifier.height(225.dp) else Modifier.weight(1f)
        Canvas(plotHeight.fillMaxWidth().padding(14.dp)
            .semantics { contentDescription = "Eutectic drawing board" }
            .pointerInput(seed, leadTin, sketch) {
                fun pixel(p: Offset) = Offset(p.x * size.width, p.y * size.height)
                fun unit(p: Offset) = Offset((p.x/size.width).coerceIn(0f,1f), (p.y/size.height).coerceIn(0f,1f))
                fun near(p: Offset, v: Offset) = (p-pixel(v)).getDistance() <= 20.dp.toPx()
                fun anchor(p: Offset) = anchors.minByOrNull { (pixel(it)-p).getDistance() }?.takeIf { near(p,it) }
                try {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        val start = anchor(down.position)
                        editing = curves.indices.lastOrNull { near(down.position, curves[it].at(.5f)) } ?: -1
                        val edit = editing
                        val samples = mutableListOf(start ?: unit(down.position))
                        if (edit == -1 && sketch && start != null) ink = samples.toList()
                        down.consume()
                        var last = down.position
                        var moved = false
                        var cancelled = false
                        do {
                            val event = awaitPointerEvent()
                            val finger = event.changes.firstOrNull { it.id == down.id }
                            if (finger == null || finger.isConsumed || event.changes.any { it.id != down.id && it.pressed }) {
                                cancelled = true
                                break
                            }
                            last = finger.position
                            moved = moved || (last-down.position).getDistance() > viewConfiguration.touchSlop
                            val pos = unit(last)
                            if (edit >= 0 && moved) preview = curves[edit].through(pos)
                            else if (sketch && start != null) {
                                samples.add(pos)
                                ink = samples.toList()
                            }
                            finger.consume()
                        } while (finger.pressed)
                        if (!cancelled) {
                            val end = anchor(last)
                            if (edit >= 0) {
                                preview?.let { updated -> commit(curves.toMutableList().apply { set(edit,updated) }) }
                            } else if (sketch && start != null && end != null && start != end) {
                                commit(curves + fitPracticeStroke(start,end,samples))
                            } else if (!sketch && !moved && end != null) {
                                val first = pending
                                if (first == null) pending = end else {
                                    if (first != end) commit(curves + PracticeCurve(first,(first+end)*.5f,end))
                                    pending = null
                                }
                            } else if (sketch) message = "Start and finish on marked dots."
                        }
                        editing = -1
                        preview = null
                        ink = emptyList()
                    }
                } finally { editing = -1; preview = null; ink = emptyList() }
            }) {
            fun px(p: Offset) = Offset(p.x*size.width,p.y*size.height)
            fun path(c: PracticeCurve) = Path().apply {
                val a=px(c.a); val b=px(c.b); val h=px(c.control)
                moveTo(a.x,a.y); quadraticBezierTo(h.x,h.y,b.x,b.y)
            }
            drawRect(guide,style=Stroke(1.dp.toPx()))
            val left = points.getValue(if (leadTin) "alpha-eut" else "left-eut")
            val right = points.getValue(if (leadTin) "beta-eut" else "right-eut")
            drawLine(guide, px(left), px(right), 2.dp.toPx())
            allCurves.drop(2).forEach { drawPath(path(it), guide, style = Stroke(2.dp.toPx())) }
            if (copy) reference.forEach { drawPath(path(it),guide,style=Stroke(2.dp.toPx(),pathEffect=PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(),5.dp.toPx())))) }
            curves.forEachIndexed { i, c ->
                val current = if (i == editing) preview ?: c else c
                val outer = when (eut) { current.a -> current.b; current.b -> current.a; else -> null }
                if (outer != null) {
                    val solidus = if (leadTin) allCurves[if (outer.x == 0f) 2 else 3] else null
                    val corner = px(solidus?.b ?: Offset(outer.x, eut.y))
                    val boundary = if (current.a == outer) current else PracticeCurve(outer, current.control, eut)
                    val region = path(boundary).apply {
                        lineTo(corner.x, corner.y)
                        if (solidus != null) {
                            val control = px(solidus.control)
                            quadraticBezierTo(control.x, control.y, px(outer).x, px(outer).y)
                        }
                        close()
                    }
                    drawPath(region, accent.copy(alpha = .10f))
                }
                drawPath(path(current),accent,style=Stroke(3.dp.toPx()))
                drawCircle(accent,5.dp.toPx(),px(current.at(.5f)))
            }
            ink.zipWithNext { a,b -> drawLine(accent,px(a),px(b),3.dp.toPx()) }
            anchors.forEach { drawCircle(color,5.dp.toPx(),px(it)) }
            pending?.let { drawCircle(accent,9.dp.toPx(),px(it),style=Stroke(2.dp.toPx())) }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(if (leadTin) "Pb" else "Pure A"); Text(if (leadTin) "wt% Sn →" else "Composition →"); Text(if (leadTin) "Sn" else "Pure B")
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(enabled = pending != null || history.isNotEmpty() || curves.isNotEmpty(), onClick = {
                if (pending != null) pending = null
                else curves = if (history.isNotEmpty()) history.removeAt(history.lastIndex) else curves.dropLast(1)
                message = ""
            }) { Text("Undo") }
            Button(onClick = {
                val correct = reference.count { goal -> curves.any { matchesPracticeCurve(it,goal,copy) } }
                message = if (correct == 2 && curves.size == 2) "Both branches reconstructed."
                    else "$correct of 2 branches match. ${if (curves.size > 2) "Undo extra curves." else "Check endpoints and bends."}"
            }) { Text("Check") }
            Text("  ${curves.size} drawn")
            TextButton(onClick = { round++ }) { Text(if (leadTin) "Restart" else "New round") }
        }
        if (message.isNotEmpty()) Text(message)
    }
}
