package com.padikit.studio

import android.content.Intent
import android.os.Bundle
import android.net.Uri
import android.util.AtomicFile
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.padikit.core.*
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.*

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState:Bundle?){
        super.onCreate(savedInstanceState);enableEdgeToEdge()
        val prefs=getSharedPreferences("workspace",MODE_PRIVATE)
        val initial=runCatching{
            CanvasSpec(prefs.getString("width","86")!!.toDouble(),prefs.getString("height","54")!!.toDouble(),
                UnitOfMeasure.valueOf(prefs.getString("unit","MM")!!),prefs.getInt("dpi",300))
        }.getOrDefault(CanvasSpec(86.0,54.0,UnitOfMeasure.MM))
        val file=AtomicFile(File(filesDir,"active-workspace.json"))
        val raw=runCatching{file.readFully().toString(Charsets.UTF_8)}.getOrNull() ?: prefs.getString("document",null)
        val document=raw?.let{runCatching{DocumentCodec.decode(it)}.getOrNull()}
        val warning=if(raw!=null && document==null){
            runCatching{File(filesDir,"recovery-${System.currentTimeMillis()}.json").writeText(raw)}
            "Workspace could not open. Check restored project files."
        }else null
        val mode=runCatching{Workspace.valueOf(prefs.getString("mode","HYBRID")!!)}.getOrDefault(Workspace.HYBRID)
        val store=AssetStore(applicationContext)
        val renderer=StudioRenderer(store)
        setContent{
            StudioHome(document ?: StudioDocument(initial),mode,prefs.getBoolean("dark",false),warning,store,renderer){doc,m,d->
                // Only the current document survives restart; undo/redo is session-local.
                val bytes=DocumentCodec.encode(doc).toByteArray()
                val stream=file.startWrite()
                try{stream.write(bytes);file.finishWrite(stream)}catch(t:Throwable){file.failWrite(stream);throw t}
                prefs.edit().putString("mode",m.name).putBoolean("dark",d).apply()
            }
        }
    }
}
private enum class Output(val ext:String,val mime:String,val title:String){
    PNG("png","image/png","PNG artwork"),PDF("pdf","application/pdf","PDF print"),
    SVG("svg","image/svg+xml","SVG cut paths"),DXF("dxf","application/dxf","DXF cut paths"),
    BUNDLE("zip","application/zip","Print + cut ZIP"),PROJECT("padikit","application/zip","Editable project"),
    UPSCALE("png","image/png","Resampled image")
}
@Composable
private fun StudioHome(initial:StudioDocument,initialMode:Workspace,initialDark:Boolean,
                       warning:String?,assets:AssetStore,renderer:StudioRenderer,persist:(StudioDocument,Workspace,Boolean)->Unit){
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    val presetPrefs=remember{context.getSharedPreferences("personal-sizes",android.content.Context.MODE_PRIVATE)}
    var customPresets by remember{mutableStateOf(presetPrefs.all.mapNotNull{entry->
        val value=entry.value as? String ?: return@mapNotNull null
        runCatching{Preset(entry.key,"Custom",DocumentCodec.decode(value).canvas)}.getOrNull()
    }.sortedBy{it.name.lowercase()})}
    var history by remember{mutableStateOf(EditorHistory(initial))}
    var mode by remember{mutableStateOf(initialMode)}
    var dark by remember{mutableStateOf(initialDark)}
    var selected by remember{mutableStateOf<String?>(null)}
    var draw by remember{mutableStateOf(false)}
    var drawingCutId by remember{mutableStateOf<String?>(null)}
    var penOnly by remember{mutableStateOf(false)}
    var smoothing by remember{mutableStateOf(0.65f)}
    var straight by remember{mutableStateOf(false)}
    var snap45 by remember{mutableStateOf(true)}
    var guides by remember{mutableStateOf(true)}
    var showSize by remember{mutableStateOf(false)}
    var dialog by remember{mutableStateOf("")}
    var message by remember{mutableStateOf(warning ?: "")}
    var busy by remember{mutableStateOf("")}
    var transparent by rememberSaveable{mutableStateOf(true)}
    var pendingOutput by rememberSaveable{mutableStateOf(Output.PNG.name)}
    var upscaleFactor by rememberSaveable{mutableStateOf(2)}
    val modelPrefs=remember{context.getSharedPreferences("enhance-model",android.content.Context.MODE_PRIVATE)}
    var model by remember{mutableStateOf(modelPrefs.getString("hash",null)?.let{hash->
        runCatching{
            if(!assets.file(hash).isFile)null else EnhanceModel(hash,modelPrefs.getString("name","Custom model")!!,
                modelPrefs.getInt("width",0),modelPrefs.getInt("height",0),modelPrefs.getInt("scale",0))
        }.getOrNull()
    })}
    var progress by remember{mutableIntStateOf(-1)}
    var comparison by remember{mutableStateOf<Comparison?>(null)}
    val doc=history.current
    val layer=doc.layers.find{it.id==selected}
    fun save(next:StudioDocument){runCatching{persist(next,mode,dark)}.onFailure{message="Autosave failed: ${it.message}"}}
    fun apply(next:EditorHistory){history=next;save(next.current)}
    fun commit(next:StudioDocument)=apply(history.record(next))
    fun addLayer(l:Layer){commit(history.current.add(l));selected=l.id;draw=false;drawingCutId=null}
    fun color(l:Layer,c:Long){commit(doc.setLayer(l.copy(argb=c,cut=null)))}
    fun shape(kind:ShapeKind,text:String=""):Layer{
        val c=history.current.canvas
        val w=c.widthMm()*0.48;val h=c.heightMm()*(if(kind==ShapeKind.TEXT)0.20 else 0.42)
        return Layer(UUID.randomUUID().toString(),when(kind){ShapeKind.TEXT->"Text";ShapeKind.ELLIPSE->"Ellipse";else->"Rectangle"},
            kind,(c.widthMm()-w)/2,(c.heightMm()-h)/2,w,h,
            argb=if(kind==ShapeKind.TEXT)0xFF171717 else 0xFFFFDE59,text=text)
    }
    fun <T> task(label:String,work:()->T,onDone:(T)->Unit){
        if(busy.isNotEmpty())return
        busy=label;message="";progress=-1
        scope.launch{
            try{
                val result=withContext(Dispatchers.IO){work()}
                onDone(result)
            }catch(t:Exception){message=t.message ?: "Operation failed"}
            catch(t:OutOfMemoryError){message="Insufficient memory for this operation. Reduce the resolution."}
            catch(t:LinkageError){message="Native model runtime could not load on this device. Use traditional enhancement."}
            finally{busy="";progress=-1}
        }
    }
    val modelPicker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->
        if(uri!=null)task("Checking custom model",{
            val hash=assets.importModel(uri);val g=LocalEnhancer.inspect(assets.file(hash))
            EnhanceModel(hash,assets.name(uri),g.width,g.height,g.scale)
        }){loaded->
            model=loaded;modelPrefs.edit().putString("hash",loaded.hash).putString("name",loaded.name)
                .putInt("width",loaded.width).putInt("height",loaded.height).putInt("scale",loaded.scale).apply()
            dialog="enhance";message="Custom model loaded"
        }
    }
    fun enhanceImage(original:Layer,ai:Boolean,factor:Int,sharp:Int,range255:Boolean=false){
        if(original.kind!=ShapeKind.IMAGE || original.locked)return
        val selectedModel=model
        if(ai&&selectedModel==null)return
        dialog=""
        task(if(ai)"Running custom AI model" else "Enhancing image",{
            var last=-1
            val report:(Int)->Unit={percent->
                if(percent!=last){last=percent;scope.launch{progress=percent}}
            }
            val hash=if(ai)LocalEnhancer.ai(assets,original,assets.file(requireNotNull(selectedModel).hash),range255,report)
                else LocalEnhancer.traditional(assets,original,factor,sharp,report)
            val sourceHash=requireNotNull(original.asset)
            hash to Comparison(assets.preview(sourceHash,original.whiteThreshold),assets.preview(hash),
                assets.imageSize(sourceHash),assets.imageSize(hash))
        }){(hash,result)->
            val current=history.current.layers.find{it.id==original.id} ?: return@task
            val enhanced=current.copy(id=UUID.randomUUID().toString(),name=current.name+" · "+(if(ai)"Model" else "Enhanced"),
                asset=hash,visible=true,locked=false,cut=null,whiteThreshold=0)
            val stack=history.current.layers.flatMap{item->if(item.id==current.id)listOf(item.copy(visible=false),enhanced) else listOf(item)}
            commit(history.current.copy(layers=stack));selected=enhanced.id
            comparison=result;dialog="compare";message="Enhanced image added. Re-trace cut paths as needed."
        }
    }
    val imagePicker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->
        if(uri!=null)task("Importing original image",{
            val hash=assets.import(uri);val size=assets.imageSize(hash);assets.preview(hash)
            Triple(hash,size,assets.name(uri))
        }){(hash,size,name)->
            val c=history.current.canvas
            val scale=min(c.widthMm()*0.75/size.first,c.heightMm()*0.75/size.second)
            val w=size.first*scale;val h=size.second*scale
            addLayer(Layer(UUID.randomUUID().toString(),name,ShapeKind.IMAGE,(c.widthMm()-w)/2,(c.heightMm()-h)/2,w,h,asset=hash))
        }
    }
    val fontPicker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->
        val l=layer
        if(uri!=null && l?.kind==ShapeKind.TEXT && !l.locked)task("Importing font",{
            assets.importFont(uri)
        }){hash->commit(history.current.setLayer(l.copy(font=hash,cut=null)));message="Font imported"}
    }
    val projectPicker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->
        if(uri!=null)task("Opening project",{
            context.contentResolver.openInputStream(uri)?.use{assets.readProject(it)} ?: throw IOException("Cannot open project")
        }){opened->commit(opened);selected=null;draw=false;message="Project opened"}
    }
    val savePicker=rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()){result->
        val uri=result.data?.data
        if(result.resultCode==android.app.Activity.RESULT_OK && uri!=null){
            val format=Output.valueOf(pendingOutput)
            val snapshot=history.current
            val image=layer
            task("Exporting ${format.title}",{
                val temp=File.createTempFile("export-",".tmp",context.cacheDir)
                try{
                    temp.outputStream().buffered().use{out->
                        when(format){
                            Output.PNG->renderer.png(snapshot,out,transparent)
                            Output.PDF->renderer.pdf(snapshot,out)
                            Output.SVG->{renderer.validateCuts(snapshot);out.write(CutExport.svg(snapshot).toByteArray())}
                            Output.DXF->{renderer.validateCuts(snapshot);out.write(CutExport.dxf(snapshot).toByteArray())}
                            Output.PROJECT->assets.writeProject(snapshot,out)
                            Output.BUNDLE->renderer.bundle(snapshot,out,transparent)
                            Output.UPSCALE->{
                                val hash=requireNotNull(image?.asset){"Select an image first"}
                                val (w,h)=assets.imageSize(hash)
                                val target=CanvasSpec(w.toDouble()*upscaleFactor,h.toDouble()*upscaleFactor,UnitOfMeasure.PX,300)
                                val full=StudioDocument(target,listOf(image.copy(x=0.0,y=0.0,width=target.widthMm(),height=target.heightMm(),cut=null,visible=true)))
                                renderer.png(full,out,true)
                            }
                        }
                    }
                    context.contentResolver.openOutputStream(uri,"wt")?.use{out->temp.inputStream().use{it.copyTo(out)}}
                        ?: throw IOException("Cannot write selected destination")
                }finally{temp.delete()}
            }){message="${format.title} exported"}
        }
    }
    fun export(format:Output){
        pendingOutput=format.name
        val name=if(format==Output.PROJECT)"Padikit-project" else if(format==Output.UPSCALE)"Padikit-${upscaleFactor}x" else "Padikit-${format.name.lowercase()}"
        savePicker.launch(Intent(Intent.ACTION_CREATE_DOCUMENT).apply{
            addCategory(Intent.CATEGORY_OPENABLE);type=format.mime;putExtra(Intent.EXTRA_TITLE,"$name.${format.ext}")
        })
    }
    MaterialTheme(colorScheme=if(dark)darkColorScheme(primary=Color(0xFFFFDE59),onPrimary=Color.Black)
        else lightColorScheme(primary=Color(0xFF6351A3))){
        Surface(Modifier.fillMaxSize()){
            Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(12.dp),verticalArrangement=Arrangement.spacedBy(7.dp)){
                Row(verticalAlignment=Alignment.CenterVertically){
                    Text("Padikit Studio",style=MaterialTheme.typography.headlineSmall,modifier=Modifier.weight(1f))
                    TextButton(onClick={dark=!dark;save(doc)}){Text(if(dark)"Day" else "Night")}
                    Button(onClick={dialog="export"}){Text("Export")}
                }
                Selector("Workspace",mode,Workspace.entries,{it.label}){mode=it;draw=false;drawingCutId=null;save(doc)}
                Row(verticalAlignment=Alignment.CenterVertically){
                    val (pw,ph)=doc.canvas.pixelSize()
                    Column(Modifier.weight(1f)){
                        Text("${doc.canvas.width} × ${doc.canvas.height} ${doc.canvas.unit.label}",style=MaterialTheme.typography.titleMedium)
                        Text("$pw × $ph px · ${doc.canvas.dpi} DPI",style=MaterialTheme.typography.labelMedium)
                    }
                    TextButton(onClick={showSize=!showSize}){Text("Size")}
                    TextButton(onClick={dialog="project"}){Text("Project")}
                }
                if(showSize)CanvasSettings(doc.canvas,customPresets,{name,spec->
                    presetPrefs.edit().putString(name,DocumentCodec.encode(StudioDocument(spec))).apply()
                    customPresets=(customPresets.filterNot{it.name==name}+Preset(name,"Custom",spec)).sortedBy{it.name.lowercase()}
                    message="Personal size saved"
                },{name->
                    presetPrefs.edit().remove(name).apply();customPresets=customPresets.filterNot{it.name==name}
                }){commit(doc.copy(canvas=it));showSize=false}
                Artboard(doc,selected,renderer,draw,penOnly,smoothing,straight&&drawingCutId==null,snap45,guides,{selected=it},{commit(it)}){stroke->
                    val target=history.current.layers.find{it.id==drawingCutId && !it.locked}
                    if(target==null){addLayer(stroke);draw=true}
                    else{
                        val points=stroke.points.map{DocPoint(stroke.x+it.x*stroke.width-target.x,
                            stroke.y+it.y*stroke.height-target.y)}
                        val area=points.indices.sumOf{i->val a=points[i];val b=points[(i+1)%points.size];a.x*b.y-b.x*a.y}
                        if(points.size<3 || abs(area)<0.01)message="Draw a closed outline around the selected artwork."
                        else{
                            commit(history.current.setLayer(target.copy(cut=CutOutline(0.0,0.0,listOf(points)))))
                            drawingCutId=null;draw=false;message="Manual cut path added"
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(5.dp)){
                    if(mode!=Workspace.PRODUCTION){
                        OutlinedButton(onClick={imagePicker.launch(arrayOf("image/*"))}){Text("+ Image")}
                        if(mode!=Workspace.ENHANCE){
                            OutlinedButton(onClick={dialog="addText"}){Text("+ Text")}
                            OutlinedButton(onClick={addLayer(shape(ShapeKind.RECTANGLE))}){Text("+ Rect")}
                            OutlinedButton(onClick={addLayer(shape(ShapeKind.ELLIPSE))}){Text("+ Oval")}
                        }
                    }
                    if(draw || mode==Workspace.HYBRID || mode==Workspace.STUDIO){
                        Button(onClick={draw=!draw;drawingCutId=null}){Text(if(draw)"Select" else "Draw")}
                    }
                    if(mode==Workspace.PRODUCTION || mode==Workspace.HYBRID)
                        OutlinedButton(onClick={dialog="sheet"},enabled=layer!=null){Text("Arrange")}
                    if(mode==Workspace.ENHANCE){
                        OutlinedButton(onClick={dialog="enhance"},enabled=layer?.kind==ShapeKind.IMAGE && !layer.locked){Text("Enhance")}
                        OutlinedButton(onClick={dialog="upscale"},enabled=layer?.kind==ShapeKind.IMAGE){Text("Quick PNG 2× / 4×")}
                    }
                }
                if(draw){
                    if(drawingCutId!=null)Text("Draw around the artwork; releasing the pen closes the cut path.",style=MaterialTheme.typography.bodySmall)
                    Row(verticalAlignment=Alignment.CenterVertically){
                        Checkbox(penOnly,{penOnly=it});Text("Stylus only")
                        Text("Smooth ${(smoothing*100).roundToInt()}%",Modifier.padding(start=10.dp))
                    }
                    if(drawingCutId==null)Row(verticalAlignment=Alignment.CenterVertically){
                        Checkbox(straight,{straight=it});Text("Straight line")
                        if(straight){Checkbox(snap45,{snap45=it});Text("45° snap")}
                    }
                    if(!straight||drawingCutId!=null)Slider(smoothing,{smoothing=it},valueRange=0f..1f)
                }
                Row(horizontalArrangement=Arrangement.spacedBy(6.dp),verticalAlignment=Alignment.CenterVertically){
                    OutlinedButton(onClick={apply(history.undo())},enabled=history.past.isNotEmpty(),modifier=Modifier.weight(1f)){Text("Undo")}
                    OutlinedButton(onClick={apply(history.redo())},enabled=history.future.isNotEmpty(),modifier=Modifier.weight(1f)){Text("Redo")}
                    TextButton(onClick={guides=!guides}){Text(if(guides)"Hide cut" else "Show cut")}
                }
                if(layer!=null){
                    LayerTools(layer,doc,{commit(doc.setLayer(it))},{commit(doc.reorder(layer.id,it))},
                        {commit(doc.delete(layer.id));selected=null},
                        {action->if(action=="manualCut"){drawingCutId=layer.id;draw=true;message=""}else dialog=action},
                        {fontPicker.launch(arrayOf("*/*"))},
                        {val copy=layer.copy(id=UUID.randomUUID().toString(),name="${layer.name} copy",x=layer.x+2,y=layer.y+2,locked=false);addLayer(copy)})
                }
                Text("Layers · ${doc.layers.size}",style=MaterialTheme.typography.titleMedium)
                if(doc.layers.isEmpty())Text("Import an image or add shapes to start.",style=MaterialTheme.typography.bodySmall)
                else LazyColumn(Modifier.heightIn(max=220.dp),verticalArrangement=Arrangement.spacedBy(3.dp)){
                    items(doc.layers.asReversed(),key={it.id}){item->
                        Surface(Modifier.fillMaxWidth().clickable{selected=item.id;draw=false;drawingCutId=null},
                            color=if(item.id==selected)MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                            shape=MaterialTheme.shapes.medium){
                            Row(Modifier.padding(10.dp),verticalAlignment=Alignment.CenterVertically){
                                Box(Modifier.size(17.dp).background(Color(item.argb.toInt())))
                                Spacer(Modifier.width(8.dp));Text(item.name,Modifier.weight(1f),maxLines=1)
                                Text(listOfNotNull(if(item.visible)null else "Hidden",if(item.locked)"Locked" else null,
                                    if(item.cut!=null)"Cut" else null).joinToString(" · "),style=MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
                if(message.isNotEmpty())Text(message,style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.primary)
            }
        }
        val close={dialog=""}
        when(dialog){
            "addText"->TextEditor("",close){addLayer(shape(ShapeKind.TEXT,it));close()}
            "editText"->layer?.let{l->TextEditor(l.text,close){commit(doc.setLayer(l.copy(text=it,cut=null)));close()}}
            "border"->layer?.let{l->BorderDialog(l.borderArgb,close){argb->commit(doc.setLayer(l.copy(borderArgb=argb)));close()}}
            "fonts"->layer?.let{l->FontDialog(assets.importedFonts(),close){system,hash->
                commit(doc.setLayer(l.copy(systemFont=system,font=hash,cut=null)));close()
            }}
            "background"->layer?.let{l->WhiteRemovalDialog(l.whiteThreshold,close){threshold->
                close()
                task("Updating image preview",{assets.preview(requireNotNull(l.asset),threshold)}){bitmap->
                    if(bitmap==null)message="Unable to render the preview"
                    else commit(history.current.setLayer(l.copy(whiteThreshold=threshold,cut=null)))
                }
            }}
            "geometry"->layer?.let{l->GeometryDialog(l,close){commit(doc.setLayer(it));close()}}
            "offset"->layer?.let{l->OffsetDialog(l,close){offset,threshold,holes->
                close();task("Tracing sticker outline",{renderer.trace(l,offset,threshold,holes)}){cut->
                    commit(history.current.setLayer(l.copy(cut=cut)))
                    message="Offset ${cut.offsetMm} mm · trace grid ${"%.2f".format(cut.sampleMm)} mm"
                }
            }}
            "sheet"->layer?.let{l->SheetDialog(l,close){sheet,margin,gap,qty->
                runCatching{SheetLayout.arrange(l,sheet,margin,gap,qty){UUID.randomUUID().toString()}}
                    .onSuccess{commit(it);selected=null;close()}.onFailure{message=it.message ?: "Layout failed";close()}
            }}
            "project"->AlertDialog(onDismissRequest=close,title={Text("Project files")},text={
                Column{
                    TextButton(onClick={close();export(Output.PROJECT)}){Text("Save editable project")}
                    TextButton(onClick={close();projectPicker.launch(arrayOf("*/*"))}){Text("Open project")}
                    TextButton(onClick={dialog="new"}){Text("New blank workspace")}
                }
            },confirmButton={TextButton(onClick=close){Text("Close")}})
            "new"->AlertDialog(onDismissRequest=close,title={Text("New workspace?")},
                text={Text("The current workspace can be recovered with Undo during this session. Save a project file first to keep it permanently.")},
                confirmButton={TextButton(onClick={commit(StudioDocument(doc.canvas));selected=null;close()}){Text("New")}},
                dismissButton={TextButton(onClick=close){Text("Cancel")}})
            "export"->AlertDialog(onDismissRequest=close,title={Text("Export")},text={
                Column(Modifier.verticalScroll(rememberScrollState())){
                    Row(verticalAlignment=Alignment.CenterVertically){Checkbox(transparent,{transparent=it});Text("Transparent PNG")}
                    Output.entries.filter{it!=Output.UPSCALE}.forEach{format->
                        TextButton(onClick={close();export(format)}){Text(format.title+" · "+format.ext.uppercase())}
                    }
                    Text("PNG uses the canvas DPI. Cut files contain closed cut paths only. Print at actual size.",style=MaterialTheme.typography.bodySmall)
                }
            },confirmButton={TextButton(onClick=close){Text("Close")}})
            "enhance"->layer?.let{l->EnhanceDialog(model,close,{close();modelPicker.launch(arrayOf("*/*"))},
                {model=null;modelPrefs.edit().clear().apply()},
                {factor,sharp->enhanceImage(l,false,factor,sharp)},
                {range->enhanceImage(l,true,1,0,range)})}
            "compare"->comparison?.let{CompareDialog(it){comparison=null;close()}}
            "upscale"->AlertDialog(onDismissRequest=close,title={Text("Resample image")},text={
                Column{
                    Text("Offline filtered enlargement, preserves transparency. This is traditional resampling.")
                    Row{listOf(2,4).forEach{f->TextButton(onClick={upscaleFactor=f;close();export(Output.UPSCALE)}){Text("${f}× PNG")}}}
                }
            },confirmButton={TextButton(onClick=close){Text("Cancel")}})
        }
        if(busy.isNotEmpty())AlertDialog(onDismissRequest={},title={Text(busy)},text={
            if(progress<0)CircularProgressIndicator() else Column{
                LinearProgressIndicator(progress={progress.coerceIn(0,100)/100f},modifier=Modifier.fillMaxWidth())
                Text("${progress.coerceIn(0,100)}%")
            }
        },confirmButton={})
    }
}
