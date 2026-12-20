package com.padikit.core

import java.util.UUID

/** Independent cut-only layers have tight local bounds, even for a rotated, mirrored sheet. */
fun Layer.tracePaths(outline:CutOutline,separate:Boolean):List<Layer>{
    val parts=if(separate)outline.loops.indices.map{outline.separate(it)} else listOf(outline)
    return parts.mapIndexed{i,part->
        val points=part.loops.flatten()
        val origin=DocPoint(points.minOf{it.x},points.minOf{it.y})
        val w=(points.maxOf{it.x}-origin.x).coerceAtLeast(.001)
        val h=(points.maxOf{it.y}-origin.y).coerceAtLeast(.001)
        val center=localToWorld(origin+DocPoint(w/2,h/2))
        val local=part.copy(loops=part.loops.map{loop->loop.map{it-origin}},recipe=null)
        Layer(UUID.randomUUID().toString(),"$name · Cut ${i+1}",ShapeKind.CUT_PATH,
            center.x-w/2,center.y-h/2,w,h,borderArgb=0L,cut=local,
            rotation=rotation,flipX=flipX,flipY=flipY)
    }
}
