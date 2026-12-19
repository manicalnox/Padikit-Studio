package com.padikit.core
import kotlin.test.*
class ArrangementTest {
    private val l=Layer("a","A",ShapeKind.RECTANGLE,10.0,10.0,12.0,20.0)
    private val doc=StudioDocument(CanvasSpec(100.0,100.0,UnitOfMeasure.MM),listOf(l,l.copy(id="b",x=32.0),l.copy(id="c",x=70.0)))
    @Test fun distribute(){
        val d=doc.alignSet(setOf("a","b","c"),true,null)
        assertEquals(40.0,d.layers[1].x,1e-8)
        assertEquals(10.0,d.alignSet(setOf("a","b"),true,0.0).layers[1].x,1e-8)
    }
    @Test fun snap(){
        assertEquals(10.0,doc.snapMove(setOf("a"),9.8,0.0,.5).dx,1e-8)
        val hidden=doc.copy(layers=doc.layers.map{it.copy(locked=it.id=="b",visible=it.id!="c")})
        assertEquals(9.8,hidden.snapMove(setOf("a"),9.8,0.0,.5).dx,1e-8)
        val r=l.anchored(1.0,0.0,37.0,60.0,15.0,16.0,90.0)
        assertEquals(37.0,r.localToWorld(DocPoint(15.0,0.0)).x,1e-8)
        assertEquals(60.0,r.localToWorld(DocPoint(15.0,0.0)).y,1e-8)
    }
    @Test fun groupLock(){
        val grouped=doc.copy(layers=doc.layers.map{it.copy(groupId="g",locked=it.id=="b")})
        assertEquals(3,grouped.members(grouped.layers.first()).size)
        assertEquals(grouped,grouped.translateSet(grouped.members(grouped.layers.first()),1.0,2.0))
    }
}
