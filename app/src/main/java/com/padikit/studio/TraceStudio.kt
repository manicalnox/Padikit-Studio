package com.padikit.studio

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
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
        val islands=if(split)MaskComponents.split(mask,r.width,r.height) else null
        val colored=IntArray(mask.size){if(mask[it])0xB8FCDC22.toInt() else 0}
        val overlay=Bitmap.createBitmap(colored,r.width,r.height,Bitmap.Config.ARGB_8888)
        val loops=MaskContours.extract(mask,r.width,r.height,0.0,true)
        return TracePreview(r,o,mask,overlay,loops,islands)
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
                    x=center.x-nw/2,y=center.y-nh/2,width=nw,height=nh,look=l.look.copy(frame="None"),asset=generated,whiteThreshold=0,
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
private fun fit(w:Float,h:Float,r:TraceRaster,zoom:Float=1f,pan:Offset=Offset.Zero):ImageFit{
    val scale=min(w/r.width,h/r.height)*zoom;val ww=r.width*scale;val hh=r.height*scale
    return ImageFit((w-ww)/2+pan.x,(h-hh)/2+pan.y,ww,hh)
}

@Composable
internal fun TraceStudioDialog(layer:Layer,renderer:StudioRenderer,onDismiss:()->Unit,initialSplit:Boolean=false,
                               onApply:(TracePreview,Double,Boolean,Double,TraceStyle,List<DocPoint>,Boolean,Boolean)->Unit){
    var automatic by remember{mutableStateOf(layer.kind==ShapeKind.IMAGE)}
    var source by remember{mutableStateOf(if(layer.kind==ShapeKind.IMAGE&&!initialSplit)TraceSource.DARK_TONES else TraceSource.ALPHA)}
    var threshold by remember{mutableFloatStateOf(if(source==TraceSource.DARK_TONES)220f else 32f)}
    var tolerance by remember{mutableFloatStateOf(40f)}
    var picked by remember{mutableIntStateOf(0xFF000000.toInt())}
    var area by remember{mutableStateOf(TraceArea())}
    var selectingArea by remember{mutableStateOf(false)}
    var outlineView by remember{mutableStateOf(false)}
    var penOnly by remember{mutableStateOf(false)}
    var preserve by remember{mutableStateOf(false)}
    var independent by remember{mutableStateOf(false)}
    var zoom by remember{mutableFloatStateOf(1f)}
    var pan by remember{mutableStateOf(Offset.Zero)}
    var page by remember{mutableIntStateOf(0)}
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
    val detaching=style==TraceStyle.SPLIT||style==TraceStyle.DETACH
    val options=TraceOptions(source,threshold.roundToInt(),picked,tolerance.roundToInt(),area,
        speckles.roundToInt(),smooth.roundToInt(),edge.roundToInt(),seed?.x,seed?.y,single,style==TraceStyle.OUTER||detaching&&preserve)
    LaunchedEffect(layer,resolution){
        raster=null;preview=null;error="";anchors=emptyList();paths=emptyList()
        try{raster=withContext(Dispatchers.IO){renderer.localRaster(layer,resolution)}}catch(t:CancellationException){throw t}catch(t:Exception){error=t.message ?: "Trace preview failed"}
        catch(_:OutOfMemoryError){error="Not enough memory for this preview"}
    }
    val splitting=style==TraceStyle.SPLIT
    LaunchedEffect(raster,options,automatic,splitting){
        val r=raster ?: return@LaunchedEffect
        anchors=emptyList();paths=emptyList();error="";delay(75)
        if(automatic){
            val choice=withContext(Dispatchers.Default){TraceMask.auto(r.pixels,r.width,r.height)}
            if(choice!=source){source=choice;threshold=if(choice==TraceSource.ALPHA)32f else 238f;return@LaunchedEffect}
        }
        try{preview=withContext(Dispatchers.Default){TraceStudio.preview(r,options,splitting)}}catch(t:CancellationException){throw t}catch(t:Exception){error=t.message ?: "Trace preview failed"}
        catch(_:OutOfMemoryError){preview=null;error="Reduce scale or select a smaller trace area."}
    }
    val ready=preview?.let{it.options==options&&it.raster===raster&&(it.islands!=null)==splitting&&maxOf(it.raster.width,it.raster.height) in resolution..resolution+1}==true
    val amount=offset.replace(',','.').toDoubleOrNull()
    val c=MaterialTheme.colorScheme
    val r=raster
    val p=preview.takeIf{ready}
    val magnetic=style==TraceStyle.MAGNET
    val action=when(style){
        TraceStyle.ALL->"Trace"
        TraceStyle.OUTER->"Trace Outer Edge"
        TraceStyle.DETACH,TraceStyle.SPLIT->"Trace and Detach"
        TraceStyle.MAGNET->"Close magnetic path"
    }
    val status=when{
        error.isNotEmpty()->error
        selectingArea->if(penOnly)"Draw a box with your pen" else "Drag across the artwork"
        p==null->"Updating preview…"
        p.loops.isEmpty()->"No match · adjust detection"
        magnetic->"${anchors.size} anchors · need 3"
        p.islands!=null->"${p.islands.size} stickers"
        p.loops.size==1->"1 contour"
        else->"${p.loops.size} contours"
    }
    fun choose(next:TraceStyle){
        style=next;selectingArea=false;error="";anchors=emptyList();paths=emptyList()
    }
    val viewport:@Composable (Modifier)->Unit={modifier->
        Column(modifier){
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                FlowPill("Solid fill",!outlineView){outlineView=false}
                Spacer(Modifier.width(4.dp))
                FlowPill("Outline",outlineView){outlineView=true}
                Spacer(Modifier.weight(1f))
                TextButton(onClick={zoom=1f;pan=Offset.Zero}){Text("Fit · ${(zoom*100).roundToInt()}%")}
            }
            val frame=Modifier.fillMaxWidth().weight(1f).clip(MaterialTheme.shapes.large)
                .background(flowCanvasColor).semantics{contentDescription="Trace preview"}

                if(r!=null){
                    val currentSelect by rememberUpdatedState(selectingArea);val currentStyle by rememberUpdatedState(style)
                    val currentSource by rememberUpdatedState(source);val currentSingle by rememberUpdatedState(single)
                    val currentPreview by rememberUpdatedState(p);val currentStraight by rememberUpdatedState(straight)
                    val shown=preview?.takeIf{it.raster===r && (ready||error.isEmpty()) && it.options.area==area}
                    Canvas(frame.pointerInput(r,penOnly){
                        awaitEachGesture{
                            val down=awaitFirstDown(requireUnconsumed=false)
                            val ww=size.width.toFloat();val hh=size.height.toFloat()
                            val v=fit(ww,hh,r,zoom,pan)
                            val start=v.norm(down.position)
                            var end=start
                            var moving=penOnly&&down.type!=PointerType.Stylus
                            val initialArea=area
                            down.consume()
                            do{
                                val event=awaitPointerEvent()
                                val change=event.changes.firstOrNull{it.id==down.id} ?: break
                                if(event.changes.size>1 && !(penOnly&&down.type==PointerType.Stylus))moving=true
                                if(moving){
                                    if(currentSelect)area=initialArea
                                    val scale=(zoom*event.calculateZoom()).coerceIn(1f,8f)
                                    val focus=event.calculateCentroid(useCurrent=false)
                                    if(focus!=Offset.Unspecified){
                                        val centered=focus-Offset(ww/2,hh/2)
                                        val next=centered+(pan-centered)*(scale/zoom)+event.calculatePan()
                                        val base=fit(ww,hh,r)
                                        val mx=max(0f,(base.w*scale-ww)/2);val my=max(0f,(base.h*scale-hh)/2)
                                        pan=Offset(next.x.coerceIn(-mx,mx),next.y.coerceIn(-my,my))
                                        zoom=scale
                                    }
                                }else{
                                    end=v.norm(change.position)
                                    if(currentSelect)area=TraceArea(min(start.x,end.x),min(start.y,end.y),max(start.x,end.x),max(start.y,end.y))
                                }
                                event.changes.forEach{it.consume()}
                            }while(change.pressed)
                            if(!moving){
                                if(currentSelect){selectingArea=false;if(abs(start.x-end.x)<.001||abs(start.y-end.y)<.001)area=initialArea}
                                else if(currentStyle==TraceStyle.MAGNET){
                                    val pp=currentPreview
                                    if(pp!=null){
                                        val point=Point(end.x*r.width,end.y*r.height)
                                        val next=MagnetTrace.snap(pp.loops,point,max(2.0,18.dp.toPx().toDouble()*r.width/v.w))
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
                            }
                        }
                    }){
                        val v=fit(size.width,size.height,r,zoom,pan)
                        val origin=IntOffset(v.left.roundToInt(),v.top.roundToInt());val dims=IntSize(v.w.roundToInt().coerceAtLeast(1),v.h.roundToInt().coerceAtLeast(1))
                        drawRect(Color.White,Offset(v.left,v.top),Size(v.w,v.h))
                        drawImage(r.bitmap.asImageBitmap(),dstOffset=origin,dstSize=dims)
                        val a=area
                        val corner=Offset(v.left+a.left.toFloat()*v.w,v.top+a.top.toFloat()*v.h)
                        val extent=Size((a.right-a.left).toFloat()*v.w,(a.bottom-a.top).toFloat()*v.h)
                        drawRect(Color(0x66231934),corner,extent)
                        if(shown!=null){
                            if(!outlineView)drawImage(shown.overlay.asImageBitmap(),dstOffset=origin,dstSize=dims)
                            else{
                                val lines=Path()
                                for(ring in shown.loops){
                                    ring.forEachIndexed{i,pt->
                                        val xy=v.point(pt,r)
                                        if(i==0)lines.moveTo(xy.x,xy.y) else lines.lineTo(xy.x,xy.y)
                                    }
                                    lines.close()
                                }
                                drawPath(lines,Color(0x99000000),style=Stroke(2.7.dp.toPx()))
                                drawPath(lines,Color(0xFFFFEA38),style=Stroke(1.5.dp.toPx()))
                            }
                        }
                        p?.islands?.forEach{island->
                            drawRect(Color(0xFF087565),
                                Offset(v.left+island.x*v.w/r.width,v.top+island.y*v.h/r.height),
                                Size(island.width*v.w/r.width,island.height*v.h/r.height),
                                style=Stroke(1.5.dp.toPx()))
                        }
                        if(area!=TraceArea()||selectingArea)drawRect(Color(0xFF7357C9),Offset(v.left+a.left.toFloat()*v.w,v.top+a.top.toFloat()*v.h),
                            Size((a.right-a.left).toFloat()*v.w,(a.bottom-a.top).toFloat()*v.h),style=Stroke(1.5.dp.toPx()))
                        for(path in paths)for(i in 1 until path.size)drawLine(Color(0xFFDE294E),v.point(path[i-1],r),v.point(path[i],r),2.dp.toPx())
                        for(anchor in anchors)drawCircle(Color(0xFFDE294E),3.dp.toPx(),v.point(anchor.point,r))
                    }
                }else Box(frame,contentAlignment=Alignment.Center){if(error.isEmpty())CircularProgressIndicator()}
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                FlowPill(if(selectingArea)"Drag area" else "Select area",selectingArea,!magnetic){selectingArea=!selectingArea}
                TextButton(onClick={area=TraceArea();selectingArea=false}){Text("Clear")}
                Spacer(Modifier.weight(1f))
                FlowPill("Pen only",penOnly){penOnly=!penOnly}
            }
        }
    }
    val controls:@Composable (Modifier)->Unit={modifier->
        Column(modifier){
            Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(c.surfaceVariant).padding(3.dp)){
                listOf("Trace style","Detection","Filters").forEachIndexed{i,title->
                    Surface(onClick={page=i},modifier=Modifier.weight(1f),shape=MaterialTheme.shapes.medium,
                        color=if(page==i)c.primary else Color.Transparent,
                        contentColor=if(page==i)c.onPrimary else c.onSurfaceVariant){
                        Box(Modifier.heightIn(min=42.dp),contentAlignment=Alignment.Center){
                            Text(title,style=MaterialTheme.typography.labelMedium,fontWeight=FontWeight.Bold)
                        }
                    }
                }
            }
            key(page){
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top=6.dp),
                    verticalArrangement=Arrangement.spacedBy(4.dp)){
                    when(page){
                        0->{
                            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp)){
                                val items=buildList{
                                    add(TraceStyle.ALL to "Trace")
                                    add(TraceStyle.OUTER to "Outer edge")
                                    if(layer.kind==ShapeKind.IMAGE)add(TraceStyle.SPLIT to "Detach")
                                    add(TraceStyle.MAGNET to "Magnet")
                                }
                                items.forEach{(item,title)->
                                    val active=if(item==TraceStyle.SPLIT)detaching else style==item
                                    OutlinedButton(onClick={if(!active)choose(item)},modifier=Modifier.weight(1f),
                                        contentPadding=PaddingValues(2.dp),
                                        colors=ButtonDefaults.outlinedButtonColors(containerColor=if(active)c.primary else Color.Transparent,
                                            contentColor=if(active)c.onPrimary else c.primary)){
                                        Text(title,style=MaterialTheme.typography.labelMedium)
                                    }
                                }
                            }
                            Text(when(style){
                                TraceStyle.ALL->"Follow outer and inner edges, including holes."
                                TraceStyle.OUTER->"Cut around each silhouette. Skip internal details."
                                TraceStyle.DETACH->"Keep selected pixels together. Hide the original."
                                TraceStyle.SPLIT->"Move each green box separately. Hide the original."
                                TraceStyle.MAGNET->"Tap along yellow edges to place at least three anchors."
                            },style=MaterialTheme.typography.bodySmall,color=c.onSurfaceVariant)
                            if(detaching){
                                TraceCheck("Separate stickers",splitting){choose(if(it)TraceStyle.SPLIT else TraceStyle.DETACH)}
                                TraceCheck("Keep enclosed details",preserve){preserve=it}
                            }else{
                                TraceCheck("Independent cut layer",independent){independent=it}
                                if(layer.cut!=null)Text(if(independent)"Existing cuts stay active. Check for overlapping lines." else "Replaces the existing cut. Undo restores it.",
                                    style=MaterialTheme.typography.bodySmall,color=c.primary)
                            }
                            if(magnetic){
                                TraceCheck("Straight segments",straight){straight=it}
                                TextButton(onClick={if(anchors.isNotEmpty())anchors=anchors.dropLast(1);if(paths.isNotEmpty())paths=paths.dropLast(1)}){Text("Undo point")}
                            }else Text("Pinch to zoom. Use Detection to adjust yellow areas.",style=MaterialTheme.typography.bodySmall,color=c.onSurfaceVariant)
                        }
                        1->{
                            Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(4.dp)){
                                if(layer.kind==ShapeKind.IMAGE)FlowPill("Auto",automatic){automatic=true;single=false;seed=null}
                                listOf(TraceSource.ALPHA to "Alpha",TraceSource.DARK_TONES to "Tone",TraceSource.COLOR to "Color").forEach{(s,n)->
                                    FlowPill(n,!automatic&&source==s){
                                        automatic=false;source=s;threshold=if(s==TraceSource.DARK_TONES)220f else 32f;single=false;seed=null
                                    }
                                }
                            }
                            if(source==TraceSource.COLOR){
                                Row(verticalAlignment=Alignment.CenterVertically){
                                    Box(Modifier.size(20.dp).background(Color(picked)))
                                    Text(if(magnetic)"Choose Trace to pick a color" else "Tap the preview to pick a color",Modifier.padding(start=8.dp),style=MaterialTheme.typography.bodySmall)
                                }
                                TraceSlider("Color tolerance",tolerance,0f..255f){tolerance=it}
                                TraceCheck("One connected area",single){single=it}
                            }else{
                                TraceSlider(if(source==TraceSource.ALPHA)"Alpha threshold" else "Tone threshold",threshold,1f..255f){threshold=it}
                                Text(if(source==TraceSource.ALPHA)"Higher values exclude translucent pixels." else "Raise to include lighter colors on white.",
                                    style=MaterialTheme.typography.bodySmall,color=c.onSurfaceVariant)
                            }
                            TraceSlider("Despeckle · px",speckles,0f..150f){speckles=it}
                        }
                        else->{
                            Text("Scale · longest side",style=MaterialTheme.typography.labelMedium)
                            Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(5.dp)){
                                listOf(360,720,1200).forEach{v->FlowPill("$v px",resolution==v){resolution=v}}
                            }
                            TraceSlider("Low pass · smoothing",smooth,0f..4f,3){smooth=it}
                            TraceSlider("High pass · edge band",edge,0f..4f,3){edge=it}
                            if(!magnetic){
                                Text("Simplify · ${"%.2f".format(simplify)} mm",style=MaterialTheme.typography.labelMedium)
                                Slider(simplify,{simplify=it},valueRange=0f..0.5f)
                                OutlinedTextField(offset,{offset=it},label={Text("Offset mm (0–50)")},singleLine=true,modifier=Modifier.fillMaxWidth())
                                TraceCheck("Smooth cut curves",smoothPath){smoothPath=it}
                                Text("Offset and curve adjustments apply after tracing.",style=MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
            val invalid=!magnetic&&(amount==null||!amount.isFinite()||amount !in 0.0..50.0)
            Text(if(invalid)"Enter an offset from 0 to 50 mm" else status,
                modifier=Modifier.padding(vertical=5.dp),style=MaterialTheme.typography.labelMedium,
                color=if(invalid||error.isNotEmpty())c.error else c.primary,maxLines=3,overflow=TextOverflow.Ellipsis)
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
                        onApply(pp,0.0,false,0.0,style,pts,false,independent)
                    }else onApply(pp,amount ?: 0.0,style==TraceStyle.ALL,simplify.toDouble(),style,emptyList(),smoothPath,independent&&!detaching)
                },enabled=!selectingArea&&ready&&preview?.loops?.isNotEmpty()==true&&(if(style==TraceStyle.MAGNET)anchors.size>=3 else amount!=null&&amount.isFinite()&&amount in 0.0..50.0),
                    modifier=Modifier.fillMaxWidth().heightIn(min=48.dp)){Text(action)}
        }
    }
    Dialog(onDismissRequest=onDismiss,properties=DialogProperties(usePlatformDefaultWidth=false)){
        Surface(Modifier.fillMaxSize().systemBarsPadding().imePadding().padding(start=6.dp,end=6.dp,top=6.dp,bottom=32.dp),shape=MaterialTheme.shapes.extraLarge){
            Column(Modifier.padding(horizontal=14.dp,vertical=8.dp)){
                Row(verticalAlignment=Alignment.CenterVertically){
                    FlowIcon(R.drawable.cf_trace,null,Modifier.size(24.dp),c.primary)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)){
                        Text("Trace Studio",style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold)
                        Text(layer.name,maxLines=1,overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.labelSmall,color=c.onSurfaceVariant)
                    }
                    FlowIconButton(R.drawable.cf_close,"Close trace",onDismiss)
                }
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()){
                    val availableHeight=maxHeight
                    if(maxWidth>=660.dp){
                        Row(Modifier.fillMaxSize(),horizontalArrangement=Arrangement.spacedBy(16.dp)){
                            viewport(Modifier.weight(1f).fillMaxHeight())
                            controls(Modifier.width(330.dp).fillMaxHeight())
                        }
                    }else{
                        Column(Modifier.fillMaxSize()){
                            if(availableHeight>330.dp)viewport(Modifier.weight(1f).fillMaxWidth())
                            controls(Modifier.weight(if(availableHeight<560.dp)1.32f else 1.08f).fillMaxWidth())
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TraceSlider(title:String,value:Float,range:ClosedFloatingPointRange<Float>,steps:Int=0,change:(Float)->Unit){
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
        Text(title,Modifier.weight(1f),style=MaterialTheme.typography.labelMedium)
        Text(value.roundToInt().toString(),color=MaterialTheme.colorScheme.primary,style=MaterialTheme.typography.labelLarge)
    }
    Slider(value,change,valueRange=range,steps=steps)
}

@Composable
private fun TraceCheck(title:String,value:Boolean,change:(Boolean)->Unit){
    Surface(onClick={change(!value)},shape=MaterialTheme.shapes.medium,color=MaterialTheme.colorScheme.surfaceVariant.copy(alpha=.45f)){
        Row(Modifier.fillMaxWidth().heightIn(min=46.dp).padding(horizontal=12.dp),verticalAlignment=Alignment.CenterVertically){
            Text(title,Modifier.weight(1f),style=MaterialTheme.typography.bodyMedium)
            Checkbox(value,onCheckedChange=null)
        }
    }
}
