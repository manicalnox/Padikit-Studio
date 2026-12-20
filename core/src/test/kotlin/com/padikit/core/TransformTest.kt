package com.padikit.core

import kotlin.test.*
class TransformTest {
    private val base=Layer("l","Image",ShapeKind.RECTANGLE,20.0,30.0,30.0,10.0,rotation=90.0)
    @Test fun rotationFlipRoundTrip(){
        for(l in listOf(base,base.copy(rotation=271.0,flipX=true,flipY=true))){
            val p=DocPoint(3.0,8.0);val q=l.worldToLocal(l.localToWorld(p))
            assertEquals(p.x,q.x,1e-8);assertEquals(p.y,q.y,1e-8)
        }
        assertTrue(base.contains(35.0,46.0));assertFalse(base.contains(21.0,31.0))
        val b=base.productionBounds();assertEquals(10.0,b.width,1e-8);assertEquals(30.0,b.height,1e-8)
    }
    @Test fun rotationKeepsCutsResizeScalesAndLocks(){
        val c=CutOutline(0.0,0.0,listOf(listOf(DocPoint(0.0,0.0),DocPoint(30.0,0.0),DocPoint(30.0,10.0))))
        val l=base.copy(cut=c)
        assertEquals(c,l.gesture(0.0,0.0,1.0,180.0).cut)
        assertEquals(DocPoint(60.0,20.0),l.gesture(0.0,0.0,2.0,0.0).cut!!.loops.single().last())
        assertEquals(l.copy(locked=true),l.copy(locked=true).gesture(10.0,0.0,2.0,60.0))
        val next=l.resizeCorner(l.localToWorld(DocPoint(60.0,20.0)))
        assertEquals(60.0,next.width,1e-8);assertEquals(20.0,next.height,1e-8)
        val a=l.localToWorld(DocPoint(0.0,0.0));val b=next.localToWorld(DocPoint(0.0,0.0))
        assertEquals(a.x,b.x,1e-8);assertEquals(a.y,b.y,1e-8)
    }
}
