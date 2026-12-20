package com.padikit.vector

import kotlin.math.*

enum class TraceSource { ALPHA, DARK_TONES, COLOR }
data class TraceArea(val left:Double=0.0,val top:Double=0.0,val right:Double=1.0,val bottom:Double=1.0) {
    init { require(left in 0.0..1.0 && top in 0.0..1.0 && right in left..1.0 && bottom in top..1.0) }
}
data class TraceOptions(
    val source:TraceSource=TraceSource.ALPHA,
    val threshold:Int=32,val color:Int=0xFF000000.toInt(),val tolerance:Int=40,
    val area:TraceArea=TraceArea(),val despeckle:Int=0,val smooth:Int=0,val edge:Int=0,
    val seedX:Double?=null,val seedY:Double?=null,val single:Boolean=false,val fillEnclosed:Boolean=false
){
    init {require(threshold in 1..255&&tolerance in 0..255&&despeckle in 0..5000&&smooth in 0..4&&edge in 0..4)}
}

/** True bounded mask operations. Tone/color modes honor source alpha; brightness uses Rec.601 luma. */
object TraceMask {
    fun auto(pixels:IntArray,w:Int,h:Int):TraceSource {
        require(w>0&&h>0&&w.toLong()*h==pixels.size.toLong())
        var transparent=0
        for(pixel in pixels)if((pixel ushr 24)<32)transparent++
        return if(transparent>pixels.size/200)TraceSource.ALPHA else TraceSource.DARK_TONES
    }

    fun build(pixels:IntArray,w:Int,h:Int,o:TraceOptions):BooleanArray {
        require(w>0&&h>0&&w.toLong()*h==pixels.size.toLong()&&pixels.size<=2_000_000)
        val left=floor(o.area.left*w).toInt().coerceIn(0,w)
        val top=floor(o.area.top*h).toInt().coerceIn(0,h)
        val right=ceil(o.area.right*w).toInt().coerceIn(left,w)
        val bottom=ceil(o.area.bottom*h).toInt().coerceIn(top,h)
        var mask=BooleanArray(pixels.size)
        val cr=(o.color ushr 16) and 255;val cg=(o.color ushr 8) and 255;val cb=o.color and 255
        val radius2=o.tolerance.toLong()*o.tolerance*3
        for(y in top until bottom)for(x in left until right){
            val i=y*w+x;val p=pixels[i];val a=p ushr 24
            val r=(p ushr 16) and 255;val g=(p ushr 8) and 255;val b=p and 255
            mask[i]=when(o.source){
                TraceSource.ALPHA->a>=o.threshold
                TraceSource.DARK_TONES->a>=16&&(299*r+587*g+114*b)/1000<=o.threshold
                TraceSource.COLOR->a>=16&&((r-cr)*(r-cr)+(g-cg)*(g-cg)+(b-cb)*(b-cb)).toLong()<=radius2
            }
        }
        if(o.smooth>0){
            // Repeated 3x3 majority smoothing avoids jagged single-cell noise.
            repeat(o.smooth){
                val next=BooleanArray(mask.size)
                for(y in top until bottom)for(x in left until right){
                    var count=0
                    for(yy in maxOf(top,y-1)..minOf(bottom-1,y+1))for(xx in maxOf(left,x-1)..minOf(right-1,x+1))if(mask[yy*w+xx])count++
                    next[y*w+x]=count>=5
                }
                mask=next
            }
        }
        // Seal enclosed gaps before despeckling. Keep background connected to
        // the image or selection boundary, even when the object touches it.
        if(o.fillEnclosed) {
            val exterior=BooleanArray(mask.size)
            val queue=IntArray(mask.size)
            fun flood(i:Int){
                if(!mask[i]&&!exterior[i])component(mask,w,h,i,exterior,queue)
            }
            for(x in 0 until w){ flood(x); flood((h-1)*w+x) }
            for(y in 0 until h){ flood(y*w); flood(y*w+w-1) }
            for(i in mask.indices)mask[i]=!exterior[i]
        }
        if(o.despeckle>1){
            val seen=BooleanArray(mask.size);val queue=IntArray(mask.size)
            for(i in mask.indices)if(mask[i]&&!seen[i]){
                val n=component(mask,w,h,i,seen,queue)
                if(n<o.despeckle)for(j in 0 until n)mask[queue[j]]=false
            }
        }
        if(o.single){
            val sx=o.seedX?.let{(it*w).toInt().coerceIn(0,w-1)} ?: return BooleanArray(mask.size)
            val sy=o.seedY?.let{(it*h).toInt().coerceIn(0,h-1)} ?: return BooleanArray(mask.size)
            val seed=sy*w+sx
            if(!mask[seed])return BooleanArray(mask.size)
            val selected=BooleanArray(mask.size);val queue=IntArray(mask.size)
            component(mask,w,h,seed,selected,queue);mask=selected
        }
        if(o.edge>0){
            // Inner edge band (high-pass-like mask), not a proprietary frequency filter.
            var inner=mask.copyOf()
            repeat(o.edge){
                val erosion=BooleanArray(mask.size)
                for(y in 1 until h-1)for(x in 1 until w-1){
                    val i=y*w+x
                    erosion[i]=inner[i]&&inner[i-1]&&inner[i+1]&&inner[i-w]&&inner[i+w]
                }
                inner=erosion
            }
            mask=BooleanArray(mask.size){mask[it]&&!inner[it]}
        }
        return mask
    }
    private fun component(mask:BooleanArray,w:Int,h:Int,seed:Int,seen:BooleanArray,q:IntArray):Int{
        var head=0;var tail=1;q[0]=seed;seen[seed]=true
        fun visit(i:Int){if(mask[i]==mask[seed]&&!seen[i]){seen[i]=true;q[tail++]=i}}
        while(head<tail){
            val i=q[head++];val x=i%w;val y=i/w
            if(x>0)visit(i-1);if(x<w-1)visit(i+1);if(y>0)visit(i-w);if(y<h-1)visit(i+w)
        }
        return tail
    }
    /** Outline simplification by local deviation, restricted to nondegenerate closed loops. */
    fun simplify(loop:List<Point>,tolerance:Double):List<Point>{
        if(tolerance<=0||loop.size<4)return loop
        val out=loop.toMutableList()
        // Single bounded pass: preserve topology better than arbitrary large simplification.
        var i=0;var tested=0
        while(out.size>3&&tested<loop.size&&i<out.size){
            val a=out[(i+out.size-1)%out.size];val b=out[i];val c=out[(i+1)%out.size]
            val d=segmentDistance(b,a,c)
            if(d<=tolerance&&hypot(c.x-a.x,c.y-a.y)>1e-8)out.removeAt(i) else i++
            tested++
        }
        return out
    }
    private fun segmentDistance(p:Point,a:Point,b:Point):Double{
        val dx=b.x-a.x;val dy=b.y-a.y;val len=dx*dx+dy*dy
        val t=if(len==0.0)0.0 else (((p.x-a.x)*dx+(p.y-a.y)*dy)/len).coerceIn(0.0,1.0)
        return hypot(p.x-a.x-t*dx,p.y-a.y-t*dy)
    }
}

/** Magnetic anchors snap to contour edges including segment interiors. */
data class EdgeAnchor(val loop:Int,val segment:Int,val t:Double,val point:Point)
object MagnetTrace {
    fun snap(loops:List<List<Point>>,p:Point,maxDistance:Double):EdgeAnchor? {
        var best:EdgeAnchor?=null;var dist=maxDistance
        loops.forEachIndexed{li,loop->loop.indices.forEach{i->
            val a=loop[i];val b=loop[(i+1)%loop.size]
            val dx=b.x-a.x;val dy=b.y-a.y;val len=dx*dx+dy*dy
            val t=if(len<=0)0.0 else (((p.x-a.x)*dx+(p.y-a.y)*dy)/len).coerceIn(0.0,1.0)
            val q=Point(a.x+t*dx,a.y+t*dy);val d=hypot(q.x-p.x,q.y-p.y)
            if(d<=dist){dist=d;best=EdgeAnchor(li,i,t,q)}
        }}
        return best
    }
    /** Shorter contour walk (or explicit straight segment) between anchors. */
    fun connect(loops:List<List<Point>>,a:EdgeAnchor,b:EdgeAnchor,straight:Boolean=false):List<Point>{
        if(straight||a.loop!=b.loop)return listOf(a.point,b.point)
        val loop=loops[a.loop];val n=loop.size
        if(a.segment==b.segment)return listOf(a.point,b.point)
        fun forward(from:EdgeAnchor,to:EdgeAnchor):List<Point>{
            val pts=mutableListOf(from.point);var i=(from.segment+1)%n
            repeat(n){pts.add(loop[i]);if(i==to.segment){pts.add(to.point);return pts.distinctConsecutive()};i=(i+1)%n}
            return listOf(from.point,to.point)
        }
        val f=forward(a,b);val r=forward(b,a).asReversed()
        fun length(points:List<Point>)=points.zipWithNext().sumOf{(u,v)->hypot(v.x-u.x,v.y-u.y)}
        return if(length(f)<=length(r))f else r
    }
    private fun List<Point>.distinctConsecutive()=filterIndexed{i,p->i==0||p!=this[i-1]}
}
