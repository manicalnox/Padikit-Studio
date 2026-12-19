package com.padikit.vector

import kotlin.test.*

class StrokesTest {
    @Test fun straightAndSnap(){
        val points=listOf(Point(1.0,2.0),Point(4.0,6.0),Point(11.0,3.0))
        assertEquals(listOf(points.first(),points.last()),Strokes.straight(points))
        val snapped=Strokes.straight(points,true)
        assertEquals(2.0,snapped.last().y,1e-8)
        assertEquals(1.0+kotlin.math.hypot(10.0,1.0),snapped.last().x,1e-8)
    }

    private val stroke = listOf(Point(0.0,0.0),Point(1.0,4.0),Point(2.0,0.0))
    @Test fun endpointsPreserved() {
        val result = Strokes.smooth(stroke,0.5)
        assertEquals(stroke.first(),result.first())
        assertEquals(stroke.last(),result.last())
        assertEquals(Point(1.0,2.0),result[1])
    }
    @Test fun zeroStrengthPreservesPath() = assertEquals(stroke,Strokes.smooth(stroke,0.0))
    @Test fun emptyPathSupported() = assertTrue(Strokes.smooth(emptyList(),1.0).isEmpty())
}
