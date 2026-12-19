package com.padikit.studio

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.padikit.core.*
import com.padikit.vector.Point
import com.padikit.vector.Strokes
import java.util.UUID
import kotlin.math.*

private data class Viewport(val left:Float,val top:Float,val w:Float,val h:Float,val scale:Double){
    fun point(x:Double,y:Double)=Offset(left+(x*scale).toFloat(),top+(y*scale).toFloat())
    fun mm(p:Offset)=DocPoint((p.x-left)/scale,(p.y-top)/scale)
    companion object{
        fun fit(w:Float,h:Float,c:CanvasSpec):Viewport{
            val scale=minOf(w*0.9/c.widthMm(),h*0.9/c.heightMm()).coerceAtLeast(1e-12)
            val cw=(c.widthMm()*scale).toFloat();val ch=(c.heightMm()*scale).toFloat()
            return Viewport((w-cw)/2,(h-ch)/2,cw,ch,scale)
        }
    }
}
private fun stroke(points:List<DocPoint>,smoothing:Double,straight:Boolean,snap:Boolean,canvas:CanvasSpec):Layer?{
    if(points.size<2)return null
    var corrected=points.map{Point(it.x,it.y)}
    if(straight){
        corrected=Strokes.straight(corrected,snap)
        val start=corrected.first();val end=corrected.last()
        val dx=end.x-start.x;val dy=end.y-start.y
        val xLimit=when{dx>0->(canvas.widthMm()-start.x)/dx;dx<0->-start.x/dx;else->1.0}
        val yLimit=when{dy>0->(canvas.heightMm()-start.y)/dy;dy<0->-start.y/dy;else->1.0}
        val factor=minOf(1.0,xLimit,yLimit).coerceAtLeast(0.0)
        if(hypot(dx,dy)*factor<0.01)return null
        corrected=listOf(start,Point(start.x+dx*factor,start.y+dy*factor))
    }else repeat(2){corrected=Strokes.smooth(corrected,smoothing)}
    val l=corrected.minOf{it.x};val t=corrected.minOf{it.y}
    val w=(corrected.maxOf{it.x}-l).coerceAtLeast(0.1)
    val h=(corrected.maxOf{it.y}-t).coerceAtLeast(0.1)
    return Layer(UUID.randomUUID().toString(),if(straight)"Corrected line" else "Pen stroke",ShapeKind.STROKE,l,t,w,h,0xFF171717,
        points=corrected.map{DocPoint((it.x-l)/w,(it.y-t)/h)})
}
@Composable
internal fun Artboard(doc:StudioDocument,selected:String?,renderer:StudioRenderer,draw:Boolean,penOnly:Boolean,
                     smoothing:Float,straight:Boolean,snap:Boolean,guides:Boolean,onSelect:(String?)->Unit,onCommit:(StudioDocument)->Unit,onStroke:(Layer)->Unit){
    var preview by remember{mutableStateOf<StudioDocument?>(null)}
    val ink=remember{mutableStateListOf<DocPoint>()}
    val current by rememberUpdatedState(doc)
    val select by rememberUpdatedState(onSelect)
    val commit by rememberUpdatedState(onCommit)
    val finishStroke by rememberUpdatedState(onStroke)
    val strength by rememberUpdatedState(smoothing)
    val lineMode by rememberUpdatedState(straight)
    val snapMode by rememberUpdatedState(snap)
    val accent=MaterialTheme.colorScheme.primary
    val input=if(draw)Modifier.pointerInput(doc.canvas,penOnly){
        awaitEachGesture{
            val down=awaitFirstDown(requireUnconsumed=false)
            if(penOnly && down.type!=PointerType.Stylus)return@awaitEachGesture
            val v=Viewport.fit(size.width.toFloat(),size.height.toFloat(),current.canvas)
            val first=v.mm(down.position)
            if(first.x !in 0.0..current.canvas.widthMm() || first.y !in 0.0..current.canvas.heightMm())return@awaitEachGesture
            ink.clear();ink.add(first);down.consume()
            try{
                do{
                    val event=awaitPointerEvent()
                    val change=event.changes.firstOrNull{it.id==down.id} ?: break
                    val point=v.mm(change.position)
                    val last=ink.last()
                    val clipped=DocPoint(point.x.coerceIn(0.0,current.canvas.widthMm()),
                        point.y.coerceIn(0.0,current.canvas.heightMm()))
                    if(hypot(point.x-last.x,point.y-last.y)>0.05 && clipped!=last)ink.add(clipped)
                    change.consume()
                }while(change.pressed)
                stroke(ink.toList(),strength.toDouble(),lineMode,snapMode,current.canvas)?.let{finishStroke(it)}
            }finally{ink.clear()}
        }
    }else Modifier.pointerInput(doc.canvas){
        detectTapGestures{p->
            val v=Viewport.fit(size.width.toFloat(),size.height.toFloat(),current.canvas)
            val mm=v.mm(p);select(current.hit(mm.x,mm.y)?.id)
        }
    }.pointerInput(doc.canvas){
        var working:StudioDocument?=null;var id:String?=null;var scale=1.0
        detectDragGestures(onDragStart={p->
            val start=current
            val v=Viewport.fit(size.width.toFloat(),size.height.toFloat(),start.canvas)
            val mm=v.mm(p);val hit=start.hit(mm.x,mm.y);select(hit?.id)
            id=hit?.takeIf{!it.locked}?.id;scale=v.scale;working=if(id!=null)start else null
        },onDragEnd={working?.let{commit(it)};working=null;id=null;preview=null},
            onDragCancel={working=null;id=null;preview=null}){change,delta->
            val before=working;val target=id
            if(before!=null && target!=null){
                change.consume();val next=before.move(target,delta.x/scale,delta.y/scale)
                working=next;preview=next
            }
        }
    }
    Canvas(Modifier.fillMaxWidth().height(315.dp).background(MaterialTheme.colorScheme.surfaceVariant).then(input)){
        val d=preview ?: doc
        val v=Viewport.fit(size.width,size.height,d.canvas)
        drawRect(Color.White,Offset(v.left,v.top),Size(v.w,v.h))
        clipRect(v.left,v.top,v.left+v.w,v.top+v.h){
            drawIntoCanvas { cc->
                val canvas=cc.nativeCanvas
                canvas.save()
                try{
                    canvas.translate(v.left,v.top);canvas.scale(v.scale.toFloat(),v.scale.toFloat())
                    renderer.drawDocument(canvas,d,v.scale,preview=true,transparent=true,guides=guides)
                }finally{canvas.restore()}
            }
            d.layers.find{it.id==selected && it.visible}?.let{l->
                drawRect(accent,v.point(l.x,l.y),Size((l.width*v.scale).toFloat(),(l.height*v.scale).toFloat()),style=Stroke(2.dp.toPx()))
            }
            val displayInk=if(lineMode&&ink.size>1)Strokes.straight(ink.map{Point(it.x,it.y)},snapMode).map{DocPoint(it.x,it.y)} else ink
            if(displayInk.size>1)for(i in 1 until displayInk.size){
                val a=displayInk[i-1];val b=displayInk[i]
                drawLine(Color(0xFF171717),v.point(a.x,a.y),v.point(b.x,b.y),(0.6*v.scale).toFloat(),StrokeCap.Round)
            }
        }
    }
}
