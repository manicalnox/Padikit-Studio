package com.padikit.studio

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.padikit.core.*
import kotlinx.coroutines.*
import kotlin.math.roundToInt

@Composable
private fun Dial(title:String,value:Int,range:IntRange=-100..100,change:(Int)->Unit){
    Row(verticalAlignment=Alignment.CenterVertically){
        Text(title,Modifier.width(90.dp),style=MaterialTheme.typography.labelMedium)
        Slider(value.toFloat(),{change(it.roundToInt())},Modifier.weight(1f),
            valueRange=range.first.toFloat()..range.last.toFloat())
        Text("$value",Modifier.width(38.dp),style=MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun Proof(doc:StudioDocument,renderer:StudioRenderer,mod:Modifier,paths:Boolean=false,progress:Float?=null){
    val lines=remember(doc,progress!=null){
        if(progress==null)emptyList() else doc.layers.filter{it.visible}.flatMap{l->
            l.cut?.let{cut->cut.flattened().flatMapIndexed{i,ring->
                (if(i in cut.open)ring else ring+ring.first()).map{l.localToWorld(it)}.zipWithNext()
            }}?:emptyList()
        }
    }
    Canvas(mod.clipToBounds().background(flowCanvasColor)){
        val scale=minOf(size.width/doc.canvas.widthMm(),size.height/doc.canvas.heightMm())*.93
        val x=(size.width-doc.canvas.widthMm()*scale).toFloat()/2
        val y=(size.height-doc.canvas.heightMm()*scale).toFloat()/2
        drawRect(Color.White,Offset(x,y),androidx.compose.ui.geometry.Size(size.width-2*x,size.height-2*y))
        val c=drawContext.canvas.nativeCanvas
        c.save()
        try{
            c.translate(x,y);c.scale(scale.toFloat(),scale.toFloat())
            renderer.drawDocument(c,doc,scale,true,true,paths)
        }finally{c.restore()}
        if(progress!=null){
            fun xy(p:DocPoint)=Offset(x+(p.x*scale).toFloat(),y+(p.y*scale).toFloat())
            val count=(lines.size*progress).roundToInt().coerceIn(0,lines.size)
            for(i in 0 until count)drawLine(Color(0xFF009E86),xy(lines[i].first),xy(lines[i].second),2.dp.toPx())
            if(count>0)drawCircle(Color(0xFF4027BB),5.dp.toPx(),xy(lines[count-1].second))
        }
    }
}

@Composable
internal fun DesignProof(doc:StudioDocument,renderer:StudioRenderer,layer:Layer?,simulation:Boolean,
                         close:()->Unit,apply:(Layer)->Unit){
    var draft by remember(layer){mutableStateOf(layer)}
    var preset by remember{mutableStateOf<Look?>(null)}
    var strength by remember{mutableIntStateOf(100)}
    var before by remember{mutableStateOf(false)}
    var progress by remember{mutableFloatStateOf(0f)}
    var playing by remember{mutableStateOf(simulation)}
    LaunchedEffect(playing){
        if(playing){
            if(progress>=1f)progress=0f
            while(progress<1f){delay(32);progress=(progress+.005f).coerceAtMost(1f)}
            playing=false
        }
    }
    val l=draft
    val preview=remember(l,before,doc){if(l==null||before)doc else doc.setLayer(l)}
    Dialog(close,properties=DialogProperties(usePlatformDefaultWidth=false)){
        Surface(Modifier.fillMaxSize()){
            Column(Modifier.safeDrawingPadding()){
                Row(Modifier.fillMaxWidth().padding(horizontal=10.dp),verticalAlignment=Alignment.CenterVertically){
                    TextButton(onClick=close){Text(if(l==null)"Close" else "Cancel")}
                    Text(when{simulation->"Cut preview";l==null->"Page ${doc.page+1}";before->"Original";else->"Edit style"},
                        Modifier.weight(1f),style=MaterialTheme.typography.titleMedium)
                    if(l!=null){
                        FlowPill("Before",before){before=!before}
                        TextButton(onClick={apply(l)}){Text("Apply")}
                    }
                }
                Proof(preview,renderer,Modifier.weight(1f).fillMaxWidth(),simulation,if(simulation)progress else null)
                if(simulation)Column(Modifier.padding(horizontal=16.dp)){
                    FlowEmpty("Path order · green shows travel along cuts. No machine commands.")
                    Row(verticalAlignment=Alignment.CenterVertically){
                        FlowPill(if(playing)"Pause" else "Play"){playing=!playing}
                        Slider(progress,{playing=false;progress=it},Modifier.weight(1f))
                        Text("${(progress*100).roundToInt()}%")
                    }
                }
                if(l!=null && layer!=null){
                    val look=l.look
                    fun update(v:Look){
                        val reshape=v.frame!=layer.look.frame||v.effect!=layer.look.effect||v.tracking!=layer.look.tracking
                        draft=l.copy(look=v,cut=if(reshape)null else layer.cut);before=false
                    }
                    Column(Modifier.fillMaxHeight(.45f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal=16.dp)){
                        if(layer.cut!=null&&l.cut==null)Text("Shape changed. Apply clears this cut. Trace again.",color=MaterialTheme.colorScheme.error)
                        if(l.kind==ShapeKind.IMAGE){
                            FlowActions{
                                listOf("Original" to Look(),"Vivid" to Look(4,14,35,0),"Paper" to Look(12,25,-100,0),
                                    "Sunset" to Look(6,9,12,34),"Ice" to Look(8,8,-15,-30)).forEach{(name,v)->
                                    FlowPill(name,preset==v){
                                        preset=if(name=="Original")null else v;strength=100
                                        update(v.copy(frame=look.frame,bleed=look.bleed))
                                    }
                                }
                            }
                            preset?.let{v->
                                Dial("Strength %",strength,0..100){n->
                                    strength=n
                                    update(look.copy(light=v.light*n/100,contrast=v.contrast*n/100,
                                        saturation=v.saturation*n/100,warmth=v.warmth*n/100))
                                }
                            }
                            FlowActions{Look.frames.forEach{f->FlowPill(f,look.frame==f){update(look.copy(frame=f))}}}
                            Dial("Brightness",look.light){preset=null;update(look.copy(light=it))}
                            Dial("Contrast",look.contrast){preset=null;update(look.copy(contrast=it))}
                            Dial("Saturation",look.saturation){preset=null;update(look.copy(saturation=it))}
                            Dial("Warmth",look.warmth){preset=null;update(look.copy(warmth=it))}
                            Dial("Bleed ×0.1 mm",look.bleed,0..50){update(look.copy(bleed=it))}
                            FlowEmpty("${look.bleed/10.0} mm per edge · expands the photo frame. Cut lines stay fixed.")
                        }
                        if(l.kind==ShapeKind.TEXT){
                            FlowActions{Look.effects.forEach{v->FlowPill(v,look.effect==v){update(look.copy(effect=v))}}}
                            Dial("Tracking",look.tracking,-5..30){update(look.copy(tracking=it))}
                            FlowActions{
                                listOf(0xFF141423,0xFFFFFFFF,0xFFFFDE59,0xFF6D50DD,0xFFD64772).forEach{ink->
                                    Surface(onClick={draft=l.copy(borderArgb=ink);before=false},modifier=Modifier.size(40.dp),
                                        color=Color(ink.toInt()),shape=RoundedCornerShape(20.dp),
                                        border=BorderStroke(2.dp,if(l.borderArgb==ink)MaterialTheme.colorScheme.primary else flowLine)){}
                                }
                            }
                            FlowEmpty("Effect color also sets the printed border.")
                        }
                        Dial("Opacity %",(l.opacity*100).roundToInt(),0..100){draft=l.copy(opacity=it/100.0);before=false}
                        TextButton(onClick={draft=layer;before=false;preset=null}){Text("Reset changes")}
                    }
                }
            }
        }
    }
}

@Composable
internal fun StackHandle(layer:Layer,doc:StudioDocument,commit:(StudioDocument)->Unit){
    var dy by remember(layer.id){mutableFloatStateOf(0f)}
    val step=with(androidx.compose.ui.platform.LocalDensity.current){54.dp.toPx()}
    Text(if(dy==0f)"☰" else "${(-dy/step).roundToInt()}",
        Modifier.pointerInput(doc,layer.id){
            if(!layer.locked)detectDragGesturesAfterLongPress(onDragEnd={
                val items=doc.layers.toMutableList()
                val i=items.indexOf(layer)
                val target=(i-(dy/step).roundToInt()).coerceIn(items.indices)
                dy=0f
                if(i>=0&&i!=target){items.add(target,items.removeAt(i));commit(doc.copy(layers=items))}
            },onDragCancel={dy=0f}){change,delta->change.consume();dy+=delta.y}
        }.padding(10.dp),color=if(layer.locked)MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.primary)
}

@Composable
internal fun LiveOffset(l:Layer,renderer:StudioRenderer,amount:Double?,threshold:Int,holes:Boolean){
    var cut by remember{mutableStateOf<CutOutline?>(null)}
    var status by remember{mutableStateOf("")}
    LaunchedEffect(l,amount,threshold,holes){
        cut=null
        if(amount==null||amount !in 0.0..50.0){status="Enter 0–50 mm";return@LaunchedEffect}
        status="Rendering…";delay(200)
        val result=withContext(Dispatchers.Default){runCatching{renderer.quickOutline(l,amount,threshold,holes)}}
        cut=result.getOrNull();status=result.exceptionOrNull()?.message?:""
    }
    val outline=cut
    if(outline==null)FlowEmpty(status) else {
        val item=l.copy(cut=outline,visible=true)
        val b=item.productionBounds()
        val page=runCatching{CanvasSpec(b.width+6,b.height+6,UnitOfMeasure.MM)}.getOrNull()
        if(page==null){FlowEmpty("Artwork too large for preview");return}
        Proof(StudioDocument(page,listOf(item.copy(x=3-b.left,y=3-b.top))),renderer,Modifier.fillMaxWidth().height(152.dp),true)
    }
}

@Composable
internal fun PageDesk(doc:StudioDocument,id:String,layer:Layer?,close:()->Unit,
                      change:(StudioDocument)->Unit,restore:(StudioDocument)->Unit,
                      insert:(Layer)->Unit,action:(String)->Unit){
    val context=LocalContext.current
    val versions=remember{context.getSharedPreferences("versions-$id",0)}
    val kit=remember{context.getSharedPreferences("brand-shelf",0)}
    var saved by remember{mutableStateOf(versions.all.keys.sortedDescending())}
    var styles by remember{mutableStateOf(kit.all.keys.sortedDescending())}
    var notice by remember{mutableStateOf("")}
    val pages=remember(doc){doc.pages()}
    var section by remember{mutableStateOf("Pages")}
    AlertDialog(onDismissRequest=close,title={Text("Project studio")},text={
        Column(verticalArrangement=Arrangement.spacedBy(9.dp)){
            listOf(listOf("Pages","Brand kit"),listOf("Versions","Print")).forEach{row->
                FlowActions{row.forEach{s->FlowPill(s,s==section){section=s;notice=""}}}
            }
            if(notice.isNotBlank())FlowEmpty(notice)
            Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(6.dp)){
                when(section){
                    "Pages"->{
                        FlowActions{
                            FlowPill("+ Blank"){change((pages+StudioDocument(doc.canvas)).atPage(pages.size))}
                            FlowPill("Duplicate"){change((pages+pages[doc.page]).atPage(pages.size))}
                            FlowPill("Delete",enabled=pages.size>1){
                                val left=pages.filterIndexed{i,_->i!=doc.page}
                                change(left.atPage(minOf(doc.page,left.lastIndex)))
                            }
                        }
                        FlowEmpty("PDF includes all pages. PNG, SVG, DXF and print ZIP use the active page.")
                        pages.forEachIndexed{i,d->
                            FlowPill("${i+1}   ·   ${d.canvas.flowSize()}   ·   ${d.layers.size} layers",i==doc.page){
                                if(i==doc.page)close() else change(pages.atPage(i))
                            }
                        }
                    }
                    "Brand kit"->{
                        FlowEmpty("Save a logo, text sample with font or color swatch. Reuse it in any project on this device.")
                        FlowPill("Save selected sample",enabled=layer!=null&&layer.kind!=ShapeKind.CUT_PATH){
                            val sample=requireNotNull(layer).copy(cut=null,groupId=null,locked=false,visible=true)
                            val key=System.currentTimeMillis().toString()
                            kit.edit().putString(key,DocumentCodec.encode(StudioDocument(doc.canvas,listOf(sample)))).apply()
                            styles=listOf(key)+styles
                        }
                        styles.forEach{key->
                            val sample=remember(key){runCatching{DocumentCodec.decode(kit.getString(key,"")!!).layers.single()}.getOrNull()}
                            if(sample!=null){
                                Text(sample.name,style=MaterialTheme.typography.titleSmall)
                                FlowActions{
                                    Box(Modifier.size(24.dp).background(Color(sample.argb.toInt()),RoundedCornerShape(6.dp)))
                                    FlowPill("Insert"){
                                        val s=minOf(1.0,doc.canvas.widthMm()/sample.width,doc.canvas.heightMm()/sample.height)
                                        val w=sample.width*s;val h=sample.height*s
                                        insert(sample.copy(id=java.util.UUID.randomUUID().toString(),width=w,height=h,
                                            x=(doc.canvas.widthMm()-w)/2,y=(doc.canvas.heightMm()-h)/2))
                                    }
                                    FlowPill("Use color",enabled=layer!=null&&!layer.locked&&layer.kind !in listOf(ShapeKind.IMAGE,ShapeKind.CUT_PATH)){
                                        change(doc.setLayer(requireNotNull(layer).copy(argb=sample.argb)))
                                    }
                                    FlowPill("Remove"){kit.edit().remove(key).apply();styles=styles-key}
                                }
                            }
                        }
                    }
                    "Versions"->{
                        FlowEmpty("Local checkpoints include every page. Undo can reverse a restore.")
                        FlowPill("Save version"){
                            val key=System.currentTimeMillis().toString()
                            versions.edit().putString(key,DocumentCodec.encode(doc)).apply()
                            saved=listOf(key)+saved
                        }
                        saved.forEach{key->
                            Text(java.text.DateFormat.getDateTimeInstance().format(java.util.Date(key.toLong())))
                            FlowActions{
                                FlowPill("Restore"){
                                    runCatching{DocumentCodec.decode(versions.getString(key,"")!!)}
                                        .onSuccess(restore).onFailure{notice="Unable to read this version"}
                                }
                                FlowPill("Remove"){versions.edit().remove(key).apply();saved=saved-key}
                            }
                        }
                    }
                    else->{
                        FlowPill("Check print quality"){action("check")}
                        FlowPill("Simulate cuts",enabled=doc.layers.any{it.visible&&it.cut!=null}){action("simulate")}
                        FlowPill("Full screen"){action("proof")}
                        FlowPill("Material presets",enabled=layer!=null&&!layer.locked&&layer.kind!=ShapeKind.CUT_PATH){action("vectorOffset")}
                        FlowEmpty("Select artwork to save reusable offset, border and sheet gap settings.")
                    }
                }
            }
        }
    },confirmButton={TextButton(onClick=close){Text("Done")}})
}
