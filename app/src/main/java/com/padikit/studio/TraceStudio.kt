package com.padikit.studio

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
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
import com.padikit.vector.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.*

internal data class TraceRaster(val bitmap:Bitmap,val pixels:IntArray,val width:Int,val height:Int,val sampleMm:Double)
internal data class TracePreview(val raster:TraceRaster,val options:TraceOptions,val mask:BooleanArray,val overlay:Bitmap,
                                 val loops:List<List<Point>>,val islands:List<MaskIsland>?=null)
internal enum class TraceStyle { OUTER, ALL, DETACH, SPLIT, MAGNET }

internal object TraceStudio {
    fun preview(r:TraceRaster,o:TraceOptions,split:Boolean):TracePreview{
        val mask=TraceMask.build(r.pixels,r.width,r.height,o)
        val colored=IntArray(mask.size){if(mask[it])0xB8FCDC22.toInt() else 0}
        val overlay=Bitmap.createBitmap(colored,r.width,r.height,Bitmap.Config.ARGB_8888)
        val loops=MaskContours.extract(mask,r.width,r.height,0.0,true)
        return TracePreview(r,o,mask,overlay,loops,if(split)MaskComponents.split(mask,r.width,r.height) else null)
    }
    fun outline(p:TracePreview,offset:Double,holes:Boolean,simplify:Double):CutOutline{
        require(offset.isFinite()&&offset in 0.0..50.0)
        val r=p.raster;val cells=ceil(offset/r.sampleMm)
        require(cells<=1000){"Offset grid is too large. Lower trace resolution or offset."}
        val margin=cells.toInt().coerceAtLeast(0)+2
        val w=r.width.toLong()+2L*margin;val h=r.height.toLong()+2L*margin
        require(w*h<=2_000_000){"Offset grid is too large. Lower trace resolution or offset."}
        val grid=BooleanArray((w*h).toInt())
        for(y in 0 until r.height)for(x in 0 until r.width)grid[(y+margin)*w.toInt()+x+margin]=p.mask[y*r.width+x]
        val loops=MaskContours.extract(grid,w.toInt(),h.toInt(),offset/r.sampleMm,holes)
            .map{TraceMask.simplify(it,simplify/r.sampleMm).map{q->DocPoint((q.x-margin)*r.sampleMm,(q.y-margin)*r.sampleMm)}}
        require(loops.isNotEmpty()){"No artwork selected. Adjust trace threshold, color or area."}
        return CutOutline(offset,r.sampleMm,loops)
    }
    /** Separate cropped components, retaining source-local coordinates and transformed placement. */
    fun split(assets:AssetStore,l:Layer,p:TracePreview,offset:Double,simplify:Double):List<Layer>{
        val r=p.raster;val islands=requireNotNull(p.islands){"Refresh the sticker preview"}
        require(islands.isNotEmpty()){"No selected artwork to detach"}
        val hash=requireNotNull(l.asset);val (w,h)=assets.imageSize(hash)
        val source=assets.decode(hash,w,h,whiteThreshold=l.whiteThreshold)
        try{
            return islands.mapIndexed{i,island->
                val sample=r.sampleMm
                val x0=floor(island.x*sample/l.width*w).toInt().coerceIn(0,w-1)
                val y0=floor(island.y*sample/l.height*h).toInt().coerceIn(0,h-1)
                val x1=ceil((island.x+island.width)*sample/l.width*w).toInt().coerceIn(x0+1,w)
                val y1=ceil((island.y+island.height)*sample/l.height*h).toInt().coerceIn(y0+1,h)
                val cw=x1-x0;val ch=y1-y0
                val result=Bitmap.createBitmap(cw,ch,Bitmap.Config.ARGB_8888)
                val generated=try{
                    val row=IntArray(cw)
                    for(y in 0 until ch){
                        source.getPixels(row,0,cw,x0,y+y0,cw,1)
                        val gy=floor((y+y0+.5)/h*l.height/sample).toInt()-island.y
                        for(x in 0 until cw){
                            val gx=floor((x+x0+.5)/w*l.width/sample).toInt()-island.x
                            if(gx !in 0 until island.width||gy !in 0 until island.height||!island.mask[gy*island.width+gx])row[x]=0
                        }
                        result.setPixels(row,0,cw,0,y,cw,1)
                    }
                    assets.storeGenerated(result)
                }finally{result.recycle()}
                val ox=x0.toDouble()/w*l.width;val oy=y0.toDouble()/h*l.height
                val nw=cw.toDouble()/w*l.width;val nh=ch.toDouble()/h*l.height
                val center=l.localToWorld(DocPoint(ox+nw/2,oy+nh/2))
                val cropped=p.copy(raster=r.copy(width=island.width,height=island.height),mask=island.mask)
                val cut=outline(cropped,offset,true,simplify)
                l.copy(id=java.util.UUID.randomUUID().toString(),name=l.name+" · "+(i+1),
                    x=center.x-nw/2,y=center.y-nh/2,width=nw,height=nh,asset=generated,whiteThreshold=0,
                    groupId=null,locked=false,visible=true,cut=cut.copy(loops=cut.loops.map{loop->loop.map{pt->
                        DocPoint(pt.x+island.x*sample-ox,pt.y+island.y*sample-oy)
                    }}))
            }
        }finally{source.recycle()}
    }
    fun detach(assets:AssetStore,l:Layer,p:TracePreview):String{
        val hash=requireNotNull(l.asset)
        val (w,h)=assets.imageSize(hash)
        val bitmap=assets.decode(hash,w,h,whiteThreshold=l.whiteThreshold)
        try{
            val source=if(bitmap.isMutable)bitmap else bitmap.copy(Bitmap.Config.ARGB_8888,true)
                ?: throw IllegalStateException("Unable to create editable bitmap")
            try{
                val row=IntArray(source.width);val r=p.raster
                for(y in 0 until source.height){
                    val yy=((y+0.5)/source.height*l.height/r.sampleMm).toInt().coerceIn(0,r.height-1)
                    source.getPixels(row,0,row.size,0,y,row.size,1)
                    for(x in row.indices){
                        val xx=((x+0.5)/source.width*l.width/r.sampleMm).toInt().coerceIn(0,r.width-1)
                        if(!p.mask[yy*r.width+xx])row[x]=0
                    }
                    source.setPixels(row,0,row.size,0,y,row.size,1)
                }
                return assets.storeGenerated(source)
            }finally{if(source!==bitmap)source.recycle()}
        }finally{bitmap.recycle()}
    }
}
private data class ImageFit(val left:Float,val top:Float,val w:Float,val h:Float){
    fun norm(p:Offset)=Point(((p.x-left)/w).toDouble().coerceIn(0.0,1.0),((p.y-top)/h).toDouble().coerceIn(0.0,1.0))
    fun point(p:Point,r:TraceRaster)=Offset(left+(p.x/r.width*w).toFloat(),top+(p.y/r.height*h).toFloat())
}
private fun fit(w:Float,h:Float,r:TraceRaster):ImageFit{
    val scale=min(w/r.width,h/r.height);val ww=r.width*scale;val hh=r.height*scale
    return ImageFit((w-ww)/2,(h-hh)/2,ww,hh)
}

@Composable
internal fun TraceStudioDialog(layer:Layer,renderer:StudioRenderer,onDismiss:()->Unit,initialSplit:Boolean=false,
                               onApply:(TracePreview,Double,Boolean,Double,TraceStyle,List<DocPoint>,Boolean)->Unit){
    var automatic by remember{mutableStateOf(layer.kind==ShapeKind.IMAGE)}
    var source by remember{mutableStateOf(if(layer.kind==ShapeKind.IMAGE&&!initialSplit)TraceSource.DARK_TONES else TraceSource.ALPHA)}
    var threshold by remember{mutableFloatStateOf(if(source==TraceSource.DARK_TONES)220f else 32f)}
    var tolerance by remember{mutableFloatStateOf(40f)}
    var picked by remember{mutableIntStateOf(0xFF000000.toInt())}
    var area by remember{mutableStateOf(TraceArea())}
    var selectingArea by remember{mutableStateOf(false)}
    var dragStart by remember{mutableStateOf<Point?>(null)}
    var single by remember{mutableStateOf(false)}
    var seed by remember{mutableStateOf<Point?>(null)}
    var speckles by remember{mutableFloatStateOf(2f)}
    var smooth by remember{mutableFloatStateOf(0f)}
    var edge by remember{mutableFloatStateOf(0f)}
    var resolution by remember{mutableIntStateOf(720)}
    var offset by remember{mutableStateOf((layer.cut?.offsetMm ?: 0.0).coerceIn(0.0,50.0).toString())}
    var simplify by remember{mutableFloatStateOf(0.10f)}
    var smoothPath by remember{mutableStateOf(false)}
    var style by remember{mutableStateOf(if(initialSplit&&layer.kind==ShapeKind.IMAGE)TraceStyle.SPLIT else TraceStyle.OUTER)}
    var anchors by remember{mutableStateOf(listOf<EdgeAnchor>())}
    var straight by remember{mutableStateOf(false)}
    var paths by remember{mutableStateOf(listOf<List<Point>>())}
    var error by remember{mutableStateOf("")}
    var raster by remember{mutableStateOf<TraceRaster?>(null)}
    var preview by remember{mutableStateOf<TracePreview?>(null)}
    val options=TraceOptions(source,threshold.roundToInt(),picked,tolerance.roundToInt(),area,
        speckles.roundToInt(),smooth.roundToInt(),edge.roundToInt(),seed?.x,seed?.y,single)
    LaunchedEffect(layer,resolution){
        raster=null;preview=null;error="";anchors=emptyList();paths=emptyList()
        try{raster=withContext(Dispatchers.IO){renderer.localRaster(layer,resolution)}}catch(t:CancellationException){throw t}catch(t:Exception){error=t.message ?: "Trace preview failed"}
        catch(_:OutOfMemoryError){error="Not enough memory for this preview"}
    }
    val splitting=style==TraceStyle.SPLIT
    LaunchedEffect(raster,options,automatic,splitting){
        val r=raster ?: return@LaunchedEffect
        preview=null;anchors=emptyList();paths=emptyList();error="";delay(85)
        if(automatic){
            val choice=withContext(Dispatchers.Default){TraceMask.auto(r.pixels,r.width,r.height)}
            if(choice!=source){source=choice;threshold=if(choice==TraceSource.ALPHA)32f else 238f;return@LaunchedEffect}
        }
        try{preview=withContext(Dispatchers.Default){TraceStudio.preview(r,options,splitting)}}catch(t:CancellationException){throw t}catch(t:Exception){error=t.message ?: "Trace preview failed"}
    }
    val previewHeight=(androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp*.26f).coerceIn(65f,225f).dp
    val ready=preview?.let{it.options==options&&it.raster===raster&&(it.islands!=null)==splitting&&maxOf(it.raster.width,it.raster.height) in resolution..resolution+1}==true
    val amount=offset.toDoubleOrNull()
    Dialog(onDismissRequest=onDismiss,properties=DialogProperties(usePlatformDefaultWidth=false)){
        Surface(Modifier.fillMaxWidth().fillMaxHeight(.94f).padding(horizontal=10.dp),shape=MaterialTheme.shapes.extraLarge){
            Column(Modifier.padding(13.dp),verticalArrangement=Arrangement.spacedBy(5.dp)){
                Row(verticalAlignment=Alignment.CenterVertically){Text("Trace studio",style=MaterialTheme.typography.titleLarge,modifier=Modifier.weight(1f));TextButton(onClick=onDismiss){Text("Close")}}
                Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(5.dp)){
                    if(layer.kind==ShapeKind.IMAGE)FilterChip(automatic&&style!=TraceStyle.MAGNET,{automatic=true;single=false;seed=null;if(style==TraceStyle.MAGNET)style=TraceStyle.OUTER},{Text("Auto")})
                    listOf(TraceSource.ALPHA to "Alpha",TraceSource.DARK_TONES to "Tone",TraceSource.COLOR to "Color").forEach{(s,n)->
                        FilterChip(selected=!automatic&&source==s&&style!=TraceStyle.MAGNET,onClick={automatic=false;source=s;if(style==TraceStyle.MAGNET)style=TraceStyle.OUTER;threshold=if(s==TraceSource.DARK_TONES)220f else 32f;single=false;seed=null},label={Text(n)})
                    }
                    FilterChip(selected=style==TraceStyle.MAGNET,onClick={style=TraceStyle.MAGNET;selectingArea=false;anchors=emptyList();paths=emptyList()},label={Text("Magnet")})
                }
                val r=raster
                val p=preview.takeIf{ready}
                if(r!=null){
                    val currentSelect by rememberUpdatedState(selectingArea);val currentStyle by rememberUpdatedState(style)
                    val currentSource by rememberUpdatedState(source);val currentSingle by rememberUpdatedState(single)
                    val currentPreview by rememberUpdatedState(p);val currentStraight by rememberUpdatedState(straight)
                    Canvas(Modifier.fillMaxWidth().height(previewHeight).background(Color(0xFFEAE6EF)).pointerInput(r){
                        awaitEachGesture{
                            val down=awaitFirstDown(requireUnconsumed=false)
                            val v=fit(size.width.toFloat(),size.height.toFloat(),r);val start=v.norm(down.position);down.consume()
                            var end=start
                            if(currentSelect)dragStart=start
                            try{
                                do{
                                    val event=awaitPointerEvent();val change=event.changes.firstOrNull{it.id==down.id} ?: break
                                    end=v.norm(change.position);change.consume()
                                    if(currentSelect)area=TraceArea(min(start.x,end.x),min(start.y,end.y),max(start.x,end.x),max(start.y,end.y))
                                }while(change.pressed)
                                if(currentSelect){selectingArea=false;if(abs(start.x-end.x)<.01||abs(start.y-end.y)<.01)area=TraceArea()}
                                else if(currentStyle==TraceStyle.MAGNET){
                                    val pp=currentPreview
                                    if(pp!=null){
                                        val point=Point(end.x*r.width,end.y*r.height)
                                        val next=MagnetTrace.snap(pp.loops,point,max(6.0,max(r.width,r.height)*.06))
                                        if(next==null)error="Tap closer to a yellow edge."
                                        else{
                                            val prev=anchors.lastOrNull()
                                            if(prev!=null)paths=paths+listOf(MagnetTrace.connect(pp.loops,prev,next,currentStraight))
                                            anchors=anchors+next;error=""
                                        }
                                    }
                                }else if(currentSource==TraceSource.COLOR || currentSingle){
                                    val x=(end.x*r.width).toInt().coerceIn(0,r.width-1);val y=(end.y*r.height).toInt().coerceIn(0,r.height-1)
                                    if(currentSource==TraceSource.COLOR)picked=r.pixels[y*r.width+x];seed=end
                                }
                            }finally{dragStart=null}
                        }
                    }){
                        val v=fit(size.width,size.height,r)
                        val origin=IntOffset(v.left.roundToInt(),v.top.roundToInt());val dims=IntSize(v.w.roundToInt().coerceAtLeast(1),v.h.roundToInt().coerceAtLeast(1))
                        drawRect(Color.White,Offset(v.left,v.top),Size(v.w,v.h))
                        drawImage(r.bitmap.asImageBitmap(),dstOffset=origin,dstSize=dims)
                        if(p!=null)drawImage(p.overlay.asImageBitmap(),dstOffset=origin,dstSize=dims)
                        p?.islands?.forEach{island->
                            drawRect(Color(0xFF087565),
                                Offset(v.left+island.x*v.w/r.width,v.top+island.y*v.h/r.height),
                                Size(island.width*v.w/r.width,island.height*v.h/r.height),
                                style=Stroke(1.5.dp.toPx()))
                        }
                        val a=area
                        drawRect(Color(0xFF7357C9),Offset(v.left+a.left.toFloat()*v.w,v.top+a.top.toFloat()*v.h),
                            Size((a.right-a.left).toFloat()*v.w,(a.bottom-a.top).toFloat()*v.h),style=Stroke(1.5.dp.toPx()))
                        for(path in paths)for(i in 1 until path.size)drawLine(Color(0xFFDE294E),v.point(path[i-1],r),v.point(path[i],r),2.dp.toPx())
                        for(anchor in anchors)drawCircle(Color(0xFFDE294E),3.dp.toPx(),v.point(anchor.point,r))
                    }
                } else Box(Modifier.fillMaxWidth().height(previewHeight),contentAlignment=Alignment.Center){CircularProgressIndicator()}
                Row(verticalAlignment=Alignment.CenterVertically){
                    OutlinedButton(onClick={selectingArea=!selectingArea},enabled=style!=TraceStyle.MAGNET){Text(if(selectingArea)"Drag area" else "Select area")}
                    TextButton(onClick={area=TraceArea();selectingArea=false}){Text("Full image")}
                    Spacer(Modifier.weight(1f));Text(if(ready)"Yellow = cut mask" else "Updating…",style=MaterialTheme.typography.labelSmall)
                }
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(2.dp)){
                    if(style==TraceStyle.MAGNET){
                        Text("Tap successive yellow edges. Shortest boundary walk joins anchors; enable straight for direct segments.",style=MaterialTheme.typography.bodySmall)
                        Row(verticalAlignment=Alignment.CenterVertically){Checkbox(straight,{straight=it});Text("Straight segments");Spacer(Modifier.weight(1f));TextButton(onClick={if(anchors.isNotEmpty())anchors=anchors.dropLast(1);if(paths.isNotEmpty())paths=paths.dropLast(1)}){Text("Undo point")}}
                        Text("${anchors.size} anchors · minimum 3 to close",style=MaterialTheme.typography.labelMedium)
                    }else{
                        Text(when {
                            p==null -> if(error.isBlank())"Updating mask…" else "Adjust the trace settings"
                            p.loops.isEmpty() -> "No artwork detected. Adjust the threshold."
                            p.islands!=null -> "${p.islands.size} stickers · originals retained"
                            else -> "Cut output"
                        },style=MaterialTheme.typography.titleSmall)
                        if(p!=null)Text("${p.loops.size} contours · ${"%.3f".format(p.raster.sampleMm)} mm per sample",style=MaterialTheme.typography.labelSmall)
                        Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(5.dp)){
                            FilterChip(style==TraceStyle.OUTER,{style=TraceStyle.OUTER},{Text("Outer")})
                            FilterChip(style==TraceStyle.ALL,{style=TraceStyle.ALL},{Text("All edges")})
                            if(layer.kind==ShapeKind.IMAGE){FilterChip(style==TraceStyle.DETACH,{style=TraceStyle.DETACH},{Text("Detach")});FilterChip(style==TraceStyle.SPLIT,{style=TraceStyle.SPLIT},{Text("Split stickers")})}
                        }
                        if(source==TraceSource.COLOR){
                            Row(verticalAlignment=Alignment.CenterVertically){Box(Modifier.size(25.dp).background(Color(picked)));Text("Tap preview to pick color",Modifier.padding(start=8.dp))}
                            Text("Color tolerance ${tolerance.roundToInt()}");Slider(tolerance,{tolerance=it},valueRange=0f..255f)
                            Row(verticalAlignment=Alignment.CenterVertically){Checkbox(single,{single=it});Text("Single connected area (tap seed)")}
                        }else{
                            Text(if(source==TraceSource.ALPHA)"Alpha threshold ${threshold.roundToInt()}" else "Dark tone threshold ${threshold.roundToInt()}")
                            Slider(threshold,{threshold=it},valueRange=1f..255f)
                        }
                        Text("Despeckle: remove regions below ${speckles.roundToInt()} pixels");Slider(speckles,{speckles=it},valueRange=0f..150f,steps=29)
                        Text("Low pass / mask smoothing ${smooth.roundToInt()}");Slider(smooth,{smooth=it},valueRange=0f..4f,steps=3)
                        Text("High pass / inner edge band ${edge.roundToInt()}");Slider(edge,{edge=it},valueRange=0f..4f,steps=3)
                        Text("Trace resolution")
                        Row(horizontalArrangement=Arrangement.spacedBy(5.dp)){listOf(360,720,1200).forEach{v->FilterChip(resolution==v,{resolution=v},{Text("$v px")})}}
                        Text("Simplify tolerance ${"%.2f".format(simplify)} mm");Slider(simplify,{simplify=it},valueRange=0f..0.5f)
                        OutlinedTextField(offset,{offset=it},label={Text("Offset mm (0–50)")},singleLine=true,modifier=Modifier.fillMaxWidth())
                        Row(verticalAlignment=Alignment.CenterVertically){Checkbox(smoothPath,{smoothPath=it});Text("Smooth cut curves")}
                        Text("Detach keeps the original hidden. Use Alpha for transparent art or Tone for a white background.",style=MaterialTheme.typography.bodySmall)
                    }
                    if(error.isNotEmpty())Text(error,color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall)
                }
                Button(onClick={
                    val pp=preview ?: return@Button
                    if(pp.loops.isEmpty()){error="No artwork selected. Adjust the threshold.";return@Button}
                    if(style==TraceStyle.MAGNET){
                        val last=anchors.last();val first=anchors.first()
                        val closing=MagnetTrace.connect(pp.loops,last,first,straight)
                        val raw=(paths.flatten()+closing).map{DocPoint(it.x*pp.raster.sampleMm,it.y*pp.raster.sampleMm)}
                        val pts=raw.filterIndexed{idx,pt->idx==0||pt!=raw[idx-1]}
                        val area2=pts.indices.sumOf{i->val a=pts[i];val b=pts[(i+1)%pts.size];a.x*b.y-b.x*a.y}
                        if(pts.size<3||abs(area2)<.01){error="Select a non-degenerate closed contour.";return@Button}
                        onApply(pp,0.0,false,0.0,style,pts,false)
                    }else onApply(pp,amount ?: 0.0,style==TraceStyle.ALL,simplify.toDouble(),style,emptyList(),smoothPath)
                },enabled=ready&&preview?.loops?.isNotEmpty()==true&&(if(style==TraceStyle.MAGNET)anchors.size>=3 else amount!=null&&amount.isFinite()&&amount in 0.0..50.0),
                    modifier=Modifier.fillMaxWidth()){Text(when(style){TraceStyle.DETACH->"Detach selected artwork";TraceStyle.SPLIT->"Detach individual stickers";TraceStyle.MAGNET->"Close magnetic path";else->"Generate cut path"})}
            }
        }
    }
}
