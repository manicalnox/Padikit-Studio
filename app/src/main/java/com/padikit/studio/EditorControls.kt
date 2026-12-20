package com.padikit.studio

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.padikit.core.*
import kotlin.math.*

@Composable
internal fun <T> Selector(label:String,selected:T,values:List<T>,display:(T)->String,onSelect:(T)->Unit){
    var open by remember{mutableStateOf(false)}
    Box{
        OutlinedButton(onClick={open=true},modifier=Modifier.fillMaxWidth()){Text("$label: ${display(selected)}")}
        DropdownMenu(expanded=open,onDismissRequest={open=false},modifier=Modifier.heightIn(max=320.dp)){
            values.forEach{item->DropdownMenuItem(text={Text(display(item))},onClick={open=false;onSelect(item)})}
        }
    }
}
@Composable
internal fun CanvasSettings(spec:CanvasSpec,custom:List<Preset>,onSave:(String,CanvasSpec)->Unit,onRemove:(String)->Unit,onApply:(CanvasSpec)->Unit){
    var width by remember(spec){mutableStateOf(spec.width.toString())}
    var height by remember(spec){mutableStateOf(spec.height.toString())}
    var dpi by remember(spec){mutableStateOf(spec.dpi.toString())}
    var unit by remember(spec){mutableStateOf(spec.unit)}
    var preset by remember(spec){mutableStateOf(Presets.all.find{it.canvas==spec}?.name ?: "Custom canvas")}
    var error by remember{mutableStateOf(false)}
    var personalName by remember{mutableStateOf("")}
    val presets=Presets.all+custom.map{it.copy(name="My · "+it.name)}
    Selector("Preset",preset,listOf("Custom canvas")+presets.map{it.name},{it}){name->
        preset=name
        presets.find{it.name==name}?.canvas?.let{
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
    OutlinedTextField(personalName,{personalName=it},label={Text("Personal preset name")},singleLine=true,modifier=Modifier.fillMaxWidth())
    Row{
        TextButton(onClick={
            runCatching{CanvasSpec(width.toDouble(),height.toDouble(),unit,dpi.toInt())}
                .onSuccess{onSave(personalName.trim(),it);preset="My · "+personalName.trim();personalName=""}
                .onFailure{error=true}
        },enabled=personalName.isNotBlank()){Text("Save preset")}
        if(preset.startsWith("My · "))TextButton(onClick={onRemove(preset.removePrefix("My · "));preset="Custom canvas"}){Text("Remove preset")}
    }
    if(error)Text("Enter valid dimensions and DPI (1–2400).",color=MaterialTheme.colorScheme.error)
}
@Composable
internal fun LayerTools(layer:Layer,doc:StudioDocument,onChange:(Layer)->Unit,onReorder:(Int)->Unit,
                       onDelete:()->Unit,onDialog:(String)->Unit,onFont:()->Unit,onDuplicate:()->Unit){
    ElevatedCard(Modifier.fillMaxWidth()){
        Column(Modifier.padding(8.dp),verticalArrangement=Arrangement.spacedBy(2.dp)){
            Text(layer.name,style=MaterialTheme.typography.titleMedium,maxLines=1)
            Text("${"%.2f".format(layer.width)} × ${"%.2f".format(layer.height)} mm" +
                (layer.cut?.let{if(it.sampleMm==0.0)" · Custom cut" else " · ${it.offsetMm} mm offset"} ?: ""),style=MaterialTheme.typography.labelMedium)
            Row(Modifier.horizontalScroll(rememberScrollState())){
                TextButton(onClick={onDialog("geometry")},enabled=!layer.locked){Text("Geometry")}
                TextButton(onClick={onChange(layer.copy(visible=!layer.visible))}){Text(if(layer.visible)"Hide" else "Show")}
                TextButton(onClick={onChange(layer.copy(locked=!layer.locked))}){Text(if(layer.locked)"Unlock" else "Lock")}
                TextButton(onClick=onDuplicate){Text("Duplicate")}
            }
            Row(Modifier.horizontalScroll(rememberScrollState())){
                TextButton(onClick={onReorder(1)},enabled=!layer.locked&&doc.layers.lastOrNull()?.id!=layer.id){Text("Raise")}
                TextButton(onClick={onReorder(-1)},enabled=!layer.locked&&doc.layers.firstOrNull()?.id!=layer.id){Text("Lower")}
                TextButton(onClick=onDelete,enabled=!layer.locked){Text("Delete")}
                if(layer.kind==ShapeKind.TEXT){
                    TextButton(onClick={onDialog("editText")},enabled=!layer.locked){Text("Edit text")}
                    TextButton(onClick={onDialog("fonts")},enabled=!layer.locked){Text("Fonts")}
                    TextButton(onClick=onFont,enabled=!layer.locked){Text("Import font")}
                    if(layer.font!=null)TextButton(onClick={onChange(layer.copy(font=null,cut=null))},enabled=!layer.locked){Text("Default font")}
                }
            }
            if(layer.kind==ShapeKind.IMAGE)
                TextButton(onClick={onDialog("background")},enabled=!layer.locked){Text("Remove near-white")}
            if(layer.kind!=ShapeKind.IMAGE)
                Row(horizontalArrangement=Arrangement.spacedBy(7.dp)){
                    listOf(0xFF171717,0xFFFFDE59,0xFFEF5D7F,0xFF6BA9E8,0xFF72B899,0xFFFFFFFF).forEach{c->
                        OutlinedButton(onClick={onChange(layer.copy(argb=c,cut=null))},enabled=!layer.locked,
                            modifier=Modifier.size(40.dp),contentPadding=PaddingValues(5.dp)){
                            Box(Modifier.fillMaxSize().background(Color(c.toInt())))
                        }
                    }
                }
            Row(Modifier.horizontalScroll(rememberScrollState())){
                Button(onClick={onDialog("trace")},enabled=!layer.locked&&layer.kind!=ShapeKind.CUT_PATH){Text("Trace studio")}
                TextButton(onClick={onDialog("offset")},enabled=!layer.locked&&layer.kind!=ShapeKind.CUT_PATH){Text("Quick offset")}
                TextButton(onClick={onDialog("manualCut")},enabled=!layer.locked){Text("Draw cut")}
                if(layer.cut!=null){
                    TextButton(onClick={onChange(layer.copy(cut=null))},enabled=!layer.locked){Text("Remove cut")}
                    TextButton(onClick={onDialog("border")},enabled=!layer.locked){Text("Border color")}
                }
            }
        }
    }
}
@Composable
internal fun GeometryDialog(layer:Layer,onDismiss:()->Unit,onApply:(Layer)->Unit){
    var name by remember{mutableStateOf(layer.name)}
    var x by remember{mutableStateOf(layer.x.toString())};var y by remember{mutableStateOf(layer.y.toString())}
    var w by remember{mutableStateOf(layer.width.toString())};var h by remember{mutableStateOf(layer.height.toString())}
    var lock by remember{mutableStateOf(layer.aspectLocked)}
    var angle by remember{mutableStateOf(layer.rotation.toString())}
    var opacity by remember{mutableFloatStateOf(layer.opacity.toFloat())}
    var strokeWidth by remember{mutableStateOf(layer.strokeMm.toString())}
    var error by remember{mutableStateOf(false)}
    val aspect=layer.width/layer.height
    AlertDialog(onDismissRequest=onDismiss,title={Text("Layer geometry (mm)")},text={
        Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(4.dp)){
            OutlinedTextField(name,{name=it},label={Text("Name")},singleLine=true)
            Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){
                OutlinedTextField(x,{x=it},modifier=Modifier.weight(1f),label={Text("X")},singleLine=true)
                OutlinedTextField(y,{y=it},modifier=Modifier.weight(1f),label={Text("Y")},singleLine=true)
            }
            OutlinedTextField(w,{w=it;if(lock)it.toDoubleOrNull()?.let{v->h=(v/aspect).toString()}},label={Text("Width")},singleLine=true)
            OutlinedTextField(h,{h=it;if(lock)it.toDoubleOrNull()?.let{v->w=(v*aspect).toString()}},label={Text("Height")},singleLine=true)
            Row(verticalAlignment=Alignment.CenterVertically){Checkbox(lock,{lock=it});Text("Lock aspect ratio")}
            OutlinedTextField(angle,{angle=it},label={Text("Rotation (degrees)")},singleLine=true)
            Text("Opacity ${(opacity*100).roundToInt()}%");Slider(opacity,{opacity=it})
            if(layer.kind==ShapeKind.STROKE)OutlinedTextField(strokeWidth,{strokeWidth=it},label={Text("Line width (mm)")},singleLine=true)
            if(layer.cut!=null)Text("Resizing clears the previous cut path; generate a new offset afterwards.",style=MaterialTheme.typography.bodySmall)
            if(error)Text("Enter valid geometry.",color=MaterialTheme.colorScheme.error)
        }
    },confirmButton={TextButton(onClick={
        runCatching{
            val nw=w.toDouble();val nh=h.toDouble();val sw=strokeWidth.toDouble()
            layer.copy(name=name.trim(),x=x.toDouble(),y=y.toDouble(),width=nw,height=nh,strokeMm=sw,rotation=normalizedAngle(angle.toDouble()),opacity=opacity.toDouble(),aspectLocked=lock,
                cut=layer.cut.takeIf{nw==layer.width&&nh==layer.height&&sw==layer.strokeMm})
        }.onSuccess(onApply).onFailure{error=true}
    }){Text("Apply")}},dismissButton={TextButton(onClick=onDismiss){Text("Cancel")}})
}
@Composable
internal fun TextEditor(initial:String,onDismiss:()->Unit,onApply:(String)->Unit){
    var value by remember{mutableStateOf(initial)}
    AlertDialog(onDismissRequest=onDismiss,title={Text("Text")},text={OutlinedTextField(value,{value=it},
        label={Text("Editable text")},minLines=3)},confirmButton={TextButton(onClick={onApply(value)},enabled=value.isNotBlank()){Text("Apply")}},
        dismissButton={TextButton(onClick=onDismiss){Text("Cancel")}})
}
@Composable
internal fun OffsetDialog(layer:Layer,onDismiss:()->Unit,onTrace:(Double,Int,Boolean)->Unit){
    var offset by remember{mutableStateOf((layer.cut?.offsetMm ?: 2.0).coerceIn(0.0,50.0).toString())}
    var threshold by remember{mutableStateOf(32f)}
    var holes by remember{mutableStateOf(false)}
    val value=offset.toDoubleOrNull()
    AlertDialog(onDismissRequest=onDismiss,title={Text("Sticker cut contour")},text={
        Column{
            Row{listOf(0,2,3,5).forEach{n->TextButton(onClick={offset=n.toString()}){Text("${n}mm")}}}
            OutlinedTextField(offset,{offset=it},label={Text("Offset (mm)")},singleLine=true)
            Text("Alpha threshold ${threshold.roundToInt()}")
            Slider(threshold,{threshold=it},valueRange=1f..255f)
            Row(verticalAlignment=Alignment.CenterVertically){Checkbox(holes,{holes=it});Text("Include internal holes")}
            Text("Traces transparent artwork on a sampled grid. Enable holes to cut internal openings; inspect tiny cuts before use. Opaque backgrounds trace as a rectangle.",style=MaterialTheme.typography.bodySmall)
        }
    },confirmButton={TextButton(onClick={onTrace(value!!,threshold.roundToInt(),holes)},enabled=value!=null&&value.isFinite()&&value in 0.0..50.0){Text("Generate")}},
        dismissButton={TextButton(onClick=onDismiss){Text("Cancel")}})
}
@Composable
internal fun SheetDialog(layer:Layer,onDismiss:()->Unit,defaultGap:Double=3.0,onApply:(CanvasSpec,Double,Double,Int)->Unit){
    val choices=Presets.all.filter{it.name in listOf("A4","A3","A5","US Letter")}
    var paper by remember{mutableStateOf(choices.first{it.name=="A4"})}
    var margin by remember{mutableStateOf("5")}
    var gap by remember{mutableStateOf(defaultGap.toString())}
    var quantity by remember{mutableStateOf("1")}
    val m=margin.toDoubleOrNull();val g=gap.toDoubleOrNull();val q=quantity.toIntOrNull()
    val capacity=runCatching{SheetLayout.capacity(layer,paper.canvas,requireNotNull(m),requireNotNull(g))}.getOrDefault(0 to 0)
    val total=capacity.first.toLong()*capacity.second
    // Reserve memory for the serialized layer data and history, including cut paths.
    val vertices=layer.cut?.loops?.sumOf{it.size.toLong()} ?: 0L
    val bytesPerLayer=(vertices*80+layer.points.size.toLong()*80+4096).coerceAtLeast(4096)
    val safe=(Runtime.getRuntime().maxMemory()/8/bytesPerLayer).coerceAtLeast(1).coerceAtMost(Int.MAX_VALUE.toLong())
    val limit=minOf(total,safe)
    AlertDialog(onDismissRequest=onDismiss,title={Text("Arrange copies")},text={
        Column(Modifier.verticalScroll(rememberScrollState())){
            Selector("Paper",paper,choices,{it.name}){paper=it}
            OutlinedTextField(margin,{margin=it},label={Text("Margin (mm)")},singleLine=true)
            OutlinedTextField(gap,{gap=it},label={Text("Gap (mm)")},singleLine=true)
            OutlinedTextField(quantity,{quantity=it},label={Text("Quantity")},singleLine=true)
            Text("${capacity.first} × ${capacity.second} · $total fits")
            Row{TextButton(onClick={quantity=limit.toString()},enabled=limit>0){Text("Maximum fit")}}
            if(safe<total)Text("Memory-safe capacity: $safe copies.",style=MaterialTheme.typography.bodySmall)
            Text("Creates a grid from the selected layer. Includes the cut border. Undo restores the previous workspace.",style=MaterialTheme.typography.bodySmall)
        }
    },confirmButton={TextButton(onClick={onApply(paper.canvas,m!!,g!!,q!!)},enabled=q!=null&&q>0&&q.toLong()<=limit){Text("Arrange")}},
        dismissButton={TextButton(onClick=onDismiss){Text("Cancel")}})
}

@Composable
internal fun FontDialog(imported:List<Pair<String,String>>,onDismiss:()->Unit,onSelect:(String,String?)->Unit){
    var query by remember{mutableStateOf("")}
    val families=listOf("sans-serif" to "Sans", "serif" to "Serif", "monospace" to "Monospace",
        "sans-serif-condensed" to "Condensed", "sans-serif-light" to "Light", "sans-serif-medium" to "Medium",
        "sans-serif-black" to "Heavy", "cursive" to "Script (device font)",
        "sans-serif-thin" to "Thin", "sans-serif-condensed-light" to "Condensed light",
        "sans-serif-condensed-medium" to "Condensed medium", "sans-serif-smallcaps" to "Small caps",
        "serif-monospace" to "Serif monospace", "casual" to "Casual", "sans-serif: bold" to "Sans bold",
        "sans-serif: italic" to "Sans italic", "serif: bold" to "Serif bold", "serif: italic" to "Serif italic",
        "monospace: bold" to "Mono bold", "monospace: italic" to "Mono italic",
        "sans-serif-condensed: bold" to "Condensed bold","sans-serif-condensed: italic" to "Condensed italic",
        "serif: bold italic" to "Serif bold italic","sans-serif: bold italic" to "Sans bold italic")
    AlertDialog(onDismissRequest=onDismiss,title={Text("Font library")},text={
        Column(Modifier.verticalScroll(rememberScrollState())){
            OutlinedTextField(query,{query=it},label={Text("Search fonts")},singleLine=true,modifier=Modifier.fillMaxWidth())
            Text("Device fonts (availability varies)",style=MaterialTheme.typography.titleSmall)
            families.filter{it.second.contains(query,true)}.forEach{(id,name)->
                val family=remember(id){androidx.compose.ui.text.font.FontFamily(systemFace(id))}
                TextButton(onClick={onSelect(id,null)},modifier=Modifier.fillMaxWidth()){
                    Text(name,Modifier.weight(1f),fontFamily=family)
                    Text("Aa 12",fontFamily=family,style=MaterialTheme.typography.titleMedium)
                }
            }
            if(imported.isNotEmpty()){
                Text("Imported fonts",style=MaterialTheme.typography.titleSmall)
                imported.filter{it.second.contains(query,true)}.forEach{(hash,name)->TextButton(onClick={onSelect("sans-serif",hash)}){Text(name)}}
            }
        }
    },confirmButton={TextButton(onClick=onDismiss){Text("Close")}})
}

@Composable
internal fun WhiteRemovalDialog(current:Int,onDismiss:()->Unit,onApply:(Int)->Unit){
    var threshold by remember{mutableStateOf(if(current==0)245f else current.toFloat())}
    AlertDialog(onDismissRequest=onDismiss,title={Text("Remove near-white pixels")},text={
        Column{
            Text("Removes all pixels with red, green and blue above the cutoff, including white details. The original file remains unchanged.")
            Text("Cutoff ${threshold.roundToInt()}");Slider(threshold,{threshold=it},valueRange=200f..255f)
        }
    },confirmButton={TextButton(onClick={onApply(threshold.roundToInt())}){Text("Apply")}},
        dismissButton={Row{
            TextButton(onClick={onApply(0)}){Text("Restore")}
            TextButton(onClick=onDismiss){Text("Cancel")}
        }})
}

@Composable
internal fun BorderDialog(current:Long,onDismiss:()->Unit,onApply:(Long)->Unit){
    var hex by remember{mutableStateOf(String.format(java.util.Locale.US,"%08X",current))}
    val argb=hex.trim().removePrefix("#").let{value->
        when(value.length){6->("FF"+value).toLongOrNull(16);8->value.toLongOrNull(16);else->null}
    }
    AlertDialog(onDismissRequest=onDismiss,title={Text("Border color")},text={
        Column{
            OutlinedTextField(hex,{hex=it},label={Text("RGB or ARGB hex")},singleLine=true)
            if(argb!=null)Box(Modifier.fillMaxWidth().height(40.dp).background(Color(argb.toInt())))
            Row{TextButton(onClick={hex="FFFFFFFF"}){Text("White")}
                TextButton(onClick={hex="FF000000"}){Text("Black")}
                TextButton(onClick={hex="00000000"}){Text("No fill")}}
        }
    },confirmButton={TextButton(onClick={onApply(argb!!)},enabled=argb!=null){Text("Apply")}},
        dismissButton={TextButton(onClick=onDismiss){Text("Cancel")}})
}
