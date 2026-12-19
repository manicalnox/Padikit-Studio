package com.padikit.core

import kotlin.test.*

class EnhanceTilesTest {
    @Test fun modelContract(){
        val g=ModelGeometry.parse(intArrayOf(1,24,32,3),intArrayOf(1,96,128,3))
        assertEquals(ModelGeometry(32,24,4),g)
        assertEquals(148 to 76,g.outputSize(37,19))
        assertFails{ModelGeometry.parse(intArrayOf(1,32,32,3),intArrayOf(1,64,96,3))}
        assertFails{ModelGeometry.parse(intArrayOf(1,32,32,4),intArrayOf(1,64,64,4))}
        assertFails{ModelGeometry.parse(intArrayOf(1,0,0,3),intArrayOf(1,64,64,3))}
        assertFails{ModelGeometry.parse(intArrayOf(1,512,512,3),intArrayOf(1,1024,1024,3))}
    }
    @Test fun tilesCoverExactlyOnce(){
        for((w,h) in listOf(1 to 1,35 to 31,300 to 147)){
            val g=ModelGeometry(32,24,3)
            val pixels=IntArray(w*h)
            for(tile in g.tiles(w,h)){
                assertEquals(tile.x-g.padX,tile.contextX)
                assertEquals(tile.y-g.padY,tile.contextY)
                assertTrue(tile.width<=g.coreWidth&&tile.height<=g.coreHeight)
                for(y in tile.y until tile.y+tile.height)
                    for(x in tile.x until tile.x+tile.width)pixels[y*w+x]++
            }
            assertTrue(pixels.all{it==1})
        }
    }
    @Test fun preservesAlphaEdges(){
        assertEquals(0,interpolatedAlpha(0,0,2,2,1){x,_->x*255})
        assertEquals(64,interpolatedAlpha(1,0,2,2,1){x,_->x*255})
        assertEquals(191,interpolatedAlpha(2,0,2,2,1){x,_->x*255})
        assertEquals(255,interpolatedAlpha(3,1,2,2,1){x,_->x*255})
        assertEquals(117,interpolatedAlpha(7,7,4,2,2){_,_->117})
    }
}
