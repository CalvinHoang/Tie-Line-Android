package com.calvinhoang.tieline.core

import org.junit.Assert.assertEquals
import org.junit.Test

class ViewportParityTest {
    @Test fun everyDiagramAllowsSixTimesZoom() {
        // Upstream 1401298: the field-count split was removed and all diagrams
        // zoom to 600%.
        assertEquals(6.0, maximumViewportScale(4), 0.0)
        assertEquals(6.0, maximumViewportScale(15), 0.0)
        assertEquals(6.0, maximumViewportScale(16), 0.0)
    }

    @Test fun anchorRemainsFixedWhenZooming() {
        val anchor = PointerPosition(250.0, 300.0)
        val zoomed = zoomViewportAt(ViewportState(1.0, 0.0, 0.0), 2.0, anchor)
        assertEquals(-250.0, zoomed.translateX, 0.0)
        assertEquals(-300.0, zoomed.translateY, 0.0)
    }

    @Test fun translationIsClampedToScaledViewbox() {
        assertEquals(ViewportState(2.0, -1000.0, 0.0), constrainViewport(ViewportState(2.0, -5000.0, 100.0), 3.0))
    }

    @Test fun panUsesSourceViewboxCoordinatesAndRemainsClamped() {
        assertEquals(
            ViewportState(2.0, -300.0, -450.0),
            panViewport(ViewportState(2.0, -400.0, -400.0), 100.0, -50.0),
        )
        assertEquals(
            ViewportState(2.0, 0.0, -1000.0),
            panViewport(ViewportState(2.0, -20.0, -990.0), 100.0, -100.0),
        )
    }
}

