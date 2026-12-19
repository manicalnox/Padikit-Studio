package com.padikit.core

import kotlin.math.*

fun normalizedAngle(value:Double):Double {
    require(value.isFinite())
    return ((value%360)+360)%360
}
fun Layer.localToWorld(p:DocPoint):DocPoint {
    val a=rotation*PI/180.0
    val xx=(p.x-width/2)*(if(flipX)-1 else 1)
    val yy=(p.y-height/2)*(if(flipY)-1 else 1)
    return DocPoint(x+width/2+xx*cos(a)-yy*sin(a),y+height/2+xx*sin(a)+yy*cos(a))
}
fun Layer.worldToLocal(p:DocPoint):DocPoint {
    val a=-rotation*PI/180
    val xx=p.x-x-width/2;val yy=p.y-y-height/2
    return DocPoint(width/2+(xx*cos(a)-yy*sin(a))*(if(flipX)-1 else 1),
        height/2+(xx*sin(a)+yy*cos(a))*(if(flipY)-1 else 1))
}
fun Layer.corners()=listOf(DocPoint(0.0,0.0),DocPoint(width,0.0),DocPoint(width,height),DocPoint(0.0,height)).map{localToWorld(it)}
/** Gesture updates about the object's center. Resizing discards old physical offsets; rotations preserve paths. */
fun Layer.gesture(dx:Double,dy:Double,scale:Double,turn:Double):Layer {
    if(locked||!visible)return this
    require(dx.isFinite()&&dy.isFinite()&&scale.isFinite()&&scale>0&&turn.isFinite())
    val f=scale.coerceIn(0.05,20.0)
    val nw=(width*f).coerceIn(0.1,100000.0);val nh=(height*f).coerceIn(0.1,100000.0)
    val changed=abs(nw-width)>1e-7||abs(nh-height)>1e-7
    return copy(x=x+dx+(width-nw)/2,y=y+dy+(height-nh)/2,width=nw,height=nh,
        rotation=normalizedAngle(rotation+turn),cut=if(changed)null else cut)
}
/** Drag a bottom-right local resize handle with its opposite corner anchored. */
fun Layer.resizeCorner(target:DocPoint):Layer {
    if(locked||!visible)return this
    val local=worldToLocal(target)
    val nw=if(aspectLocked) {
        val f=((local.x*width+local.y*height)/(width*width+height*height)).coerceIn(0.01,100.0)
        (width*f).coerceIn(0.1,100000.0)
    } else local.x.coerceIn(0.1,100000.0)
    val nh=if(aspectLocked)(nw*height/width).coerceIn(0.1,100000.0) else local.y.coerceIn(0.1,100000.0)
    val anchor=localToWorld(DocPoint(0.0,0.0))
    val next=copy(width=nw,height=nh,cut=if(abs(nw-width)<1e-8&&abs(nh-height)<1e-8)cut else null)
    val after=next.localToWorld(DocPoint(0.0,0.0))
    return next.copy(x=next.x+anchor.x-after.x,y=next.y+anchor.y-after.y)
}
