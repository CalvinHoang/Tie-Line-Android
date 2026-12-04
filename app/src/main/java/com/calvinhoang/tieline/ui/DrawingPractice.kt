package com.calvinhoang.tieline.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.calvinhoang.tieline.core.RealSystemCatalogue
import com.calvinhoang.tieline.core.generateSimpleRound

// Each curve is saved as a, control, b, the ink length, then the ink points.
private val curvesSaver = listSaver<List<PracticeCurve>, Float>(
    save = { curves ->
        curves.flatMap { c ->
            listOf(c.a.x, c.a.y, c.control.x, c.control.y, c.b.x, c.b.y, c.trace.size.toFloat()) + c.trace.flatMap { listOf(it.x, it.y) }
        }
    },
    restore = { values ->
        val out = mutableListOf<PracticeCurve>()
        var i = 0
        while (i + 7 <= values.size) {
            val n = values[i + 6].toInt()
            val trace = (0 until n).map { k -> Offset(values[i + 7 + 2 * k], values[i + 8 + 2 * k]) }
            out += PracticeCurve(Offset(values[i], values[i + 1]), Offset(values[i + 2], values[i + 3]), Offset(values[i + 4], values[i + 5]), trace)
            i += 7 + 2 * n
        }
        out
    },
)

@Composable
internal fun DrawingPractice(onExit: () -> Unit) {
    BackHandler(onBack = onExit)
    var copy by rememberSaveable { mutableStateOf(true) }
    var sketch by rememberSaveable { mutableStateOf(true) }
    var round by rememberSaveable { mutableIntStateOf(0) }
    val systems = remember { RealSystemCatalogue.index() }
    var systemId by rememberSaveable { mutableStateOf(systems.firstOrNull { it.id == "pb-sn" }?.id ?: systems.firstOrNull()?.id) }
    val seed = (if (copy) 7u else 71u) + round.toUInt()
    val board = remember(seed, systemId) {
        systemId?.let { id -> runCatching { practiceBoardFor(RealSystemCatalogue.system(id)) }.getOrNull() }
            ?: practiceBoardFor(generateSimpleRound(seed))
    }
    val key = board.id
    val anchors = board.anchors
    var curves by rememberSaveable(key, stateSaver = curvesSaver) { mutableStateOf(emptyList()) }
    var pending by remember(key, sketch) { mutableStateOf<Offset?>(null) }
    var ink by remember(key, sketch) { mutableStateOf(emptyList<Offset>()) }
    var editing by remember(key, sketch) { mutableIntStateOf(-1) }
    var preview by remember(key, sketch) { mutableStateOf<PracticeCurve?>(null) }
    var message by rememberSaveable(key) { mutableStateOf("") }
    val history = remember(key) { mutableStateListOf<List<PracticeCurve>>() }
    fun commit(next: List<PracticeCurve>) {
        history.add(curves)
        curves = next
        message = ""
    }
    val color = MaterialTheme.colorScheme.onSurface
    val accent = MaterialTheme.colorScheme.primary
    val guide = MaterialTheme.colorScheme.outline
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    // The plot sits inside the canvas, so dots on the pure-component edges keep a
    // full touch target and stay clear of the screen edge.
    val insetPx = with(density) { 30.dp.toPx() }
    val touchPx = with(density) { 24.dp.toPx() }
    val compact = LocalConfiguration.current.screenHeightDp < 540
    val page = if (compact) Modifier.verticalScroll(rememberScrollState()) else Modifier
    Column(Modifier.fillMaxSize().systemBarsPadding().then(page).padding(horizontal = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onExit) { Text("Back") }
            Text("Drawing practice", style = MaterialTheme.typography.titleLarge)
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(systemId == null, { systemId = null }, { Text("Generated") })
            systems.forEach { system ->
                FilterChip(systemId == system.id, { systemId = system.id }, { Text(system.components.joinToString("–")) })
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(copy, { copy = true }, { Text("Copy reference") })
            FilterChip(!copy, { copy = false }, { Text("Solve from clues") })
        }
        Text(board.clue, style = MaterialTheme.typography.bodyMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(sketch, { sketch = true }, { Text("Sketch") })
            FilterChip(!sketch, { sketch = false }, { Text("Place & bend") })
        }
        Text(if (sketch) "Draw between dots. Drag a curve’s centre handle to refine it."
             else if (pending == null) "Tap two dots, then pull the centre handle to bend the line."
             else "Tap the other endpoint.")
        Text(if (board.ticks.isEmpty()) "Temperature ↑" else "T (°C) ↑", style = MaterialTheme.typography.labelSmall)
        val plotHeight = if (compact) Modifier.height(240.dp) else Modifier.weight(1f)
        Canvas(plotHeight.fillMaxWidth()
            .semantics { contentDescription = "Liquidus drawing board" }
            // Strokes that start on an edge dot must not be taken as the system back gesture.
            .then(anchors.fold(Modifier as Modifier) { modifier, anchor ->
                modifier.systemGestureExclusion { coordinates ->
                    val w = coordinates.size.width - 2 * insetPx
                    val h = coordinates.size.height - 2 * insetPx
                    val centre = Offset(insetPx + anchor.x * w, insetPx + anchor.y * h)
                    Rect(centre, touchPx * 2)
                }
            })
            .pointerInput(key, sketch) {
                fun plotW() = size.width - 2 * insetPx
                fun plotH() = size.height - 2 * insetPx
                fun pixel(p: Offset) = Offset(insetPx + p.x * plotW(), insetPx + p.y * plotH())
                fun unit(p: Offset) = Offset(((p.x - insetPx) / plotW()).coerceIn(0f, 1f), ((p.y - insetPx) / plotH()).coerceIn(0f, 1f))
                fun near(p: Offset, v: Offset) = (p-pixel(v)).getDistance() <= touchPx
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
                                    if (first != end) commit(curves + PracticeCurve(first, (first+end)*.5f, end))
                                    pending = null
                                }
                            } else if (sketch) message = "Start and finish on marked dots."
                        } else if (sketch && start != null) {
                            message = "Stroke interrupted. Try again from the dot."
                        }
                        editing = -1
                        preview = null
                        ink = emptyList()
                    }
                } finally { editing = -1; preview = null; ink = emptyList() }
            }) {
            val w = size.width - 2 * insetPx
            val h = size.height - 2 * insetPx
            fun px(p: Offset) = Offset(insetPx + p.x * w, insetPx + p.y * h)
            fun path(c: PracticeCurve) = Path().apply {
                val a=px(c.a); val b=px(c.b); val q=px(c.control)
                moveTo(a.x,a.y); quadraticBezierTo(q.x,q.y,b.x,b.y)
            }
            fun polyline(points: List<Offset>) = Path().apply {
                points.forEachIndexed { i, p -> val s = px(p); if (i == 0) moveTo(s.x, s.y) else lineTo(s.x, s.y) }
            }
            drawRect(guide, topLeft = Offset(insetPx, insetPx), size = androidx.compose.ui.geometry.Size(w, h), style = Stroke(1.dp.toPx()))
            board.ticks.forEach { (y, label) ->
                val at = px(Offset(0f, y))
                drawLine(guide, at, at - Offset(6.dp.toPx(), 0f), 1.dp.toPx())
                val text = measurer.measure(label, TextStyle(color = muted, fontSize = 9.sp))
                drawText(text, topLeft = at - Offset(text.size.width + 7.dp.toPx(), text.size.height / 2f))
            }
            board.guides.forEach { drawPath(polyline(it), guide, style = Stroke(2.dp.toPx())) }
            if (copy) board.targets.forEach {
                drawPath(polyline(it.samples), guide, style = Stroke(2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 5.dp.toPx()))))
            }
            curves.forEachIndexed { i, c ->
                val current = if (i == editing) preview ?: c else c
                // Show sketched ink as drawn, so what is graded is what the player sees.
                drawPath(if (current.trace.size >= 2) polyline(current.trace) else path(current),accent,style=Stroke(3.dp.toPx()))
                drawCircle(accent,5.dp.toPx(),px(current.at(.5f)))
            }
            ink.zipWithNext { a,b -> drawLine(accent,px(a),px(b),3.dp.toPx()) }
            anchors.forEach { drawCircle(color,5.dp.toPx(),px(it)) }
            pending?.let { drawCircle(accent,9.dp.toPx(),px(it),style=Stroke(2.dp.toPx())) }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(board.leftLabel); Text(board.compositionLabel); Text(board.rightLabel)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(enabled = pending != null || history.isNotEmpty() || curves.isNotEmpty(), onClick = {
                if (pending != null) pending = null
                else curves = if (history.isNotEmpty()) history.removeAt(history.lastIndex) else curves.dropLast(1)
                message = ""
            }) { Text("Undo") }
            Button(onClick = {
                val total = board.targets.size
                val correct = board.targets.count { goal -> curves.any { matchesPracticeCurve(it, goal, copy) } }
                message = if (correct == total && curves.size == total) {
                    if (total == 1) "Liquidus reconstructed." else "All $total branches reconstructed."
                } else {
                    "$correct of $total match. ${if (curves.size > total) "Undo extra curves." else if (copy) "Follow the dashed curve more closely." else "Check endpoints and bends."}"
                }
            }) { Text("Check") }
            Text("  ${curves.size} drawn")
            TextButton(onClick = { round++; curves = emptyList(); history.clear() }) { Text(if (systemId != null) "Restart" else "New round") }
        }
        if (message.isNotEmpty()) Text(message)
    }
}
