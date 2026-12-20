package com.padikit.core

import kotlin.math.*

/** Local control vectors, stored relative to the anchor so moving an anchor moves its handles. */
data class Handles(val incoming:DocPoint,val outgoing:DocPoint,val smooth:Boolean=true)
operator fun DocPoint.plus(q:DocPoint)=DocPoint(x+q.x,y+q.y)
operator fun DocPoint.minus(q:DocPoint)=DocPoint(x-q.x,y-q.y)
operator fun DocPoint.times(k:Double)=DocPoint(x*k,y*k)
fun CutOutline.smoothAt(n:CutNode):CutOutline {
    val ring=loops[n.loop]
    val t=(ring[(n.index+1)%ring.size]-ring[(n.index+ring.size-1)%ring.size])*(1.0/6)
    return copy(handles=handles+(n to Handles(t*(-1.0),t)))
}
fun CutOutline.adjust(n:CutNode,incoming:Boolean,v:DocPoint):CutOutline {
    val h=handles.getValue(n)
    val opposite=if(h.smooth)v*(-1.0) else if(incoming)h.outgoing else h.incoming
    val next=if(incoming)Handles(v,opposite,h.smooth) else Handles(opposite,v,h.smooth)
    return copy(handles=handles+(n to next))
}
fun CutOutline.separate(index:Int)=copy(loops=listOf(loops[index]),recipe=null,fillCount=1,open=if(index in open)setOf(0)else emptySet(),
    handles=handles.filterKeys{it.loop==index}.mapKeys{it.key.copy(loop=0)})
fun CutOutline.flattened(tolerance:Double=.015):List<List<DocPoint>> {
    if(handles.isEmpty())return loops
    return loops.mapIndexed{i,ring->
        val result=ArrayList<DocPoint>()
        fun segment(a:DocPoint,b:DocPoint,c:DocPoint,d:DocPoint,depth:Int){
            val v=d-a
            fun distance(q:DocPoint):Double {
                val t=(((q.x-a.x)*v.x+(q.y-a.y)*v.y)/(v.x*v.x+v.y*v.y).coerceAtLeast(1e-24)).coerceIn(0.0,1.0)
                return hypot(q.x-a.x-t*v.x,q.y-a.y-t*v.y)
            }
            if(depth>=12||maxOf(distance(b),distance(c))<=tolerance){result.add(a);return}
            val ab=(a+b)*.5;val bc=(b+c)*.5;val cd=(c+d)*.5
            val e=(ab+bc)*.5;val f=(bc+cd)*.5;val g=(e+f)*.5
            segment(a,ab,e,g,depth+1);segment(g,f,cd,d,depth+1)
        }
        ring.forEachIndexed{j,a->
            if(i in open && j==ring.lastIndex){result.add(a);return@forEachIndexed}
            val next=(j+1)%ring.size;val d=ring[next]
            val u=handles[CutNode(i,j)];val v=handles[CutNode(i,next)]
            if(u==null&&v==null)result.add(a)
            else segment(a,u?.let{a+it.outgoing}?:a,v?.let{d+it.incoming}?:d,d,0)
        }
        result
    }
}

fun CutOutline.soften():CutOutline {
    require(loops.sumOf{it.size}<=12000){"Simplify the trace before smoothing"}
    val vectors=mutableMapOf<CutNode,Handles>()
    loops.forEachIndexed{i,ring->ring.forEachIndexed{j,q->
        val a=ring[(j+ring.size-1)%ring.size];val b=ring[(j+1)%ring.size]
        val tangent=b-a
        val size=hypot(tangent.x,tangent.y)
        if(size>1e-9){
            val limit=minOf(hypot(q.x-a.x,q.y-a.y),hypot(b.x-q.x,b.y-q.y))*.25
            val delta=tangent*(limit/size)
            vectors[CutNode(i,j)]=Handles(delta*(-1.0),delta)
        }
    }}
    return copy(handles=vectors)
}
