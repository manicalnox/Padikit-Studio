package com.padikit.vector
import kotlin.test.*

class TraceMaskTest {
    @Test fun alphaToneColorAreaAndDespeckle(){
        val w=8;val h=8
        val a=IntArray(w*h){0xFFFFFFFF.toInt()}
        for(y in 1..3)for(x in 1..3)a[y*w+x]=0xFF000000.toInt()
        a[6*w+6]=0xFF000000.toInt();a[5*w+1]=0
        assertEquals(63,TraceMask.build(a,w,h,TraceOptions()).count{it})
        assertEquals(10,TraceMask.build(a,w,h,TraceOptions(source=TraceSource.DARK_TONES)).count{it})
        assertEquals(9,TraceMask.build(a,w,h,TraceOptions(source=TraceSource.DARK_TONES,despeckle=2)).count{it})
        assertEquals(9,TraceMask.build(a,w,h,TraceOptions(source=TraceSource.COLOR,tolerance=0,area=TraceArea(0.0,0.0,0.5,0.5))).count{it})
        assertEquals(9,TraceMask.build(a,w,h,TraceOptions(source=TraceSource.COLOR,tolerance=0,single=true,seedX=.25,seedY=.25)).count{it})
        assertEquals(8,TraceMask.build(a,w,h,TraceOptions(source=TraceSource.DARK_TONES,despeckle=2,edge=1)).count{it})
    }
    @Test fun magnetSnapsAndWalksEdge(){
        val loop=listOf(Point(0.0,0.0),Point(10.0,0.0),Point(10.0,10.0),Point(0.0,10.0))
        val loops=listOf(loop)
        val a=assertNotNull(MagnetTrace.snap(loops,Point(3.0,1.0),2.0))
        val b=assertNotNull(MagnetTrace.snap(loops,Point(9.0,3.0),2.0))
        assertEquals(Point(3.0,0.0),a.point);assertEquals(Point(10.0,3.0),b.point)
        assertEquals(listOf(a.point,Point(10.0,0.0),b.point),MagnetTrace.connect(loops,a,b))
        assertEquals(listOf(a.point,b.point),MagnetTrace.connect(loops,a,b,true))
        assertNull(MagnetTrace.snap(loops,Point(5.0,5.0),1.0))
    }
}
