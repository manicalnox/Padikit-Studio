package com.padikit.core

/** One fixed-size model tile supplies an interior crop; surrounding pixels are context. */
data class EnhanceTile(val x:Int,val y:Int,val width:Int,val height:Int,val contextX:Int,val contextY:Int)
data class ModelGeometry(val width:Int,val height:Int,val scale:Int) {
    init {
        require(width in 16..256 && height in 16..256){"Model tile must be 16–256 pixels on each side"}
        require(scale in 2..4){"Model must enlarge by a uniform integer factor of 2, 3 or 4"}
    }
    val padX=minOf(12,width/8)
    val padY=minOf(12,height/8)
    val coreWidth=width-2*padX
    val coreHeight=height-2*padY
    fun tiles(imageWidth:Int,imageHeight:Int):Sequence<EnhanceTile> = sequence {
        require(imageWidth>0&&imageHeight>0)
        for(y in 0 until imageHeight step coreHeight)
            for(x in 0 until imageWidth step coreWidth)
                yield(EnhanceTile(x,y,minOf(coreWidth,imageWidth-x),minOf(coreHeight,imageHeight-y),x-padX,y-padY))
    }
    fun outputSize(w:Int,h:Int):Pair<Int,Int> {
        require(w>0&&h>0)
        return Math.multiplyExact(w,scale) to Math.multiplyExact(h,scale)
    }
    companion object {
        /** Fixed NHWC RGB single-image tensors only. */
        fun parse(input:IntArray,output:IntArray):ModelGeometry {
            require(input.size==4 && output.size==4 && input[0]==1 && output[0]==1 &&
                input[3]==3 && output[3]==3 && input[1]>0 && input[2]>0){"Expected [1,H,W,3] RGB input and output"}
            val factor=output[1]/input[1]
            require(factor in 2..4 && output[1].toLong()==input[1].toLong()*factor &&
                output[2].toLong()==input[2].toLong()*factor){"Expected exact 2x, 3x or 4x RGB output"}
            return ModelGeometry(input[2],input[1],factor)
        }
    }
}

/** Edge-clamped, center-aligned interpolation of alpha. Model inference never invents opacity. */
fun interpolatedAlpha(x:Int,y:Int,scale:Int,w:Int,h:Int,alpha:(Int,Int)->Int):Int {
    val fx=((x+0.5)/scale-0.5).coerceIn(0.0,(w-1).toDouble())
    val fy=((y+0.5)/scale-0.5).coerceIn(0.0,(h-1).toDouble())
    val ix=fx.toInt();val iy=fy.toInt()
    val x1=minOf(w-1,ix+1);val y1=minOf(h-1,iy+1)
    val a=fx-ix;val b=fy-iy
    return ((alpha(ix,iy)*(1-a)+alpha(x1,iy)*a)*(1-b)+
        (alpha(ix,y1)*(1-a)+alpha(x1,y1)*a)*b+0.5).toInt().coerceIn(0,255)
}
