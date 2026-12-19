package com.padikit.studio

import android.graphics.Bitmap
import com.padikit.core.*
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.tensorflow.lite.DataType
import org.tensorflow.lite.Interpreter
import kotlin.math.roundToInt

/** Imported trusted ML models run entirely locally on CPU. No automatic downloads. */
internal object LocalEnhancer {
    private fun interpreter(file:File):Interpreter {
        require(file.isFile&&file.length() in 8L..64L*1024*1024){"Model must be a .tflite file up to 64 MB"}
        val header=ByteArray(8)
        java.io.DataInputStream(file.inputStream()).use{it.readFully(header)}
        require(header.copyOfRange(4,8).contentEquals("TFL3".toByteArray())){"Not a TensorFlow Lite model"}
        return Interpreter(file,Interpreter.Options().setNumThreads(2))
    }
    private fun geometry(engine:Interpreter):ModelGeometry {
        require(engine.inputTensorCount==1&&engine.outputTensorCount==1){"Model needs one input and one output"}
        val input=engine.getInputTensor(0);val output=engine.getOutputTensor(0)
        require(input.dataType()==DataType.FLOAT32&&output.dataType()==DataType.FLOAT32){"Only FLOAT32 RGB models are supported"}
        require(input.shapeSignature().all{it>0}&&output.shapeSignature().all{it>0}){"Dynamic tensors are not supported; export a fixed tile model"}
        val result=ModelGeometry.parse(input.shape(),output.shape())
        engine.allocateTensors()
        return result
    }
    fun inspect(file:File):ModelGeometry=interpreter(file).use{geometry(it)}
    private fun memoryCheck(inputW:Int,inputH:Int,outW:Int,outH:Int) {
        val available=Runtime.getRuntime().maxMemory()-(Runtime.getRuntime().totalMemory()-Runtime.getRuntime().freeMemory())
        val pixels=outW.toLong()*outH
        require(pixels<=Int.MAX_VALUE.toLong()/4 &&
            inputW.toLong()*inputH*8+pixels*4 < available*0.65){"Output needs more memory; choose a smaller image or scale"}
    }
    fun ai(assets:AssetStore,layer:Layer,file:File,range255:Boolean,progress:(Int)->Unit):String =
        interpreter(file).use { engine->
            val g=geometry(engine)
            val hash=requireNotNull(layer.asset)
            val (w,h)=assets.imageSize(hash)
            val (ow,oh)=g.outputSize(w,h)
            memoryCheck(w,h,ow,oh)
            val source=assets.decode(hash,w,h,whiteThreshold=layer.whiteThreshold)
            try{
                require(source.width==w&&source.height==h)
                val original=IntArray(Math.multiplyExact(w,h))
                source.getPixels(original,0,w,0,0,w,h)
                val destination=Bitmap.createBitmap(ow,oh,Bitmap.Config.ARGB_8888)
                try{
                    val input=ByteBuffer.allocateDirect(g.width*g.height*3*4).order(ByteOrder.nativeOrder())
                    val modelW=g.width*g.scale;val modelH=g.height*g.scale
                    val output=ByteBuffer.allocateDirect(modelW*modelH*3*4).order(ByteOrder.nativeOrder())
                    val divisor=if(range255)1f else 255f
                    val multiplier=if(range255)1f else 255f
                    fun color(x:Int,y:Int)=original[y.coerceIn(0,h-1)*w+x.coerceIn(0,w-1)]
                    fun channel(value:Float):Int {
                        require(value.isFinite()){"Model produced invalid output"}
                        return (value*multiplier).coerceIn(0f,255f).roundToInt()
                    }
                    val total=((w-1)/g.coreWidth+1).toLong()*((h-1)/g.coreHeight+1)
                    var count=0L
                    for(tile in g.tiles(w,h)){
                        input.clear();output.clear()
                        for(yy in 0 until g.height)for(xx in 0 until g.width){
                            val p=color(tile.contextX+xx,tile.contextY+yy)
                            input.putFloat(((p ushr 16) and 255)/divisor)
                            input.putFloat(((p ushr 8) and 255)/divisor)
                            input.putFloat((p and 255)/divisor)
                        }
                        input.rewind();engine.run(input,output)
                        val tileW=tile.width*g.scale;val tileH=tile.height*g.scale
                        val row=IntArray(tileW)
                        for(yy in 0 until tileH){
                            val dy=tile.y*g.scale+yy
                            for(xx in 0 until tileW){
                                val dx=tile.x*g.scale+xx
                                val i=((yy+g.padY*g.scale)*modelW+xx+g.padX*g.scale)*12
                                val a=interpolatedAlpha(dx,dy,g.scale,w,h){sx,sy->original[sy*w+sx] ushr 24}
                                val r=channel(output.getFloat(i))
                                val green=channel(output.getFloat(i+4))
                                val b=channel(output.getFloat(i+8))
                                row[xx]=if(a==0)0 else (a shl 24) or (r shl 16) or (green shl 8) or b
                            }
                            destination.setPixels(row,0,tileW,tile.x*g.scale,dy,tileW,1)
                        }
                        count++;progress((count*100/total).toInt())
                    }
                    assets.storeGenerated(destination)
                }finally{destination.recycle()}
            }finally{source.recycle()}
        }
    /** Traditional enhancement, deliberately not described as AI. Alpha stays untouched. */
    fun traditional(assets:AssetStore,layer:Layer,scale:Int,sharpen:Int,progress:(Int)->Unit):String {
        require(scale in 1..4 && sharpen in 0..100)
        val hash=requireNotNull(layer.asset)
        val (w,h)=assets.imageSize(hash)
        val ow=Math.multiplyExact(w,scale);val oh=Math.multiplyExact(h,scale)
        // Additional intermediate bitmap for sharpening, guarded before allocation.
        memoryCheck(w,h,ow,Math.multiplyExact(oh,if(sharpen>0)2 else 1))
        val source=assets.decode(hash,w,h,whiteThreshold=layer.whiteThreshold)
        val scaled=try{Bitmap.createScaledBitmap(source,ow,oh,true)}catch(t:Throwable){source.recycle();throw t}
        try {
            progress(30)
            if(sharpen==0)return assets.storeGenerated(scaled)
            val dest=Bitmap.createBitmap(ow,oh,Bitmap.Config.ARGB_8888)
            try{
                var above=IntArray(ow);var center=IntArray(ow);var below=IntArray(ow)
                val result=IntArray(ow)
                scaled.getPixels(center,0,ow,0,0,ow,1);center.copyInto(above)
                for(y in 0 until oh){
                    scaled.getPixels(below,0,ow,0,minOf(oh-1,y+1),ow,1)
                    for(x in 0 until ow){
                        val p=center[x];val alpha=p ushr 24
                        // Avoid sharpening colors into transparent edges.
                        val left=center[maxOf(0,x-1)];val right=center[minOf(ow-1,x+1)]
                        if(alpha<250 || left ushr 24 < 250 || right ushr 24 < 250 || above[x] ushr 24 < 250 || below[x] ushr 24 < 250)result[x]=p
                        else{
                            fun sharpenChannel(shift:Int):Int{
                                val v=(p ushr shift) and 255
                                val average=(((left ushr shift) and 255)+((right ushr shift) and 255)+
                                    ((above[x] ushr shift) and 255)+((below[x] ushr shift) and 255))/4.0
                                return (v+(v-average)*sharpen/100.0).roundToInt().coerceIn(0,255)
                            }
                            result[x]=(alpha shl 24) or (sharpenChannel(16) shl 16) or (sharpenChannel(8) shl 8) or sharpenChannel(0)
                        }
                    }
                    dest.setPixels(result,0,ow,0,y,ow,1)
                    val swap=above;above=center;center=below;below=swap
                    if(y%64==0)progress(30+(y.toLong()*65/oh).toInt())
                }
                progress(100);return assets.storeGenerated(dest)
            }finally{dest.recycle()}
        }finally{if(scaled!==source)scaled.recycle();source.recycle()}
    }
}
