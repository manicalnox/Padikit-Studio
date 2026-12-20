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
    @Test fun twoStickersOnWhiteAndTransparentSheets(){
        for(background in listOf(0,-1)){
            val pixels=IntArray(100){background}
            for(y in 1..3)for(x in listOf(1,2,7,8))pixels[10*y+x]=0xff303030.toInt()
            val source=TraceMask.auto(pixels,10,10)
            val mask=TraceMask.build(pixels,10,10,TraceOptions(source,if(background==0)32 else 220))
            val parts=MaskComponents.split(mask,10,10)
            assertEquals(listOf(1,7),parts.map{it.x})
            assertTrue(parts.all{it.width==2 && it.height==3 && it.mask.all{v->v}})
        }
    }
}
