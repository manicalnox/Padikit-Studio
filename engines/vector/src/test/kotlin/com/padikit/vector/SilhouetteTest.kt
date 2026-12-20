package com.padikit.vector
import kotlin.test.*

class SilhouetteTest {
    private val sheet=IntArray(121){i->
        val x=i%11;val y=i/11
        if(x in 1..9&&y in 1..9&&(x==1||x==9||y==1||y==9)||i==60)0xff232323.toInt() else -1
    }
    private val tones=TraceOptions(TraceSource.DARK_TONES,220)
    @Test fun nestedArtworkAndWhiteInterior(){
        val all=TraceMask.build(sheet,11,11,tones)
        assertEquals(3,MaskContours.extract(all,11,11,0.0,true).size)
        val solid=TraceMask.build(sheet,11,11,tones.copy(fillEnclosed=true))
        assertEquals(81,solid.count{it})
        assertEquals(1,MaskComponents.split(solid,11,11).size)
        assertEquals(1,MaskContours.extract(solid,11,11,0.0,true).size)
        assertFalse(solid[0])
        assertEquals(-1,sheet[59])
    }
    @Test fun openAndClippedShapesStayOpen(){
        val clipped=tones.copy(area=TraceArea(0.0,0.0,.65,1.0),fillEnclosed=true)
        val mask=TraceMask.build(sheet,11,11,clipped)
        assertFalse(mask[59])
        assertTrue(mask.indices.none{it%11>=8&&mask[it]})
        val gap=sheet.clone().also{it[16]=-1}
        assertFalse(TraceMask.build(gap,11,11,tones.copy(fillEnclosed=true))[59])
    }
    @Test fun degenerateSheets(){
        for(n in listOf(1,5,200)){
            val p=IntArray(n){if(it%2==0)0 else -1}
            assertContentEquals(BooleanArray(n){it%2==1},TraceMask.build(p,n,1,TraceOptions(fillEnclosed=true)))
        }
    }
}
