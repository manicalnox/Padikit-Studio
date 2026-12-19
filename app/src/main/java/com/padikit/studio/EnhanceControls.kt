package com.padikit.studio

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

internal data class EnhanceModel(val hash:String,val name:String,val width:Int,val height:Int,val scale:Int)
internal data class Comparison(val before:Bitmap?,val after:Bitmap?,val sourceSize:Pair<Int,Int>,val outputSize:Pair<Int,Int>)

@Composable
internal fun EnhanceDialog(model:EnhanceModel?,onDismiss:()->Unit,onImport:()->Unit,onForget:()->Unit,
                           onTraditional:(Int,Int)->Unit,onAi:(Boolean)->Unit) {
    var factor by remember{mutableIntStateOf(2)}
    var sharp by remember{mutableFloatStateOf(35f)}
    var range255 by remember{mutableStateOf(false)}
    AlertDialog(onDismissRequest=onDismiss,title={Text("Enhance image")},text={
        Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(7.dp)){
            Text("Traditional enhancement",style=MaterialTheme.typography.titleMedium)
            Text("Filtered resizing and optional edge sharpening. Not AI.",style=MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement=Arrangement.spacedBy(5.dp)){
                listOf(1,2,3,4).forEach{value->FilterChip(factor==value,{factor=value},{Text("${value}×")})}
            }
            Text("Sharpen ${sharp.roundToInt()}%")
            Slider(sharp,{sharp=it},valueRange=0f..100f)
            Button(onClick={onTraditional(factor,sharp.roundToInt())},modifier=Modifier.fillMaxWidth()){Text("Enhance locally")}
            HorizontalDivider()
            Text("Custom AI model",style=MaterialTheme.typography.titleMedium)
            if(model==null){
                Text("Import a trusted .tflite super-resolution model. No trained model is included.")
            }else{
                Text(model.name,style=MaterialTheme.typography.bodyMedium)
                Text("${model.width} × ${model.height} tile • ${model.scale}× output",style=MaterialTheme.typography.bodySmall)
                Row(verticalAlignment=Alignment.CenterVertically){
                    Checkbox(range255,{range255=it});Text(if(range255)"RGB 0–255" else "RGB 0–1")
                }
                Button(onClick={onAi(range255)},modifier=Modifier.fillMaxWidth()){Text("Run ${model.scale}× model")}
            }
            Row(horizontalArrangement=Arrangement.spacedBy(4.dp)){
                OutlinedButton(onClick=onImport){Text(if(model==null)"Import model" else "Change model")}
                if(model!=null)TextButton(onClick=onForget){Text("Forget")}
            }
            Text("Fixed NHWC FLOAT32 RGB tiles, 16–256 px, 2×/3×/4×. Model range must match. CPU processing; large images may exceed memory. Original image stays in the project.",style=MaterialTheme.typography.bodySmall)
        }
    },confirmButton={TextButton(onClick=onDismiss){Text("Close")}})
}

@Composable
internal fun CompareDialog(result:Comparison,onDismiss:()->Unit){
    var after by remember{mutableStateOf(true)}
    val bitmap=if(after)result.after else result.before
    val size=if(after)result.outputSize else result.sourceSize
    AlertDialog(onDismissRequest=onDismiss,title={Text("Before / after")},text={
        Column(verticalArrangement=Arrangement.spacedBy(6.dp)){
            Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){
                FilterChip(!after,{after=false},{Text("Before")})
                FilterChip(after,{after=true},{Text("After")})
            }
            Text("${size.first} × ${size.second} px",style=MaterialTheme.typography.labelMedium)
            Box(Modifier.fillMaxWidth().height(240.dp).background(Color(0xFFDDE1E0)),contentAlignment=Alignment.Center){
                if(bitmap!=null)Image(bitmap.asImageBitmap(),"Image comparison",Modifier.fillMaxSize(),contentScale=ContentScale.Fit)
                else Text("Preview unavailable")
            }
            Text("Preview is fitted to the screen. Enhanced image is a new layer of the same physical size; original is retained as a hidden layer. Use Undo to revert.",style=MaterialTheme.typography.bodySmall)
        }
    },confirmButton={TextButton(onClick=onDismiss){Text("Done")}})
}
