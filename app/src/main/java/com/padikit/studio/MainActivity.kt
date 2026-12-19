package com.padikit.studio

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.ui.unit.dp
import com.padikit.core.*

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val prefs = getSharedPreferences("workspace", MODE_PRIVATE)
        val initial = runCatching {
            CanvasSpec(prefs.getString("width","86")!!.toDouble(),prefs.getString("height","54")!!.toDouble(),
                UnitOfMeasure.valueOf(prefs.getString("unit","MM")!!),prefs.getInt("dpi",300))
        }.getOrDefault(CanvasSpec(86.0,54.0,UnitOfMeasure.MM))
        val initialWorkspace = runCatching { Workspace.valueOf(prefs.getString("mode","HYBRID")!!) }.getOrDefault(Workspace.HYBRID)
        setContent {
            StudioHome(initial,initialWorkspace,prefs.getBoolean("dark",false)) { spec, mode, dark ->
                prefs.edit().putString("width",spec.width.toString()).putString("height",spec.height.toString())
                    .putString("unit",spec.unit.name).putInt("dpi",spec.dpi).putString("mode",mode.name)
                    .putBoolean("dark",dark).apply()
            }
        }
    }
}

@Composable
private fun StudioHome(initial: CanvasSpec, initialWorkspace: Workspace, initialDark: Boolean,
                       persist: (CanvasSpec,Workspace,Boolean)->Unit) {
    var spec by remember { mutableStateOf(initial) }
    var mode by remember { mutableStateOf(initialWorkspace) }
    var dark by remember { mutableStateOf(initialDark) }
    var width by remember { mutableStateOf(initial.width.toString()) }
    var height by remember { mutableStateOf(initial.height.toString()) }
    var dpi by remember { mutableStateOf(initial.dpi.toString()) }
    var unit by remember { mutableStateOf(initial.unit) }
    var presetName by remember { mutableStateOf("Custom canvas") }
    var error by remember { mutableStateOf<String?>(null) }
    fun apply(next: CanvasSpec) {
        spec = next
        width = next.width.toString(); height = next.height.toString(); unit = next.unit; dpi = next.dpi.toString()
        error = null
        persist(next,mode,dark)
    }
    MaterialTheme(colorScheme = if(dark) darkColorScheme(primary=Color(0xFFFFDE59),onPrimary=Color.Black)
        else lightColorScheme(primary=Color(0xFF6351A3))) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                    Text("Padikit Studio",style=MaterialTheme.typography.headlineSmall,modifier=Modifier.weight(1f))
                    TextButton(onClick={dark=!dark;persist(spec,mode,dark)}) { Text(if(dark) "Day" else "Night") }
                }
                Text("Foundation build · 0.0.1",style=MaterialTheme.typography.labelMedium)
                Selector("Workspace",mode,Workspace.entries,{it.label}) { mode=it;persist(spec,mode,dark) }
                Text("Create design",style=MaterialTheme.typography.titleLarge)
                Selector("Canvas preset",presetName,listOf("Custom canvas")+Presets.all.map{it.name},{it}) { name ->
                    presetName=name
                    Presets.all.find{it.name==name}?.let{apply(it.canvas)}
                }
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(width,{width=it}, modifier=Modifier.weight(1f),label={Text("Width")},singleLine=true)
                    OutlinedTextField(height,{height=it}, modifier=Modifier.weight(1f),label={Text("Height")},singleLine=true)
                }
                Selector("Units",unit,UnitOfMeasure.entries,{it.label}) {unit=it}
                OutlinedTextField(dpi,{dpi=it},label={Text("DPI")},singleLine=true,modifier=Modifier.fillMaxWidth())
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick={val old=width;width=height;height=old}) { Text("Swap") }
                    Button(onClick={
                        runCatching { CanvasSpec(width.toDouble(),height.toDouble(),unit,dpi.toInt()) }
                            .onSuccess {presetName="Custom canvas";apply(it)}
                            .onFailure {error="Enter valid positive dimensions and DPI (1–2400)."}
                    }) { Text("Apply size") }
                }
                error?.let{Text(it,color=MaterialTheme.colorScheme.error)}
                val (pw,ph)=spec.pixelSize()
                Canvas(Modifier.fillMaxWidth().height(240.dp).background(MaterialTheme.colorScheme.surfaceVariant)) {
                    val availableW=size.width*0.85f; val availableH=size.height*0.85f
                    val aspect=pw.toFloat()/ph.toFloat()
                    val w=minOf(availableW,availableH*aspect);val h=w/aspect
                    drawRect(Color.White,topLeft=Offset((size.width-w)/2,(size.height-h)/2),size=Size(w,h))
                }
                Text("${spec.width} × ${spec.height} ${spec.unit.label} · $pw × $ph px")
                Text("Canvas preview only. Drawing, image import and exports are next milestones.",
                    style=MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun <T> Selector(label: String, selected: T, values: List<T>, display: (T)->String, onSelect: (T)->Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick={open=true},modifier=Modifier.fillMaxWidth()) { Text("$label: ${display(selected)}") }
        DropdownMenu(expanded=open,onDismissRequest={open=false},modifier=Modifier.heightIn(max=320.dp)) {
            values.forEach { item ->
                DropdownMenuItem(text={Text(display(item))},onClick={open=false;onSelect(item)})
            }
        }
    }
}
