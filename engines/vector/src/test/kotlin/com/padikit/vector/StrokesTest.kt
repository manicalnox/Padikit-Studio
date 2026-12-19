package com.padikit.vector

import kotlin.test.*

class StrokesTest {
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
