package com.padikit.studio

import android.content.Intent
import android.os.Bundle
import android.net.Uri
import android.util.AtomicFile
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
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
        val mode=runCatching{Workspace.valueOf(prefs.getString("mode","CREATIVE")!!)}.getOrDefault(Workspace.CREATIVE)
        val library=ProjectLibrary(applicationContext)
        val warning=runCatching{library.recoverLegacy(initial,mode)}.getOrElse{it.message ?: "Workspace migration failed; original retained"}
        val store=AssetStore(applicationContext)
        val renderer=StudioRenderer(store)
        setContent{
            ProjectApp(library,store,renderer,prefs.getBoolean("dark",false),warning){dark->
                prefs.edit().putBoolean("dark",dark).apply()
            }
        }
    }
}
@Composable
private fun ProjectApp(library:ProjectLibrary,assets:AssetStore,renderer:StudioRenderer,initialDark:Boolean,warning:String?,onTheme:(Boolean)->Unit){
    var projects by remember{mutableStateOf(library.load())}
    var active by rememberSaveable{mutableStateOf(if(library.autoResume)projects.find{it.id==library.lastId&&!it.archived}?.id else null)}
    var dark by remember{mutableStateOf(initialDark)}
    var auto by remember{mutableStateOf(library.autoResume)}
    var notice by remember{mutableStateOf(warning)}
    var importing by remember{mutableStateOf(false)}
    val scope=rememberCoroutineScope();val context=LocalContext.current
    fun put(p:LocalProject){library.save(p);projects=(projects.filterNot{it.id==p.id}+p).sortedByDescending{it.modified}}
    fun create(name:String,doc:StudioDocument,mode:Workspace){
        runCatching{library.create(name,doc,mode)}.onSuccess{p->projects=listOf(p)+projects;active=p.id}
            .onFailure{notice=it.message ?: "Could not create project"}
    }
    val importPicker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->
        if(uri!=null&&!importing){
            importing=true
            scope.launch{
                try{
                    val (name,doc)=withContext(Dispatchers.IO){
                        val d=context.contentResolver.openInputStream(uri)?.use{assets.readProject(it)} ?: throw IOException("Cannot open project")
                        assets.name(uri).substringBeforeLast('.') to d
                    }
                    create(name,doc,Workspace.CREATIVE)
                }catch(t:Exception){notice=t.message ?: "Project import failed"}finally{importing=false}
            }
        }
    }
    val project=projects.find{it.id==active&&!it.archived}
    if(project==null){
        CreativeDashboard(projects,library.lastId,dark,notice,auto,renderer,{dark=!dark;onTheme(dark)},
            {auto=it;library.autoResume=it},{p->if(p.archived)notice="Restore the archived project first." else{library.lastId=p.id;active=p.id}},
            ::create,{p->runCatching{put(p.copy(modified=System.currentTimeMillis()))}.onFailure{notice=it.message}},
            {importPicker.launch(arrayOf("*/*"))})
    }else key(project.id){
        StudioHome(project,dark,assets,renderer,{active=null},
            {doc->create("Untitled project",doc,Workspace.CREATIVE)},
            {name,doc->create(name,doc,Workspace.CREATIVE)}
        ){doc,m,d,view->
            val latest=projects.find{it.id==project.id} ?: project
            put(latest.copy(document=doc,mode=m,view=view,modified=System.currentTimeMillis()))
            library.lastId=project.id;dark=d;onTheme(d)
        }
    }
    if(importing)CreativeTheme(dark){AlertDialog(onDismissRequest={},title={Text("Importing project")},text={CircularProgressIndicator()},confirmButton={})}
}
private enum class Output(val ext:String,val mime:String,val title:String){
    PNG("png","image/png","PNG artwork"),PDF("pdf","application/pdf","PDF print"),
    SVG("svg","image/svg+xml","SVG cut paths"),DXF("dxf","application/dxf","DXF cut paths"),
    BUNDLE("zip","application/zip","Print + cut ZIP"),PROJECT("padikit","application/zip","Editable project"),
    UPSCALE("png","image/png","Resampled image")
}
@Composable
private fun StudioHome(project:LocalProject,initialDark:Boolean,assets:AssetStore,renderer:StudioRenderer,
                       onDashboard:()->Unit,onNew:(StudioDocument)->Unit,onImportProject:(String,StudioDocument)->Unit,
                       persist:(StudioDocument,Workspace,Boolean,ProjectView)->Unit){
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    val presetPrefs=remember{context.getSharedPreferences("personal-sizes",android.content.Context.MODE_PRIVATE)}
    var customPresets by remember{mutableStateOf(presetPrefs.all.mapNotNull{entry->
        val value=entry.value as? String ?: return@mapNotNull null
        runCatching{Preset(entry.key,"Custom",DocumentCodec.decode(value).canvas)}.getOrNull()
    }.sortedBy{it.name.lowercase()})}
    var history by remember{mutableStateOf(EditorHistory(project.document))}
    var mode by remember{mutableStateOf(project.mode)}
    var dark by remember{mutableStateOf(initialDark)}
    var selected by remember{mutableStateOf(project.view.selected)}
    var view by remember{mutableStateOf(project.view)}
    var navigate by remember{mutableStateOf(false)}
    var draw by remember{mutableStateOf(false)}
    var drawingCutId by remember{mutableStateOf<String?>(null)}
    var penOnly by remember{mutableStateOf(false)}
    var smoothing by remember{mutableStateOf(0.65f)}
    var straight by remember{mutableStateOf(false)}
    var snap45 by remember{mutableStateOf(true)}
    var guides by remember{mutableStateOf(true)}
    var showSize by remember{mutableStateOf(false)}
    var dialog by remember{mutableStateOf("")}
    var message by remember{mutableStateOf("")}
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
    fun save(next:StudioDocument){runCatching{persist(next,mode,dark,view.copy(selected=selected))}.onFailure{message="Autosave failed: ${it.message}"}}
    fun apply(next:EditorHistory){history=next;save(next.current)}
    fun commit(next:StudioDocument)=apply(history.record(next))
    fun addLayer(l:Layer){selected=l.id;commit(history.current.add(l));draw=false;drawingCutId=null}
    fun color(l:Layer,c:Long){commit(doc.setLayer(l.copy(argb=c,cut=null)))}
    fun shape(kind:ShapeKind,text:String=""):Layer{
        val c=history.current.canvas
        val w=c.widthMm()*0.48;val h=c.heightMm()*(if(kind==ShapeKind.TEXT)0.20 else 0.42)
        return Layer(UUID.randomUUID().toString(),when(kind){ShapeKind.TEXT->"Text";ShapeKind.ELLIPSE->"Ellipse";ShapeKind.TRIANGLE->"Triangle";ShapeKind.STAR->"Star";else->"Rectangle"},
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
            (context.contentResolver.openInputStream(uri)?.use{assets.readProject(it)} ?: throw IOException("Cannot open project")) to assets.name(uri).substringBeforeLast('.')
        }){(opened,name)->save(history.current);onImportProject(name,opened)}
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
                                val full=StudioDocument(target,listOf(image.copy(x=0.0,y=0.0,width=target.widthMm(),height=target.heightMm(),cut=null,visible=true,rotation=0.0,flipX=false,flipY=false)))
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
        val name=if(format==Output.PROJECT)project.title.replace(Regex("[^a-zA-Z0-9 _-]"),"_").take(80) else if(format==Output.UPSCALE)"Padikit-${upscaleFactor}x" else "Padikit-${format.name.lowercase()}"
        savePicker.launch(Intent(Intent.ACTION_CREATE_DOCUMENT).apply{
            addCategory(Intent.CATEGORY_OPENABLE);type=format.mime;putExtra(Intent.EXTRA_TITLE,"$name.${format.ext}")
        })
    }
    BackHandler(enabled=busy.isEmpty()){if(dialog.isNotEmpty())dialog="" else{save(doc);onDashboard()}}
    CreativeTheme(dark){
        Surface(Modifier.fillMaxSize(),color=MaterialTheme.colorScheme.background){
            Column(Modifier.safeDrawingPadding().padding(horizontal=10.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
                Row(Modifier.fillMaxWidth().padding(top=5.dp),verticalAlignment=Alignment.CenterVertically){
                    TextButton(onClick={save(doc);onDashboard()},contentPadding=PaddingValues(6.dp)){Text("‹ Projects")}
                    Column(Modifier.weight(1f)){
                        Text(project.title,style=MaterialTheme.typography.titleMedium,maxLines=1)
                        Text("Autosave · ${doc.canvas.dpi} DPI",style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.primary)
                    }
                    Button(onClick={dialog="export"},contentPadding=PaddingValues(horizontal=13.dp,vertical=7.dp)){Text("Export")}
                }
                Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(5.dp)){
                    Workspace.entries.forEach{m->FilterChip(m==mode,{mode=m;draw=false;drawingCutId=null;navigate=false;save(doc)},{Text(m.label)})}
                }
                Row(verticalAlignment=Alignment.CenterVertically){
                    Column(Modifier.weight(1f)){
                        Text("${doc.canvas.width} × ${doc.canvas.height} ${doc.canvas.unit.label}",style=MaterialTheme.typography.labelLarge)
                        Text("${(view.zoom*100).roundToInt()}% · ${doc.layers.size} layers",style=MaterialTheme.typography.labelSmall)
                    }
                    TextButton(onClick={view=view.copy(zoom=(view.zoom/1.2f).coerceAtLeast(.5f));save(doc)},contentPadding=PaddingValues(3.dp)){Text("−")}
                    TextButton(onClick={view=view.copy(zoom=1f,panX=0f,panY=0f);save(doc)},contentPadding=PaddingValues(3.dp)){Text("Fit")}
                    TextButton(onClick={view=view.copy(zoom=(view.zoom*1.2f).coerceAtMost(8f));save(doc)},contentPadding=PaddingValues(3.dp)){Text("+")}
                    TextButton(onClick={dialog="size"},contentPadding=PaddingValues(3.dp)){Text("Size")}
                }
                Artboard(doc,selected,renderer,draw,penOnly,smoothing,straight&&drawingCutId==null,snap45,guides,view,navigate,
                    modifier=Modifier.weight(1f).fillMaxWidth(),
                    onView={view=it.copy(selected=selected);save(history.current)},
                    onSelect={selected=it;save(history.current)},onCommit={commit(it)}){stroke->
                    val target=history.current.layers.find{it.id==drawingCutId && !it.locked}
                    if(target==null){addLayer(stroke);draw=true}
                    else{
                        val points=stroke.points.map{target.worldToLocal(DocPoint(stroke.x+it.x*stroke.width,stroke.y+it.y*stroke.height))}
                        val area=points.indices.sumOf{i->val a=points[i];val b=points[(i+1)%points.size];a.x*b.y-b.x*a.y}
                        if(points.size<3 || abs(area)<0.01)message="Draw a closed outline around the selected artwork."
                        else{
                            commit(history.current.setLayer(target.copy(cut=CutOutline(0.0,0.0,listOf(points)))))
                            drawingCutId=null;draw=false;message="Manual cut path added"
                        }
                    }
                }
                Row(Modifier.horizontalScroll(rememberScrollState()),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(3.dp)){
                    FilterChip(!draw&&!navigate,{draw=false;navigate=false;drawingCutId=null},{Text("Select")})
                    FilterChip(navigate,{navigate=!navigate;draw=false;drawingCutId=null},{Text("Pan / zoom")})
                    FilterChip(draw,{draw=!draw;navigate=false;drawingCutId=null},{Text("Draw")})
                    TextButton(onClick={apply(history.undo())},enabled=history.past.isNotEmpty(),contentPadding=PaddingValues(4.dp)){Text("Undo")}
                    TextButton(onClick={apply(history.redo())},enabled=history.future.isNotEmpty(),contentPadding=PaddingValues(4.dp)){Text("Redo")}
                    TextButton(onClick={guides=!guides},contentPadding=PaddingValues(4.dp)){Text(if(guides)"Hide cut" else "Show cut")}
                }
                if(draw)Row(verticalAlignment=Alignment.CenterVertically){
                    Text(if(drawingCutId!=null)"Draw around artwork" else "Pen · smooth ${(smoothing*100).roundToInt()}%",Modifier.weight(1f),style=MaterialTheme.typography.labelMedium)
                    TextButton(onClick={dialog="pen"}){Text("Pen settings")}
                }
                if(layer!=null){
                    Surface(color=MaterialTheme.colorScheme.surface,shape=MaterialTheme.shapes.large,modifier=Modifier.fillMaxWidth()){
                        Column(Modifier.padding(horizontal=9.dp,vertical=5.dp)){
                            Row(verticalAlignment=Alignment.CenterVertically){
                                Column(Modifier.weight(1f)){
                                    Text(layer.name,style=MaterialTheme.typography.titleSmall,maxLines=1)
                                    Text("${"%.1f".format(layer.width)} × ${"%.1f".format(layer.height)} mm · ${layer.rotation.roundToInt()}°",style=MaterialTheme.typography.labelSmall)
                                }
                                TextButton(onClick={commit(doc.setLayer(layer.copy(locked=!layer.locked)))},contentPadding=PaddingValues(6.dp)){Text(if(layer.locked)"Unlock" else "Lock")}
                                TextButton(onClick={dialog="geometry"},enabled=!layer.locked,contentPadding=PaddingValues(5.dp)){Text("Transform")}
                            }
                            Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(5.dp)){
                                OutlinedButton(onClick={dialog="trace"},enabled=!layer.locked&&layer.kind!=ShapeKind.CUT_PATH,contentPadding=PaddingValues(horizontal=10.dp,vertical=3.dp)){Text("Trace")}
                                OutlinedButton(onClick={dialog="offset"},enabled=!layer.locked&&layer.kind!=ShapeKind.CUT_PATH,contentPadding=PaddingValues(horizontal=10.dp,vertical=3.dp)){Text("Offset")}
                                TextButton(onClick={dialog="properties"},contentPadding=PaddingValues(horizontal=8.dp)){Text("Properties")}
                            }
                        }
                    }
                }
                Surface(shape=MaterialTheme.shapes.extraLarge,color=MaterialTheme.colorScheme.surface,modifier=Modifier.fillMaxWidth()){
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal=6.dp,vertical=5.dp),horizontalArrangement=Arrangement.spacedBy(2.dp),verticalAlignment=Alignment.CenterVertically){
                        TextButton(onClick={imagePicker.launch(arrayOf("image/*"))}){Text("+ Image")}
                        TextButton(onClick={dialog="addText"}){Text("+ Text")}
                        TextButton(onClick={dialog="shapes"}){Text("Shapes")}
                        TextButton(onClick={dialog="layers"}){Text("Layers")}
                        if(mode==Workspace.PRODUCTION||mode==Workspace.HYBRID)TextButton(onClick={dialog="sheet"},enabled=layer!=null){Text("Arrange")}
                        if(mode==Workspace.ENHANCE){
                            TextButton(onClick={dialog="enhance"},enabled=layer?.kind==ShapeKind.IMAGE&&!layer.locked){Text("Enhance")}
                            TextButton(onClick={dialog="upscale"},enabled=layer?.kind==ShapeKind.IMAGE){Text("Quick PNG")}
                        }
                        TextButton(onClick={dialog="project"}){Text("More")}
                    }
                }
                if(message.isNotEmpty())Row(verticalAlignment=Alignment.CenterVertically){
                    Text(message,Modifier.weight(1f),style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.primary,maxLines=2)
                    TextButton(onClick={message=""},contentPadding=PaddingValues(3.dp)){Text("Dismiss")}
                }
            }
        }
        val close={dialog=""}
        when(dialog){
            "size"->AlertDialog(onDismissRequest=close,title={Text("Canvas size")},text={
                Column(Modifier.verticalScroll(rememberScrollState())){
                    CanvasSettings(doc.canvas,customPresets,{name,spec->
                        presetPrefs.edit().putString(name,DocumentCodec.encode(StudioDocument(spec))).apply()
                        customPresets=(customPresets.filterNot{it.name==name}+Preset(name,"Custom",spec)).sortedBy{it.name.lowercase()}
                    },{name->presetPrefs.edit().remove(name).apply();customPresets=customPresets.filterNot{it.name==name}}){
                        view=ProjectView();commit(doc.copy(canvas=it));close()
                    }
                }
            },confirmButton={TextButton(onClick=close){Text("Close")}})
            "pen"->AlertDialog(onDismissRequest=close,title={Text("Pen and line correction")},text={
                Column{
                    Row(verticalAlignment=Alignment.CenterVertically){Checkbox(penOnly,{penOnly=it});Text("Stylus only")}
                    Row(verticalAlignment=Alignment.CenterVertically){Checkbox(straight,{straight=it});Text("Straight line")}
                    Row(verticalAlignment=Alignment.CenterVertically){Checkbox(snap45,{snap45=it});Text("45° snap")}
                    Text("Smooth ${(smoothing*100).roundToInt()}%");Slider(smoothing,{smoothing=it})
                }
            },confirmButton={TextButton(onClick=close){Text("Done")}})
            "shapes"->AlertDialog(onDismissRequest=close,title={Text("Add shape")},text={
                Column{
                    listOf(ShapeKind.RECTANGLE to "Rectangle",ShapeKind.ELLIPSE to "Ellipse",ShapeKind.TRIANGLE to "Triangle",ShapeKind.STAR to "Star").forEach{(k,n)->TextButton(onClick={addLayer(shape(k));close()}){Text(n)}}
                }
            },confirmButton={TextButton(onClick=close){Text("Close")}})
            "layers"->AlertDialog(onDismissRequest=close,title={Text("Layers · ${doc.layers.size}")},text={
                LazyColumn(Modifier.heightIn(max=420.dp)){
                    items(doc.layers.asReversed(),key={it.id}){item->
                        Surface(Modifier.fillMaxWidth().clickable{selected=item.id;draw=false;navigate=false;drawingCutId=null;save(doc);dialog="properties"},
                            color=if(item.id==selected)MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,shape=MaterialTheme.shapes.medium){
                            Row(Modifier.padding(10.dp),verticalAlignment=Alignment.CenterVertically){
                                Box(Modifier.size(17.dp).background(Color(item.argb.toInt())));Spacer(Modifier.width(8.dp))
                                Column(Modifier.weight(1f)){Text(item.name,maxLines=1);Text(listOfNotNull(if(item.visible)null else "Hidden",if(item.locked)"Locked" else null,if(item.cut!=null)"Cut" else null).joinToString(" · "),style=MaterialTheme.typography.labelSmall)}
                            }
                        }
                    }
                }
            },confirmButton={TextButton(onClick=close){Text("Done")}})
            "properties"->layer?.let{l->AlertDialog(onDismissRequest=close,title={Text("Layer properties")},text={
                Column(Modifier.verticalScroll(rememberScrollState())){
                    LayerTools(l,doc,{commit(history.current.setLayer(it))},{commit(history.current.reorder(l.id,it))},
                        {commit(history.current.delete(l.id));selected=null;close()},
                        {action->if(action=="manualCut"){drawingCutId=l.id;draw=true;navigate=false;close()}else dialog=action},
                        {fontPicker.launch(arrayOf("*/*"))},
                        {val copy=l.copy(id=UUID.randomUUID().toString(),name="${l.name} copy",x=l.x+2,y=l.y+2,locked=false);addLayer(copy);close()})
                    if(!l.locked){
                        Row(Modifier.horizontalScroll(rememberScrollState())){
                            TextButton(onClick={commit(doc.setLayer(l.copy(flipX=!l.flipX)))}){Text("Flip H")}
                            TextButton(onClick={commit(doc.setLayer(l.copy(flipY=!l.flipY)))}){Text("Flip V")}
                            TextButton(onClick={val b=l.productionBounds();commit(doc.setLayer(l.copy(x=(doc.canvas.widthMm()-b.width)/2-b.left,y=(doc.canvas.heightMm()-b.height)/2-b.top)))}){Text("Center")}
                        }
                        if((l.cut?.loops?.size ?: 0)>1)TextButton(onClick={
                            val cut=l.cut
                            if(cut!=null){
                                val separated=cut.loops.mapIndexed{i,points->l.copy(id=UUID.randomUUID().toString(),name="Cut path ${i+1}",kind=ShapeKind.CUT_PATH,
                                    asset=null,font=null,text="",points=emptyList(),cut=cut.copy(loops=listOf(points)),borderArgb=0L)}
                                commit(doc.copy(layers=doc.layers.map{if(it.id==l.id)it.copy(cut=null)else it}+separated));selected=separated.first().id;close()
                            }
                        }){Text("Separate cut contours")}
                    }
                }
            },confirmButton={TextButton(onClick=close){Text("Done")}})}
            "trace"->layer?.let{l->TraceStudioDialog(l,renderer,close){preview,offset,holes,simplify,style,magnet->
                close();task("Creating trace result",{
                    val cut=if(style==TraceStyle.MAGNET)CutOutline(0.0,0.0,listOf(magnet))
                        else TraceStudio.outline(preview,offset,holes||style==TraceStyle.DETACH,simplify)
                    cut to if(style==TraceStyle.DETACH)TraceStudio.detach(assets,l,preview) else null
                }){(cut,detached)->
                    val current=history.current.layers.find{it.id==l.id} ?: return@task
                    if(detached==null){commit(history.current.setLayer(current.copy(cut=cut)));message="Trace complete · ${cut.loops.size} closed contours"}
                    else{
                        val new=current.copy(id=UUID.randomUUID().toString(),name=current.name+" · detached",asset=detached,whiteThreshold=0,cut=cut,locked=false,visible=true)
                        val stack=history.current.layers.flatMap{if(it.id==current.id)listOf(it.copy(visible=false),new)else listOf(it)}
                        selected=new.id;commit(history.current.copy(layers=stack));message="Detached layer created. Original retained."
                    }
                }
            }}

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
                    TextButton(onClick={dialog="new"}){Text("New project")}
                    TextButton(onClick={dark=!dark;save(doc);close()}){Text(if(dark)"Day theme" else "Night theme")}
                }
            },confirmButton={TextButton(onClick=close){Text("Close")}})
            "new"->AlertDialog(onDismissRequest=close,title={Text("Create separate project?")},
                text={Text("Your current project remains saved. Start a blank project with the same size, or use the dashboard for more sizes and templates.")},
                confirmButton={TextButton(onClick={save(doc);close();onNew(StudioDocument(doc.canvas))}){Text("Create")}},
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
