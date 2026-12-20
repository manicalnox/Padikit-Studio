package com.padikit.core

enum class LayerOrder { FRONT, FORWARD, BACKWARD, BACK }
fun StudioDocument.arrangeLayer(id:String,order:LayerOrder):StudioDocument {
    val from=layers.indexOfFirst{it.id==id}
    if(from<0||layers[from].locked)return this
    val to=when(order){
        LayerOrder.FRONT->layers.lastIndex
        LayerOrder.FORWARD->(from+1).coerceAtMost(layers.lastIndex)
        LayerOrder.BACKWARD->(from-1).coerceAtLeast(0)
        LayerOrder.BACK->0
    }
    if(to==from)return this
    return copy(layers=layers.toMutableList().apply{add(to,removeAt(from))})
}
enum class PagePosition { LEFT, CENTER_X, RIGHT, TOP, CENTER_Y, BOTTOM, CENTER }
fun Layer.positionOn(canvas:CanvasSpec,position:PagePosition):Layer {
    if(locked)return this
    val b=productionBounds()
    val nx=when(position){
        PagePosition.LEFT->-b.left
        PagePosition.RIGHT->canvas.widthMm()-b.right
        PagePosition.CENTER_X,PagePosition.CENTER->(canvas.widthMm()-b.width)/2-b.left
        else->x
    }
    val ny=when(position){
        PagePosition.TOP->-b.top
        PagePosition.BOTTOM->canvas.heightMm()-b.bottom
        PagePosition.CENTER_Y,PagePosition.CENTER->(canvas.heightMm()-b.height)/2-b.top
        else->y
    }
    return copy(x=nx,y=ny)
}
data class CutNode(val loop:Int,val index:Int)
fun CutOutline.moveNode(node:CutNode,point:DocPoint):CutOutline =
    copy(loops=loops.mapIndexed{i,loop->if(i==node.loop)loop.mapIndexed{j,p->if(j==node.index)point else p} else loop})
fun CutOutline.insertAfter(node:CutNode):CutOutline {
    require(node.loop !in open || node.index<loops[node.loop].lastIndex)
    val loop=loops[node.loop];val a=loop[node.index];val b=loop[(node.index+1)%loop.size]
    val next=node.copy(index=(node.index+1)%loop.size)
    val u=handles[node];val v=handles[next]
    val shifted=handles.mapKeys{(n,_)->if(n.loop==node.loop&&n.index>node.index)n.copy(index=n.index+1)else n}.toMutableMap()
    var mid=(a+b)*.5
    if(u!=null||v!=null){
        val c=u?.let{a+it.outgoing}?:a;val d=v?.let{b+it.incoming}?:b
        val left=(a+c*2.0+d)*.25;val right=(c+d*2.0+b)*.25
        mid=(left+right)*.5
        if(u!=null)shifted[node]=u.copy(outgoing=u.outgoing*.5,smooth=false)
        if(v!=null)shifted[if(next.index==0)next else next.copy(index=next.index+1)]=v.copy(incoming=v.incoming*.5,smooth=false)
        shifted[node.copy(index=node.index+1)]=Handles(left-mid,right-mid)
    }
    return copy(loops=loops.mapIndexed{i,pts->if(i==node.loop)pts.toMutableList().apply{add(node.index+1,mid)}else pts},handles=shifted)
}
fun CutOutline.deleteNode(node:CutNode):CutOutline {
    if(loops[node.loop].size<=3)return this
    val shifted=(handles-node).mapKeys{(n,_)->if(n.loop==node.loop&&n.index>node.index)n.copy(index=n.index-1)else n}
    return copy(loops=loops.mapIndexed{i,pts->if(i==node.loop)pts.filterIndexed{j,_->j!=node.index}else pts},handles=shifted)
}
fun CutOutline.validNodeLoops():Boolean=loops.indices.all{idx->
    val pts=loops[idx]
    pts.distinct().size==pts.size && (idx in open || kotlin.math.abs(pts.indices.sumOf{i->
        val a=pts[i];val b=pts[(i+1)%pts.size];a.x*b.y-b.x*a.y
    })>1e-7)
}

/** Open the segment following a node. Reorder the remaining path so its endpoints
 * are first and last, preserving each anchor's relative controls. */
fun CutOutline.breakAfter(n:CutNode):CutOutline {
    require(n.loop !in open)
    val ring=loops[n.loop]
    val first=(n.index+1)%ring.size
    val rotated=loops.toMutableList().apply{set(n.loop,ring.drop(first)+ring.take(first))}
    return copy(loops=rotated,open=open+n.loop,handles=handles.mapKeys{(key,_)->
        if(key.loop!=n.loop)key else key.copy(index=(key.index-first+ring.size)%ring.size)
    })
}
fun CutOutline.joinEnds(index:Int)=copy(open=open-index)

fun CutOutline.simplifyPath(index:Int,tolerance:Double):CutOutline {
    require(tolerance.isFinite()&&tolerance>0)
    val pts=separate(index).flattened(tolerance/4).single()
    val line=org.locationtech.jts.geom.GeometryFactory().createLineString(
        (if(index in open)pts else pts+pts.first()).map{org.locationtech.jts.geom.Coordinate(it.x,it.y)}.toTypedArray())
    val result=org.locationtech.jts.simplify.TopologyPreservingSimplifier.simplify(line,tolerance)
    val reduced=result.coordinates.map{DocPoint(it.x,it.y)}.let{if(index in open)it else it.dropLast(1)}
    require(reduced.size>=3 && reduced.size<loops[index].size){"No safe reduction at this tolerance"}
    return copy(loops=loops.toMutableList().apply{set(index,reduced)},handles=handles.filterKeys{it.loop!=index})
}
