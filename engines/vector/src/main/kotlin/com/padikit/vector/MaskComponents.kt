package com.padikit.vector

data class MaskIsland(val x:Int,val y:Int,val width:Int,val height:Int,val mask:BooleanArray)
object MaskComponents {
    /** Four-connected components; memory is bounded by the input and total crop area. */
    fun split(mask:BooleanArray,w:Int,h:Int,maxIslands:Int=80):List<MaskIsland>{
        require(w>0&&h>0&&w.toLong()*h==mask.size.toLong()&&mask.size<=2_000_000)
        val seen=BooleanArray(mask.size);val q=IntArray(mask.size)
        val out=mutableListOf<MaskIsland>();var area=0L
        for(i in mask.indices){
            if(!mask[i]||seen[i])continue
            var head=0;var tail=0;var l=w;var t=h;var r=0;var b=0
            fun push(j:Int){if(mask[j]&&!seen[j]){seen[j]=true;q[tail++]=j}}
            push(i)
            while(head<tail){
                val k=q[head++];val x=k%w;val y=k/w
                l=minOf(l,x);r=maxOf(r,x);t=minOf(t,y);b=maxOf(b,y)
                if(x>0)push(k-1);if(x<w-1)push(k+1)
                if(y>0)push(k-w);if(y<h-1)push(k+w)
            }
            val cw=r-l+1;val ch=b-t+1;area+=cw.toLong()*ch
            require(out.size<maxIslands&&area<=4_000_000){"Too many detached regions. Increase despeckle or select a smaller area."}
            val crop=BooleanArray(cw*ch)
            for(j in 0 until tail){val k=q[j];crop[(k/w-t)*cw+k%w-l]=true}
            out+=MaskIsland(l,t,cw,ch,crop)
        }
        return out.sortedWith(compareBy<MaskIsland>{it.y}.thenBy{it.x})
    }
}
