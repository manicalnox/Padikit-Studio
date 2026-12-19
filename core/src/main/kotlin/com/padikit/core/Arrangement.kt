package com.padikit.core
import kotlin.math.abs

fun Layer.worldBounds():Bounds=productionBounds().let{Bounds(it.left+x,it.top+y,it.right+x,it.bottom+y)}
fun StudioDocument.members(layer:Layer):Set<String> = if(layer.groupId==null)setOf(layer.id)
    else layers.filter{it.groupId==layer.groupId}.map{it.id}.toSet()
fun StudioDocument.translateSet(ids:Set<String>,dx:Double,dy:Double):StudioDocument {
    if(layers.any{it.id in ids&&it.locked})return this
    return copy(layers=layers.map{if(it.id in ids)it.copy(x=it.x+dx,y=it.y+dy)else it})
}
fun StudioDocument.alignSet(ids:Set<String>,axisX:Boolean,fraction:Double?):StudioDocument {
    val chosen=layers.filter{it.id in ids}
    require(chosen.size>=if(fraction==null)3 else 2){"Choose more objects"}
    require(chosen.none{it.locked||!it.visible}){"Show and unlock all selected layers first"}
    fun start(b:Bounds)=if(axisX)b.left else b.top
    fun end(b:Bounds)=if(axisX)b.right else b.bottom
    val ordered=chosen.associate{it.id to it.worldBounds()}.toList().sortedBy{start(it.second)}
    val first=ordered.minOf{start(it.second)};val last=ordered.maxOf{end(it.second)}
    val gap=(last-first-ordered.sumOf{end(it.second)-start(it.second)})/(ordered.size-1)
    var pos=first
    val deltas=ordered.associate{(id,b)->
        val size=end(b)-start(b)
        val delta=(if(fraction==null)pos else first+(last-first-size)*fraction)-start(b)
        pos+=size+gap
        id to delta
    }
    return copy(layers=layers.map{l->val d=deltas[l.id]?:return@map l
        if(axisX)l.copy(x=l.x+d)else l.copy(y=l.y+d)})
}
data class GuideMove(val dx:Double,val dy:Double,val guideX:Double?=null,val guideY:Double?=null)
fun StudioDocument.snapMove(ids:Set<String>,dx:Double,dy:Double,tolerance:Double):GuideMove {
    val active=layers.filter{it.id in ids&&it.visible}.map{it.worldBounds()}
    if(active.isEmpty()||tolerance<=0)return GuideMove(dx,dy)
    val targets=layers.filter{it.visible&&!it.locked&&it.id !in ids}.map{it.worldBounds()}
    fun snap(x:Boolean,delta:Double):Pair<Double,Double?> {
        fun low(b:Bounds)=if(x)b.left else b.top
        fun high(b:Bounds)=if(x)b.right else b.bottom
        val min=active.minOf{low(it)}+delta;val max=active.maxOf{high(it)}+delta
        val page=if(x)canvas.widthMm() else canvas.heightMm()
        var diff=tolerance+1e-9;var guide:Double?=null
        fun consider(a:Double,b:Double){if(abs(b-a)<abs(diff)){diff=b-a;guide=b}}
        for(v in listOf(min,(min+max)/2,max)){
            consider(v,0.0);consider(v,page/2);consider(v,page)
            targets.forEach{b->consider(v,low(b));consider(v,high(b));consider(v,(low(b)+high(b))/2)}
        }
        val before=targets.filter{high(it)<=min}.maxOfOrNull{high(it)}
        val after=targets.filter{low(it)>=max}.minOfOrNull{low(it)}
        if(before!=null&&after!=null)consider((min+max)/2,(before+after)/2)
        return (if(guide==null)delta else delta+diff) to guide
    }
    val x=snap(true,dx);val y=snap(false,dy)
    return GuideMove(x.first,y.first,x.second,y.second)
}
fun Layer.anchored(ax:Double,ay:Double,px:Double,py:Double,w:Double,h:Double,angle:Double):Layer {
    if(locked)return this
    val changed=width!=w||height!=h
    require(!changed||kind!=ShapeKind.CUT_PATH){"Use Edit points to change a cut-only layer"}
    val next=copy(width=w,height=h,rotation=normalizedAngle(angle),cut=if(changed)null else cut)
    val at=next.localToWorld(DocPoint(w*ax,h*ay))
    return next.copy(x=next.x+px-at.x,y=next.y+py-at.y)
}
