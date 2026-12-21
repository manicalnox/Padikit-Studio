package com.padikit.core

import kotlin.math.*

data class Bounds(val left: Double,val top: Double,val right: Double,val bottom: Double) {
    val width get() = right-left
    val height get() = bottom-top
}
fun Layer.productionBounds(): Bounds {
    val points=cut?.flattened()?.flatten().orEmpty()
    val extra=(if(kind==ShapeKind.STROKE)strokeMm/2 else 0.0)+look.bleed/10.0
    val corners=listOf(DocPoint(-extra,-extra),DocPoint(width+extra,-extra),
        DocPoint(width+extra,height+extra),DocPoint(-extra,height+extra))
    val transformed=(points+corners).map{localToWorld(it)}
    return Bounds(transformed.minOf{it.x}-x,transformed.minOf{it.y}-y,
        transformed.maxOf{it.x}-x,transformed.maxOf{it.y}-y)
}

object SheetLayout {
    fun capacity(layer: Layer, sheet: CanvasSpec, margin: Double, gap: Double): Pair<Int,Int> {
        require(margin.isFinite() && margin >= 0 && gap.isFinite() && gap >= 0)
        val b=layer.productionBounds()
        fun count(available: Double,size: Double): Int =
            floor((available-2*margin+gap)/(size+gap)+1e-9).coerceIn(0.0,Int.MAX_VALUE.toDouble()).toInt()
        return count(sheet.widthMm(),b.width) to count(sheet.heightMm(),b.height)
    }
    fun arrange(layer: Layer,sheet: CanvasSpec,margin: Double,gap: Double,quantity: Int,
                idFactory: ()->String): StudioDocument {
        val (cols,rows)=capacity(layer,sheet,margin,gap)
        require(quantity > 0 && quantity.toLong() <= cols.toLong()*rows) { "Quantity exceeds sheet capacity" }
        val b=layer.productionBounds()
        return StudioDocument(sheet,List(quantity){i ->
            layer.copy(id=idFactory(),groupId=null,name="${layer.name} ${i+1}", locked=false,visible=true,
                x=margin+(i%cols)*(b.width+gap)-b.left,
                y=margin+(i/cols)*(b.height+gap)-b.top)
        })
    }
}

object CutExport {
    private fun number(value: Double): String = java.lang.String.format(java.util.Locale.US,"%.6f",value).trimEnd('0').trimEnd('.').let{if(it=="-0")"0" else it}
    private fun polygons(d: StudioDocument) = d.layers.filter{it.visible}.flatMap{l ->
        l.cut?.flattened().orEmpty().mapIndexed{i,loop -> loop.map{l.localToWorld(it)} to (i !in requireNotNull(l.cut).open)}
    }
    fun svg(d: StudioDocument): String {
        val w=number(d.canvas.widthMm());val h=number(d.canvas.heightMm())
        return buildString {
            append("""<svg xmlns="http://www.w3.org/2000/svg" width="${w}mm" height="${h}mm" viewBox="0 0 $w $h">""")
            append('\n')
            for(l in d.layers.filter{it.visible}){
                val cut=l.cut?:continue
                fun xy(p:DocPoint)=l.localToWorld(p).let{number(it.x)+" "+number(it.y)}
                cut.loops.forEachIndexed{i,ring->
                    append("""<path fill="none" stroke="#ff0000" stroke-width="0.1" d="M """)
                    append(xy(ring.first()))
                    for(j in ring.indices){
                        if(i in cut.open && j==ring.lastIndex)break
                        val k=(j+1)%ring.size;val a=ring[j];val b=ring[k]
                        val u=cut.handles[CutNode(i,j)];val v=cut.handles[CutNode(i,k)]
                        if(u!=null||v!=null){
                            append(" C "+xy(u?.let{a+it.outgoing}?:a)+" "+xy(v?.let{b+it.incoming}?:b)+" "+xy(b))
                        }else if(k!=0)append(" L "+xy(b))
                    }
                    if(i !in cut.open)append(" Z")
                    append("\"/>\n")
                }
            }
            append("</svg>\n")
        }
    }
    /** R2000 LWPOLYLINE, millimetres, closed; convert screen-down Y to CAD-up. */
    fun dxf(d: StudioDocument): String = buildString {
        fun pair(code: Int,value: Any){append(code);append('\n');append(value);append('\n')}
        pair(0,"SECTION");pair(2,"HEADER");pair(9,"\$ACADVER");pair(1,"AC1015")
        pair(9,"\$INSUNITS");pair(70,4);pair(0,"ENDSEC");pair(0,"SECTION");pair(2,"ENTITIES")
        for((p,closed) in polygons(d)){
            pair(0,"LWPOLYLINE");pair(8,"CUT");pair(100,"AcDbEntity");pair(100,"AcDbPolyline")
            pair(90,p.size);pair(70,if(closed)1 else 0)
            for(v in p){pair(10,number(v.x));pair(20,number(d.canvas.heightMm()-v.y))}
        }
        pair(0,"ENDSEC");pair(0,"EOF")
    }
}
