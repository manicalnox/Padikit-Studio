package com.padikit.studio

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.padikit.core.*

internal val flowCanvasColor:Color
    @Composable get()=if(MaterialTheme.colorScheme.background==Color(0xFF221D2C))Color(0xFF18141F) else Color(0xFFECE6F4)
internal val flowLine:Color
    @Composable get()=if(MaterialTheme.colorScheme.background==Color(0xFF221D2C))Color(0xFF51435E) else Color(0xFFE5DFF0)

internal fun FlowTool.iconId():Int=when(this){
    FlowTool.SELECT->R.drawable.cf_select
    FlowTool.TRACE->R.drawable.cf_trace
    FlowTool.DRAW->R.drawable.cf_pen
    FlowTool.OFFSET->R.drawable.cf_offset
    FlowTool.LAYERS->R.drawable.cf_layers
    FlowTool.SIZE,FlowTool.ARRANGE->R.drawable.cf_ruler
    FlowTool.IMAGE->R.drawable.cf_image
    FlowTool.TEXT->R.drawable.cf_text
    FlowTool.SHAPES->R.drawable.cf_shapes
    FlowTool.ENHANCE->R.drawable.cf_spark
    FlowTool.ADJUST->R.drawable.cf_filter
    FlowTool.OUTPUT->R.drawable.cf_export
}
@Composable
internal fun FlowIcon(@DrawableRes id:Int,description:String?=null,modifier:Modifier=Modifier.size(22.dp),tint:Color=LocalContentColor.current){
    Icon(painterResource(id),description,modifier,tint)
}
@Composable
internal fun FlowIconButton(@DrawableRes id:Int,description:String,onClick:()->Unit,enabled:Boolean=true,tint:Color=MaterialTheme.colorScheme.onSurface){
    IconButton(onClick=onClick,enabled=enabled,modifier=Modifier.size(44.dp)){
        FlowIcon(id,description,Modifier.size(21.dp),if(enabled)tint else tint.copy(alpha=.34f))
    }
}
@Composable
internal fun FlowPill(label:String,selected:Boolean=false,enabled:Boolean=true,onClick:()->Unit){
    val color=MaterialTheme.colorScheme
    Surface(onClick=onClick,enabled=enabled,shape=RoundedCornerShape(22.dp),
        color=if(selected)color.primary else color.surfaceVariant,
        contentColor=if(selected)color.onPrimary else if(enabled)color.onSurface else color.onSurface.copy(alpha=.38f),
        border=if(selected)null else BorderStroke(1.dp,flowLine)){
        Box(Modifier.heightIn(min=40.dp).padding(horizontal=12.dp,vertical=6.dp),contentAlignment=Alignment.Center){
            Text(label,style=MaterialTheme.typography.labelMedium,fontWeight=FontWeight.SemiBold,maxLines=1)
        }
    }
}
@Composable
internal fun FlowToolTile(id:Int,label:String,active:Boolean,onClick:()->Unit,modifier:Modifier=Modifier){
    val c=MaterialTheme.colorScheme
    Column(modifier.heightIn(min=53.dp).clip(RoundedCornerShape(11.dp)).clickable(role=Role.Button,onClick=onClick)
        .background(if(active)c.primaryContainer else Color.Transparent).padding(horizontal=3.dp,vertical=6.dp),
        horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center){
        val tint=if(active)c.primary else c.onSurfaceVariant
        FlowIcon(id,null,Modifier.size(22.dp),tint)
        Spacer(Modifier.height(4.dp))
        Text(label,color=tint,fontSize=10.sp,fontWeight=if(active)FontWeight.SemiBold else FontWeight.Medium,maxLines=1,overflow=TextOverflow.Ellipsis)
    }
}
@Composable
internal fun FlowModeBar(mode:Workspace,onMode:(Workspace)->Unit){
    Surface(color=MaterialTheme.colorScheme.surface){
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal=10.dp,vertical=7.dp),
            horizontalArrangement=Arrangement.spacedBy(5.dp)){
            Workspace.entries.forEach{m->
                val col=MaterialTheme.colorScheme
                Box(Modifier.clip(RoundedCornerShape(22.dp)).background(if(m==mode)col.primary else Color.Transparent)
                    .clickable(role=Role.Button){onMode(m)}.heightIn(min=38.dp).padding(horizontal=12.dp),
                    contentAlignment=Alignment.Center){
                    Text(m.label,color=if(m==mode)col.onPrimary else col.onSurfaceVariant,
                        style=MaterialTheme.typography.labelMedium,fontWeight=FontWeight.SemiBold)
                }
            }
        }
    }
    HorizontalDivider(color=flowLine)
}
@Composable
internal fun FlowToolTray(mode:Workspace,active:FlowTool,expanded:Boolean,onTool:(FlowTool)->Unit,onMore:()->Unit,wide:Boolean=false){
    Surface(color=MaterialTheme.colorScheme.surface,shape=RoundedCornerShape(if(wide)0.dp else 14.dp),
        border=BorderStroke(1.dp,flowLine),shadowElevation=if(wide)0.dp else 3.dp,
        modifier=if(wide)Modifier.width(76.dp).fillMaxHeight() else Modifier.fillMaxWidth().padding(horizontal=9.dp,vertical=6.dp)){
        if(wide){
            Column(Modifier.verticalScroll(rememberScrollState()).padding(5.dp),verticalArrangement=Arrangement.spacedBy(5.dp)){
                mode.flowTools().forEach{t->FlowToolTile(t.iconId(),t.label,t==active,{onTool(t)},Modifier.fillMaxWidth())}
                FlowToolTile(R.drawable.cf_more,"More",false,onMore,Modifier.fillMaxWidth())
            }
        }else{
            Row(Modifier.padding(horizontal=4.dp,vertical=3.dp),horizontalArrangement=Arrangement.spacedBy(2.dp)){
                mode.flowTools().forEach{t->FlowToolTile(t.iconId(),t.label,t==active,{onTool(t)},Modifier.weight(1f))}
                FlowToolTile(R.drawable.cf_more,"More",false,onMore,Modifier.weight(.85f))
            }
        }
    }
}
@Composable
internal fun FlowInspector(title:String,expanded:Boolean,onExpand:(Boolean)->Unit,maxContentHeight:Dp,wide:Boolean=false,content:@Composable ColumnScope.()->Unit){
    Surface(color=MaterialTheme.colorScheme.surface,shape=RoundedCornerShape(topStart=if(wide)0.dp else 19.dp,topEnd=if(wide)0.dp else 19.dp),
        border=BorderStroke(1.dp,flowLine),shadowElevation=if(wide)0.dp else 5.dp,
        modifier=if(wide)Modifier.width(280.dp).fillMaxHeight() else Modifier.fillMaxWidth()){
        Column(Modifier.padding(horizontal=12.dp)){
            if(!wide){
                var drag by remember{mutableFloatStateOf(0f)}
                Box(Modifier.fillMaxWidth().height(21.dp).pointerInput(expanded){
                    detectVerticalDragGestures(onDragStart={drag=0f},onVerticalDrag={change,dy->change.consume();drag+=dy},
                        onDragEnd={if(drag>25f)onExpand(false)else if(drag< -25f)onExpand(true)})
                }.clickable{onExpand(!expanded)},contentAlignment=Alignment.Center){
                    Box(Modifier.size(33.dp,4.dp).clip(RoundedCornerShape(3.dp)).background(flowLine))
                }
            }
            Row(Modifier.fillMaxWidth().heightIn(min=38.dp),verticalAlignment=Alignment.CenterVertically){
                Text(title,Modifier.weight(1f),style=MaterialTheme.typography.titleSmall,fontWeight=FontWeight.SemiBold,maxLines=1)
                FlowIconButton(if(expanded)R.drawable.cf_close else R.drawable.cf_up,if(expanded)"Collapse panel" else "Expand panel",{onExpand(!expanded)})
            }
            AnimatedVisibility(expanded,enter=expandVertically(),exit=shrinkVertically()){
                val scroll=key(title){rememberScrollState()}
                Column(Modifier.fillMaxWidth().heightIn(max=maxContentHeight).verticalScroll(scroll).padding(bottom=10.dp),
                    verticalArrangement=Arrangement.spacedBy(6.dp),content=content)
            }
        }
    }
}
@Composable
internal fun FlowActions(content:@Composable RowScope.()->Unit){
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp),
        verticalAlignment=Alignment.CenterVertically,content=content)
}
@Composable
internal fun FlowEmpty(message:String){
    Text(message,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant,modifier=Modifier.padding(vertical=4.dp))
}
internal fun CanvasSpec.flowSize():String{
    fun n(v:Double)=if(v==v.toLong().toDouble())v.toLong().toString() else v.toString()
    return "${n(width)} × ${n(height)} ${unit.label}"
}
