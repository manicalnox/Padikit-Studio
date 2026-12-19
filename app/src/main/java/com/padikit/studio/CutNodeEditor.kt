package com.padikit.studio

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.padikit.core.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.*

private data class NodeView(val scale:Double,val origin:Offset){
    fun screen(p:DocPoint)=origin+Offset((p.x*scale).toFloat(),(p.y*scale).toFloat())
    fun local(p:Offset)=DocPoint((p.x-origin.x)/scale,(p.y-origin.y)/scale)
}
private fun nodeView(w:Float,h:Float,l:Layer,original:CutOutline,zoom:Float,pan:Offset):NodeView{
    val all=original.loops.flatten()+listOf(DocPoint(0.0,0.0),DocPoint(l.width,l.height))
    val left=all.minOf{it.x};val right=all.maxOf{it.x}
    val top=all.minOf{it.y};val bottom=all.maxOf{it.y}
    val scale=(minOf(w*.86/(right-left),h*.86/(bottom-top))*zoom).coerceAtLeast(1e-9)
    return NodeView(scale,Offset(w/2-((left+right)/2*scale).toFloat(),h/2-((top+bottom)/2*scale).toFloat())+pan)
}
@Composable
internal fun CutNodeEditor(layer:Layer,renderer:StudioRenderer,onDismiss:()->Unit,onApply:(CutOutline)->Unit){
    val original=layer.cut ?: return
    var draft by remember(layer.id,original){mutableStateOf(original)}
    var selected by remember{mutableStateOf<CutNode?>(null)}
    var past by remember{mutableStateOf(listOf<CutOutline>())}
    var zoom by remember{mutableFloatStateOf(1f)}
    var pan by remember{mutableStateOf(Offset.Zero)}
    var panMode by remember{mutableStateOf(false)}
    var raster by remember{mutableStateOf<TraceRaster?>(null)}
    var error by remember{mutableStateOf("")}
    LaunchedEffect(layer){try{raster=withContext(Dispatchers.IO){renderer.localRaster(layer)}}catch(e:kotlinx.coroutines.CancellationException){throw e}catch(e:Exception){error=e.message?:"Preview unavailable"}catch(_:OutOfMemoryError){error="Preview too large"}}
    fun record(before:CutOutline){if(before!=draft)past=(past+before).takeLast(30)}
    val current by rememberUpdatedState(draft)
    val currentZoom by rememberUpdatedState(zoom)
    val currentPan by rememberUpdatedState(pan)
    val currentMode by rememberUpdatedState(panMode)
    val accent=MaterialTheme.colorScheme.primary
    Dialog(onDismissRequest=onDismiss,properties=DialogProperties(usePlatformDefaultWidth=false)){
        Surface(Modifier.fillMaxWidth().fillMaxHeight(.94f).padding(8.dp),shape=MaterialTheme.shapes.extraLarge){
            Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
                Row(verticalAlignment=Alignment.CenterVertically){
                    Text("Edit cut points",Modifier.weight(1f),style=MaterialTheme.typography.titleLarge)
                    TextButton(onClick=onDismiss){Text("Cancel")}
                }
                Text("Select a point, drag with S Pen or finger. Pan mode moves the view, not the cut.",style=MaterialTheme.typography.bodySmall)
                Canvas(Modifier.weight(1f).fillMaxWidth().clipToBounds().background(flowCanvasColor).pointerInput(layer.id,original){
                    awaitEachGesture{
                        val down=awaitFirstDown(requireUnconsumed=false)
                        val before=current
                        var z=currentZoom;var p=currentPan
                        val v=nodeView(size.width.toFloat(),size.height.toFloat(),layer,original,z,p)
                        var hit:CutNode?=null;var nearest=22.dp.toPx()
                        if(!currentMode)before.loops.forEachIndexed{i,loop->loop.forEachIndexed{j,pt->
                            val d=(v.screen(pt)-down.position).getDistance()
                            if(d<nearest){nearest=d;hit=CutNode(i,j)}
                        }}
                        if(!currentMode)selected=hit
                        down.consume()
                        var navigating=currentMode||hit==null
                        do{
                            val event=awaitPointerEvent()
                            val held=event.changes.count{it.pressed&&it.previousPressed}
                            if(held>1){if(!navigating)draft=before;navigating=true}
                            if(navigating){
                                val nz=(z*event.calculateZoom()).coerceIn(.5f,8f);val ratio=nz/z
                                val center=event.calculateCentroid(useCurrent=false)
                                val middle=Offset(size.width/2f,size.height/2f)
                                val anchor=if(center.isSpecified)center else middle
                                p=p*ratio+(anchor-middle)*(1-ratio)+event.calculatePan()
                                z=nz;zoom=z;pan=p
                            }else{
                                val change=event.changes.firstOrNull{it.id==down.id}
                                val node=hit
                                if(change!=null&&node!=null){
                                    val start=before.loops[node.loop][node.index]
                                    val delta=change.position-down.position
                                    draft=before.moveNode(node,DocPoint(start.x+delta.x/v.scale,start.y+delta.y/v.scale))
                                }
                            }
                            event.changes.forEach{it.consume()}
                        }while(event.changes.any{it.pressed})
                        record(before)
                    }
                }){
                    val v=nodeView(size.width,size.height,layer,original,zoom,pan)
                    val a=v.screen(DocPoint(0.0,0.0));val b=v.screen(DocPoint(layer.width,layer.height))
                    drawRect(Color.White,a,androidx.compose.ui.geometry.Size(b.x-a.x,b.y-a.y))
                    raster?.let{r->drawImage(r.bitmap.asImageBitmap(),dstOffset=IntOffset(a.x.roundToInt(),a.y.roundToInt()),
                        dstSize=IntSize((b.x-a.x).roundToInt().coerceAtLeast(1),(b.y-a.y).roundToInt().coerceAtLeast(1)))}
                    draft.loops.forEachIndexed{i,loop->
                        loop.indices.forEach{j->drawLine(Color(0xFFE33259),v.screen(loop[j]),v.screen(loop[(j+1)%loop.size]),2.dp.toPx())}
                        loop.forEachIndexed{j,pt->val center=v.screen(pt);val active=selected==CutNode(i,j)
                            drawCircle(if(active)accent else Color.White,if(active)7.dp.toPx() else 4.dp.toPx(),center)
                            drawCircle(accent,if(active)7.dp.toPx() else 4.dp.toPx(),center,style=Stroke(1.dp.toPx()))
                        }
                    }
                }
                Row(Modifier.horizontalScroll(rememberScrollState()),verticalAlignment=Alignment.CenterVertically){
                    FlowPill("Pan",panMode){panMode=!panMode}
                    TextButton(onClick={zoom=(zoom/1.25f).coerceAtLeast(.5f)}){Text("−")}
                    Text("${(zoom*100).roundToInt()}%")
                    TextButton(onClick={zoom=(zoom*1.25f).coerceAtMost(8f)}){Text("+")}
                    TextButton(onClick={zoom=1f;pan=Offset.Zero}){Text("Fit")}
                    TextButton(onClick={if(past.isNotEmpty()){draft=past.last();past=past.dropLast(1);selected=null}},enabled=past.isNotEmpty()){Text("Undo")}
                }
                val node=selected
                Row(Modifier.horizontalScroll(rememberScrollState()),verticalAlignment=Alignment.CenterVertically){
                    FlowPill("Add after",enabled=node!=null){if(node!=null){val before=draft;draft=draft.insertAfter(node);selected=node.copy(index=node.index+1);record(before)}}
                    Spacer(Modifier.width(5.dp))
                    FlowPill("Delete point",enabled=node!=null&&draft.loops[node.loop].size>3){if(node!=null){val before=draft;draft=draft.deleteNode(node);selected=null;record(before)}}
                }
                Text("${draft.loops.size} contours · ${draft.loops.sumOf{it.size}} points · straight segments",style=MaterialTheme.typography.labelMedium)
                if(!draft.validNodeLoops())Text("Contour must contain distinct points and have non-zero area.",color=MaterialTheme.colorScheme.error)
                if(error.isNotEmpty())Text(error,color=MaterialTheme.colorScheme.error)
                Button(onClick={onApply(draft)},enabled=draft.validNodeLoops(),modifier=Modifier.fillMaxWidth()){Text("Apply cut points")}
            }
        }
    }
}
