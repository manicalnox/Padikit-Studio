package com.padikit.core

/** Store the original contours in artwork fractions so each border is calculated
 * directly from the same source, even after a nonuniform resize. */
data class OffsetStack(
    val source:List<List<DocPoint>>,val distances:List<Double>,
    val corner:Corner,val miter:Double,val holes:Boolean
){
    init{
        require(distances.size in 1..12 && distances.distinct().size==distances.size)
        require(distances.all{it in -50.0..50.0} && miter in 1.0..20.0)
        require(source.isNotEmpty()&&source.all{it.size>=3})
    }
    fun build(w:Double,h:Double):CutOutline{
        val base=source.map{loop->loop.map{DocPoint(it.x*w,it.y*h)}}
        val cuts=distances.sortedDescending().map{VectorGeometry.offset(base,it,corner,miter,holes)}
        val outer=cuts.first()
        return outer.copy(loops=cuts.flatMap{it.loops},recipe=this,fillCount=outer.loops.size)
    }
}
fun Layer.offsetStack(basis:List<List<DocPoint>>,values:List<Double>,corner:Corner,miter:Double,holes:Boolean)=
    OffsetStack(basis.map{loop->loop.map{DocPoint(it.x/width,it.y/height)}},values,corner,miter,holes).build(width,height)

fun Layer.scaledCut(w:Double,h:Double):CutOutline? {
    val old=cut?:return null
    if(w==width&&h==height)return old
    fun scale(p:DocPoint)=DocPoint(p.x*w/width,p.y*h/height)
    return old.copy(loops=old.loops.map{it.map(::scale)},handles=old.handles.mapValues{(_,v)->
        v.copy(incoming=scale(v.incoming),outgoing=scale(v.outgoing))
    },offsetMm=if(old.recipe==null)0.0 else old.offsetMm,sampleMm=old.sampleMm*maxOf(w/width,h/height))
}
fun StudioDocument.finishResize(previous:StudioDocument):StudioDocument{
    val before=previous.layers.associateBy{it.id}
    return copy(layers=layers.map{l->
        val old=before[l.id];val recipe=l.cut?.recipe
        if(recipe!=null&&old!=null&&(l.width!=old.width||l.height!=old.height))
            l.copy(cut=recipe.build(l.width,l.height)) else l
    })
}
