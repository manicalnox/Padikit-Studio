package com.padikit.vector

import kotlin.math.*

/** Euclidean-radius dilation on a sampled alpha mask, followed by closed exterior pixel-edge tracing.
 * Callers must provide sufficient transparent padding for the requested radius. Coordinates are grid edges.
 */
object MaskContours {
    fun extract(mask: BooleanArray,w:Int,h:Int,radius:Double,includeHoles:Boolean=false): List<List<Point>> {
        require(w>0 && h>0 && w.toLong()*h==mask.size.toLong() && radius.isFinite() && radius>=0)
        if(!mask.any{it}) return emptyList()
        val filled=if(radius==0.0) mask else dilated(mask,w,h,radius)
        val stride=w+1
        val edges=IntArray(Math.multiplyExact(stride,h+1))
        fun add(x:Int,y:Int,d:Int){val i=y*stride+x;edges[i]=edges[i] or (1 shl d)}
        for(y in 0 until h) for(x in 0 until w) if(filled[y*w+x]){
            if(y==0 || !filled[(y-1)*w+x]) add(x,y,0)
            if(x==w-1 || !filled[y*w+x+1]) add(x+1,y,1)
            if(y==h-1 || !filled[(y+1)*w+x]) add(x+1,y+1,2)
            if(x==0 || !filled[y*w+x-1]) add(x,y+1,3)
        }
        val step=intArrayOf(1,stride,-1,-stride)
        val result=mutableListOf<List<Point>>()
        for(start in edges.indices) while(edges[start]!=0){
            var vertex=start
            var dir=Integer.numberOfTrailingZeros(edges[start])
            var previous=-1
            val points=mutableListOf<Point>()
            do {
                if(dir!=previous) points.add(Point((vertex%stride).toDouble(),(vertex/stride).toDouble()))
                edges[vertex]=edges[vertex] and (1 shl dir).inv()
                vertex+=step[dir]
                previous=dir
                if(vertex==start)break
                val bits=edges[vertex]
                check(bits!=0){"Unclosed mask outline"}
                // Prefer right turn, straight, then left at diagonal-touching cells.
                dir=intArrayOf((dir+1)%4,dir,(dir+3)%4,(dir+2)%4).first{bits and (1 shl it)!=0}
            }while(vertex!=start)
            val area=points.indices.sumOf{i->val p=points[i];val q=points[(i+1)%points.size];p.x*q.y-q.x*p.y}
            // Positive in screen-down coordinates means exterior. Negative winding marks internal holes; include only when requested.
            if(points.size>=3 && (area>0 || includeHoles&&area<0))result.add(points)
        }
        return result
    }
    private fun dilated(mask:BooleanArray,w:Int,h:Int,radius:Double):BooleanArray {
        val field=DoubleArray(w*h)
        val n=max(w,h);val src=DoubleArray(n);val dst=DoubleArray(n)
        val v=IntArray(n);val z=DoubleArray(n+1)
        val inf=1e15
        fun line(length:Int){
            var k=0;v[0]=0;z[0]=Double.NEGATIVE_INFINITY;z[1]=Double.POSITIVE_INFINITY
            for(q in 1 until length){
                var s:Double
                while(true){
                    val p=v[k]
                    s=((src[q]+q.toDouble()*q)-(src[p]+p.toDouble()*p))/(2.0*(q-p))
                    if(s>z[k] || k==0)break
                    k--
                }
                k++;v[k]=q;z[k]=s;z[k+1]=Double.POSITIVE_INFINITY
            }
            k=0
            for(q in 0 until length){
                while(z[k+1]<q)k++
                val p=v[k];val delta=(q-p).toDouble()
                dst[q]=delta*delta+src[p]
            }
        }
        for(y in 0 until h){
            for(x in 0 until w)src[x]=if(mask[y*w+x])0.0 else inf
            line(w)
            for(x in 0 until w)field[y*w+x]=dst[x]
        }
        val out=BooleanArray(w*h)
        for(x in 0 until w){
            for(y in 0 until h)src[y]=field[y*w+x]
            line(h)
            for(y in 0 until h)out[y*w+x]=dst[y]<=radius*radius+1e-9
        }
        return out
    }
}
