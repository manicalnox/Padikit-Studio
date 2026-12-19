package com.padikit.core
import kotlin.test.*
class PrecisionTest {
    private val a=Layer("a","A",ShapeKind.RECTANGLE,10.0,10.0,20.0,30.0)
    private val b=a.copy(id="b")
    private val c=a.copy(id="c")
    private val doc=StudioDocument(CanvasSpec(210.0,297.0,UnitOfMeasure.MM),listOf(a,b,c))
    @Test fun stackOrdersAndLock(){
        assertEquals(listOf("b","c","a"),doc.arrangeLayer("a",LayerOrder.FRONT).layers.map{it.id})
        assertEquals(listOf("b","a","c"),doc.arrangeLayer("a",LayerOrder.FORWARD).layers.map{it.id})
        assertEquals(listOf("a","c","b"),doc.arrangeLayer("c",LayerOrder.BACKWARD).layers.map{it.id})
        assertEquals(listOf("c","a","b"),doc.arrangeLayer("c",LayerOrder.BACK).layers.map{it.id})
        val locked=doc.setLayer(a.copy(locked=true));assertEquals(locked,locked.arrangeLayer("a",LayerOrder.FRONT))
    }
    @Test fun positionIncludesRotatedCut(){
        val l=a.copy(rotation=90.0,cut=CutOutline(2.0,.1,listOf(listOf(DocPoint(-2.0,-2.0),DocPoint(22.0,-2.0),DocPoint(22.0,32.0),DocPoint(-2.0,32.0)))))
        val right=l.positionOn(doc.canvas,PagePosition.RIGHT)
        assertEquals(210.0,right.x+right.productionBounds().right,1e-8)
        val center=l.positionOn(doc.canvas,PagePosition.CENTER)
        val bounds=center.productionBounds()
        assertEquals(105.0,center.x+bounds.left+bounds.width/2,1e-8)
        assertEquals(148.5,center.y+bounds.top+bounds.height/2,1e-8)
    }
    @Test fun nodeEditsPreserveOtherLoopsAndUndo(){
        val loop=listOf(DocPoint(0.0,0.0),DocPoint(10.0,0.0),DocPoint(10.0,10.0),DocPoint(0.0,10.0))
        val cut=CutOutline(0.0,.1,listOf(loop,loop))
        val node=CutNode(0,0)
        val inserted=cut.insertAfter(node)
        assertEquals(DocPoint(5.0,0.0),inserted.loops[0][1])
        assertEquals(loop,inserted.loops[1])
        val moved=inserted.moveNode(CutNode(0,1),DocPoint(5.0,-1.0))
        assertTrue(moved.validNodeLoops())
        assertEquals(cut,moved.deleteNode(CutNode(0,1)))
        assertFalse(cut.moveNode(node,loop[1]).validNodeLoops())
        val tri=cut.deleteNode(node);assertEquals(tri,tri.deleteNode(node))
        val old=doc.setLayer(a.copy(cut=cut));val edited=old.setLayer(a.copy(cut=moved))
        assertEquals(old,EditorHistory(old).record(edited).undo().current)
    }
}
