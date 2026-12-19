package com.padikit.vector
import kotlin.test.*

class MaskContoursTest {
    @Test fun rectangleExpandsByRequestedGridRadius(){
        val mask=BooleanArray(30*30){i-> i%30 in 10..19 && i/30 in 10..19}
        val p=MaskContours.extract(mask,30,30,2.0).single()
        assertEquals(8.0,p.minOf{it.x});assertEquals(22.0,p.maxOf{it.x})
        assertEquals(8.0,p.minOf{it.y});assertEquals(22.0,p.maxOf{it.y})
    }
    @Test fun holesIgnoredAndSeparateIslandsRetained(){
        val w=25;val h=15
        val mask=BooleanArray(w*h){i->val x=i%w;val y=i/w
            (x in 2..9 && y in 2..9 && !(x in 4..6 && y in 4..6)) || (x in 17..20 && y in 3..6)}
        assertEquals(2,MaskContours.extract(mask,w,h,0.0).size)
    }
    @Test fun optionalHoleHasOppositeWindingAndClosesWithDilation(){
        val w=20;val h=20
        val ring=BooleanArray(w*h){i->val x=i%w;val y=i/w
            x in 3..16 && y in 3..16 && !(x in 8..11 && y in 8..11)}
        val loops=MaskContours.extract(ring,w,h,0.0,true)
        fun area(p:List<Point>)=p.indices.sumOf{i->val a=p[i];val b=p[(i+1)%p.size];a.x*b.y-b.x*a.y}
        assertEquals(2,loops.size);assertTrue(loops.any{area(it)>0});assertTrue(loops.any{area(it)<0})
        assertEquals(1,MaskContours.extract(ring,w,h,2.0,true).size)
    }
    @Test fun emptyAndDiagonalAreSafe(){
        assertTrue(MaskContours.extract(BooleanArray(4),2,2,1.0).isEmpty())
        assertEquals(2,MaskContours.extract(booleanArrayOf(true,false,false,true),2,2,0.0).size)
    }
}
