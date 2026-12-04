package com.calvinhoang.tieline.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.calvinhoang.tieline.core.ConstructionState
import com.calvinhoang.tieline.core.FRAME
import com.calvinhoang.tieline.core.FieldLabelPlacement
import com.calvinhoang.tieline.core.InvariantHorizontalGeometry
import com.calvinhoang.tieline.core.LogicalPoint
import com.calvinhoang.tieline.core.PointerPosition
import com.calvinhoang.tieline.core.PuzzleDefinition
import com.calvinhoang.tieline.core.QuadraticCurveGeometry
import com.calvinhoang.tieline.core.SvgPoint
import com.calvinhoang.tieline.core.VIEWBOX
import com.calvinhoang.tieline.core.ViewportState
import com.calvinhoang.tieline.core.fieldLabelPlacement
import com.calvinhoang.tieline.core.logicalToSvg
import com.calvinhoang.tieline.core.maximumViewportScale
import com.calvinhoang.tieline.core.panViewport
import com.calvinhoang.tieline.core.pointInPolygon
import com.calvinhoang.tieline.core.sameLogicalPoint
import com.calvinhoang.tieline.core.svgToLogical
import com.calvinhoang.tieline.core.zoomViewportAt
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

// Phase family colors from src/app/styles.css (.phase-* rules). The light theme
// overrides only the four var()-backed families; the literal hex families are shared.
private val DarkPhasePalette = mapOf(
    "L" to Color(0xFF62D8D6), "L1" to Color(0xFF62D8D6), "L2" to Color(0xFF83BFF0),
    "alpha" to Color(0xFFEFD47D), "alpha1" to Color(0xFFEFD47D), "alpha2" to Color(0xFFF0A56E),
    "beta" to Color(0xFFD6A0E5), "gamma" to Color(0xFFFF9F73), "delta" to Color(0xFF9BCF82),
    "epsilon" to Color(0xFF75B8F0), "zeta" to Color(0xFFEE8DAC), "eta" to Color(0xFFD0A6FF),
    "theta" to Color(0xFFF2C66D), "kappa" to Color(0xFF66D1B8), "lambda" to Color(0xFFD98F6F),
    "betaPrime" to Color(0xFFB9A6F3),
)
private val LightPhasePalette = DarkPhasePalette + mapOf(
    "L" to Color(0xFF1E5B66), "L1" to Color(0xFF1E5B66),
    "alpha" to Color(0xFF7E5C10), "alpha1" to Color(0xFF7E5C10),
    "beta" to Color(0xFF66406E), "gamma" to Color(0xFF96421A),
    "L2" to Color(0xFF2F4F7C), "alpha2" to Color(0xFF8A4D17),
    "delta" to Color(0xFF4F6B2A), "betaPrime" to Color(0xFF5F4B8A),
)

// Board stroke tokens from src/app/styles.css (.board-frame, .geometry-line,
// .invariant-line) including the :root[data-theme="light"] overrides. Widths are
// dp because the source declares them in CSS pixels with non-scaling-stroke.
private val DarkFrameColor = Color(0xFF596068)
private val LightFrameColor = Color(0xFF5B4F3B)
private val DarkCurveColor = Color(0xFFDCE1E4)
private val LightCurveColor = Color(0xFF2B2318)
private val DarkAxisColor = Color(0xFFAEB5BB)
private val LightAxisColor = Color(0xFF4C4131)
private val StabilityGuideColor = Color(0xFF929AA0)

// The web plate is normally viewed much wider than a phone. Preserve its
// proportional sizing where it remains legible, but do not let responsive
// fitting turn essential board text into sub-pixel decoration.
private const val MinimumFieldLabelSp = 8f
private const val MinimumAxisFurnitureSp = 11f

/**
 * `.field-target` fills. The source resolves these through the CSS cascade: the
 * two-class pair rules outrank any single-phase rule, and among single-phase
 * rules the last declaration wins, so they are tested in reverse source order.
 */
private fun fieldTint(colorIds: List<String>, darkTheme: Boolean): Color? {
    if (colorIds.isEmpty()) return null
    val liquid = colorIds.contains("L") || colorIds.contains("L1")
    val alpha = colorIds.contains("alpha") || colorIds.contains("alpha1")
    val beta = colorIds.contains("beta")
    return when {
        liquid && alpha -> Color(0x1456D4D2)
        liquid && beta -> Color(0x12B0AEE0)
        alpha && beta -> Color(0x0FE0B9A4)
        beta -> Color(0x0DD6A0E5)
        colorIds.contains("alpha2") -> Color(0x0DF0A56E)
        alpha -> Color(0x0DEFD47D)
        colorIds.contains("L2") -> Color(0x0F83BFF0)
        liquid -> Color(0x0F62D8D6)
        // .is-labelled, for families with no tint rule of their own.
        darkTheme -> Color(0x06FFFFFF)
        else -> Color(0x082B2318)
    }
}

private data class Hatch(
    val angleDegrees: Float,
    val spacing: Float,
    val color: Color,
    val width: Float,
    val dash: FloatArray? = null,
)

// Pattern definitions from the source <defs>: tile geometry becomes an angle and a
// perpendicular spacing in SVG units, and the pattern-line opacity is folded into
// the layer opacity the .field-texture / .stability-overlay rules apply.
private val TextureHatches = mapOf(
    "partial-solubility" to Hatch(125f, 9f, Color(0xFF7D858B).copy(alpha = .221f), 1.1f),
    "complete-solid-solution" to Hatch(0f, 10f, Color(0xFF8D9499).copy(alpha = .211f), 1f, floatArrayOf(5f, 4f)),
    "ordered-solid-solution" to Hatch(125f, 6f, Color(0xFF8D9499).copy(alpha = .186f), .9f),
)
private val SpinodalHatch = Hatch(55f, 8f, Color(0xFF929AA0).copy(alpha = .336f), 1.2f)

private data class LabelDraw(val fill: TextLayoutResult, val halo: TextLayoutResult?, val anchor: SvgPoint)

internal data class BoardCompositionSite(
    val compositionBPercent: Double,
    val phaseIds: List<String>,
    val label: String?,
)

/**
 * Builds the axis sites the board can actually render. Composed rounds can
 * retain a fixed composition on an intermediate solid solution after the
 * source generator has omitted its [IntermediateCompositionDefinition].
 * Recover that display-only site without mutating the puzzle or its solution.
 */
internal fun boardCompositionSites(puzzle: PuzzleDefinition): List<BoardCompositionSite> {
    val sites = puzzle.intermediateCompositions.mapTo(mutableListOf()) { site ->
        BoardCompositionSite(site.compositionBPercent, site.phaseIds, site.label)
    }
    val representedPhases = sites.flatMapTo(mutableSetOf()) { it.phaseIds }
    puzzle.phases.forEach { phase ->
        val composition = phase.fixedCompositionBPercent ?: return@forEach
        if (!representedPhases.add(phase.id)) return@forEach
        val matchingIndex = sites.indexOfFirst { abs(it.compositionBPercent - composition) < 1e-6 }
        if (matchingIndex >= 0) {
            val matching = sites[matchingIndex]
            sites[matchingIndex] = matching.copy(phaseIds = matching.phaseIds + phase.id)
        } else {
            sites += BoardCompositionSite(composition, listOf(phase.id), null)
        }
    }
    return sites.sortedWith(compareBy<BoardCompositionSite> { it.compositionBPercent }.thenBy { it.phaseIds.firstOrNull() })
}

private data class BoardTransform(
    val size: Size,
    val viewport: ViewportState,
) {
    private val translation = Offset(
        (viewport.translateX / VIEWBOX.width * size.width).toFloat(),
        (viewport.translateY / VIEWBOX.height * size.height).toFloat(),
    )

    fun base(point: SvgPoint): Offset = Offset(
        (point.x / VIEWBOX.width * size.width).toFloat(),
        (point.y / VIEWBOX.height * size.height).toFloat(),
    )

    fun screen(point: SvgPoint): Offset = base(point) * viewport.scale.toFloat() + translation

    fun screen(point: LogicalPoint): Offset = screen(logicalToSvg(point))

    fun polygon(points: List<LogicalPoint>): Path = Path().apply {
        points.forEachIndexed { index, point ->
            val offset = screen(point)
            if (index == 0) moveTo(offset.x, offset.y) else lineTo(offset.x, offset.y)
        }
        close()
    }

    fun logical(screen: Offset): LogicalPoint {
        val content = (screen - translation) / viewport.scale.toFloat()
        return svgToLogical(
            content.x / size.width * VIEWBOX.width,
            content.y / size.height * VIEWBOX.height,
        )
    }
}

/** Fills [clip] with parallel rules, the native equivalent of an SVG hatch pattern. */
private fun DrawScope.drawHatch(clip: Path, hatch: Hatch, svgToPx: Float) {
    val spacing = hatch.spacing * svgToPx
    if (spacing < 0.5f) return
    val bounds = clip.getBounds()
    if (bounds.width <= 0f || bounds.height <= 0f) return
    clipPath(clip) {
        val reach = hypot(bounds.width, bounds.height)
        val radians = Math.toRadians(hatch.angleDegrees.toDouble())
        val dx = cos(radians).toFloat()
        val dy = sin(radians).toFloat()
        val effect = hatch.dash?.let { PathEffect.dashPathEffect(it.map { value -> value * svgToPx }.toFloatArray()) }
        val center = bounds.center
        var offset = -reach
        while (offset <= reach) {
            val x = center.x - dy * offset
            val y = center.y + dx * offset
            drawLine(
                hatch.color,
                Offset(x - dx * reach, y - dy * reach),
                Offset(x + dx * reach, y + dy * reach),
                hatch.width * svgToPx,
                pathEffect = effect,
            )
            offset += spacing
        }
    }
}

@Composable
fun PhaseDiagram(
    puzzle: PuzzleDefinition,
    state: ConstructionState,
    onFieldTap: (String) -> Unit,
    onViewportChange: (ViewportState) -> Unit,
    modifier: Modifier = Modifier,
    onSelectPhase: (String) -> Unit = {},
    interactionDisabled: Boolean = false,
) {
    val text = rememberTextMeasurer(cacheSize = 64)
    val pointById = remember(state.points) { state.points.associateBy { it.id } }
    val labels = remember(puzzle.diagramLabels) { puzzle.diagramLabels.associateBy { it.id } }
    val phaseById = remember(puzzle.phases) { puzzle.phases.associateBy { it.id } }
    val currentState by rememberUpdatedState(state)
    val currentViewportHandler by rememberUpdatedState(onViewportChange)
    val currentTapHandler by rememberUpdatedState(onFieldTap)
    val currentPhaseHandler by rememberUpdatedState(onSelectPhase)
    val maximumScale = maximumViewportScale(puzzle.expectedFieldCount)
    val ink = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val accent = MaterialTheme.colorScheme.primary
    val paper = MaterialTheme.colorScheme.surface
    val darkTheme = paper.luminance() < 0.5f
    val boardSurface = MaterialTheme.colorScheme.surfaceVariant
    val hairline = MaterialTheme.colorScheme.outline
    val frameColor = if (darkTheme) DarkFrameColor else LightFrameColor
    val curveColor = if (darkTheme) DarkCurveColor else LightCurveColor
    val axisColor = if (darkTheme) DarkAxisColor else LightAxisColor
    val curveWidth = if (darkTheme) 2.25.dp else 2.dp
    val invariantWidth = if (darkTheme) 2.8.dp else 2.4.dp
    val phasePalette = if (darkTheme) DarkPhasePalette else LightPhasePalette
    val plusColor = if (darkTheme) Color(0xFFAAB2B8) else muted
    val bodyFont = MaterialTheme.typography.bodyLarge.fontFamily

    BoxWithConstraints(modifier) {
        // The source sizes board text in SVG units inside the scaled plate, so a
        // glyph keeps its proportion to the diagram rather than to the screen.
        val svgToPx = with(LocalDensity.current) { maxWidth.toPx() } / VIEWBOX.width.toFloat()
        val density = LocalDensity.current

        // Label placement runs a polygon-fitting grid search per field. Keyed like the
        // source's cache — field plus phase count, validated on polygon identity — so a
        // pan or pinch reuses the result instead of re-solving every frame.
        val placementCache = remember(puzzle.id) { mutableMapOf<String, Pair<List<LogicalPoint>, FieldLabelPlacement>>() }

        // Text measurement is hoisted out of the draw scope: layouts depend on the
        // labels, the theme and the board size, never on the viewport, so they survive
        // every gesture frame and are rebuilt only when a field's labels change.
        val labelDraws = remember(
            state.cells,
            labels,
            phasePalette,
            plusColor,
            ink,
            boardSurface,
            svgToPx,
            density.density,
            density.fontScale,
            text,
        ) {
            state.cells.filter { it.phaseOrder.isNotEmpty() }.map { cell ->
                val key = "${cell.id}:${cell.phaseOrder.size}"
                val cached = placementCache[key]
                val placement = if (cached != null && cached.first === cell.polygon) {
                    cached.second
                } else {
                    fieldLabelPlacement(cell.polygon, cell.phaseOrder.size).also { placementCache[key] = cell.polygon to it }
                }
                val entries = cell.phaseOrder.mapNotNull { id -> labels[id]?.let { label -> label.symbol to label.colorPhaseId } }
                val separator = if (placement.orientation == "vertical") "\n+\n" else " + "
                val minimumScale = with(density) { MinimumFieldLabelSp.sp.toPx() } / (28f * svgToPx)
                val effectiveScale = maxOf(placement.scale.toFloat(), minimumScale)
                val fontSize = with(density) { (28f * effectiveScale * svgToPx).toSp() }
                val value = buildAnnotatedString {
                    entries.forEachIndexed { index, (symbol, colorPhaseId) ->
                        if (index > 0) withStyle(SpanStyle(color = plusColor)) { append(separator) }
                        withStyle(SpanStyle(color = phasePalette[colorPhaseId] ?: ink)) { append(symbol) }
                    }
                }
                // paint-order: stroke — the same glyphs are stroked in the plate colour
                // first so a label stays readable where curves run under it.
                val plain = entries.joinToString(separator) { it.first }
                val haloWidth = 8f * effectiveScale * svgToPx
                LabelDraw(
                    text.measure(value, TextStyle(accent, fontSize, fontFamily = TieLineSerif)),
                    if (haloWidth < 0.5f) null else text.measure(
                        buildAnnotatedString { append(plain) },
                        TextStyle(
                            boardSurface,
                            fontSize,
                            fontFamily = TieLineSerif,
                            drawStyle = Stroke(haloWidth, join = StrokeJoin.Round),
                        ),
                    ),
                    SvgPoint(placement.x, placement.y),
                )
            }
        }

        // The source occasionally leaves a fixed-composition phase dangling
        // without an intermediate-composition entry. Keep this recovery local
        // to the board so generation fingerprints and validation stay intact.
        val compositionSites = remember(puzzle) { boardCompositionSites(puzzle) }

        val axisDraws = remember(
            puzzle,
            compositionSites,
            axisColor,
            phasePalette,
            bodyFont,
            svgToPx,
            density.density,
            density.fontScale,
            text,
        ) {
            // .axis-label inherits the root face; the composition glyphs are STIX in
            // both themes, like the field labels.
            fun legibleAxisSize(svgUnits: Float) = with(density) {
                maxOf(svgUnits * svgToPx, MinimumAxisFurnitureSp.sp.toPx()).toSp()
            }
            val axisStyle = TextStyle(
                axisColor,
                legibleAxisSize(26f),
                fontWeight = if (darkTheme) FontWeight.SemiBold else FontWeight.Medium,
                fontFamily = bodyFont,
            )
            val compositionStyle = TextStyle(axisColor, legibleAxisSize(17f), fontFamily = TieLineSerif)
            val symbolStyle = { color: Color -> TextStyle(color, legibleAxisSize(19f), fontFamily = TieLineSerif) }
            buildList {
                add(LabelDraw(text.measure(puzzle.endMemberLabels.left, axisStyle), null, SvgPoint(FRAME.left, FRAME.bottom + 26)))
                add(LabelDraw(text.measure(puzzle.endMemberLabels.right, axisStyle), null, SvgPoint(FRAME.right, FRAME.bottom + 26)))
                // Real systems carry a temperature scale in °C and a composition unit.
                puzzle.temperatureAxis?.let { axis ->
                    val tickStyle = TextStyle(axisColor, legibleAxisSize(16f), fontFamily = bodyFont)
                    axis.ticksCelsius.forEach { celsius ->
                        val measured = text.measure(celsius.roundToInt().toString(), tickStyle)
                        val y = logicalToSvg(LogicalPoint(0.0, axis.logical(celsius))).y
                        val halfWidth = measured.size.width / svgToPx / 2.0
                        val halfHeight = measured.size.height / svgToPx / 2.0
                        add(LabelDraw(measured, null, SvgPoint(FRAME.left - 13 - halfWidth, y - halfHeight)))
                    }
                    add(LabelDraw(text.measure("°C", tickStyle), null, SvgPoint(FRAME.left - 30, FRAME.top - 40)))
                    add(LabelDraw(text.measure(axis.compositionLabel, tickStyle), null, SvgPoint((FRAME.left + FRAME.right) / 2, FRAME.bottom + 28)))
                }
                compositionSites.forEach { site ->
                    val x = logicalToSvg(LogicalPoint(site.compositionBPercent, 0.0)).x
                    site.label?.let { label ->
                        add(LabelDraw(text.measure(label, compositionStyle), null, SvgPoint(x, FRAME.bottom + 26)))
                    }
                    site.phaseIds.forEachIndexed { index, phaseId ->
                        val phase = phaseById[phaseId] ?: return@forEachIndexed
                        add(
                            LabelDraw(
                                text.measure(phase.symbol, symbolStyle(phasePalette[phaseId] ?: ink)),
                                null,
                                SvgPoint(x, FRAME.bottom + 62 + index * 24),
                            ),
                        )
                    }
                }
            }
        }

        // .composition-phase-link ticks, and the tap targets for the phase symbols
        // hanging beneath them.
        val interactiveCompositionSites = remember(compositionSites, phaseById) {
            compositionSites.map { site ->
                val x = logicalToSvg(LogicalPoint(site.compositionBPercent, 0.0)).x
                val phaseIds = site.phaseIds.filter { phaseById.containsKey(it) }
                val accessibilityLabel = site.label
                    ?: phaseIds.firstNotNullOfOrNull { phaseById[it]?.name }
                    ?: "${site.compositionBPercent.roundToInt()}% B"
                Triple(x, phaseIds, accessibilityLabel)
            }
        }

        val textures = remember(state.cells, puzzle.expectedFields) {
            state.cells.mapNotNull { cell ->
                val expected = puzzle.expectedFields.firstOrNull { sameLogicalPoint(it.witnessPoint, cell.labelPoint) }
                expected?.texture?.let { cell to it }
            }
        }

        val spinodalDome = remember(state.geometry, state.points) {
            val left = state.geometry.filterIsInstance<QuadraticCurveGeometry>().firstOrNull { it.semanticRole == "spinodal-left" }
            val right = state.geometry.filterIsInstance<QuadraticCurveGeometry>().firstOrNull { it.semanticRole == "spinodal-right" }
            if (left == null || right == null) return@remember null
            val byId = state.points.associateBy { it.id }
            val start = byId[left.startPointId]?.point
            val peak = byId[left.endPointId]?.point
            val end = byId[right.endPointId]?.point
            if (start == null || peak == null || end == null) null
            else listOf(start, left.control, peak, right.control, end)
        }

        val accessibilitySummary = buildString {
            append("Phase diagram board. Zoom ")
            append((state.viewport.scale * 100).roundToInt())
            append(" percent. ")
            val labelled = state.cells.count { it.phaseOrder.isNotEmpty() }
            append("$labelled of ${state.cells.size} fields labelled.")
        }
        val selectedLabel = labels[state.activePhaseId]?.name ?: "selected phase"
        val fieldActions = if (interactionDisabled) emptyList() else state.cells.mapIndexed { index, cell ->
            CustomAccessibilityAction("Toggle $selectedLabel in field ${index + 1}") {
                currentTapHandler(cell.id)
                true
            }
        } + interactiveCompositionSites.flatMap { (_, phaseIds, label) ->
            phaseIds.map { phaseId ->
                CustomAccessibilityAction("Select ${phaseById[phaseId]?.name ?: phaseId} phase for $label") {
                    currentPhaseHandler(phaseId)
                    true
                }
            }
        }

        val gestureModifier = if (interactionDisabled) Modifier else Modifier
            .pointerInput(puzzle.id) {
                detectTransformGestures { centroid, pan, zoom, _ ->
                    val viewport = currentState.viewport
                    val anchor = PointerPosition(
                        centroid.x / size.width.coerceAtLeast(1) * VIEWBOX.width,
                        centroid.y / size.height.coerceAtLeast(1) * VIEWBOX.height,
                    )
                    val zoomed = zoomViewportAt(viewport, viewport.scale * zoom, anchor, maximumScale)
                    currentViewportHandler(
                        panViewport(
                            zoomed,
                            pan.x / size.width.coerceAtLeast(1) * VIEWBOX.width,
                            pan.y / size.height.coerceAtLeast(1) * VIEWBOX.height,
                            maximumScale,
                        ),
                    )
                }
            }
            .pointerInput(puzzle.id, interactiveCompositionSites) {
                detectTapGestures { tap ->
                    val current = currentState
                    val board = BoardTransform(Size(size.width.toFloat(), size.height.toFloat()), current.viewport)
                    val touchSlop = 20f * svgToPx * current.viewport.scale.toFloat()
                    val symbol = interactiveCompositionSites.firstNotNullOfOrNull { (x, phaseIds, _) ->
                        phaseIds.withIndex().firstOrNull { (index, _) ->
                            (board.screen(SvgPoint(x, FRAME.bottom + 62 + index * 24)) - tap).getDistance() <= touchSlop
                        }?.value
                    }
                    if (symbol != null) {
                        currentPhaseHandler(symbol)
                        return@detectTapGestures
                    }
                    val logical = board.logical(tap)
                    current.cells.firstOrNull { pointInPolygon(logical, it.polygon) }?.let { currentTapHandler(it.id) }
                }
            }

        Canvas(
            Modifier
                .fillMaxSize()
                .semantics(mergeDescendants = true) {
                    role = Role.Image
                    contentDescription = "Interactive phase diagram"
                    stateDescription = accessibilitySummary
                    customActions = fieldActions
                }
                .then(gestureModifier),
        ) {
            val board = BoardTransform(size, state.viewport)
            val plateScale = svgToPx * state.viewport.scale.toFloat()

            // .board-surface: the plot sits on its own plate, a step apart from the
            // sheet the shell paints.
            val plateTopLeft = board.screen(SvgPoint(FRAME.left, FRAME.top))
            val plateBottomRight = board.screen(SvgPoint(FRAME.right, FRAME.bottom))
            drawRect(
                boardSurface,
                topLeft = plateTopLeft,
                size = Size(plateBottomRight.x - plateTopLeft.x, plateBottomRight.y - plateTopLeft.y),
            )

            state.cells.forEach { cell ->
                val colorIds = cell.phaseOrder.mapNotNull { labels[it]?.colorPhaseId }
                fieldTint(colorIds, darkTheme)?.let { drawPath(board.polygon(cell.polygon), it) }
            }

            textures.forEach { (cell, texture) ->
                TextureHatches[texture]?.let { drawHatch(board.polygon(cell.polygon), it, plateScale) }
            }

            spinodalDome?.let { dome ->
                val path = Path().apply {
                    val a = board.screen(dome[0])
                    val lc = board.screen(dome[1])
                    val p = board.screen(dome[2])
                    val rc = board.screen(dome[3])
                    val b = board.screen(dome[4])
                    moveTo(a.x, a.y)
                    quadraticBezierTo(lc.x, lc.y, p.x, p.y)
                    quadraticBezierTo(rc.x, rc.y, b.x, b.y)
                    close()
                }
                drawHatch(path, SpinodalHatch, plateScale)
            }

            val frameBottomLeft = board.screen(SvgPoint(FRAME.left, FRAME.bottom))
            val frameTopRight = board.screen(SvgPoint(FRAME.right, FRAME.top))
            val frameWidth = 1.6.dp.toPx()
            drawLine(frameColor, plateTopLeft, frameBottomLeft, frameWidth)
            drawLine(frameColor, frameTopRight, plateBottomRight, frameWidth)
            drawLine(frameColor, frameBottomLeft, plateBottomRight, frameWidth)

            state.geometry.forEach { geometry ->
                val start = pointById[geometry.startPointId]?.point ?: return@forEach
                val end = pointById[geometry.endPointId]?.point ?: return@forEach
                when (geometry) {
                    // .geometry-line.is-stability-guide: a curve that bounds no field
                    // is a dashed grey guide, not a solid boundary.
                    is QuadraticCurveGeometry -> {
                        val guide = geometry.fieldBoundary == false
                        drawPath(
                            Path().apply {
                                val a = board.screen(start)
                                val c = board.screen(geometry.control)
                                val b = board.screen(end)
                                moveTo(a.x, a.y)
                                quadraticBezierTo(c.x, c.y, b.x, b.y)
                            },
                            if (guide) StabilityGuideColor else curveColor,
                            alpha = if (guide) .9f else 1f,
                            style = Stroke(
                                if (guide) 2.dp.toPx() else curveWidth.toPx(),
                                cap = StrokeCap.Round,
                                pathEffect = if (guide) {
                                    PathEffect.dashPathEffect(floatArrayOf(7f * plateScale, 6f * plateScale))
                                } else {
                                    null
                                },
                            ),
                        )
                    }
                    is InvariantHorizontalGeometry -> drawLine(accent, board.screen(start), board.screen(end), invariantWidth.toPx())
                }
            }

            // Real boards join quadratic pieces at "knot" points; they are not features to mark.
            state.points.forEach {
                if (it.roleId.startsWith("knot-")) return@forEach
                drawCircle(paper, 4.2f, board.screen(it.point)); drawCircle(ink, 3.0f, board.screen(it.point), style = Stroke(1.5f))
            }

            puzzle.temperatureAxis?.let { axis ->
                axis.ticksCelsius.forEach { celsius ->
                    val y = logicalToSvg(LogicalPoint(0.0, axis.logical(celsius))).y
                    drawLine(hairline, board.screen(SvgPoint(FRAME.left - 9, y)), board.screen(SvgPoint(FRAME.left, y)), 1.5f * plateScale)
                }
            }

            interactiveCompositionSites.forEach { (x, _, _) ->
                drawLine(
                    hairline,
                    board.screen(SvgPoint(x, FRAME.bottom + 32)),
                    board.screen(SvgPoint(x, FRAME.bottom + 43)),
                    1.5f * plateScale,
                )
            }

            labelDraws.forEach { draw ->
                val anchor = board.screen(draw.anchor)
                draw.halo?.let { drawText(it, topLeft = anchor - Offset(it.size.width / 2f, it.size.height / 2f)) }
                drawText(draw.fill, topLeft = anchor - Offset(draw.fill.size.width / 2f, draw.fill.size.height / 2f))
            }

            axisDraws.forEach { draw ->
                val anchor = board.screen(draw.anchor)
                drawText(draw.fill, topLeft = anchor - Offset(draw.fill.size.width / 2f, 0f))
            }
        }
    }
}
