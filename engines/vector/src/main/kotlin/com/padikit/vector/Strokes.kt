package com.padikit.vector

data class Point(val x: Double, val y: Double)
object Strokes {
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
