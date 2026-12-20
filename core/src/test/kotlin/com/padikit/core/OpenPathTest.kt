package com.padikit.core
import kotlin.test.*

class OpenPathTest {
    private val layer=Layer("a","Cut",ShapeKind.RECTANGLE,1.0,1.0,20.0,10.0)
    private val cut=CutOutline(0.0,0.0,VectorGeometry.source(layer))
    private fun doc(c:CutOutline)=StudioDocument(CanvasSpec(40.0,40.0,UnitOfMeasure.MM), listOf(layer.copy(cut=c)))
    @Test fun openingAndClosing(){
        val curve=cut.smoothAt(CutNode(0,2))
        val path=curve.breakAfter(CutNode(0,0))
        assertEquals(curve.handles.values.single(),path.handles[CutNode(0,1)])
        assertEquals(curve.loops.single().first(),path.flattened().single().last())
        assertFalse(" Z" in CutExport.svg(doc(path)))
        assertTrue("\n70\n0\n" in CutExport.dxf(doc(path)))
        assertTrue(" Z" in CutExport.svg(doc(path.joinEnds(0))))
        assertEquals(setOf(0),path.separate(0).open)
    }
    @Test fun simplifyCollinearSpan(){
        val more=cut.insertAfter(CutNode(0,1))
        assertEquals(4,more.simplifyPath(0,.05).loops.single().size)
    }
}
