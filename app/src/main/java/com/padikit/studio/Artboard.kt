package com.padikit.studio

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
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
        fun fit(w:Float,h:Float,c:CanvasSpec,view:ProjectView):Viewport{
            val scale=(minOf(w*0.9/c.widthMm(),h*0.9/c.heightMm())*view.zoom).coerceAtLeast(1e-12)
            val cw=(c.widthMm()*scale).toFloat();val ch=(c.heightMm()*scale).toFloat()
            return Viewport((w-cw)/2+view.panX*w,(h-ch)/2+view.panY*h,cw,ch,scale)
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
                     smoothing:Float,straight:Boolean,snap:Boolean,guides:Boolean,view:ProjectView,navigate:Boolean,
                     modifier:Modifier=Modifier,snapDp:Float=0f,onHistory:(Boolean)->Unit={},onView:(ProjectView)->Unit,onSelect:(String?)->Unit,onCommit:(StudioDocument)->Unit,onStroke:(Layer)->Unit){
    var preview by remember{mutableStateOf<StudioDocument?>(null)}
    var draftView by remember{mutableStateOf<ProjectView?>(null)}
    val ink=remember{mutableStateListOf<DocPoint>()}
    val historyTap by rememberUpdatedState(onHistory)
    val smartTolerance by rememberUpdatedState(snapDp)
    var guidesAt by remember{mutableStateOf<GuideMove?>(null)}
    val current by rememberUpdatedState(doc)
    val currentView by rememberUpdatedState(view)
    val focusedId by rememberUpdatedState(selected)
    val changeView by rememberUpdatedState(onView)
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
            val v=Viewport.fit(size.width.toFloat(),size.height.toFloat(),current.canvas,currentView)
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
    }else Modifier.pointerInput(doc.canvas,navigate){
        awaitEachGesture{
            val down=awaitFirstDown(requireUnconsumed=false)
            val originalFocus=focusedId
            val origins=mutableMapOf(down.id to down.position)
            var isTap=true
            var fingers=1
            val start=current
            var vState=currentView
            val sw=size.width.toFloat().coerceAtLeast(1f);val sh=size.height.toFloat().coerceAtLeast(1f)
            val v=Viewport.fit(sw,sh,start.canvas,vState)
            val focused=start.layers.find{it.id==focusedId&&it.visible&&!it.locked}
            val handle=focused?.takeIf{it.groupId==null&&it.kind!=ShapeKind.CUT_PATH}?.let{it.localToWorld(DocPoint(it.width,it.height))}?.let{v.point(it.x,it.y)}
            val rotationHandle=focused?.takeIf{it.groupId==null}?.let{it.localToWorld(DocPoint(it.width/2,-25/v.scale))}?.let{v.point(it.x,it.y)}
            val resize=!navigate&&handle!=null&&(down.position-handle).getDistance()<24.dp.toPx()
            val rotate=!navigate&&rotationHandle!=null&&(down.position-rotationHandle).getDistance()<24.dp.toPx()
            val mm=v.mm(down.position)
            val hit=if(navigate)null else if(resize||rotate)focused else start.hit(mm.x,mm.y)
            if(!navigate)select(hit?.id)
            val members=hit?.let{start.members(it)}?:emptySet()
            var rawX=0.0;var rawY=0.0;var transformed=false
            var working=start
            var changed=false;var viewChanged=false
            var turnBase=0.0
            val angleCenter=hit?.let{v.point(it.x+it.width/2,it.y+it.height/2)}
            if(angleCenter!=null)turnBase=atan2((down.position.y-angleCenter.y).toDouble(),(down.position.x-angleCenter.x).toDouble())*180/PI
            down.consume()
            try{
                do{
                    val event=awaitPointerEvent()
                    fingers=maxOf(fingers,event.changes.count{it.pressed})
                    for(point in event.changes){
                        val origin=origins.getOrPut(point.id){point.position}
                        if((point.position-origin).getDistance()>viewConfiguration.touchSlop ||
                            point.uptimeMillis-down.uptimeMillis>230L)isTap=false
                    }
                    val held=event.changes.count{it.pressed&&it.previousPressed}
                    val pan=event.calculatePan()
                    val zoom=if(held>1)event.calculateZoom() else 1f
                    val rot=if(held>1)event.calculateRotation() else 0f
                    val target=hit?.id?.let{id->working.layers.find{it.id==id&&!it.locked}}
                    if(target!=null && !navigate){
                        val one=event.changes.firstOrNull{it.id==down.id}
                        if(held>1)transformed=true
                        if(!resize&&!rotate&&(!transformed||members.size>1||target.kind==ShapeKind.CUT_PATH)){
                            rawX+=pan.x/v.scale;rawY+=pan.y/v.scale
                            val move=start.snapMove(members,rawX,rawY,smartTolerance.dp.toPx()/v.scale)
                            guidesAt=move
                            working=start.translateSet(members,move.dx,move.dy)
                            preview=working;changed=working!=start
                        }else{
                        val next=when{
                            held>1->target.gesture(pan.x/v.scale,pan.y/v.scale,zoom.toDouble().coerceIn(.5,2.0),rot.toDouble())
                            resize&&one!=null->hit!!.resizeCorner(v.mm(one.position))
                            rotate&&one!=null&&angleCenter!=null->{
                                val angle=atan2((one.position.y-angleCenter.y).toDouble(),(one.position.x-angleCenter.x).toDouble())*180/PI
                                hit!!.copy(rotation=normalizedAngle(hit!!.rotation+angle-turnBase))
                            }
                            pan.getDistance()>0f->target.gesture(pan.x/v.scale,pan.y/v.scale,1.0,0.0)
                            else->target
                        }
                        if(next!=target){working=working.setLayer(next);preview=working;changed=true}
                        }
                    }else if(navigate||hit==null){
                        if(pan.getDistance()>0.001f||abs(zoom-1f)>0.0001f){
                            val nextZoom=(vState.zoom*zoom).coerceIn(.5f,8f)
                            val ratio=nextZoom/vState.zoom
                            val center=event.calculateCentroid(useCurrent=false).let{if(it.isSpecified)it else Offset(sw/2,sh/2)}
                            val px=(vState.panX*ratio+(center.x/sw-.5f)*(1-ratio)+pan.x/sw).coerceIn(-nextZoom,nextZoom)
                            val py=(vState.panY*ratio+(center.y/sh-.5f)*(1-ratio)+pan.y/sh).coerceIn(-nextZoom,nextZoom)
                            vState=vState.copy(zoom=nextZoom,panX=px,panY=py)
                            draftView=vState;viewChanged=true
                        }
                    }
                    event.changes.forEach{it.consume()}
                }while(event.changes.any{it.pressed})
                if(isTap&&fingers in 2..3&&origins.size==fingers){
                    select(originalFocus);historyTap(fingers==3)
                }else{
                    if(changed)commit(working)
                    if(viewChanged)changeView(vState)
                }
            }finally{preview=null;draftView=null;guidesAt=null}
        }
    }
    Canvas(modifier.fillMaxWidth().clipToBounds().background(flowCanvasColor).then(input)){
        val d=preview ?: doc
        val v=Viewport.fit(size.width,size.height,d.canvas,draftView ?: view)
        // The approved Flow canvas is a plain lavender/ink stage with a floating paper sheet.
        for(i in 7 downTo 1){
            val halo=i.dp.toPx()
            drawRect(Color.Black.copy(alpha=0.018f),Offset(v.left-halo,v.top+halo*.5f),Size(v.w+halo*2,v.h+halo*1.3f))
        }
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
            val displayInk=if(lineMode&&ink.size>1)Strokes.straight(ink.map{Point(it.x,it.y)},snapMode).map{DocPoint(it.x,it.y)} else ink
            if(displayInk.size>1)for(i in 1 until displayInk.size){
                val a=displayInk[i-1];val b=displayInk[i]
                drawLine(Color(0xFF171717),v.point(a.x,a.y),v.point(b.x,b.y),(0.6*v.scale).toFloat(),StrokeCap.Round)
            }
        }
        guidesAt?.let{g->
            g.guideX?.let{x->drawLine(Color(0xFFE13292),v.point(x,0.0),v.point(x,d.canvas.heightMm()),1.dp.toPx())}
            g.guideY?.let{y->drawLine(Color(0xFFE13292),v.point(0.0,y),v.point(d.canvas.widthMm(),y),1.dp.toPx())}
        }
        val primary=d.layers.find{it.id==selected&&it.visible}
        d.layers.filter{it.visible&&(it.id==selected||primary?.groupId!=null&&it.groupId==primary.groupId)}.forEach{l->
            val corners=l.corners().map{v.point(it.x,it.y)}
            for(i in corners.indices)drawLine(accent,corners[i],corners[(i+1)%corners.size],1.5.dp.toPx())
            if(!l.locked&&!draw&&!navigate&&l.groupId==null&&l.kind!=ShapeKind.CUT_PATH){
                val last=corners[2]
                drawCircle(Color.White,7.dp.toPx(),last);drawCircle(accent,7.dp.toPx(),last,style=Stroke(1.5.dp.toPx()))
                val p=l.localToWorld(DocPoint(l.width/2,-25/v.scale));val handle=v.point(p.x,p.y)
                val top=l.localToWorld(DocPoint(l.width/2,0.0));drawLine(accent,v.point(top.x,top.y),handle,1.5.dp.toPx())
                drawCircle(Color.White,6.dp.toPx(),handle);drawCircle(accent,6.dp.toPx(),handle,style=Stroke(1.5.dp.toPx()))
            }
        }
    }
}
