package com.padikit.studio

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.padikit.core.*
import java.util.UUID

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val prefs = getSharedPreferences("workspace", MODE_PRIVATE)
        val prior = runCatching {
            CanvasSpec(prefs.getString("width","86")!!.toDouble(),prefs.getString("height","54")!!.toDouble(),
                UnitOfMeasure.valueOf(prefs.getString("unit","MM")!!),prefs.getInt("dpi",300))
        }.getOrDefault(CanvasSpec(86.0,54.0,UnitOfMeasure.MM))
        val raw = prefs.getString("document",null)
        val restored = raw?.let { runCatching { DocumentCodec.decode(it) }.getOrNull() }
        val warning=if(raw!=null && restored==null){
            prefs.edit().putString("document-recovery",raw).apply()
            "Saved workspace could not open. Recovery copy retained."
        } else null
        val mode=runCatching{Workspace.valueOf(prefs.getString("mode","HYBRID")!!)}.getOrDefault(Workspace.HYBRID)
        setContent {
            StudioHome(restored ?: StudioDocument(prior),mode,prefs.getBoolean("dark",false),warning) { doc,m,d ->
                prefs.edit().putString("document",DocumentCodec.encode(doc))
                    .putString("mode",m.name).putBoolean("dark",d).apply()
            }
        }
    }
}

@Composable
private fun StudioHome(initial: StudioDocument, initialWorkspace: Workspace, initialDark: Boolean,
                       warning: String?, persist: (StudioDocument,Workspace,Boolean)->Unit) {
    var history by remember { mutableStateOf(EditorHistory(initial)) }
    var mode by remember { mutableStateOf(initialWorkspace) }
    var dark by remember { mutableStateOf(initialDark) }
    var selected by remember { mutableStateOf<String?>(null) }
    var showSize by remember { mutableStateOf(false) }
    var editLayer by remember { mutableStateOf(false) }
    val doc=history.current
    val layer=doc.layers.find { it.id==selected }
    fun apply(next: EditorHistory) { history=next;persist(next.current,mode,dark) }
    fun commit(next: StudioDocument)=apply(history.record(next))
    fun add(kind: ShapeKind) {
        val w=doc.canvas.widthMm()*0.42;val h=doc.canvas.heightMm()*0.42
        val id=UUID.randomUUID().toString()
        commit(doc.add(Layer(id,if(kind==ShapeKind.ELLIPSE)"Ellipse" else "Rectangle",kind,
            (doc.canvas.widthMm()-w)/2,(doc.canvas.heightMm()-h)/2,w,h)))
        selected=id
    }
    MaterialTheme(colorScheme=if(dark)darkColorScheme(primary=Color(0xFFFFDE59),onPrimary=Color.Black)
        else lightColorScheme(primary=Color(0xFF6351A3))) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(12.dp),
                verticalArrangement=Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                    Text("Padikit Studio",style=MaterialTheme.typography.headlineSmall,modifier=Modifier.weight(1f))
                    TextButton(onClick={dark=!dark;persist(doc,mode,dark)}){Text(if(dark)"Day" else "Night")}
                }
                warning?.let{Text(it,color=MaterialTheme.colorScheme.error)}
                Selector("Workspace",mode,Workspace.entries,{it.label}){mode=it;persist(doc,mode,dark)}
                val spec=doc.canvas; val (pw,ph)=spec.pixelSize()
                Row(verticalAlignment=Alignment.CenterVertically){
                    Column(Modifier.weight(1f)){
                        Text("${spec.width} × ${spec.height} ${spec.unit.label}",style=MaterialTheme.typography.titleMedium)
                        Text("$pw × $ph px · ${spec.dpi} DPI",style=MaterialTheme.typography.labelMedium)
                    }
                    TextButton(onClick={showSize=!showSize}){Text(if(showSize)"Hide size" else "Size")}
                }
                if(showSize) CanvasSettings(spec){commit(doc.copy(canvas=it));showSize=false}
                Artboard(doc,selected,{selected=it},{commit(it)})
                Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){
                    Button(onClick={add(ShapeKind.RECTANGLE)},modifier=Modifier.weight(1f)){Text("+ Rectangle")}
                    Button(onClick={add(ShapeKind.ELLIPSE)},modifier=Modifier.weight(1f)){Text("+ Ellipse")}
                }
                Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){
                    OutlinedButton(onClick={apply(history.undo())},enabled=history.past.isNotEmpty(),modifier=Modifier.weight(1f)){Text("Undo")}
                    OutlinedButton(onClick={apply(history.redo())},enabled=history.future.isNotEmpty(),modifier=Modifier.weight(1f)){Text("Redo")}
                }
                if(layer!=null){
                    Text(layer.name,style=MaterialTheme.typography.titleMedium)
                    Row{
                        TextButton(onClick={editLayer=true},enabled=!layer.locked){Text("Geometry")}
                        TextButton(onClick={commit(doc.setLayer(layer.copy(visible=!layer.visible)))}){Text(if(layer.visible)"Hide" else "Show")}
                        TextButton(onClick={commit(doc.setLayer(layer.copy(locked=!layer.locked)))}){Text(if(layer.locked)"Unlock" else "Lock")}
                    }
                    Row{
                        TextButton(onClick={commit(doc.reorder(layer.id,1))},enabled=!layer.locked){Text("Raise")}
                        TextButton(onClick={commit(doc.reorder(layer.id,-1))},enabled=!layer.locked){Text("Lower")}
                        TextButton(onClick={commit(doc.delete(layer.id));selected=null},enabled=!layer.locked){Text("Delete")}
                    }
                    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                        listOf(0xFF171717,0xFFFFDE59,0xFFEF5D7F,0xFF6BA9E8,0xFF72B899).forEach{color->
                            OutlinedButton(onClick={commit(doc.setLayer(layer.copy(argb=color)))},enabled=!layer.locked,
                                modifier=Modifier.size(42.dp),contentPadding=PaddingValues(5.dp)){
                                Box(Modifier.fillMaxSize().background(Color(color.toInt())))
                            }
                        }
                    }
                    if(editLayer) GeometryDialog(layer,{editLayer=false}){commit(doc.setLayer(it));editLayer=false}
                }
                Text("Layers · ${doc.layers.size}",style=MaterialTheme.typography.titleMedium)
                if(doc.layers.isEmpty()) Text("Add a shape to start.")
                doc.layers.asReversed().forEach { item ->
                    Surface(Modifier.fillMaxWidth().clickable{selected=item.id},
                        color=if(item.id==selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                        shape=MaterialTheme.shapes.medium){
                        Row(Modifier.padding(12.dp),verticalAlignment=Alignment.CenterVertically){
                            Box(Modifier.size(20.dp).background(Color(item.argb.toInt())))
                            Spacer(Modifier.width(10.dp));Text(item.name,Modifier.weight(1f))
                            Text(listOfNotNull(if(item.visible)null else "Hidden",if(item.locked)"Locked" else null).joinToString(" · "))
                        }
                    }
                }
                Text("Workspace autosaves locally. All modes currently share the basic editor.",
                    style=MaterialTheme.typography.bodySmall)
            }
        }
    }
}

private data class Viewport(val left: Float,val top: Float,val w: Float,val h: Float,val scale: Double){
    fun point(x: Double,y: Double)=Offset(left+(x*scale).toFloat(),top+(y*scale).toFloat())
    fun mmX(x: Float)=(x-left)/scale
    fun mmY(y: Float)=(y-top)/scale
    companion object {
        fun fit(w: Float,h: Float,c: CanvasSpec): Viewport {
            val scale=minOf(w*0.9/c.widthMm(),h*0.9/c.heightMm()).coerceAtLeast(1e-12)
            val cw=(c.widthMm()*scale).toFloat();val ch=(c.heightMm()*scale).toFloat()
            return Viewport((w-cw)/2,(h-ch)/2,cw,ch,scale)
        }
    }
}
@Composable
private fun Artboard(doc: StudioDocument,selected: String?,onSelect:(String?)->Unit,onCommit:(StudioDocument)->Unit){
    var preview by remember{mutableStateOf<StudioDocument?>(null)}
    val current by rememberUpdatedState(doc)
    val select by rememberUpdatedState(onSelect)
    val commit by rememberUpdatedState(onCommit)
    val accent=MaterialTheme.colorScheme.primary
    Canvas(Modifier.fillMaxWidth().height(300.dp).background(MaterialTheme.colorScheme.surfaceVariant)
        .pointerInput(doc.canvas){
            detectTapGestures{p->
                val v=Viewport.fit(size.width.toFloat(),size.height.toFloat(),current.canvas)
                select(current.hit(v.mmX(p.x),v.mmY(p.y))?.id)
            }
        }.pointerInput(doc.canvas){
            var working:StudioDocument?=null;var id:String?=null;var scale=1.0
            detectDragGestures(onDragStart={p->
                val start=current
                val v=Viewport.fit(size.width.toFloat(),size.height.toFloat(),start.canvas)
                val hit=start.hit(v.mmX(p.x),v.mmY(p.y))
                select(hit?.id);id=hit?.takeIf{!it.locked}?.id;scale=v.scale
                working=if(id!=null) start else null
            },onDragEnd={working?.let{commit(it)};working=null;id=null;preview=null},
                onDragCancel={working=null;id=null;preview=null}){change,delta->
                val before=working;val target=id
                if(before!=null && target!=null){
                    change.consume()
                    val next=before.move(target,delta.x/scale,delta.y/scale)
                    working=next;preview=next
                }
            }
        }){
        val d=preview ?: doc
        val v=Viewport.fit(size.width,size.height,d.canvas)
        drawRect(Color.White,Offset(v.left,v.top),Size(v.w,v.h))
        clipRect(v.left,v.top,v.left+v.w,v.top+v.h){
            d.layers.filter{it.visible}.forEach{l->
                val p=v.point(l.x,l.y);val s=Size((l.width*v.scale).toFloat(),(l.height*v.scale).toFloat())
                val color=Color(l.argb.toInt())
                if(l.kind==ShapeKind.ELLIPSE) drawOval(color,p,s) else drawRect(color,p,s)
                if(l.id==selected) drawRect(accent,p,s,style=Stroke(2.dp.toPx()))
            }
        }
    }
}
@Composable
private fun CanvasSettings(spec:CanvasSpec,onApply:(CanvasSpec)->Unit){
    var width by remember(spec){mutableStateOf(spec.width.toString())}
    var height by remember(spec){mutableStateOf(spec.height.toString())}
    var dpi by remember(spec){mutableStateOf(spec.dpi.toString())}
    var unit by remember(spec){mutableStateOf(spec.unit)}
    var preset by remember(spec){mutableStateOf(Presets.all.find{it.canvas==spec}?.name ?: "Custom canvas")}
    var error by remember{mutableStateOf(false)}
    Selector("Preset",preset,listOf("Custom canvas")+Presets.all.map{it.name},{it}){name->
        preset=name
        Presets.all.find{it.name==name}?.canvas?.let{
            width=it.width.toString();height=it.height.toString();dpi=it.dpi.toString();unit=it.unit
        }
    }
    Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){
        OutlinedTextField(width,{width=it},modifier=Modifier.weight(1f),label={Text("Width")},singleLine=true)
        OutlinedTextField(height,{height=it},modifier=Modifier.weight(1f),label={Text("Height")},singleLine=true)
    }
    Selector("Units",unit,UnitOfMeasure.entries,{it.label}){unit=it}
    OutlinedTextField(dpi,{dpi=it},label={Text("DPI")},singleLine=true,modifier=Modifier.fillMaxWidth())
    Row{
        TextButton(onClick={val old=width;width=height;height=old}){Text("Swap")}
        Button(onClick={runCatching{CanvasSpec(width.toDouble(),height.toDouble(),unit,dpi.toInt())}
            .onSuccess(onApply).onFailure{error=true}}){Text("Apply size")}
    }
    if(error)Text("Enter valid dimensions and DPI (1–2400).",color=MaterialTheme.colorScheme.error)
}
@Composable
private fun GeometryDialog(layer:Layer,onDismiss:()->Unit,onApply:(Layer)->Unit){
    var name by remember{mutableStateOf(layer.name)}
    var x by remember{mutableStateOf(layer.x.toString())}
    var y by remember{mutableStateOf(layer.y.toString())}
    var w by remember{mutableStateOf(layer.width.toString())}
    var h by remember{mutableStateOf(layer.height.toString())}
    var error by remember{mutableStateOf(false)}
    AlertDialog(onDismissRequest=onDismiss,title={Text("Layer geometry (mm)")},text={
        Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(4.dp)){
            OutlinedTextField(name,{name=it},label={Text("Name")},singleLine=true)
            OutlinedTextField(x,{x=it},label={Text("X")},singleLine=true)
            OutlinedTextField(y,{y=it},label={Text("Y")},singleLine=true)
            OutlinedTextField(w,{w=it},label={Text("Width")},singleLine=true)
            OutlinedTextField(h,{h=it},label={Text("Height")},singleLine=true)
            if(error)Text("Enter a name, finite coordinates and positive sizes.",color=MaterialTheme.colorScheme.error)
        }
    },confirmButton={TextButton(onClick={
        runCatching{layer.copy(name=name.trim(),x=x.toDouble(),y=y.toDouble(),width=w.toDouble(),height=h.toDouble())}
            .onSuccess(onApply).onFailure{error=true}
    }){Text("Apply")}},dismissButton={TextButton(onClick=onDismiss){Text("Cancel")}})
}
@Composable
private fun <T> Selector(label:String,selected:T,values:List<T>,display:(T)->String,onSelect:(T)->Unit){
    var open by remember{mutableStateOf(false)}
    Box{
        OutlinedButton(onClick={open=true},modifier=Modifier.fillMaxWidth()){Text("$label: ${display(selected)}")}
        DropdownMenu(expanded=open,onDismissRequest={open=false},modifier=Modifier.heightIn(max=320.dp)){
            values.forEach{item->DropdownMenuItem(text={Text(display(item))},onClick={open=false;onSelect(item)})}
        }
    }
}
