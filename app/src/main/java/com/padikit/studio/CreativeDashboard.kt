package com.padikit.studio

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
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
    val scheme=if(dark)darkColorScheme(primary=Color(0xFFD2B9FF),onPrimary=Color(0xFF2F174A),
        primaryContainer=Color(0xFF413255),onPrimaryContainer=Color(0xFFEDE4FF),
        background=Color(0xFF221D2C),surface=Color(0xFF2E273A),surfaceVariant=Color(0xFF3E344C),
        onSurface=Color(0xFFF1EBFA),onSurfaceVariant=Color(0xFFB7A9CA),outline=Color(0xFF776684))
    else lightColorScheme(primary=Color(0xFF785AD1),onPrimary=Color.White,primaryContainer=Color(0xFFE6DFFF),
        onPrimaryContainer=Color(0xFF38226C),background=Color(0xFFFBF9FF),surface=Color.White,
        surfaceVariant=Color(0xFFEEEBF7),onSurface=Color(0xFF302843),onSurfaceVariant=Color(0xFF756C88),outline=Color(0xFFC7BFD8))
    val typography=Typography().let{base->base.copy(
        headlineLarge=base.headlineLarge.copy(fontSize=30.sp,lineHeight=34.sp,letterSpacing=(-.8).sp,fontWeight=FontWeight.Bold),
        titleLarge=base.titleLarge.copy(fontSize=20.sp,letterSpacing=(-.4).sp,fontWeight=FontWeight.SemiBold),
        titleMedium=base.titleMedium.copy(fontSize=16.sp,fontWeight=FontWeight.SemiBold,letterSpacing=(-.15).sp),
        titleSmall=base.titleSmall.copy(fontSize=14.sp,fontWeight=FontWeight.SemiBold),
        bodySmall=base.bodySmall.copy(fontSize=12.sp,lineHeight=16.sp),
        labelMedium=base.labelMedium.copy(fontSize=12.sp,fontWeight=FontWeight.Medium))}
    MaterialTheme(colorScheme=scheme,typography=typography,shapes=Shapes(small=RoundedCornerShape(9.dp),
        medium=RoundedCornerShape(12.dp),large=RoundedCornerShape(15.dp),extraLarge=RoundedCornerShape(19.dp)),content=content)
}

@Composable
internal fun ProjectThumb(document:StudioDocument,renderer:StudioRenderer,modifier:Modifier=Modifier){
    Canvas(modifier.clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surfaceVariant)){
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
    var sort by remember{mutableStateOf("Recently edited")}
    var sorting by remember{mutableStateOf(false)}
    val shown=projects.filter{p->
        (if(filter=="Archive")p.archived else !p.archived)&&
            (filter!="Favorites"||p.favorite) &&
            (p.title+" "+p.folder+" "+p.mode.label+" "+p.document.canvas.flowSize()).contains(query,ignoreCase=true)
    }.let{if(sort=="Name")it.sortedBy{p->p.title.lowercase()}else it.sortedByDescending{p->p.modified}}
    CreativeTheme(dark){
        val c=MaterialTheme.colorScheme
        Surface(Modifier.fillMaxSize(),color=c.background){
            Column(Modifier.fillMaxSize().safeDrawingPadding()){
                Row(Modifier.fillMaxWidth().heightIn(min=57.dp).padding(horizontal=16.dp),verticalAlignment=Alignment.CenterVertically){
                    Box(Modifier.size(38.dp).clip(RoundedCornerShape(11.dp)).background(c.primary),contentAlignment=Alignment.Center){
                        FlowIcon(R.drawable.cf_logo,null,Modifier.size(25.dp),c.onPrimary)
                    }
                    Column(Modifier.weight(1f).padding(start=10.dp)){
                        Text("PADIKIT STUDIO",style=MaterialTheme.typography.titleMedium)
                        Text("My workspace",style=MaterialTheme.typography.labelSmall,color=c.onSurfaceVariant)
                    }
                    FlowIconButton(R.drawable.cf_settings,"Settings",{showSettings=true})
                }
                HorizontalDivider(color=flowLine)
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()){
                    val columns=when{maxWidth>=820.dp->4;maxWidth>=600.dp->3;else->2}
                    LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(horizontal=16.dp,vertical=18.dp),
                        verticalArrangement=Arrangement.spacedBy(10.dp)){
                        item{
                            Text("My projects",style=MaterialTheme.typography.headlineLarge)
                            Text("Pick up where you left off.",color=c.onSurfaceVariant,style=MaterialTheme.typography.bodySmall)
                            Spacer(Modifier.height(16.dp))
                            val heroShape=RoundedCornerShape(19.dp)
                            Box(Modifier.fillMaxWidth().height(109.dp).clip(heroShape)
                                .background(Brush.linearGradient(listOf(c.primary,if(dark)Color(0xFFB18BE9)else Color(0xFFA887ED))))
                                .clickable{newSpec=Presets.all.first{it.name=="A4"}.canvas}.padding(16.dp)){
                                Row(Modifier.fillMaxSize(),verticalAlignment=Alignment.CenterVertically){
                                    Column(Modifier.weight(1f)){
                                        Text("New project",style=MaterialTheme.typography.titleLarge,color=c.onPrimary)
                                        Spacer(Modifier.height(5.dp))
                                        Text("Start with a size or template",style=MaterialTheme.typography.bodySmall,color=c.onPrimary)
                                    }
                                    Box(Modifier.size(43.dp).clip(RoundedCornerShape(50)).background(c.onPrimary.copy(alpha=.15f)),contentAlignment=Alignment.Center){
                                        FlowIcon(R.drawable.cf_plus,"New project",Modifier.size(25.dp),c.onPrimary)
                                    }
                                }
                            }
                            Spacer(Modifier.height(9.dp))
                            Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(5.dp)){
                                listOf("Instagram post" to "Instagram","Instagram story/reel" to "Story","NFC landscape" to "NFC card","A4" to "Print A4").forEach{(name,label)->
                                    FlowPill(label){newSpec=Presets.all.first{it.name==name}.canvas}
                                }
                            }
                            if(warning!=null)Text(warning,style=MaterialTheme.typography.bodySmall,color=c.error)
                        }
                        if(last!=null&&filter=="Recent")item{
                            Text("Continue editing",style=MaterialTheme.typography.titleSmall)
                            Spacer(Modifier.height(8.dp))
                            Surface(onClick={onOpen(last)},modifier=Modifier.fillMaxWidth(),shape=RoundedCornerShape(15.dp),color=c.surface,border=BorderStroke(1.dp,flowLine)){
                                Row(Modifier.padding(10.dp),verticalAlignment=Alignment.CenterVertically){
                                    ProjectThumb(last.document,renderer,Modifier.size(87.dp,67.dp))
                                    Column(Modifier.weight(1f).padding(start=11.dp)){
                                        Text(last.title,style=MaterialTheme.typography.titleSmall,maxLines=1,overflow=TextOverflow.Ellipsis)
                                        Text(last.document.canvas.flowSize(),style=MaterialTheme.typography.bodySmall,color=c.onSurfaceVariant)
                                        Text("Autosaved · "+last.mode.label,style=MaterialTheme.typography.labelSmall,color=c.onSurfaceVariant)
                                    }
                                    FlowIcon(R.drawable.cf_chevron,"Continue editing",Modifier.size(20.dp),c.onSurfaceVariant)
                                }
                            }
                        }
                        item{
                            Row(verticalAlignment=Alignment.CenterVertically){
                                Text(when(filter){"Folders"->"Project files";"Favorites"->"Favorite projects";"Archive"->"Archived projects";else->"All projects"},
                                    style=MaterialTheme.typography.titleSmall,modifier=Modifier.weight(1f))
                                FlowIconButton(R.drawable.cf_export,"Import project",onImport)
                                Box{
                                    FlowIconButton(R.drawable.cf_sort,"Sort projects",{sorting=true})
                                    DropdownMenu(sorting,{sorting=false}){
                                        listOf("Recently edited","Name").forEach{v->DropdownMenuItem(text={Text(v)},onClick={sort=v;sorting=false})}
                                        DropdownMenuItem(text={Text(if(filter=="Archive")"Show recent" else "View archive")},onClick={filter=if(filter=="Archive")"Recent"else"Archive";sorting=false})
                                    }
                                }
                            }
                            Surface(color=c.surfaceVariant,shape=RoundedCornerShape(9.dp),border=BorderStroke(1.dp,flowLine)){
                                BasicTextField(query,{query=it},modifier=Modifier.fillMaxWidth().heightIn(min=48.dp),singleLine=true,
                                    textStyle=TextStyle(color=c.onSurface,fontSize=14.sp),cursorBrush=SolidColor(c.primary),
                                    decorationBox={inner->
                                        Row(Modifier.padding(horizontal=11.dp,vertical=10.dp),verticalAlignment=Alignment.CenterVertically){
                                            FlowIcon(R.drawable.cf_search,null,Modifier.size(19.dp),c.onSurfaceVariant)
                                            Spacer(Modifier.width(8.dp));Box(Modifier.weight(1f)){
                                                if(query.isEmpty())Text("Search projects",style=MaterialTheme.typography.bodySmall,color=c.onSurfaceVariant)
                                                inner()
                                            }
                                            if(query.isNotEmpty())FlowIconButton(R.drawable.cf_close,"Clear search",{query=""})
                                        }
                                    })
                            }
                        }
                        if(shown.isEmpty())item{
                            Surface(color=c.surface,shape=RoundedCornerShape(15.dp),border=BorderStroke(1.dp,flowLine),modifier=Modifier.fillMaxWidth()){
                                Column(Modifier.padding(22.dp),horizontalAlignment=Alignment.CenterHorizontally){
                                    FlowIcon(if(filter=="Favorites")R.drawable.cf_star else R.drawable.cf_folder,null,Modifier.size(29.dp),c.onSurfaceVariant)
                                    Spacer(Modifier.height(7.dp))
                                    Text(if(query.isNotBlank())"No matching projects" else if(filter=="Recent")"Your projects will appear here" else "No projects in this view",style=MaterialTheme.typography.bodySmall,color=c.onSurfaceVariant)
                                }
                            }
                        }
                        if(filter=="Folders"){
                            shown.groupBy{it.folder.ifBlank{"Unfiled"}}.toSortedMap().forEach{(folder,group)->
                                item{Text(folder,style=MaterialTheme.typography.titleSmall,color=c.primary)}
                                items(group.chunked(columns)){pair->
                                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(9.dp)){
                                        pair.forEach{p->Box(Modifier.weight(1f)){ProjectTile(p,renderer,{onOpen(p)},{manage=p})}}
                                        repeat(columns-pair.size){Spacer(Modifier.weight(1f))}
                                    }
                                }
                            }
                        }else items(shown.chunked(columns)){pair->
                            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(9.dp)){
                                pair.forEach{p->Box(Modifier.weight(1f)){ProjectTile(p,renderer,{onOpen(p)},{manage=p})}}
                                repeat(columns-pair.size){Spacer(Modifier.weight(1f))}
                            }
                        }
                    }
                }
                HorizontalDivider(color=flowLine)
                Surface(color=c.surface){
                    Row(Modifier.fillMaxWidth().padding(horizontal=12.dp,vertical=4.dp),horizontalArrangement=Arrangement.spacedBy(4.dp)){
                        listOf(Triple("Recent",R.drawable.cf_home,"Recent"),Triple("Folders",R.drawable.cf_folder,"Folders"),
                            Triple("Favorites",R.drawable.cf_star,"Favorites"),Triple("Settings",R.drawable.cf_settings,"Settings")).forEach{(label,icon,target)->
                            FlowToolTile(icon,label,filter==target,{if(target=="Settings")showSettings=true else {filter=target;query=""}},Modifier.weight(1f))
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
                TextButton(onClick={filter="Archive";showSettings=false}){FlowIcon(R.drawable.cf_archive,null,Modifier.size(19.dp));Spacer(Modifier.width(7.dp));Text("Archived projects")}
                Text("Project snapshots are stored locally. Export editable projects before uninstalling.",style=MaterialTheme.typography.bodySmall)
            }
        },confirmButton={TextButton(onClick={showSettings=false}){Text("Done")}})
    }
}
@Composable
private fun ProjectTile(p:LocalProject,renderer:StudioRenderer,onOpen:()->Unit,onManage:()->Unit){
    val c=MaterialTheme.colorScheme
    Surface(modifier=Modifier.fillMaxWidth(),shape=RoundedCornerShape(15.dp),color=c.surface,border=BorderStroke(1.dp,flowLine)){
        Column(Modifier.clickable(onClick=onOpen).padding(8.dp)){
            ProjectThumb(p.document,renderer,Modifier.fillMaxWidth().height(85.dp))
            Row(verticalAlignment=Alignment.CenterVertically){
                Column(Modifier.weight(1f)){
                    Text(p.title,maxLines=1,overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.titleSmall)
                    Text(p.document.canvas.flowSize()+" · "+p.mode.label,style=MaterialTheme.typography.labelSmall,color=c.onSurfaceVariant,maxLines=2)
                }
                if(p.favorite)FlowIcon(R.drawable.cf_star,null,Modifier.size(14.dp),c.primary)
                FlowIconButton(R.drawable.cf_more,"Manage "+p.title,onManage)
            }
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
