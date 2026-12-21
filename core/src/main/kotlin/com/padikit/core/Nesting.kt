package com.padikit.core

import org.locationtech.jts.geom.*
import org.locationtech.jts.geom.util.AffineTransformation
import kotlin.math.*

/** Experimental print targets, in millimetres. Never sent as cutting geometry. */
object Registration {
    const val inset=15.0
    const val arm=20.0
    const val square=5.0
    const val zone=40.0
    fun reserved(sheet:CanvasSpec):List<Bounds> {
        val w=sheet.widthMm();val h=sheet.heightMm()
        return listOf(Bounds(0.0,0.0,zone,zone),Bounds(w-zone,0.0,w,zone),Bounds(0.0,h-zone,zone,h))
    }
    fun validate(doc:StudioDocument) {
        if(!doc.registration)return
        require(doc.canvas.widthMm()>2*zone&&doc.canvas.heightMm()>2*zone){"Use a larger sheet for registration marks"}
        val zones=reserved(doc.canvas)
        for(l in doc.layers.filter{it.visible}){
            val b=l.worldBounds()
            require(b.left>=-1e-6&&b.top>=-1e-6&&b.right<=doc.canvas.widthMm()+1e-6&&b.bottom<=doc.canvas.heightMm()+1e-6&&
                zones.none{b.left<it.right-1e-6&&b.right>it.left+1e-6&&b.top<it.bottom-1e-6&&b.bottom>it.top+1e-6}){
                "Move ${l.name} clear of the sheet edges and shaded corners or run Auto nest."
            }
        }
    }
}

object Nesting {
    private val factory=GeometryFactory()
    private fun rect(b:Bounds)=factory.toGeometry(Envelope(b.left,b.right,b.top,b.bottom))
    // Reserve the full image/text frame where transparency cannot be inferred from the cut.
    private fun footprint(l:Layer,images:Map<String,List<List<DocPoint>>>):Geometry {
        if(l.look.bleed>0)return rect(l.worldBounds())
        fun world(loops:List<List<DocPoint>>)=loops.map{ring->ring.map{l.localToWorld(it)}}
        if((l.kind==ShapeKind.IMAGE&&images[l.id].isNullOrEmpty())||l.kind in listOf(ShapeKind.TEXT,ShapeKind.STROKE)||l.cut?.open?.isNotEmpty()==true)
            return rect(l.worldBounds())
        val cut=l.cut?.flattened()?.let{rings->
            factory.buildGeometry(world(rings).map{VectorGeometry.area(listOf(it))}).union()
        }
        if(l.kind==ShapeKind.CUT_PATH)return cut?:rect(l.worldBounds())
        val art=if(l.kind==ShapeKind.IMAGE){
            factory.buildGeometry(world(images.getValue(l.id)).map{VectorGeometry.area(listOf(it))}).union()
        }else VectorGeometry.area(world(VectorGeometry.source(l)))
        return if(cut==null)art else art.union(cut)
    }
    private fun shifted(g:Geometry,dx:Double,dy:Double)=AffineTransformation.translationInstance(dx,dy).transform(g)
    private fun collision(a:Geometry,b:Geometry,gap:Double):Boolean {
        if(a.envelopeInternal.distance(b.envelopeInternal)>gap+1e-7)return false
        return if(gap>1e-6)a.distance(b)<gap-1e-7 else a.relate(b,"T********")
    }
    private data class Placement(val layer:Layer,val geometry:Geometry,val score:Double)
    fun arrange(doc:StudioDocument,margin:Double,gap:Double,rotate:Boolean,images:Map<String,List<List<DocPoint>>> = emptyMap()):StudioDocument {
        require(margin in 0.0..500.0&&gap in 0.0..500.0)
        val width=doc.canvas.widthMm();val height=doc.canvas.heightMm()
        val visible=doc.layers.filter{it.visible}
        val moving=visible.filterNot{it.locked}.sortedByDescending{it.width*it.height}
        require(moving.isNotEmpty()){"Show and unlock artwork first"}
        require(moving.none{it.groupId!=null}){"Ungroup movable objects before nesting"}
        val occupied=mutableListOf<Geometry>()
        val zones=if(doc.registration)Registration.reserved(doc.canvas).map{rect(it)}else emptyList()
        fun fits(g:Geometry)=occupied.none{collision(g,it,gap)}
        for(l in visible.filter{it.locked}){
            val b=l.worldBounds()
            val g=footprint(l,images)
            require(fits(g)&&b.left>=margin&&b.top>=margin&&b.right<=width-margin&&b.bottom<=height-margin){"Check locked objects and margins"}
            occupied.add(g)
        }
        val placed=mutableMapOf<String,Layer>()
        for(item in moving){
            var best:Placement?=null
            for(angle in if(rotate)listOf(0,90,180,270)else listOf(0)){
                val l=item.copy(x=0.0,y=0.0,rotation=normalizedAngle(item.rotation+angle))
                val g=footprint(l,images)
                val e=g.envelopeInternal
                if(g.isEmpty||e.width<1e-7||e.height<1e-7)continue
                val b=l.worldBounds()
                val xs=sortedSetOf(margin);val ys=sortedSetOf(margin)
                for(o in occupied+zones){
                    val q=o.envelopeInternal
                    val d=if(zones.any{it===o})0.0 else gap
                    xs.add(q.maxX+d);ys.add(q.maxY+d)
                    xs.add(q.minX);ys.add(q.minY)
                    // Concave silhouettes can interleave even when their envelopes intersect.
                    if(!g.isRectangle||!o.isRectangle)for(f in listOf(.25,.5,.75)){
                        xs.add(q.minX+q.width*f+d*1.5);ys.add(q.minY+q.height*f+d*1.5)
                    }
                }
                val validX=xs.filter{it>=margin&&it+e.width<=width-margin+1e-7}
                search@ for(y in ys){
                    if(y<margin)continue
                    if(y+e.height>height-margin+1e-7)break
                    for(x in validX){
                        val score=y+e.height+x/(width+1.0)*.001
                        if(score>=(best?.score?:Double.MAX_VALUE))break@search
                        val dx=x-e.minX;val dy=y-e.minY
                        if(doc.registration&&(b.left+dx< -1e-6||b.top+dy< -1e-6||b.right+dx>width+1e-6||b.bottom+dy>height+1e-6))continue
                        if(doc.registration&&zones.any{collision(shifted(rect(b),dx,dy),it,0.0)})continue
                        val candidate=shifted(g,dx,dy)
                        if(!fits(candidate))continue
                        best=Placement(l.copy(x=dx,y=dy),candidate,score)
                        break@search
                    }
                }
            }
            val choice=requireNotNull(best){"Could not place ${item.name}. Reduce spacing or use a larger sheet."}
            occupied.add(choice.geometry);placed[item.id]=choice.layer
        }
        return doc.copy(layers=doc.layers.map{placed[it.id]?:it}).also{Registration.validate(it)}
    }
}
