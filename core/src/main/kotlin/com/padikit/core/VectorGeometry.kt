package com.padikit.core

import org.locationtech.jts.geom.*
import org.locationtech.jts.operation.buffer.BufferOp
import org.locationtech.jts.operation.buffer.BufferParameters
import org.locationtech.jts.operation.overlayng.OverlayNG
import org.locationtech.jts.operation.overlayng.OverlayNGRobust
import org.locationtech.jts.geom.util.GeometryFixer
import kotlin.math.*

enum class Corner { Round, Bevel, Miter }
enum class Combine { Weld, Subtract, Intersect, XOR, Divide }
object VectorGeometry {
    private val factory=GeometryFactory()
    fun source(l:Layer):List<List<DocPoint>> {
        if(l.vector.isNotEmpty())return l.vector.map{loop->loop.map{DocPoint(it.x*l.width,it.y*l.height)}}
        val w=l.width;val h=l.height
        return when(l.kind){
            ShapeKind.RECTANGLE-> listOf(listOf(DocPoint(0.0,0.0),DocPoint(w,0.0),DocPoint(w,h),DocPoint(0.0,h)))
            ShapeKind.TRIANGLE->listOf(listOf(DocPoint(w/2,0.0),DocPoint(w,h),DocPoint(0.0,h)))
            ShapeKind.STAR,ShapeKind.ELLIPSE->{
                val count=if(l.kind==ShapeKind.STAR)10 else ceil(PI*sqrt(max(w,h)/.04)).toInt().coerceIn(64,4096).let{(it+3)/4*4}
                listOf(List(count){i->
                    val r=if(l.kind==ShapeKind.STAR&&i%2==1).43 else 1.0
                    val a=2*PI*i/count-PI/2
                    DocPoint(w/2*(1+cos(a)*r),h/2*(1+sin(a)*r))
                })
            }
            else->requireNotNull(l.cut){"Trace this layer first"}.also{require(it.open.isEmpty()){"Join open paths before combining"}}.flattened()
        }
    }
    private fun overlay(a:Geometry,b:Geometry,op:Int):Geometry=OverlayNGRobust.overlay(a,b,op)
    internal fun area(loops:List<List<DocPoint>>):Geometry {
        require(loops.isNotEmpty()&&loops.size<=2048&&loops.sumOf{it.size.toLong()}<=200000){"Simplify the outline or remove small specks first"}
        var pieces=loops.map{ring->
            val coords=(ring+ring.first()).map{Coordinate(it.x,it.y)}.toTypedArray()
            GeometryFixer.fix(factory.createPolygon(coords))
        }
        while(pieces.size>1)pieces=pieces.chunked(2).map{if(it.size==1)it[0] else overlay(it[0],it[1],OverlayNG.SYMDIFFERENCE)}
        return pieces.single()
    }
    private fun polygons(g:Geometry):List<Polygon> = when {
        g.isEmpty -> emptyList()
        g is Polygon -> listOf(g)
        g is GeometryCollection -> (0 until g.numGeometries).flatMap{polygons(g.getGeometryN(it))}
        else -> emptyList()
    }
    private fun ring(line:LineString)=line.coordinates.dropLast(1).map{DocPoint(it.x,it.y)}
    private fun rings(p:Polygon,holes:Boolean=true)=listOf(ring(p.exteriorRing))+
        (if(holes)List(p.numInteriorRing){ring(p.getInteriorRingN(it))}else emptyList())
    fun offset(input:List<List<DocPoint>>,distance:Double,corner:Corner,limit:Double,holes:Boolean):CutOutline {
        require(distance in -50.0..50.0&&limit in 1.0..20.0)
        val params=BufferParameters(32,BufferParameters.CAP_ROUND,when(corner){
            Corner.Round->BufferParameters.JOIN_ROUND
            Corner.Bevel->BufferParameters.JOIN_BEVEL
            Corner.Miter->BufferParameters.JOIN_MITRE
        },limit)
        params.setSimplifyFactor(0.0)
        val initial=area(input)
        val base=if(holes)initial else factory.buildGeometry(polygons(initial).map{factory.createPolygon(it.exteriorRing.coordinates)}).union()
        val result=if(distance==0.0)base else BufferOp.bufferOp(base,distance,params)
        val loops=polygons(result).flatMap{rings(it,holes)}
        require(loops.isNotEmpty()){"This inset removes the entire contour. Use a smaller distance."}
        return CutOutline(distance,0.0,loops)
    }
    fun combine(doc:StudioDocument,ids:Set<String>,op:Combine,id:()->String):StudioDocument {
        val items=doc.layers.filter{it.id in ids}
        require(items.size>=2&&items.all{it.visible&&!it.locked}){"Choose at least two visible, unlocked objects"}
        require(op!=Combine.Divide||items.size==2){"Divide uses exactly two objects"}
        val shapes=items.map{l->area(source(l).map{loop->loop.map{l.localToWorld(it)}})}
        val parts=if(op==Combine.Divide){
            listOf(overlay(shapes[0],shapes[1],OverlayNG.DIFFERENCE),overlay(shapes[0],shapes[1],OverlayNG.INTERSECTION),
                overlay(shapes[1],shapes[0],OverlayNG.DIFFERENCE)).flatMap{polygons(it)}.map{listOf(it)}
        }else listOf(polygons(shapes.reduce{a,b->overlay(a,b,when(op){
            Combine.Weld->OverlayNG.UNION
            Combine.Subtract->OverlayNG.DIFFERENCE
            Combine.Intersect->OverlayNG.INTERSECTION
            else->OverlayNG.SYMDIFFERENCE
        })}))
        require(parts.isNotEmpty()&&parts.all{it.isNotEmpty()}){"No filled area remains. Originals are unchanged."}
        val output=parts.mapIndexed{i,part->
            val loops=part.flatMap{rings(it)}
            val pts=loops.flatten();val x=pts.minOf{it.x};val y=pts.minOf{it.y}
            val w=pts.maxOf{it.x}-x;val h=pts.maxOf{it.y}-y
            val local=loops.map{loop->loop.map{DocPoint(it.x-x,it.y-y)}}
            Layer(id(),"$op ${i+1}",ShapeKind.RECTANGLE,x,y,w,h,items.first().argb,
                cut=CutOutline(0.0,0.0,local),borderArgb=0L,
                vector=local.map{loop->loop.map{DocPoint(it.x/w,it.y/h)}})
        }
        return doc.copy(layers=doc.layers.flatMap{l->when(l.id){
            items.last().id->listOf(l.copy(visible=false))+output
            in ids->listOf(l.copy(visible=false))
            else->listOf(l)
        }})
    }
}
