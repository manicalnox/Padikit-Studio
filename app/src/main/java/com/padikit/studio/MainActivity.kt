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
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.core.view.WindowCompat
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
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
                WindowCompat.getInsetsController(window,window.decorView).apply{
                    isAppearanceLightStatusBars=!dark
                    isAppearanceLightNavigationBars=!dark
                }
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
    LaunchedEffect(dark){onTheme(dark)}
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
    var snapDp by rememberSaveable{mutableFloatStateOf(0f)}
    var precision by rememberSaveable{mutableStateOf(false)}
    var zoomJob by remember{mutableStateOf<kotlinx.coroutines.Job?>(null)}
    var navigate by remember{mutableStateOf(false)}
    var draw by remember{mutableStateOf(false)}
    var drawingCutId by remember{mutableStateOf<String?>(null)}
    var penOnly by remember{mutableStateOf(false)}
    var smoothing by remember{mutableStateOf(0.65f)}
    var straight by remember{mutableStateOf(false)}
    var snap45 by remember{mutableStateOf(true)}
    var guides by remember{mutableStateOf(true)}
    var tool by rememberSaveable{mutableStateOf(FlowTool.SELECT)}
    var panelExpanded by rememberSaveable{mutableStateOf(true)}
    var allTools by remember{mutableStateOf(false)}
    var saveFailed by remember{mutableStateOf(false)}
    var quickOffset by remember{mutableStateOf("2")}
    var quickHoles by remember{mutableStateOf(false)}
    val quickThreshold=32f
    var dialog by remember{mutableStateOf("")}
    var copied by remember{mutableStateOf<Layer?>(null)}
    var fitPage by remember{mutableStateOf(false)}
    var checks by remember{mutableStateOf(emptyList<String>())}
    var recent by remember{mutableStateOf(emptyList<FlowTool>())}
    var previewOffset by remember{mutableStateOf(false)}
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
    fun save(next:StudioDocument):Boolean{
        val result=runCatching{persist(next,mode,dark,view.copy(selected=selected))}
        saveFailed=result.isFailure
        if(result.isFailure)message="Autosave failed: ${result.exceptionOrNull()?.message}"
        return result.isSuccess
    }
    fun zoomTo(factor:Float,fit:Boolean=false){
        zoomJob?.cancel()
        val start=view;val goal=if(fit)1f else (view.zoom*factor).coerceIn(.5f,8f)
        val ratio=goal/start.zoom
        val px=if(fit)0f else (start.panX*ratio).coerceIn(-goal,goal)
        val py=if(fit)0f else (start.panY*ratio).coerceIn(-goal,goal)
        zoomJob=scope.launch{
            androidx.compose.animation.core.animate(0f,1f,animationSpec=androidx.compose.animation.core.tween(165)){t,_->
                view=start.copy(zoom=(start.zoom+(goal-start.zoom)*t).coerceIn(.5f,8f),
                    panX=start.panX+(px-start.panX)*t,panY=start.panY+(py-start.panY)*t)
            }
            save(history.current)
        }
    }
    fun apply(next:EditorHistory){history=next;save(next.current)}
    fun commit(next:StudioDocument){
        val previous=history.current
        runCatching{next.finishResize(previous)}.onSuccess{apply(history.record(it))}
            .onFailure{message=it.message?:"Cannot resize these offsets"}
    }
    fun addLayer(l:Layer){selected=l.id;commit(history.current.add(l));draw=false;drawingCutId=null}
    fun color(l:Layer,c:Long){commit(doc.setLayer(l.copy(argb=c)))}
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
            selected=enhanced.id;commit(history.current.copy(layers=stack))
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
        }){(opened,name)->if(save(history.current))onImportProject(name,opened)}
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
    fun activate(next:FlowTool){
        recent=(listOf(next)+recent.filterNot{it==next}).take(5)
        if(next==FlowTool.TRACE && layer!=null && !layer.locked && layer.kind!=ShapeKind.CUT_PATH){
            dialog="trace";return
        }
        if(next==tool&&panelExpanded){panelExpanded=false;return}
        tool=next;panelExpanded=true;draw=next==FlowTool.DRAW;navigate=false;drawingCutId=null
    }
    fun selectMode(next:Workspace){
        mode=next;tool=FlowTool.SELECT;panelExpanded=true;draw=false;navigate=false;drawingCutId=null;save(doc)
    }
    fun runOffset(l:Layer,offset:Double,threshold:Int,holes:Boolean){
        task("Tracing sticker outline",{
            renderer.quickOutline(l,offset,threshold,holes)
        }){cut->
            val current=history.current.layers.find{it.id==l.id} ?: return@task
            commit(history.current.setLayer(current.copy(cut=cut)))
            message="Offset ${cut.offsetMm} mm · trace grid ${"%.2f".format(cut.sampleMm)} mm"
        }
    }
    LaunchedEffect(layer?.id){quickOffset=(layer?.cut?.offsetMm ?: 2.0).coerceIn(0.0,50.0).let{if(it==it.toInt().toDouble())it.toInt().toString()else it.toString()}}
    BackHandler(enabled=busy.isEmpty()){
        when{dialog.isNotEmpty()->dialog=""
            allTools->allTools=false
            panelExpanded->panelExpanded=false
            else->if(save(doc))onDashboard()}
    }
    CreativeTheme(dark){
        val c=MaterialTheme.colorScheme
        val canEdit=layer!=null&&!layer.locked
        val canTrace=canEdit&&layer?.kind!=ShapeKind.CUT_PATH
        val isImage=layer?.kind==ShapeKind.IMAGE
        val isText=layer?.kind==ShapeKind.TEXT
        val inspectorContent:@Composable ColumnScope.()->Unit={
            when(tool){
                FlowTool.SELECT->{
                    if(layer==null){
                        FlowEmpty("Tap artwork to select it, or add something new.")
                        FlowActions{
                            FlowPill("Import image"){imagePicker.launch(arrayOf("image/*"))}
                            FlowPill("Add text"){dialog="addText"}
                            FlowPill("Shapes"){dialog="shapes"}
                        }
                    }else if(!precision||!canEdit){
                        Row(verticalAlignment=Alignment.CenterVertically){
                            Column(Modifier.weight(1f)){
                                Text(layer.name,style=MaterialTheme.typography.titleSmall,maxLines=1,overflow=TextOverflow.Ellipsis)
                                Text("${"%.1f".format(layer.width)} × ${"%.1f".format(layer.height)} mm · ${layer.rotation.roundToInt()}°",
                                    style=MaterialTheme.typography.bodySmall,color=c.onSurfaceVariant)
                            }
                            FlowIconButton(if(layer.locked)R.drawable.cf_lock else R.drawable.cf_unlock,
                                if(layer.locked)"Unlock layer"else"Lock layer",{commit(doc.setLayer(layer.copy(locked=!layer.locked)))},tint=c.primary)
                            FlowIconButton(R.drawable.cf_rotate,"Transform layer",{dialog="geometry"},enabled=canEdit)
                        }
                        FlowActions{
                            if(canTrace&&layer.visible)FlowPill(if(isImage)"Photo" else if(isText)"Effects" else "Opacity"){dialog="look"}
                            if(FlowTool.TRACE !in mode.flowTools())FlowPill("Trace",enabled=canTrace){dialog="trace"}
                            if(isImage)FlowPill("Detach",enabled=canEdit){dialog="detach"}
                            FlowPill("Edit points",enabled=canEdit&&layer.cut!=null){dialog="cutNodes"}
                            FlowPill("Position",enabled=canEdit){dialog="position"}
                            if(canTrace){
                                FlowPill("Copy style"){copied=layer;message="Style copied · select another ${layer.kind.name.lowercase()}"}
                                copied?.takeIf{it.kind==layer.kind}?.let{style->
                                    FlowPill("Paste style"){
                                        val updated=layer.styled(style)
                                        commit(doc.setLayer(updated))
                                        message=if(layer.cut!=null&&updated.cut==null)"Style changed the shape · trace again" else "Style applied"
                                    }
                                }
                            }
                            FlowPill("Order",enabled=canEdit){dialog="order"}
                            FlowPill("Offset",enabled=canTrace){tool=FlowTool.OFFSET;panelExpanded=true}
                            FlowPill("Properties"){dialog="properties"}
                            FlowPill(if(layer.visible)"Hide"else"Show"){commit(doc.setLayer(layer.copy(visible=!layer.visible)))}
                        }
                    }
                    FlowActions{
                        FlowPill("Precision",precision,canEdit){precision=!precision}
                        FlowPill("Multi-select"){dialog="lab"}
                        FlowPill(if(snapDp==0f)"Snap off" else "Snap ${snapDp.toInt()} dp",snapDp>0f){
                            snapDp=when(snapDp){0f->4f;4f->8f;8f->12f;else->0f}
                        }
                    }
                    if(precision&&layer!=null&&canEdit)PrecisionFields(layer,doc.canvas.dpi){commit(doc.setLayer(it))}
                    FlowActions{
                        FlowPill("Select",!navigate){navigate=false;draw=false;drawingCutId=null}
                        FlowPill("Pan / zoom",navigate){navigate=true;draw=false;drawingCutId=null}
                        FlowPill(if(guides)"Hide cut guides"else"Show cut guides"){guides=!guides}
                        FlowPill("Size"){dialog="size"}
                    }
                }
                FlowTool.TRACE->{
                    FlowEmpty(when {
                        layer==null -> "Import an image or select artwork on the canvas."
                        layer.locked -> "Unlock this layer to trace it."
                        layer.kind==ShapeKind.CUT_PATH -> "Choose artwork to trace, or edit these points."
                        else -> layer.name
                    })
                    FlowActions{
                        FlowPill("Import image"){imagePicker.launch(arrayOf("image/*"))}
                        FlowPill("Open trace",enabled=canTrace){dialog="trace"}
                        FlowPill("Edit points",enabled=canEdit&&layer?.cut!=null){dialog="cutNodes"}
                    }
                }
                FlowTool.DRAW->{
                    if(drawingCutId!=null)FlowEmpty("Draw a closed contour around the selected artwork.")
                    FlowActions{
                        FlowPill("Pen-only",penOnly){penOnly=!penOnly}
                        FlowPill("Straight",straight){straight=!straight}
                        FlowPill("45° snap",snap45){snap45=!snap45}
                    }
                    Row(verticalAlignment=Alignment.CenterVertically){
                        Text("Smooth",style=MaterialTheme.typography.labelMedium)
                        Slider(smoothing,{smoothing=it},modifier=Modifier.weight(1f).padding(horizontal=6.dp))
                        Text("${(smoothing*100).roundToInt()}%",style=MaterialTheme.typography.labelMedium)
                    }
                    FlowActions{
                        FlowPill(if(draw)"Stop drawing"else"Draw",draw){draw=!draw;navigate=false;drawingCutId=null}
                        FlowPill("Manual cut",enabled=canEdit){drawingCutId=selected;draw=true;navigate=false}
                        FlowPill("Pen settings"){dialog="pen"}
                    }
                }
                FlowTool.OFFSET->{
                    if(layer==null)FlowEmpty("Select artwork on the canvas to trace its outline.")
                    else if(!canTrace)FlowEmpty("Unlock an artwork layer to generate an offset.")
                    val amount=quickOffset.toDoubleOrNull()
                    FlowActions{
                        listOf(0,2,3,5).forEach{n->FlowPill("${n} mm",amount==n.toDouble(),canTrace){quickOffset=n.toString()}}
                        Surface(color=c.surfaceVariant,shape=RoundedCornerShape(8.dp),border=BorderStroke(1.dp,flowLine)){
                            BasicTextField(quickOffset,{quickOffset=it},modifier=Modifier.width(65.dp).heightIn(min=40.dp),
                                enabled=canTrace,singleLine=true,textStyle=TextStyle(color=c.onSurface,fontSize=13.sp),
                                cursorBrush=SolidColor(c.primary),keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal),
                                decorationBox={inner->Row(Modifier.padding(7.dp),verticalAlignment=Alignment.CenterVertically){Box(Modifier.weight(1f)){if(quickOffset.isEmpty())Text("mm",fontSize=12.sp,color=c.onSurfaceVariant);inner()};Text("mm",fontSize=10.sp,color=c.onSurfaceVariant)}})
                        }
                    }
                    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
                        Button(onClick={layer?.let{runOffset(it,amount ?: 2.0,quickThreshold.roundToInt(),quickHoles)}},enabled=canTrace&&amount!=null&&amount.isFinite()&&amount in 0.0..50.0){Text("Generate")}
                        Text("Cut inner holes",Modifier.weight(1f),style=MaterialTheme.typography.bodySmall)
                        Switch(quickHoles,{quickHoles=it},enabled=canTrace)
                    }
                    FlowActions{
                        FlowPill("Precision offset",enabled=canEdit){dialog="vectorOffset"}
                        FlowPill("Trace Studio",enabled=canTrace){dialog="trace"}
                        FlowPill("Detach",enabled=canEdit&&isImage){dialog="detach"}
                        FlowPill("Advanced",enabled=canTrace){dialog="offset"}
                    }
                    if(canTrace&&layer!=null){
                        FlowActions{
                            FlowPill("Live offset",previewOffset){previewOffset=!previewOffset}
                            if(previewOffset)FlowPill("View outline"){dialog="offsetPreview"}
                        }
                        if(previewOffset&&dialog!="offsetPreview")LiveOffset(layer,renderer,amount,quickThreshold.roundToInt(),quickHoles)
                    }
                    if(layer?.cut!=null&&layer.kind!=ShapeKind.CUT_PATH)FlowActions{
                        FlowPill("Edit points",enabled=canEdit){dialog="cutNodes"}
                        FlowPill("Border color",enabled=canEdit){dialog="border"}
                        FlowPill("Remove cut",enabled=canEdit){commit(doc.setLayer(layer.copy(cut=null)))}
                    }
                }
                FlowTool.LAYERS->{
                    FlowActions{
                        FlowPill("Multi-select"){dialog="lab"}
                        FlowPill("Align & combine"){dialog="lab"}
                    }
                    FlowEmpty("Hold ☰ and drag to reorder")
                    if(doc.layers.isEmpty())FlowEmpty("No layers yet. Import an image, add text or a shape.")
                    doc.layers.asReversed().take(100).forEach{l->
                        Surface(color=if(l.id==selected)c.primaryContainer else c.surfaceVariant,shape=RoundedCornerShape(9.dp),border=BorderStroke(1.dp,if(l.id==selected)c.primary else flowLine)){
                            Row(Modifier.fillMaxWidth().clickable{selected=l.id;draw=false;navigate=false;drawingCutId=null;save(doc)}.padding(start=8.dp),verticalAlignment=Alignment.CenterVertically){
                                StackHandle(l,doc,::commit)
                                Box(Modifier.size(16.dp).clip(RoundedCornerShape(4.dp)).background(Color(l.argb.toInt())))
                                Spacer(Modifier.width(8.dp))
                                Text(l.name,Modifier.weight(1f),style=MaterialTheme.typography.bodySmall,maxLines=1,overflow=TextOverflow.Ellipsis)
                                FlowIconButton(if(l.visible)R.drawable.cf_eye else R.drawable.cf_eyeoff,if(l.visible)"Hide "+l.name else "Show "+l.name,{commit(doc.setLayer(l.copy(visible=!l.visible)))})
                                FlowIconButton(if(l.locked)R.drawable.cf_lock else R.drawable.cf_unlock,if(l.locked)"Unlock "+l.name else "Lock "+l.name,{commit(doc.setLayer(l.copy(locked=!l.locked)))})
                                FlowIconButton(R.drawable.cf_more,"Properties for "+l.name,{selected=l.id;save(doc);dialog="properties"})
                            }
                        }
                    }
                    if(doc.layers.size>100)FlowPill("View all ${doc.layers.size} layers"){dialog="layers"}
                    if(layer!=null)FlowActions{FlowPill("Properties"){dialog="properties"};FlowPill("Full layer list"){dialog="layers"}}
                }
                FlowTool.SIZE->{
                    FlowEmpty(doc.canvas.flowSize()+" · ${doc.canvas.dpi} DPI")
                    FlowActions{
                        listOf("A4","NFC landscape","Instagram post").forEach{n->
                            val spec=Presets.all.first{it.name==n}.canvas
                            FlowPill(if(n=="NFC landscape")"86 × 54"else if(n=="Instagram post")"1080 × 1080"else n,doc.canvas==spec){
                                view=ProjectView();commit(doc.copy(canvas=spec))
                            }
                        }
                        FlowPill("Custom"){dialog="size"}
                    }
                }
                FlowTool.IMAGE->{
                    FlowActions{
                        FlowPill("Import"){imagePicker.launch(arrayOf("image/*"))}
                        FlowPill("Remove BG",enabled=isImage&&canEdit){dialog="background"}
                        FlowPill("Transform",enabled=isImage&&canEdit){dialog="geometry"}
                        FlowPill("Photo",enabled=isImage&&canEdit&&layer?.visible==true){dialog="look"}
                        FlowPill("Enhance",enabled=isImage&&canEdit){dialog="enhance"}
                    }
                    if(!isImage)FlowEmpty("Import a picture, or select an existing image.")
                }
                FlowTool.TEXT->{
                    FlowActions{
                        FlowPill("Add text"){dialog="addText"}
                        FlowPill("Edit",enabled=isText&&canEdit){dialog="editText"}
                        FlowPill("Effects",enabled=isText&&canEdit&&layer?.visible==true){dialog="look"}
                        FlowPill("Fonts",enabled=isText&&canEdit){dialog="fonts"}
                        FlowPill("Import font",enabled=isText&&canEdit){fontPicker.launch(arrayOf("*/*"))}
                    }
                    if(isText&&layer!=null){
                        Text(layer.text,maxLines=2,overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.bodySmall)
                        FlowActions{FlowPill("Properties"){dialog="properties"};FlowPill("Transform",enabled=canEdit){dialog="geometry"}}
                    }
                }
                FlowTool.SHAPES->{
                    FlowActions{FlowPill("Combine shapes"){dialog="lab"}}
                    FlowActions{
                        listOf(ShapeKind.RECTANGLE to "Rectangle",ShapeKind.ELLIPSE to "Circle",ShapeKind.TRIANGLE to "Triangle",ShapeKind.STAR to "Star").forEach{(kind,name)->
                            FlowPill(name){addLayer(shape(kind))}
                        }
                    }
                    if(layer!=null&&layer.kind!=ShapeKind.IMAGE)FlowActions{
                        listOf(0xFF171717,0xFFFFDE59,0xFFEF5D7F,0xFF6BA9E8,0xFF72B899,0xFFFFFFFF).forEach{value->
                            Surface(onClick={color(layer,value)},enabled=canEdit,shape=RoundedCornerShape(20.dp),color=Color(value.toInt()),border=BorderStroke(1.dp,flowLine),modifier=Modifier.size(38.dp)){}
                        }
                        FlowPill("Properties"){dialog="properties"}
                    }
                }
                FlowTool.ENHANCE,FlowTool.ADJUST->{
                    if(!isImage)FlowEmpty("Select an image to use offline enhancement.")
                    FlowActions{
                        FlowPill("Photo",enabled=isImage&&canEdit&&layer?.visible==true){dialog="look"}
                        FlowPill("Enhance",enabled=isImage&&canEdit){dialog="enhance"}
                        FlowPill("Remove BG",enabled=isImage&&canEdit){dialog="background"}
                        FlowPill("Resample PNG",enabled=isImage){dialog="upscale"}
                    }
                    FlowEmpty(if(model!=null)"Custom model: ${model?.name}"else"Local processing · import a compatible model in Enhance")
                }
                FlowTool.ARRANGE->{
                    FlowEmpty(doc.canvas.flowSize()+" · ${doc.canvas.dpi} DPI")
                    FlowActions{
                        FlowPill("Auto nest"){dialog="nest"}
                        FlowPill("Print marks",doc.registration){
                            commit(doc.copy(registration=!doc.registration))
                            message=if(!doc.registration)"Experimental marks · test before cutting" else "Print marks off"
                        }
                        FlowPill("Arrange copies",enabled=canEdit){dialog="sheet"}
                        FlowPill("Paper size"){dialog="size"}
                        FlowPill(if(guides)"Hide cut guides"else"Show cut guides"){guides=!guides}
                    }
                }
                FlowTool.OUTPUT->{
                    FlowActions{
                        FlowPill("Print check"){dialog="check"}
                        FlowPill("Simulate",enabled=doc.layers.any{it.visible&&it.cut!=null}){dialog="simulate"}
                    }
                    FlowActions{listOf(Output.PNG,Output.PDF,Output.SVG,Output.DXF).forEach{f->FlowPill(f.ext.uppercase()){export(f)}}}
                    FlowActions{FlowPill("Print + cut ZIP"){export(Output.BUNDLE)};FlowPill("Editable project"){export(Output.PROJECT)};FlowPill("Options"){dialog="export"}}
                }
            }
        }
        val canvasContent:@Composable (Modifier)->Unit={mod->
            Column(mod.clipToBounds().background(flowCanvasColor)){
                Row(Modifier.fillMaxWidth().padding(start=13.dp,end=6.dp,top=4.dp),verticalAlignment=Alignment.CenterVertically){
                    Text(if(mode==Workspace.PRODUCTION)"Print sheet"else "Artboard ${(doc.page+1).toString().padStart(2,'0')}",Modifier.weight(1f).clickable{dialog="desk"},style=MaterialTheme.typography.labelMedium,color=c.onSurfaceVariant)
                    Box{
                        var open by remember{mutableStateOf(false)}
                        FlowIconButton(R.drawable.cf_more,"Quick actions",{open=true})
                        DropdownMenu(expanded=open,onDismissRequest={open=false}){
                            listOf("Pages & brand kit" to "desk","Full screen" to "proof",
                                "Print check" to "check","Simulate cuts" to "simulate").forEach{(label,key)->
                                DropdownMenuItem(text={Text(label)},onClick={open=false;dialog=key},
                                    enabled=key!="simulate"||doc.layers.any{it.visible&&it.cut!=null})
                            }
                        }
                    }
                    FlowPill(if(navigate)"Pan on" else "Pan",navigate){navigate=!navigate;draw=false;drawingCutId=null}
                    if(layer!=null)FlowIconButton(R.drawable.cf_trash,"Delete selected layer",{val id=selected;selected=null;if(id!=null)commit(history.current.delete(id))},enabled=canEdit,tint=c.error)
                    FlowIconButton(R.drawable.cf_ruler,"Canvas dimensions",{dialog="size"},tint=c.onSurfaceVariant)
                }
                Artboard(doc,selected,renderer,draw,penOnly,smoothing,straight&&drawingCutId==null,snap45,guides,view,navigate,
                    modifier=Modifier.weight(1f).fillMaxWidth().clipToBounds(),snapDp=snapDp,
                    onHistory={redo->apply(if(redo)history.redo() else history.undo())},
                    onView={zoomJob?.cancel();view=it.copy(selected=selected);save(history.current)},
                    onSelect={if(selected!=it){selected=it;save(history.current)}},onCommit={commit(it)}){stroke->
                    val target=history.current.layers.find{it.id==drawingCutId && !it.locked}
                    if(target==null){addLayer(stroke);draw=true;tool=FlowTool.DRAW}
                    else{
                        val points=stroke.points.map{target.worldToLocal(DocPoint(stroke.x+it.x*stroke.width,stroke.y+it.y*stroke.height))}
                        val area=points.indices.sumOf{i->val a=points[i];val b=points[(i+1)%points.size];a.x*b.y-b.x*a.y}
                        if(points.size<3 || abs(area)<0.01)message="Draw a closed outline around the selected artwork."
                        else{
                            commit(history.current.setLayer(target.copy(cut=CutOutline(0.0,0.0,listOf(points)))))
                            drawingCutId=null;draw=false;tool=FlowTool.SELECT;message="Manual cut path added"
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().padding(start=12.dp,end=9.dp,bottom=8.dp,top=3.dp),verticalAlignment=Alignment.CenterVertically){
                    Column(Modifier.weight(1f)){
                        Text(doc.canvas.flowSize(),style=MaterialTheme.typography.labelMedium,color=c.onSurfaceVariant)
                        Text("${doc.canvas.dpi} DPI · ${doc.layers.size} layers",style=MaterialTheme.typography.labelSmall,color=c.onSurfaceVariant)
                    }
                    Surface(color=c.surface,shape=RoundedCornerShape(9.dp),border=BorderStroke(1.dp,flowLine),shadowElevation=2.dp){
                        Row(verticalAlignment=Alignment.CenterVertically){
                            FlowIconButton(R.drawable.cf_minus,"Zoom out",{zoomTo(1/1.25f)})
                            Text("${(view.zoom*100).roundToInt()}%",style=MaterialTheme.typography.labelMedium)
                            FlowIconButton(R.drawable.cf_plus,"Zoom in",{zoomTo(1.25f)})
                            FlowIconButton(R.drawable.cf_fit,"Fit artboard",{zoomTo(1f,true)})
                        }
                    }
                }
            }
        }
        Surface(Modifier.fillMaxSize(),color=c.background){
            Column(Modifier.fillMaxSize().safeDrawingPadding()){
                Row(Modifier.fillMaxWidth().heightIn(min=56.dp).padding(start=3.dp,end=8.dp),verticalAlignment=Alignment.CenterVertically){
                    FlowIconButton(R.drawable.cf_back,"Back to projects",{if(save(doc))onDashboard()})
                    Column(Modifier.weight(1f)){
                        Text(project.title,style=MaterialTheme.typography.titleSmall,maxLines=1,overflow=TextOverflow.Ellipsis)
                        Row(verticalAlignment=Alignment.CenterVertically){
                            FlowIcon(if(saveFailed)R.drawable.cf_close else R.drawable.cf_check,null,Modifier.size(13.dp),if(saveFailed)c.error else c.onSurfaceVariant)
                            Spacer(Modifier.width(3.dp))
                            Text(if(saveFailed)"Save failed"else"Saved locally",style=MaterialTheme.typography.labelSmall,color=if(saveFailed)c.error else c.onSurfaceVariant,maxLines=1)
                        }
                    }
                    FlowIconButton(R.drawable.cf_undo,"Undo",{apply(history.undo())},history.past.isNotEmpty())
                    FlowIconButton(R.drawable.cf_redo,"Redo",{apply(history.redo())},history.future.isNotEmpty())
                    Button(onClick={dialog="export"},shape=RoundedCornerShape(10.dp),contentPadding=PaddingValues(horizontal=10.dp,vertical=7.dp)){
                        FlowIcon(R.drawable.cf_export,null,Modifier.size(17.dp));Spacer(Modifier.width(4.dp));Text("Export",fontSize=12.sp)
                    }
                }
                HorizontalDivider(color=flowLine)
                FlowModeBar(mode,::selectMode)
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()){
                    val wide=maxWidth>=720.dp
                    val panelHeight=(maxHeight*.34f).coerceIn(94.dp,240.dp)
                    val widePanelHeight=(maxHeight-56.dp).coerceAtLeast(70.dp)
                    if(wide){
                        Row(Modifier.fillMaxSize()){
                            FlowToolTray(mode,tool,panelExpanded,::activate,{allTools=true},true)
                            canvasContent(Modifier.weight(1f).fillMaxHeight())
                            if(panelExpanded)FlowInspector(tool.panelTitle,true,{panelExpanded=it},widePanelHeight,true,inspectorContent)
                            else Surface(color=c.surface){FlowIconButton(R.drawable.cf_up,"Open inspector",{panelExpanded=true})}
                        }
                    }else Column(Modifier.fillMaxSize()){
                        canvasContent(Modifier.weight(1f).fillMaxWidth())
                        FlowToolTray(mode,tool,panelExpanded,::activate,{allTools=true})
                        FlowInspector(tool.panelTitle,panelExpanded,{panelExpanded=it},panelHeight,content=inspectorContent)
                    }
                }
                if(message.isNotEmpty())Surface(color=c.primaryContainer){
                    Row(Modifier.fillMaxWidth().padding(start=10.dp),verticalAlignment=Alignment.CenterVertically){
                        Text(message,Modifier.weight(1f),style=MaterialTheme.typography.labelSmall,color=c.onPrimaryContainer,maxLines=2)
                        FlowIconButton(R.drawable.cf_close,"Dismiss message",{message=""})
                    }
                }
            }
        }
        if(allTools)AlertDialog(onDismissRequest={allTools=false},title={Text("All tools")},text={
            Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(5.dp)){
                FlowActions{
                    FlowPill("Pages & kit"){allTools=false;dialog="desk"}
                    FlowPill("Preview"){allTools=false;dialog="proof"}
                    recent.forEach{t->FlowPill(t.label){allTools=false;activate(t)}}
                }
                FlowTool.entries.chunked(3).forEach{group->
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(5.dp)){
                        group.forEach{t->FlowToolTile(t.iconId(),t.label,tool==t,{allTools=false;activate(t)},Modifier.weight(1f))}
                        repeat(3-group.size){Spacer(Modifier.weight(1f))}
                    }
                }
                HorizontalDivider(color=flowLine)
                FlowActions{FlowPill("Project files"){allTools=false;dialog="project"};FlowPill(if(dark)"Day theme"else"Night theme"){dark=!dark;save(doc);allTools=false}}
                FlowActions{FlowPill("Properties",enabled=layer!=null){allTools=false;dialog="properties"};FlowPill("Trace Studio",enabled=canTrace){allTools=false;dialog="trace"}}
            }
        },confirmButton={TextButton(onClick={allTools=false}){Text("Done")}})
        val close={dialog=""}
        fun selectPage(d:StudioDocument){
            zoomJob?.cancel();close();view=ProjectView();selected=null;drawingCutId=null;draw=false;navigate=false
            tool=FlowTool.SELECT;apply(history.record(d))
        }
        when(dialog){
            "offsetPreview"->layer?.let{l->
                AlertDialog(onDismissRequest=close,title={Text("Live offset")},text={
                    Column{
                        LiveOffset(l,renderer,quickOffset.toDoubleOrNull(),quickThreshold.roundToInt(),quickHoles)
                        val n=(quickOffset.toFloatOrNull()?:2f).takeIf{it.isFinite()}?.coerceIn(0f,50f)?:2f
                        Text("$n mm")
                        Slider(n,{quickOffset=((it*10).roundToInt()/10f).toString()},valueRange=0f..50f)
                    }
                },confirmButton={TextButton(onClick=close){Text("Done")}})
            }
            "look","simulate","proof"->DesignProof(doc,renderer,layer.takeIf{dialog=="look"},dialog=="simulate",close){
                commit(doc.setLayer(it));close()
            }
            "desk"->PageDesk(doc,project.id,layer,close,::selectPage,::selectPage,{addLayer(it);close()},{dialog=it})
            "check"->LaunchedEffect(doc){
                close()
                task("Inspecting page",{doc.inspectPrint(assets::imageSize)}){checks=it;dialog="results"}
            }
            "results"->AlertDialog(onDismissRequest=close,title={Text("Page ${doc.page+1} · print check")},text={
                Column(Modifier.verticalScroll(rememberScrollState())){
                    if(checks.isEmpty())Text("No warnings for page bounds, DPI or crossing cuts.")
                    checks.forEach{FlowEmpty(it)}
                    FlowEmpty("Target 300 DPI · check a paper proof before cutting.")
                }
            },confirmButton={TextButton(onClick=close){Text("Done")}})
            "size"->AlertDialog(onDismissRequest=close,title={Text("Canvas size")},text={
                Column(Modifier.verticalScroll(rememberScrollState())){
                    Row(verticalAlignment=Alignment.CenterVertically){
                        Checkbox(fitPage,{fitPage=it});Text("Scale artwork to fit")
                    }
                    CanvasSettings(doc.canvas,customPresets,{name,spec->
                        presetPrefs.edit().putString(name,DocumentCodec.encode(StudioDocument(spec))).apply()
                        customPresets=(customPresets.filterNot{it.name==name}+Preset(name,"Custom",spec)).sortedBy{it.name.lowercase()}
                    },{name->presetPrefs.edit().remove(name).apply();customPresets=customPresets.filterNot{it.name==name}}){
                        runCatching{if(fitPage)doc.fitTo(it) else doc.copy(canvas=it)}
                            .onSuccess{next->view=ProjectView();commit(next);close()}
                            .onFailure{e->message=e.message?:"Cannot resize";close()}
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
                        Surface(Modifier.fillMaxWidth().clickable{selected=item.id;draw=false;navigate=false;drawingCutId=null;tool=FlowTool.SELECT;save(doc);dialog="properties"},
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
                        {selected=null;commit(history.current.delete(l.id));close()},
                        {action->if(action=="manualCut"){drawingCutId=l.id;draw=true;navigate=false;tool=FlowTool.DRAW;panelExpanded=true;close()}else dialog=action},
                        {fontPicker.launch(arrayOf("*/*"))},
                        {val copy=l.copy(groupId=null,id=UUID.randomUUID().toString(),name="${l.name} copy",x=l.x+2,y=l.y+2,locked=false);addLayer(copy);close()})
                    if(!l.locked){
                        FlowActions{FlowPill("Order"){dialog="order"};FlowPill("Position"){dialog="position"};FlowPill("Edit points",enabled=l.cut!=null){dialog="cutNodes"}}
                        Row(Modifier.horizontalScroll(rememberScrollState())){
                            TextButton(onClick={commit(doc.setLayer(l.copy(flipX=!l.flipX)))}){Text("Flip H")}
                            TextButton(onClick={commit(doc.setLayer(l.copy(flipY=!l.flipY)))}){Text("Flip V")}
                            TextButton(onClick={val b=l.productionBounds();commit(doc.setLayer(l.copy(x=(doc.canvas.widthMm()-b.width)/2-b.left,y=(doc.canvas.heightMm()-b.height)/2-b.top)))}){Text("Center")}
                        }
                        if((l.cut?.loops?.size ?: 0)>1)TextButton(onClick={
                            val cut=l.cut
                            if(cut!=null){
                                val separated=l.tracePaths(cut,true)
                                val kept=if(l.kind==ShapeKind.CUT_PATH)doc.layers.filterNot{it.id==l.id}
                                    else doc.setLayer(l.copy(cut=null)).layers
                                selected=separated.first().id;commit(doc.copy(layers=kept+separated));close()
                            }
                        }){Text("Separate cut contours")}
                    }
                }
            },confirmButton={TextButton(onClick=close){Text("Done")}})}
            "trace","detach"->layer?.let{l->TraceStudioDialog(l,renderer,close,initialSplit=dialog=="detach"){preview,offset,holes,simplify,style,magnet,soften,independent->
                close();guides=true;tool=FlowTool.SELECT;draw=false;navigate=false;drawingCutId=null;panelExpanded=true
                if(style==TraceStyle.SPLIT){
                    task("Separating stickers",{TraceStudio.split(assets,l,preview,offset,simplify).map{if(soften)it.copy(cut=it.cut?.soften())else it}}){pieces->
                        val current=history.current.layers.find{it.id==l.id} ?: return@task
                        val stack=history.current.layers.flatMap{if(it.id==current.id)listOf(it.copy(visible=false))+pieces else listOf(it)}
                        selected=pieces.first().id;commit(history.current.copy(layers=stack));message="Detached ${pieces.size} stickers · original retained"
                    }
                }else task("Creating trace result",{
                    val cut=if(style==TraceStyle.MAGNET)CutOutline(0.0,0.0,listOf(magnet))
                        else TraceStudio.outline(preview,offset,holes||style==TraceStyle.DETACH,simplify)
                    (if(soften)cut.soften()else cut) to if(style==TraceStyle.DETACH)TraceStudio.detach(assets,l,preview) else null
                }){(cut,detached)->
                    val current=history.current.layers.find{it.id==l.id} ?: return@task
                    if(independent){
                        val path=current.tracePaths(cut,false).single()
                        selected=path.id;commit(history.current.add(path))
                        message="Created cut layer · ${cut.loops.size} contours"
                    }else if(detached==null){commit(history.current.setLayer(current.copy(cut=cut)));message="Trace complete · ${cut.loops.size} closed contours"}
                    else{
                        val new=current.copy(id=UUID.randomUUID().toString(),name=current.name+" · detached",asset=detached,whiteThreshold=0,cut=cut,groupId=null,locked=false,visible=true)
                        val stack=history.current.layers.flatMap{if(it.id==current.id)listOf(it.copy(visible=false),new)else listOf(it)}
                        selected=new.id;commit(history.current.copy(layers=stack));message="Detached layer created. Original retained."
                    }
                }
            }}

            "lab"->LayerLab(doc,selected,renderer,close,::commit,{ids,operation->
                close()
                task("Combining shapes",{VectorGeometry.combine(doc,ids,operation){UUID.randomUUID().toString()}}){result->
                    selected=result.layers.firstOrNull{r->doc.layers.none{it.id==r.id}}?.id
                    commit(result);tool=FlowTool.SELECT;panelExpanded=true;draw=false;navigate=false
                    message="Created $operation · original layers hidden"
                }
            }){id->selected=id;tool=FlowTool.SELECT;panelExpanded=true;draw=false;navigate=false;save(doc);close()}
            "vectorOffset"->layer?.let{l->VectorOffsetDialog(l,close){st,useCut,distances->
                close()
                task("Computing offset",{
                    val prior=l.cut?.recipe
                    val basis=when{
                        prior!=null->prior.source.map{ring->ring.map{DocPoint(it.x*l.width,it.y*l.height)}}
                        useCut->requireNotNull(l.cut).also{require(it.open.isEmpty()){"Join open paths before offsetting"}}.flattened()
                        l.kind in listOf(ShapeKind.IMAGE,ShapeKind.TEXT,ShapeKind.STROKE)->renderer.trace(l,0.0,32,true).loops
                        else->VectorGeometry.source(l)
                    }
                    l.offsetStack(basis,distances,st.corner,st.miter,st.holes)
                }){cut->
                    context.getSharedPreferences("sticker-styles-config",0).edit().putFloat("gap",st.gap.toFloat()).apply()
                    commit(doc.setLayer(l.copy(cut=cut,borderArgb=st.border)));guides=true
                    message="Applied ${distances.joinToString()} mm · ${st.corner} · ${cut.loops.size} contours"
                }
            }}
            "cutNodes"->layer?.let{l->if(!l.locked&&l.cut!=null)CutNodeEditor(l,renderer,close){cut->
                commit(history.current.setLayer(l.copy(cut=if(l.cut==cut)cut else cut.copy(recipe=null))));close();message="Cut points updated"
            }}
            "order"->layer?.let{l->AlertDialog(onDismissRequest=close,title={Text("Layer order")},text={
                Column{listOf(LayerOrder.FRONT to "Bring to front",LayerOrder.FORWARD to "Bring forward",LayerOrder.BACKWARD to "Send backward",LayerOrder.BACK to "Send to back").forEach{(order,label)->
                    TextButton(onClick={commit(history.current.arrangeLayer(l.id,order))},enabled=!l.locked){Text(label)}
                }}
            },confirmButton={TextButton(onClick=close){Text("Done")}})}
            "position"->layer?.let{l->AlertDialog(onDismissRequest=close,title={Text("Reposition")},text={
                Column(Modifier.verticalScroll(rememberScrollState())){
                    FlowActions{FlowPill("Left"){commit(doc.setLayer(l.positionOn(doc.canvas,PagePosition.LEFT)))};FlowPill("Center X"){commit(doc.setLayer(l.positionOn(doc.canvas,PagePosition.CENTER_X)))};FlowPill("Right"){commit(doc.setLayer(l.positionOn(doc.canvas,PagePosition.RIGHT)))}}
                    FlowActions{FlowPill("Top"){commit(doc.setLayer(l.positionOn(doc.canvas,PagePosition.TOP)))};FlowPill("Center Y"){commit(doc.setLayer(l.positionOn(doc.canvas,PagePosition.CENTER_Y)))};FlowPill("Bottom"){commit(doc.setLayer(l.positionOn(doc.canvas,PagePosition.BOTTOM)))}}
                    TextButton(onClick={commit(doc.setLayer(l.positionOn(doc.canvas,PagePosition.CENTER)))}){Text("Center on page")}
                    Text("Nudge by 1 mm",style=MaterialTheme.typography.labelMedium)
                    FlowActions{
                        listOf("←" to (-1.0 to 0.0),"↑" to (0.0 to -1.0),"↓" to (0.0 to 1.0),"→" to (1.0 to 0.0)).forEach{(label,delta)->
                            FlowPill(label,enabled=!l.locked){commit(history.current.move(l.id,delta.first,delta.second))}
                        }
                    }
                    TextButton(onClick={dialog="geometry"}){Text("Exact coordinates and size")}
                }
            },confirmButton={TextButton(onClick=close){Text("Done")}})}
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
                close();runOffset(l,offset,threshold,holes)
            }}
            "nest"->NestDialog(doc,close){margin,gap,rotate,marks->
                close()
                task("Arranging visible artwork",{
                    Nesting.arrange(doc.copy(registration=marks),margin,gap,rotate,renderer.imageBands(doc))
                }){arranged->
                    commit(arranged);guides=true
                    message="Sheet arranged · Undo restores previous positions"
                }
            }
            "sheet"->layer?.let{l->SheetDialog(l,close,context.getSharedPreferences("sticker-styles-config",0).getFloat("gap",3f).toDouble()){sheet,margin,gap,qty->
                runCatching{
                    val grid=SheetLayout.arrange(l,sheet,margin,gap,qty){UUID.randomUUID().toString()}
                    if(doc.registration)Nesting.arrange(grid.copy(registration=true),margin,gap,false,renderer.imageBands(grid)) else grid
                }
                    .onSuccess{selected=null;commit(it.copy(others=doc.others,page=doc.page));close()}.onFailure{message=it.message ?: "Layout failed";close()}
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
                confirmButton={TextButton(onClick={if(save(doc)){close();onNew(StudioDocument(doc.canvas))}}){Text("Create")}},
                dismissButton={TextButton(onClick=close){Text("Cancel")}})
            "export"->AlertDialog(onDismissRequest=close,title={Text("Export")},text={
                Column(Modifier.verticalScroll(rememberScrollState())){
                    Row(verticalAlignment=Alignment.CenterVertically){Checkbox(transparent,{transparent=it});Text("Transparent PNG")}
                    Output.entries.filter{it!=Output.UPSCALE}.forEach{format->
                        TextButton(onClick={close();export(format)}){Text(format.title+" · "+format.ext.uppercase())}
                    }
                    Text("PNG uses the canvas DPI. Open paths export without a closing segment. Print at actual size.",style=MaterialTheme.typography.bodySmall)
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
