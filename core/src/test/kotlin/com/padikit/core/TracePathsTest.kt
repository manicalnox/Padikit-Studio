package com.padikit.core
import kotlin.test.*

class TracePathsTest {
    @Test fun tightPathsKeepWorldCoordinatesAndCurves(){
        val src=Layer("art","Leaf",ShapeKind.RECTANGLE,30.0,20.0,90.0,60.0,rotation=32.0,flipX=true)
        val loop=listOf(DocPoint(4.0,5.0),DocPoint(12.0,3.0),DocPoint(15.0,18.0))
        val cut=CutOutline(0.0,.1,listOf(loop,loop.map{it+DocPoint(20.0,3.0)})).smoothAt(CutNode(1,0))
        for(split in listOf(false,true)){
            val paths=src.tracePaths(cut,split)
            assertEquals(if(split)2 else 1,paths.size)
            assertTrue(paths.all{it.kind==ShapeKind.CUT_PATH&&it.borderArgb==0L&&it.asset==null})
            val expected=cut.flattened().flatten().map(src::localToWorld)
            val actual=paths.flatMap{it.cut!!.flattened().flatten().map(it::localToWorld)}
            assertEquals(expected.size,actual.size)
            expected.zip(actual).forEach{(a,b)->assertEquals(a.x,b.x,1e-7);assertEquals(a.y,b.y,1e-7)}
        }
    }
}
