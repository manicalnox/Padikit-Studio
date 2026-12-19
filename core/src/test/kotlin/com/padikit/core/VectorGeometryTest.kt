package com.padikit.core
import kotlin.test.*
class VectorGeometryTest {
    private val a=Layer("a","Base",ShapeKind.RECTANGLE,10.0,10.0,20.0,20.0)
    private val b=a.copy(id="b",x=20.0)
    private val sheet=CanvasSpec(210.0,297.0,UnitOfMeasure.MM)
    @Test fun offsetTests(){
        val loop=VectorGeometry.source(a)
        for(corner in Corner.entries){
            val cut=VectorGeometry.offset(loop,2.0,corner,3.0,true)
            assertEquals(-2.0,cut.loops.first().minOf{it.x},1e-6)
            assertEquals(18.0,VectorGeometry.offset(loop,-2.0,corner,3.0,true).loops.first().maxOf{it.x},1e-6)
        }
        assertFailsWith<IllegalArgumentException>{VectorGeometry.offset(loop,-15.0,Corner.Round,3.0,true)}
        val hole=loop.map{it.map{q->q*.5+DocPoint(5.0,5.0)}}
        assertEquals(2,VectorGeometry.offset(loop+hole,1.0,Corner.Round,3.0,true).loops.size)
        assertEquals(1,VectorGeometry.offset(loop+hole,6.0,Corner.Round,3.0,true).loops.size)
        assertEquals(1,VectorGeometry.offset(loop+hole,-1.0,Corner.Round,3.0,false).loops.size)
        for(k in listOf(ShapeKind.STAR,ShapeKind.ELLIPSE)){
            val c=VectorGeometry.offset(VectorGeometry.source(a.copy(kind=k)),.8,Corner.Miter,2.0,true)
            assertTrue(c.validNodeLoops())
            val obj=a.copy(cut=c)
            assertEquals(CutExport.svg(StudioDocument(sheet,listOf(obj))),CutExport.svg(StudioDocument(sheet.copy(dpi=600),listOf(obj))))
        }
    }
    @Test fun shapes(){
        fun apply(op:Combine,second:Layer=b):List<Layer>{
            var i=0
            return VectorGeometry.combine(StudioDocument(sheet,listOf(a,second)),setOf("a","b"),op){(++i).toString()}.layers.filter{it.visible}
        }
        assertEquals(30.0,apply(Combine.Weld).single().width)
        assertEquals(10.0,apply(Combine.Subtract).single().width)
        assertEquals(10.0,apply(Combine.Intersect).single().width)
        assertEquals(3,apply(Combine.Divide).size)
        assertEquals(2,apply(Combine.XOR).single().vector.size)
        assertEquals(2,apply(Combine.Weld,b.copy(x=60.0)).single().vector.size)
        assertFalse(apply(Combine.Subtract,b.copy(x=14.0,y=14.0,width=5.0,height=5.0)).single().contains(15.0,15.0))
        assertFailsWith<IllegalArgumentException>{apply(Combine.Intersect,b.copy(x=80.0))}
    }
    @Test fun curveRoundTrip(){
        val n=CutNode(0,0);val c=CutOutline(0.0,0.0,VectorGeometry.source(a)).smoothAt(n)
        assertTrue(c.flattened()[0].size>4)
        val split=c.insertAfter(n)
        assertEquals(2,split.handles.size)
        assertEquals(1,split.deleteNode(CutNode(0,1)).handles.size)
        val doc=StudioDocument(sheet,listOf(a.copy(cut=c)))
        assertTrue(CutExport.svg(doc).contains(" C "))
        assertTrue(CutExport.dxf(doc).contains("90\n${c.flattened()[0].size}\n"))
    }
}
