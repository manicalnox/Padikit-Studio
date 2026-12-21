package com.padikit.core

/** Neutral values reproduce pre-2.9 artwork. Sizes use physical mm. */
data class Look(
    val light:Int=0,val contrast:Int=0,val saturation:Int=0,val warmth:Int=0,
    val frame:String="None",val effect:String="None",val tracking:Int=0,
    val bleed:Int=0
){
    init {
        require(listOf(light,contrast,saturation,warmth).all{it in -100..100})
        require(frame in frames && effect in effects && tracking in -5..30 && bleed in 0..50)
    }
    companion object {
        val frames=listOf("None","Oval","Round","Diamond")
        val effects=listOf("None","Outline","Shadow","Glow","Curve")
    }
}

fun StudioDocument.pages()=others.toMutableList().apply {
    add(page,this@pages.copy(others=emptyList(),page=0))
}.toList()

fun List<StudioDocument>.atPage(index:Int):StudioDocument =
    get(index).copy(others=filterIndexed{i,_->i!=index},page=index)

fun StudioDocument.fitTo(target:CanvasSpec):StudioDocument {
    require(layers.none{it.locked}){"Unlock all layers before scaling the page"}
    val s=minOf(target.widthMm()/canvas.widthMm(),target.heightMm()/canvas.heightMm())
    val dx=(target.widthMm()-s*canvas.widthMm())/2
    val dy=(target.heightMm()-s*canvas.heightMm())/2
    return copy(canvas=target,layers=layers.map{l->
        l.copy(x=dx+s*l.x,y=dy+s*l.y,width=l.width*s,height=l.height*s,
            strokeMm=l.strokeMm*s,cut=l.scaledCut(l.width*s,l.height*s))
    })
}

fun Layer.styled(source:Layer):Layer {
    require(!locked && kind==source.kind && kind!=ShapeKind.CUT_PATH)
    val changesShape=look.frame!=source.look.frame || (kind==ShapeKind.TEXT &&
        (look.effect!=source.look.effect || look.tracking!=source.look.tracking ||
         font!=source.font || systemFont!=source.systemFont))
    return copy(argb=source.argb,borderArgb=source.borderArgb,opacity=source.opacity,look=source.look,
        font=source.font,systemFont=source.systemFont,cut=if(changesShape)null else cut)
}

/** Compare actual transformed contours, including open paths. */
fun StudioDocument.inspectPrint(size:(String)->Pair<Int,Int>):List<String> = buildList {
    val visible=layers.filter{it.visible}
    if(visible.isEmpty())add("Page is empty")
    if(canvas.dpi<300)add("Page resolution is below 300 DPI")
    runCatching{Registration.validate(this@inspectPrint)}.onFailure{add(it.message?:"Registration conflict")}
    val factory=org.locationtech.jts.geom.GeometryFactory()
    val paths=visible.mapNotNull{l->
        val b=l.worldBounds()
        if(b.left < -1e-6 || b.top < -1e-6 || b.right>canvas.widthMm()+1e-6 || b.bottom>canvas.heightMm()+1e-6)
            add("${l.name} extends off the page")
        if(l.kind==ShapeKind.IMAGE){
            val (w,h)=size(requireNotNull(l.asset))
            val dpi=minOf(w*25.4/l.width,h*25.4/l.height)
            if(dpi<299.99)add("${l.name} · ${dpi.toInt()} effective DPI")
        }
        val cut=l.cut?:return@mapNotNull null
        if(cut.open.isNotEmpty())add("${l.name} contains open paths")
        val lines=cut.flattened().mapIndexed{i,ring->
            val pts=if(i in cut.open)ring else ring+ring.first()
            factory.createLineString(pts.map{p->l.localToWorld(p).let{org.locationtech.jts.geom.Coordinate(it.x,it.y)}}.toTypedArray())
        }
        val g=factory.createMultiLineString(lines.toTypedArray())
        if(!g.isSimple)add("${l.name} has crossing or repeated paths")
        l.name to g
    }
    for(i in paths.indices)for(j in 0 until i){
        val (a,x)=paths[i];val (b,y)=paths[j]
        if(x.envelopeInternal.intersects(y.envelopeInternal)&&x.intersects(y))add("$a and $b · cuts touch or cross")
        if(this.size>=100){add("Showing the first warnings only");return@buildList}
    }
}
