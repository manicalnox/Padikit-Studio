package com.padikit.vector
import kotlin.test.*
class TraceAutoTest {
    @Test fun autoAndDespeckle(){
        val p=IntArray(100){-1}
        assertEquals(TraceSource.DARK_TONES,TraceMask.auto(p,10,10))
        p[0]=0
        assertEquals(TraceSource.ALPHA,TraceMask.auto(p,10,10))
        p.fill(0);p[1]=-1;p[45]=-1;p[46]=-1
        assertEquals(2,TraceMask.build(p,10,10,TraceOptions(despeckle=2)).count{it})
    }
}
