package com.calvinhoang.tieline.core

data class PointerPosition(val x: Double, val y: Double)

// Upstream 1401298 raised every diagram to 600%; the field-count split is gone.
@Suppress("UNUSED_PARAMETER")
fun maximumViewportScale(expectedFieldCount: Int): Double = 6.0

fun constrainViewport(viewport: ViewportState, maximumScale: Double): ViewportState {
    val scale = viewport.scale.coerceIn(1.0, maximumScale)
    return ViewportState(
        scale,
        viewport.translateX.coerceIn(VIEWBOX.width * (1 - scale), 0.0),
        viewport.translateY.coerceIn(VIEWBOX.height * (1 - scale), 0.0),
    )
}

fun zoomViewportAt(
    viewport: ViewportState,
    scale: Double,
    anchor: PointerPosition = PointerPosition(VIEWBOX.width / 2, VIEWBOX.height / 2),
    maximumScale: Double = 6.0,
): ViewportState {
    val nextScale = scale.coerceIn(1.0, maximumScale)
    val worldX = (anchor.x - viewport.translateX) / viewport.scale
    val worldY = (anchor.y - viewport.translateY) / viewport.scale
    return constrainViewport(
        ViewportState(nextScale, anchor.x - worldX * nextScale, anchor.y - worldY * nextScale),
        maximumScale,
    )
}

fun panViewport(
    viewport: ViewportState,
    deltaX: Double,
    deltaY: Double,
    maximumScale: Double = 6.0,
): ViewportState = constrainViewport(
    viewport.copy(
        translateX = viewport.translateX + deltaX,
        translateY = viewport.translateY + deltaY,
    ),
    maximumScale,
)

