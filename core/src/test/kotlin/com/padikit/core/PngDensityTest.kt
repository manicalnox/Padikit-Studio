package com.padikit.core

import java.io.*
import java.util.zip.CRC32
import kotlin.test.*

class PngDensityTest {
    @Test fun replacesDensityAndPreservesOtherChunks(){
        val raw=ByteArrayOutputStream()
        val d=DataOutputStream(raw)
        d.write(byteArrayOf(-119,80,78,71,13,10,26,10))
        fun chunk(name:String,body:ByteArray){
            val label=name.toByteArray();d.writeInt(body.size);d.write(label);d.write(body)
            d.writeInt(CRC32().apply{update(label);update(body)}.value.toInt())
        }
        chunk("IHDR",ByteArray(13));chunk("pHYs",ByteArray(9));chunk("IEND",ByteArray(0))
        val out=ByteArrayOutputStream()
        PngDensity.apply(raw.toByteArray().inputStream(),out,300)
        val input=DataInputStream(out.toByteArray().inputStream())
        input.skipBytes(8+4+4+13+4)
        assertEquals(9,input.readInt());val name=ByteArray(4);input.readFully(name)
        assertEquals("pHYs",String(name));assertEquals(11811,input.readInt());assertEquals(11811,input.readInt())
        assertEquals(1,input.readByte().toInt())
        input.readInt()
        assertEquals(0,input.readInt());input.readFully(name);assertEquals("IEND",String(name))
    }
}
