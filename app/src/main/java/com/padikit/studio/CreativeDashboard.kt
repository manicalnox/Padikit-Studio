package com.padikit.studio

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.dp
import com.padikit.core.*
import kotlin.math.min

@Composable
internal fun CreativeTheme(dark:Boolean,content:@Composable ()->Unit){
    val scheme=if(dark)darkColorScheme(primary=Color(0xFFD2B9FF),onPrimary=Color(0xFF30204E),
        primaryContainer=Color(0xFF413255),onPrimaryContainer=Color(0xFFEDE4FF),
        background=Color(0xFF221D2C),surface=Color(0xFF2E273A),surfaceVariant=Color(0xFF3E344C),
        onSurface=Color(0xFFF1EBFA),onSurfaceVariant=Color(0xFFC0B3D1),outline=Color(0xFF776684))
    else lightColorScheme(primary=Color(0xFF785AD1),onPrimary=Color.White,primaryContainer=Color(0xFFE6DFFF),
        onPrimaryContainer=Color(0xFF38226C),background=Color(0xFFFBF9FF),surface=Color.White,
        surfaceVariant=Color(0xFFEEEBF7),onSurface=Color(0xFF302843),onSurfaceVariant=Color(0xFF756C88),outline=Color(0xFFC7BFD8))
    MaterialTheme(colorScheme=scheme,content=content)
}

@Composable
internal fun ProjectThumb(document:StudioDocument,renderer:StudioRenderer,modifier:Modifier=Modifier){
    Canvas(modifier.background(MaterialTheme.colorScheme.surfaceVariant)){
        val c=document.canvas;val scale=min((size.width-12f).coerceAtLeast(1f)/c.widthMm(),(size.height-12f).coerceAtLeast(1f)/c.heightMm())
        val w=c.widthMm()*scale;val h=c.heightMm()*scale
        drawIntoCanvas{cc->
            val canvas=cc.nativeCanvas;canvas.save()
            try{
                canvas.translate(((size.width-w)/2).toFloat(),((size.height-h)/2).toFloat());canvas.scale(scale.toFloat(),scale.toFloat())
                val paint=android.graphics.Paint().apply{color=android.graphics.Color.WHITE}
                canvas.drawRect(0f,0f,c.widthMm().toFloat(),c.heightMm().toFloat(),paint)
                renderer.drawDocument(canvas,document,scale,true,true,false)
            }finally{canvas.restore()}
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CreativeDashboard(projects:List<LocalProject>,lastId:String?,dark:Boolean,warning:String?,autoResume:Boolean,renderer:StudioRenderer,
                               onDark:()->Unit,onAuto:(Boolean)->Unit,onOpen:(LocalProject)->Unit,onCreate:(String,StudioDocument,Workspace)->Unit,
                               onEdit:(LocalProject)->Unit,onImport:()->Unit){
    var query by remember{mutableStateOf("")}
    var filter by remember{mutableStateOf("Recent")}
    var newSpec by remember{mutableStateOf<CanvasSpec?>(null)}
    var manage by remember{mutableStateOf<LocalProject?>(null)}
    var showSettings by remember{mutableStateOf(false)}
    val last=projects.find{it.id==lastId&&!it.archived} ?: projects.firstOrNull{!it.archived}
    val shown=projects.filter{p->
        (if(filter=="Archive")p.archived else !p.archived)&&
            (filter!="Favorites"||p.favorite) &&
            (p.title+" "+p.folder+" "+p.mode.label).contains(query,ignoreCase=true)
    }.sortedByDescending{it.modified}
    CreativeTheme(dark){
        Surface(Modifier.fillMaxSize(),color=MaterialTheme.colorScheme.background){
            Column(Modifier.safeDrawingPadding().padding(horizontal=17.dp)){
                Row(Modifier.fillMaxWidth().padding(vertical=10.dp),verticalAlignment=Alignment.CenterVertically){
                    Surface(color=MaterialTheme.colorScheme.primary,shape=MaterialTheme.shapes.medium){Text("P",Modifier.padding(horizontal=12.dp,vertical=7.dp),color=MaterialTheme.colorScheme.onPrimary,style=MaterialTheme.typography.titleLarge)}
                    Column(Modifier.weight(1f).padding(start=10.dp)){
                        Text("PADIKIT STUDIO",style=MaterialTheme.typography.titleMedium)
                        Text("Creative workspace",style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    TextButton(onClick={showSettings=true}){Text("Settings")}
                }
                LazyColumn(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(9.dp),contentPadding=PaddingValues(bottom=16.dp)){
                    item{
                        Text("My projects",style=MaterialTheme.typography.headlineLarge)
                        Text("Pick up where you left off.",color=MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(13.dp))
                        Surface(onClick={newSpec=Presets.all.first{it.name=="A4"}.canvas},color=MaterialTheme.colorScheme.primary,
                            shape=MaterialTheme.shapes.extraLarge,modifier=Modifier.fillMaxWidth()){
                            Row(Modifier.padding(horizontal=19.dp,vertical=22.dp),verticalAlignment=Alignment.CenterVertically){
                                Column(Modifier.weight(1f)){
                                    Text("New project",style=MaterialTheme.typography.titleLarge,color=MaterialTheme.colorScheme.onPrimary)
                                    Text("Choose a size or template",color=MaterialTheme.colorScheme.onPrimary,style=MaterialTheme.typography.bodyMedium)
                                }
                                Text("+",style=MaterialTheme.typography.displaySmall,color=MaterialTheme.colorScheme.onPrimary)
                            }
                        }
                        Row(Modifier.horizontalScroll(rememberScrollState()).padding(top=8.dp),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                            listOf("Instagram post","Instagram story/reel","NFC landscape","A4").forEach{name->
                                FilterChip(false,{newSpec=Presets.all.first{it.name==name}.canvas},{Text(when(name){"Instagram post"->"Instagram";"Instagram story/reel"->"Story";"NFC landscape"->"NFC card";else->name})})
                            }
                        }
                        if(warning!=null)Text(warning,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.error)
                    }
                    if(last!=null)item{
                        Text("Continue editing",style=MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(7.dp))
                        ElevatedCard(onClick={onOpen(last)},modifier=Modifier.fillMaxWidth(),shape=MaterialTheme.shapes.large){
                            Row(Modifier.padding(10.dp),verticalAlignment=Alignment.CenterVertically){
                                ProjectThumb(last.document,renderer,Modifier.size(90.dp,68.dp))
                                Column(Modifier.weight(1f).padding(start=12.dp)){
                                    Text(last.title,style=MaterialTheme.typography.titleMedium,maxLines=1)
                                    Text("${last.document.canvas.width} × ${last.document.canvas.height} ${last.document.canvas.unit.label}",style=MaterialTheme.typography.bodySmall)
                                    Text("Autosaved · "+last.mode.label,style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.primary)
                                }
                                Text("›",style=MaterialTheme.typography.headlineSmall)
                            }
                        }
                    }
                    item{
                        Row(verticalAlignment=Alignment.CenterVertically){
                            Text("All projects",style=MaterialTheme.typography.titleMedium,modifier=Modifier.weight(1f))
                            TextButton(onClick=onImport){Text("Import")}
                        }
                        OutlinedTextField(query,{query=it},label={Text("Search projects")},singleLine=true,modifier=Modifier.fillMaxWidth())
                        Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(5.dp)){
                            listOf("Recent","Favorites","Folders","Archive").forEach{n->FilterChip(filter==n,{filter=n},{Text(n)})}
                        }
                    }
                    if(shown.isEmpty())item{Text("No projects in this view.",color=MaterialTheme.colorScheme.onSurfaceVariant)}
                    if(filter=="Folders"){
                        shown.groupBy{it.folder.ifBlank{"Unfiled"}}.toSortedMap().forEach { (folder,group)->
                            item{Text(folder,style=MaterialTheme.typography.titleSmall,color=MaterialTheme.colorScheme.primary)}
                            items(group,key={it.id}){p->ProjectTile(p,renderer,{onOpen(p)},{manage=p})}
                        }
                    }else items(shown.chunked(2)){pair->
                        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(9.dp)){
                            pair.forEach{p->Box(Modifier.weight(1f)){ProjectTile(p,renderer,{onOpen(p)},{manage=p},true)}}
                            if(pair.size==1)Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
        newSpec?.let{initial->NewProjectDialog(initial,{newSpec=null}){name,canvas,mode,template->
            newSpec=null;onCreate(name,ProjectTemplates.make(canvas,template),mode)
        }}
        manage?.let{p->
            var title by remember(p.id){mutableStateOf(p.title)}
            var folder by remember(p.id){mutableStateOf(p.folder)}
            AlertDialog(onDismissRequest={manage=null},title={Text("Project details")},text={
                Column{
                    OutlinedTextField(title,{title=it},label={Text("Name")},singleLine=true)
                    OutlinedTextField(folder,{folder=it},label={Text("Folder")},singleLine=true)
                    TextButton(onClick={onEdit(p.copy(favorite=!p.favorite));manage=null}){Text(if(p.favorite)"Remove favorite" else "Add to favorites")}
                    TextButton(onClick={onCreate(p.title+" copy",p.document,p.mode);manage=null}){Text("Duplicate project")}
                    TextButton(onClick={onEdit(p.copy(archived=!p.archived));manage=null}){Text(if(p.archived)"Restore project" else "Archive project")}
                }
            },confirmButton={TextButton(onClick={onEdit(p.copy(title=title.trim().take(120).ifBlank{p.title},folder=folder.trim().take(80)));manage=null}){Text("Save")}},
                dismissButton={TextButton(onClick={manage=null}){Text("Cancel")}})
        }
        if(showSettings)AlertDialog(onDismissRequest={showSettings=false},title={Text("Studio settings")},text={
            Column{
                Row(verticalAlignment=Alignment.CenterVertically){Text("Night theme",Modifier.weight(1f));Switch(dark,{onDark()})}
                Row(verticalAlignment=Alignment.CenterVertically){Text("Resume last project on launch",Modifier.weight(1f));Switch(autoResume,onAuto)}
                Text("Project snapshots are stored locally. Export editable projects before uninstalling.",style=MaterialTheme.typography.bodySmall)
            }
        },confirmButton={TextButton(onClick={showSettings=false}){Text("Done")}})
    }
}
@Composable
private fun ProjectTile(p:LocalProject,renderer:StudioRenderer,onOpen:()->Unit,onManage:()->Unit,grid:Boolean=false){
    ElevatedCard(modifier=Modifier.fillMaxWidth(),shape=MaterialTheme.shapes.large){
        if(grid){
            Column(Modifier.clickable(onClick=onOpen).padding(8.dp)){
                ProjectThumb(p.document,renderer,Modifier.fillMaxWidth().height(95.dp))
                Row(verticalAlignment=Alignment.CenterVertically){Text(p.title,Modifier.weight(1f),maxLines=1,style=MaterialTheme.typography.titleSmall);TextButton(onClick=onManage,contentPadding=PaddingValues(2.dp)){Text("⋯")}}
                Text(p.mode.label+(if(p.favorite)" · ★" else ""),style=MaterialTheme.typography.labelSmall)
            }
        }else Row(Modifier.clickable(onClick=onOpen).padding(8.dp),verticalAlignment=Alignment.CenterVertically){
            ProjectThumb(p.document,renderer,Modifier.size(70.dp,50.dp));Column(Modifier.weight(1f).padding(start=8.dp)){Text(p.title,maxLines=1);Text(p.mode.label,style=MaterialTheme.typography.labelSmall)}
            TextButton(onClick=onManage){Text("⋯")}
        }
    }
}
@Composable
private fun NewProjectDialog(initial:CanvasSpec,onDismiss:()->Unit,onCreate:(String,CanvasSpec,Workspace,String)->Unit){
    var title by remember{mutableStateOf("Untitled project")}
    var width by remember{mutableStateOf(initial.width.toString())};var height by remember{mutableStateOf(initial.height.toString())}
    var unit by remember{mutableStateOf(initial.unit)};var dpi by remember{mutableStateOf(initial.dpi.toString())}
    var mode by remember{mutableStateOf(Workspace.CREATIVE)}
    var preset by remember{mutableStateOf(Presets.all.firstOrNull{it.canvas==initial}?.name ?: "Custom")}
    var template by remember{mutableStateOf("Blank")};var error by remember{mutableStateOf(false)}
    val opts=listOf("Custom")+Presets.all.map{it.name}
    AlertDialog(onDismissRequest=onDismiss,title={Text("Create project")},text={
        Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(4.dp)){
            OutlinedTextField(title,{title=it},label={Text("Project name")},singleLine=true)
            Selector("Canvas",preset,opts,{it}){p->preset=p;Presets.all.find{it.name==p}?.canvas?.let{c->width=c.width.toString();height=c.height.toString();unit=c.unit;dpi=c.dpi.toString()}}
            Row(horizontalArrangement=Arrangement.spacedBy(5.dp)){OutlinedTextField(width,{width=it},Modifier.weight(1f),label={Text("Width")},singleLine=true);OutlinedTextField(height,{height=it},Modifier.weight(1f),label={Text("Height")},singleLine=true)}
            Selector("Unit",unit,UnitOfMeasure.entries,{it.label}){unit=it}
            OutlinedTextField(dpi,{dpi=it},label={Text("DPI")},singleLine=true)
            Selector("Workspace",mode,Workspace.entries,{it.label}){mode=it}
            Selector("Starting template",template,listOf("Blank","NFC card","Social promo","Sticker badge"),{it}){template=it}
            if(error)Text("Check canvas size and DPI.",color=MaterialTheme.colorScheme.error)
        }
    },confirmButton={Button(onClick={runCatching{CanvasSpec(width.toDouble(),height.toDouble(),unit,dpi.toInt())}.onSuccess{onCreate(title,it,mode,template)}.onFailure{error=true}}){Text("Create")}},
        dismissButton={TextButton(onClick=onDismiss){Text("Cancel")}})
}
internal object ProjectTemplates{
    fun make(c:CanvasSpec,template:String):StudioDocument{
        val w=c.widthMm();val h=c.heightMm();var n=0
        fun shape(name:String,kind:ShapeKind,x:Double,y:Double,ww:Double,hh:Double,color:Long,text:String="")=
            Layer("template-${++n}",name,kind,w*x,h*y,w*ww,h*hh,color,text=text)
        val layers=when(template){
            "NFC card"->listOf(shape("Background",ShapeKind.RECTANGLE,0.0,0.0,1.0,1.0,0xFF202321),shape("Headline",ShapeKind.TEXT,.08,.12,.84,.3,0xFFFFDE59,"YOUR NAME"),shape("Contact",ShapeKind.TEXT,.08,.67,.84,.18,0xFFFFFFFF,"Tap to connect"))
            "Social promo"->listOf(shape("Background",ShapeKind.RECTANGLE,0.0,0.0,1.0,1.0,0xFFE4D6FF),shape("Accent",ShapeKind.ELLIPSE,.10,.10,.80,.62,0xFF785AD1),shape("Headline",ShapeKind.TEXT,.15,.20,.70,.30,0xFFFFFFFF,"CREATE\nMAKE\nPRINT"),shape("Tagline",ShapeKind.TEXT,.10,.77,.80,.15,0xFF302843,"Your next design"))
            "Sticker badge"->listOf(shape("Badge",ShapeKind.ELLIPSE,.17,.17,.66,.66,0xFFD1ED98),shape("Text",ShapeKind.TEXT,.24,.35,.52,.30,0xFF203116,"STICK\nWITH IT"))
            else->emptyList()
        }
        return StudioDocument(c,layers)
    }
}
