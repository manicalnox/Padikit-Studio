package com.padikit.vector

import kotlin.math.*

data class Point(val x: Double, val y: Double)
object Strokes {
    /** Snap endpoint direction to equal angular increments, retaining gesture length. */
    fun straight(points:List<Point>, snap45:Boolean=false):List<Point>{
        require(points.size>=2 && points.all{it.x.isFinite()&&it.y.isFinite()})
        val a=points.first();val b=points.last()
        if(!snap45)return listOf(a,b)
        val dx=b.x-a.x;val dy=b.y-a.y
        val length=hypot(dx,dy)
        val angle=round(atan2(dy,dx)/(PI/4))*(PI/4)
        return listOf(a,Point(a.x+cos(angle)*length,a.y+sin(angle)*length))
    }

    /** A single weighted smoothing pass; endpoints are unchanged. Not a curve fit or offset engine. */
    fun smooth(points: List<Point>, strength: Double): List<Point> {
        require(strength in 0.0..1.0)
        require(points.all { it.x.isFinite() && it.y.isFinite() })
        return points.mapIndexed { i, p ->
            if (i == 0 || i == points.lastIndex) p else {
                val a = points[i-1]; val b = points[i+1]
                Point(p.x * (1-strength) + (a.x+b.x)/2*strength,
                      p.y * (1-strength) + (a.y+b.y)/2*strength)
            }
        }
    }
}
