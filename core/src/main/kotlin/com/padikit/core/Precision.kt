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
    val loop=loops[node.loop];val a=loop[node.index];val b=loop[(node.index+1)%loop.size]
    return copy(loops=loops.mapIndexed{i,pts->if(i==node.loop)pts.toMutableList().apply{add(node.index+1,DocPoint((a.x+b.x)/2,(a.y+b.y)/2))}else pts})
}
fun CutOutline.deleteNode(node:CutNode):CutOutline {
    if(loops[node.loop].size<=3)return this
    return copy(loops=loops.mapIndexed{i,pts->if(i==node.loop)pts.filterIndexed{j,_->j!=node.index}else pts})
}
fun CutOutline.validNodeLoops():Boolean=loops.all{pts->
    pts.distinct().size==pts.size && kotlin.math.abs(pts.indices.sumOf{i->
        val a=pts[i];val b=pts[(i+1)%pts.size];a.x*b.y-b.x*a.y
    })>1e-7
}
