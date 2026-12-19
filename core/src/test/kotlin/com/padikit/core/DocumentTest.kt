package com.padikit.core

import kotlin.test.*

class DocumentTest {
    private val canvas = CanvasSpec(86.0, 54.0, UnitOfMeasure.MM)
    private val square = Layer("one", "Square", ShapeKind.RECTANGLE, 10.0, 10.0, 20.0, 20.0)
    private val ellipse = square.copy(id = "two", name = "Circle", kind = ShapeKind.ELLIPSE)
    private val doc = StudioDocument(canvas, listOf(square, ellipse))

    @Test fun topmostHitAndEllipseCorners() {
        assertEquals("two", doc.hit(20.0,20.0)?.id)
        assertEquals("one", doc.hit(10.0,10.0)?.id)
        assertNull(doc.hit(-1.0,10.0))
        assertEquals("one", doc.setLayer(ellipse.copy(visible=false)).hit(20.0,20.0)?.id)
    }
    @Test fun lockedLayersAreProtectedFromMoveDeleteAndReorder() {
        val locked = doc.setLayer(ellipse.copy(locked=true))
        assertEquals(locked, locked.move("two", 2.0, 3.0))
        assertEquals(locked, locked.delete("two"))
        assertEquals(locked, locked.reorder("two",-1))
    }
    @Test fun historyRestoresOrderGeometryAndCanvas() {
        val moved = doc.move("one", 2.0, 3.0).reorder("one",1)
        val resized = moved.copy(canvas=canvas.swapped())
        val history = EditorHistory(doc).record(moved).record(resized)
        assertEquals(moved, history.undo().current)
        assertEquals(doc, history.undo().undo().current)
        assertEquals(resized, history.undo().redo().current)
        assertTrue(history.undo().record(doc).future.isEmpty())
        assertEquals(history, history.record(resized))
    }
    @Test fun physicalDimensionsIgnorePrintDpi() {
        val px = CanvasSpec(300.0,600.0,UnitOfMeasure.PX,300)
        assertEquals(25.4,px.widthMm(),1e-9)
        assertEquals(50.8,px.heightMm(),1e-9)
        assertEquals(canvas.widthMm(),canvas.copy(dpi=600).widthMm())
    }
    @Test fun invalidLayersAreRejected() {
        assertFailsWith<IllegalArgumentException> { square.copy(width=0.0) }
        assertFailsWith<IllegalArgumentException> { square.copy(x=Double.NaN) }
        assertFailsWith<IllegalArgumentException> { StudioDocument(canvas,listOf(square,square)) }
    }
}
