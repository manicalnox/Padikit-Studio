package com.padikit.core

import java.io.*
import java.util.zip.CRC32
import kotlin.math.roundToInt

/** Stream a PNG, inserting one pHYs chunk and replacing any existing density. */
object PngDensity {
    fun apply(input:InputStream,output:OutputStream,dpi:Int) {
        require(dpi>0)
        val source=DataInputStream(input)
        val sink=DataOutputStream(output)
        val signature=ByteArray(8);source.readFully(signature)
        require(signature.contentEquals(byteArrayOf(-119,80,78,71,13,10,26,10))){"Invalid PNG"}
        sink.write(signature)
        val buffer=ByteArray(65536)
        var header=false
        while(true){
            val size=source.readInt()
            require(size>=0){"Invalid PNG chunk length"}
            val type=ByteArray(4);source.readFully(type)
            val name=String(type,Charsets.US_ASCII)
            if(!header)require(name=="IHDR" && size==13){"Invalid PNG header"}
            val keep=name!="pHYs"
            if(keep){sink.writeInt(size);sink.write(type)}
            var remaining=size
            while(remaining>0){
                val n=minOf(remaining,buffer.size);source.readFully(buffer,0,n)
                if(keep)sink.write(buffer,0,n)
                remaining-=n
            }
            val crc=source.readInt();if(keep)sink.writeInt(crc)
            if(name=="IHDR"){
                header=true
                val ppm=(dpi/0.0254).roundToInt()
                val body=ByteArrayOutputStream(9).also{b->DataOutputStream(b).apply{
                    writeInt(ppm);writeInt(ppm);writeByte(1)
                }}.toByteArray()
                val label="pHYs".toByteArray(Charsets.US_ASCII)
                sink.writeInt(body.size);sink.write(label);sink.write(body)
                sink.writeInt(CRC32().apply{update(label);update(body)}.value.toInt())
            }
            if(name=="IEND")break
        }
        sink.flush()
    }
}
