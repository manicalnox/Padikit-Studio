package com.padikit.studio

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.padikit.core.*
import kotlinx.coroutines.*
import org.json.JSONObject
import java.util.UUID
import kotlin.math.*

@Composable
internal fun PrecisionFields(l:Layer,dpi:Int,apply:(Layer)->Unit){
    var anchor by remember{mutableIntStateOf(4)}
    var unit by remember{mutableStateOf(UnitOfMeasure.MM)}
    val factor=when(unit){UnitOfMeasure.MM->1.0;UnitOfMeasure.CM->10.0;UnitOfMeasure.IN->25.4;UnitOfMeasure.PX->25.4/dpi}
    val ax=anchor%3*.5;val ay=anchor/3*.5
    val q=l.localToWorld(DocPoint(l.width*ax,l.height*ay))
    var vals by remember(l,anchor,unit){mutableStateOf(listOf(q.x/factor,q.y/factor,l.width/factor,l.height/factor,l.rotation).map{it.toString()})}
    var error by remember{mutableStateOf("")}
    FlowActions{UnitOfMeasure.entries.forEach{u->FlowPill(u.label,u==unit){unit=u}}}
    Row(verticalAlignment=Alignment.CenterVertically){
        Column{repeat(3){row->Row{repeat(3){col->
            val i=row*3+col
            Box(Modifier.size(32.dp).clickable{anchor=i},contentAlignment=Alignment.Center){
                Box(Modifier.size(if(anchor==i)14.dp else 9.dp).background(if(anchor==i)MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, RoundedCornerShape(3.dp)))
            }
        }}}}
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)){
            Text("Anchor point",style=MaterialTheme.typography.labelMedium)
            Text("X and Y locate this point on the page.",style=MaterialTheme.typography.bodySmall)
        }
    }
    for(row in 0..1)Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){
        repeat(2){col->val i=row*2+col
            OutlinedTextField(vals[i],{v->vals=vals.toMutableList().apply{
                set(i,v)
                if(l.aspectLocked&&i>=2)v.toDoubleOrNull()?.let{set(if(i==2)3 else 2,(it*(if(i==2)l.height/l.width else l.width/l.height)).toString())}
            }},label={Text(listOf("X","Y","Width","Height")[i])},singleLine=true,modifier=Modifier.weight(1f))
        }
    }
    OutlinedTextField(vals[4],{v->vals=vals.take(4)+v},label={Text("Rotation °")},singleLine=true,modifier=Modifier.fillMaxWidth())
    if(l.cut!=null)FlowEmpty("Edited paths scale with artwork. Precision offsets keep their distance.")
    if(error.isNotEmpty())Text(error,color=MaterialTheme.colorScheme.error)
    Button(onClick={runCatching{
        val v=vals.map{it.toDouble()}
        fun exact(d:Double,old:Double)=if(abs(d*factor-old)<1e-9)old else d*factor
        l.anchored(ax,ay,v[0]*factor,v[1]*factor,exact(v[2],l.width),exact(v[3],l.height),v[4])
    }.onSuccess{error="";apply(it)}.onFailure{error="Check dimensions and coordinates. Cut-only paths cannot be resized here."}},enabled=!l.locked){Text("Apply transform")}
}

internal data class StickerStyle(val distance:Double,val corner:Corner,val miter:Double,val holes:Boolean,val border:Long,val gap:Double){
    fun encode()=JSONObject().put("distance",distance).put("corner",corner.name).put("miter",miter).put("holes",holes).put("border",border).put("gap",gap).toString()
    companion object {
        fun decode(raw:String)=JSONObject(raw).let{StickerStyle(it.getDouble("distance"),Corner.valueOf(it.getString("corner")),it.getDouble("miter"),it.getBoolean("holes"),it.getLong("border"),it.getDouble("gap"))}
    }
}
@Composable
internal fun VectorOffsetDialog(l:Layer,close:()->Unit,apply:(StickerStyle,Boolean,List<Double>)->Unit){
    val context=LocalContext.current
    val prefs=remember{context.getSharedPreferences("sticker-styles",0)}
    var names by remember{mutableStateOf(prefs.all.keys.sorted())}
    var name by remember{mutableStateOf("")}
    var distance by remember{mutableStateOf("2")}
    var extra by remember{mutableStateOf("")}
    val more=runCatching{if(extra.isBlank())emptyList<Double>() else extra.split(",").map{it.trim().toDouble()}}.getOrNull()
    val distances=distance.toDoubleOrNull()?.let{d->more?.let{listOf(d)+it}}?.takeIf{ds->
        ds.size<=12&&ds.all{it in -50.0..50.0}&&ds.distinct().size==ds.size
    }
    var corner by remember{mutableStateOf(Corner.Round)}
    var miter by remember{mutableStateOf("3")}
    var holes by remember{mutableStateOf(false)}
    var border by remember{mutableStateOf(l.borderArgb)}
    var gap by remember{mutableStateOf("3")}
    val native=l.kind in listOf(ShapeKind.RECTANGLE,ShapeKind.ELLIPSE,ShapeKind.STAR,ShapeKind.TRIANGLE)
    var useCut by remember{mutableStateOf(!native&&l.cut!=null&&l.cut?.recipe==null)}
    val style=runCatching{StickerStyle(distance.toDouble(),corner,miter.toDouble(),holes,border,gap.toDouble()).also{
        require(it.distance in -50.0..50.0&&it.miter in 1.0..20.0&&it.gap in 0.0..500.0)
    }}.getOrNull()
    AlertDialog(onDismissRequest=close,title={Text("Precision offset & presets")},text={
        Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(5.dp)){
            FlowActions{
                listOf(0,2,3).forEach{v->FlowPill("$v mm"){distance=v.toString();name="";corner=Corner.Round;miter="3";holes=false;border=0xFFFFFFFF;gap="3"}}
            }
            if(names.isNotEmpty())Selector("Saved style",name,names,{it}){n->
                val st=StickerStyle.decode(prefs.getString(n,null)!!)
                name=n;distance=st.distance.toString();corner=st.corner;miter=st.miter.toString();holes=st.holes;border=st.border;gap=st.gap.toString()
            }
            if(l.cut!=null&&l.kind!=ShapeKind.CUT_PATH&&l.cut?.recipe==null)Row(verticalAlignment=Alignment.CenterVertically){
                Checkbox(useCut,{useCut=it});Text("Offset current cut")
            }
            FlowEmpty(if(useCut)"Distance is added to the current cut." else if(native)"Uses the original shape." else "Uses a sampled artwork trace.")
            OutlinedTextField(distance,{distance=it},label={Text("mm · negative for inset")},singleLine=true)
            OutlinedTextField(extra,{extra=it},label={Text("Additional offsets (mm)")},placeholder={Text("1, 3, 5")},singleLine=true)
            if(distances==null)Text("Use up to 12 distinct distances from −50 to 50 mm.",color=MaterialTheme.colorScheme.error)
            else Text("From the same edge · "+distances.sorted().joinToString(" / ")+" mm",style=MaterialTheme.typography.bodySmall)
            FlowActions{Corner.entries.forEach{c->FlowPill(c.name,c==corner){corner=c}}}
            if(corner==Corner.Miter)OutlinedTextField(miter,{miter=it},label={Text("Miter limit (1–20)")},singleLine=true)
            Row(verticalAlignment=Alignment.CenterVertically){Checkbox(holes,{holes=it});Text("Keep holes")}
            FlowActions{listOf("White" to 0xFFFFFFFFL,"Black" to 0xFF000000L,"Clear" to 0L,"Current" to l.borderArgb).forEach{(label,color)->FlowPill(label,border==color){border=color}}}
            OutlinedTextField(gap,{gap=it},label={Text("Sheet gap (mm)")},singleLine=true)
            OutlinedTextField(name,{name=it.take(45)},label={Text("Style name")},singleLine=true)
            FlowActions{
                FlowPill(if(name.trim() in names)"Update style" else "Save style",enabled=style!=null&&name.isNotBlank()){
                    prefs.edit().putString(name.trim(),style!!.encode()).apply();names=prefs.all.keys.sorted()
                }
                if(name.trim() in names)FlowPill("Remove"){prefs.edit().remove(name.trim()).apply();names=prefs.all.keys.sorted();name=""}
            }
            if(style==null)Text("Use ±50 mm or less, a 1–20 miter limit and a 0–500 mm gap.",color=MaterialTheme.colorScheme.error)
        }
    },confirmButton={Button(onClick={apply(style!!,useCut,distances!!)},enabled=style!=null&&distances!=null){Text("Apply")}},dismissButton={TextButton(onClick=close){Text("Cancel")}})
}

@Composable
internal fun LayerLab(doc:StudioDocument,initial:String?,renderer:StudioRenderer,close:()->Unit,
    commit:(StudioDocument)->Unit,combine:(Set<String>,Combine)->Unit,focus:(String)->Unit){
    var chosen by remember{mutableStateOf(setOfNotNull(initial))}
    var filter by remember{mutableStateOf("")}
    var error by remember{mutableStateOf("")}
    val rowPx=with(androidx.compose.ui.platform.LocalDensity.current){60.dp.toPx()}
    val selected=doc.layers.filter{it.id in chosen}
    val visible=doc.layers.asReversed().filter{it.name.contains(filter,true)}
    fun change(block:(Layer)->Layer)=commit(doc.copy(layers=doc.layers.map{if(it.id in chosen)block(it)else it}))
    val canEdit=selected.size>=2&&selected.none{it.locked||!it.visible}
    Dialog(onDismissRequest=close,properties=DialogProperties(usePlatformDefaultWidth=false)){
        Surface(Modifier.fillMaxWidth().fillMaxHeight(.95f).padding(8.dp),shape=MaterialTheme.shapes.extraLarge){
            Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(5.dp)){
                Row(verticalAlignment=Alignment.CenterVertically){
                    Text("Layers · ${selected.size} selected",Modifier.weight(1f),style=MaterialTheme.typography.titleMedium)
                    TextButton(onClick=close){Text("Done")}
                }
                OutlinedTextField(filter,{filter=it},label={Text("Search layers")},singleLine=true,modifier=Modifier.fillMaxWidth())
                FlowActions{
                    FlowPill("All"){chosen=visible.map{it.id}.toSet()}
                    FlowPill("Clear"){chosen=emptySet()}
                    FlowPill("Group",enabled=canEdit){val g=UUID.randomUUID().toString();change{it.copy(groupId=g)}}
                    FlowPill("Ungroup",enabled=selected.any{it.groupId!=null&&!it.locked}){
                        val groups=selected.mapNotNull{it.groupId}.toSet()
                        if(doc.layers.any{it.groupId in groups&&it.locked})error="Unlock the group first"
                        else commit(doc.copy(layers=doc.layers.map{if(it.groupId in groups)it.copy(groupId=null)else it}))
                    }
                    FlowPill(if(selected.all{it.visible})"Hide" else "Show",enabled=selected.isNotEmpty()){val show=selected.any{!it.visible};change{it.copy(visible=show)}}
                    FlowPill(if(selected.all{it.locked})"Unlock" else "Lock",enabled=selected.isNotEmpty()){val lock=selected.any{!it.locked};change{it.copy(locked=lock)}}
                }
                if(selected.size>=2){
                    FlowActions{
                        listOf("Left","Center X","Right","Top","Center Y","Bottom","Space X","Space Y").forEachIndexed{i,n->
                            FlowPill(n,enabled=canEdit&&(i<6||selected.size>=3)){commit(doc.alignSet(chosen,i<3||i==6,if(i<6)i%3*.5 else null))}
                        }
                    }
                    FlowActions{Combine.entries.forEach{op->FlowPill(op.name,enabled=canEdit&&(op!=Combine.Divide||selected.size==2)){combine(chosen,op)}}}
                    FlowEmpty("Shapes use the bottom layer’s color. Subtract removes upper shapes. Originals stay hidden.")
                }else FlowEmpty("Check objects to align or combine. Drag the grip to reorder.")
                if(error.isNotEmpty())Text(error,color=MaterialTheme.colorScheme.error)
                LazyColumn(Modifier.weight(1f)){
                    items(visible,key={it.id}){item->
                        var thumbnail by remember(item){mutableStateOf<android.graphics.Bitmap?>(null)}
                        LaunchedEffect(item){try{thumbnail=withContext(Dispatchers.IO){renderer.localRaster(item,160).bitmap}}catch(e:CancellationException){throw e}catch(_:Exception){}}
                        var drag by remember{mutableFloatStateOf(0f)}
                        Row(Modifier.fillMaxWidth().height(60.dp).background(if(item.id in chosen)MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface, RoundedCornerShape(10.dp)),verticalAlignment=Alignment.CenterVertically){
                            Checkbox(item.id in chosen,{chosen=if(it)chosen+item.id else chosen-item.id})
                            Box(Modifier.size(36.dp).clip(RoundedCornerShape(6.dp)).background(MaterialTheme.colorScheme.surfaceVariant)){
                                thumbnail?.let{Image(it.asImageBitmap(),null,Modifier.fillMaxSize())}
                            }
                            Column(Modifier.weight(1f).clickable{focus(item.id)}.padding(horizontal=8.dp)){
                                Text(item.name,maxLines=1,overflow=TextOverflow.Ellipsis)
                                Text(listOfNotNull(if(item.groupId!=null)"Group"else null,if(!item.visible)"Hidden"else null,if(item.locked)"Locked"else null,if(item.cut!=null)"Cut"else null).joinToString(" · "),style=MaterialTheme.typography.labelSmall)
                            }
                            if(!item.locked&&filter.isEmpty())Box(Modifier.size(44.dp).pointerInput(doc,item.id){
                                detectDragGestures(onDragStart={drag=0f},onDragCancel={drag=0f},onDragEnd={
                                    val stack=doc.layers.toMutableList()
                                    val from=stack.indexOf(item);val to=(from-(drag/rowPx).roundToInt()).coerceIn(0,stack.lastIndex)
                                    stack.add(to,stack.removeAt(from));drag=0f;commit(doc.copy(layers=stack))
                                }){change,delta->change.consume();drag+=delta.y}
                            },contentAlignment=Alignment.Center){Text(if(abs(drag)<1f)"☰" else (drag/rowPx).roundToInt().toString())}
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun NestDialog(doc:StudioDocument,close:()->Unit,apply:(Double,Double,Boolean,Boolean)->Unit){
    var margin by remember{mutableStateOf("5")}
    var gap by remember{mutableStateOf("3")}
    var rotate by remember{mutableStateOf(true)}
    var marks by remember{mutableStateOf(doc.registration)}
    val m=margin.toDoubleOrNull()
    val g=gap.toDoubleOrNull()
    val count=doc.layers.count{it.visible&&!it.locked}
    AlertDialog(onDismissRequest=close,title={Text("Auto nest")},text={
        Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text("$count movable layers · ${doc.canvas.flowSize()}",style=MaterialTheme.typography.titleSmall)
            Text("Each visible layer is a separate item. Lock artwork that must stay in place. Transparent images use occupied bands. Text keeps its full frame.")
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                OutlinedTextField(margin,{margin=it},label={Text("Margin mm")},modifier=Modifier.weight(1f),singleLine=true)
                OutlinedTextField(gap,{gap=it},label={Text("Gap mm")},modifier=Modifier.weight(1f),singleLine=true)
            }
            Row(verticalAlignment=Alignment.CenterVertically){Checkbox(rotate,{rotate=it});Text("Allow quarter turns")}
            Row(verticalAlignment=Alignment.CenterVertically){Checkbox(marks,{marks=it});Text("Reserve print marks")}
            if(marks)FlowEmpty("Experimental · three 40 mm corner zones. Print at 100% and check alignment on scrap before production.")
            if(count==0)Text("Unlock a visible layer first.")
        }
    },confirmButton={Button(enabled=count>0&&m!=null&&g!=null&&m in 0.0..500.0&&g in 0.0..500.0,
        onClick={apply(m!!,g!!,rotate,marks)}){Text("Arrange sheet")}},
        dismissButton={TextButton(onClick=close){Text("Cancel")}})
}
