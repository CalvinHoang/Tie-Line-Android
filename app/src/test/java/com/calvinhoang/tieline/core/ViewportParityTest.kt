package com.calvinhoang.tieline.core

import org.junit.Assert.assertEquals
import org.junit.Test

class ViewportParityTest {
    @Test fun denseDiagramsAllowSixTimesZoom() {
        assertEquals(3.0, maximumViewportScale(15), 0.0)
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
}

