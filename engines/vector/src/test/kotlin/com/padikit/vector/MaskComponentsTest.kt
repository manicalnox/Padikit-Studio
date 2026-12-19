package com.padikit.vector
import kotlin.test.*
class MaskComponentsTest {
    @Test fun separateAndCropWithHole(){
        val mask=BooleanArray(6*4)
        for(y in 0..2)for(x in 0..2)if(x!=1||y!=1)mask[y*6+x]=true
        mask[3*6+4]=true;mask[3*6+5]=true
        val pieces=MaskComponents.split(mask,6,4)
        assertEquals(2,pieces.size)
        assertEquals(3,pieces[0].width);assertEquals(3,pieces[0].height)
        assertFalse(pieces[0].mask[4]);assertEquals(4,pieces[1].x);assertEquals(3,pieces[1].y)
        assertEquals(2,pieces[1].mask.count{it})
    }
    @Test fun diagonalsSeparateAndLimit(){
        val mask=booleanArrayOf(true,false,false,true)
        assertEquals(2,MaskComponents.split(mask,2,2).size)
        assertFailsWith<IllegalArgumentException>{MaskComponents.split(mask,2,2,1)}
    }
}
