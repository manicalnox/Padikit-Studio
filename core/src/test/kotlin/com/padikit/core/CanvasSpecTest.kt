package com.padikit.core

import kotlin.test.*

class CanvasSpecTest {
    @Test fun cardIsExact() {
        val card = CanvasSpec(86.0,54.0,UnitOfMeasure.MM)
        assertEquals(1016 to 638,card.pixelSize())
        assertEquals(638 to 1016,card.swapped().pixelSize())
    }
    @Test fun inchesAndCentimetersAgree() {
        assertEquals(CanvasSpec(2.0,3.0,UnitOfMeasure.IN).pixelSize(), CanvasSpec(5.08,7.62,UnitOfMeasure.CM).pixelSize())
    }
    @Test fun socialPixelsUnaffectedByDpi() {
        assertEquals(1080 to 1920, CanvasSpec(1080.0,1920.0,UnitOfMeasure.PX,600).pixelSize())
    }
    @Test fun invalidDimensionsRejected() {
        assertFailsWith<IllegalArgumentException> { CanvasSpec(0.0,54.0,UnitOfMeasure.MM) }
        assertFailsWith<IllegalArgumentException> { CanvasSpec(Double.NaN,54.0,UnitOfMeasure.MM) }
        assertFailsWith<IllegalArgumentException> { CanvasSpec(86.0,54.0,UnitOfMeasure.MM,0) }
    }
}
