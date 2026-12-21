package com.padikit.studio

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Typeface
import android.graphics.Matrix
import androidx.exifinterface.media.ExifInterface
import android.net.Uri
import android.provider.OpenableColumns
import android.util.LruCache
import com.padikit.core.*
import java.io.*
import java.security.MessageDigest
import java.util.zip.*

internal class AssetStore(private val context:Context) {
    private val directory=File(context.filesDir,"assets").apply{mkdirs()}
    private val resolver=context.contentResolver
    private val previews=object:LruCache<String,Bitmap>(32*1024*1024){
        override fun sizeOf(key:String,value:Bitmap)=value.allocationByteCount
    }
    private val fonts=LruCache<String,Typeface>(32)
    private val fontNames=context.getSharedPreferences("font-library",Context.MODE_PRIVATE)
    fun importedFonts():List<Pair<String,String>> = fontNames.all.entries
        .mapNotNull{entry->(entry.value as? String)?.let{entry.key to it}}
        .filter{hashPattern.matches(it.first)&&file(it.first).isFile}.sortedBy{it.second.lowercase()}
    fun importFont(uri:Uri):String{
        val hash=import(uri);typeface(hash)
        fontNames.edit().putString(hash,name(uri)).apply()
        return hash
    }
    private val hashPattern=Regex("[a-f0-9]{64}")
    fun tempPng():File=File.createTempFile("render-",".png",context.cacheDir)
    fun file(hash:String):File {
        require(hashPattern.matches(hash)){"Invalid asset reference"}
        return File(directory,hash)
    }
    fun name(uri:Uri):String=resolver.query(uri,arrayOf(OpenableColumns.DISPLAY_NAME),null,null,null)?.use{
        if(it.moveToFirst())it.getString(0) else null
    } ?: "Imported asset"
    /** Content-addressed originals, streaming copy, no public storage permission. */
    fun import(uri:Uri):String=resolver.openInputStream(uri)?.use{store(it)}
        ?: throw IOException("Cannot open selected file")
    private fun store(input:InputStream,expected:String?=null,limit:Long=Long.MAX_VALUE):String {
        val temp=File.createTempFile("import-",".tmp",directory)
        try{
            val digest=MessageDigest.getInstance("SHA-256")
            temp.outputStream().buffered().use{out->
                val buffer=ByteArray(64*1024)
                var bytes=0L
                while(true){
                    val n=input.read(buffer);if(n<0)break
                    bytes+=n
                    require(bytes<=limit){"Selected file exceeds allowed size"}
                    if(bytes>directory.usableSpace+temp.length()-8L*1024*1024)throw IOException("Not enough free storage")
                    digest.update(buffer,0,n);out.write(buffer,0,n)
                }
            }
            val hash=digest.digest().joinToString(""){"%02x".format(it.toInt() and 255)}
            require(expected==null || expected==hash){"Asset checksum mismatch"}
            val destination=file(hash)
            if(!destination.exists() && !temp.renameTo(destination))throw IOException("Unable to save asset")
            return hash
        }finally{temp.delete()}
    }
    fun importModel(uri:Uri):String=resolver.openInputStream(uri)?.use{store(it,limit=64L*1024*1024)}
        ?: throw IOException("Cannot open selected model")
    fun storeGenerated(bitmap:Bitmap):String{
        val temp=tempPng()
        try{
            temp.outputStream().buffered().use{check(bitmap.compress(Bitmap.CompressFormat.PNG,100,it)){"PNG encoding failed"}}
            return temp.inputStream().buffered().use{store(it)}
        }finally{temp.delete()}
    }
    private fun orientation(hash:String)=runCatching {
        ExifInterface(file(hash)).getAttributeInt(ExifInterface.TAG_ORIENTATION,ExifInterface.ORIENTATION_NORMAL)
    }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
    fun imageSize(hash:String):Pair<Int,Int>{
        val options=BitmapFactory.Options().apply{inJustDecodeBounds=true}
        BitmapFactory.decodeFile(file(hash).path,options)
        require(options.outWidth>0 && options.outHeight>0){"Unsupported or unreadable image"}
        val orientation=orientation(hash)
        return if(orientation in 5..8)options.outHeight to options.outWidth else options.outWidth to options.outHeight
    }
    fun preview(hash:String,whiteThreshold:Int=0):Bitmap? {
        val key="$hash:$whiteThreshold"
        previews.get(key)?.let{return it}
        return runCatching{decode(hash,1600,1600,false,whiteThreshold).also{previews.put(key,it)}}.getOrNull()
    }
    fun decode(hash:String,targetW:Int,targetH:Int,exact:Boolean=true,whiteThreshold:Int=0):Bitmap{
        val (w,h)=imageSize(hash)
        var sample=1
        while(w.toLong()/sample/2>=targetW.coerceAtLeast(1) && h.toLong()/sample/2>=targetH.coerceAtLeast(1)
            && sample<=Int.MAX_VALUE/2)sample*=2
        if(!exact)while(maxOf(w,h).toLong()/sample>1600 && sample<=Int.MAX_VALUE/2)sample*=2
        val estimate=(w.toLong()/sample+1)*(h.toLong()/sample+1)*4
        val available=Runtime.getRuntime().maxMemory()-(Runtime.getRuntime().totalMemory()-Runtime.getRuntime().freeMemory())
        require(estimate < available*0.65){"Image needs more memory; use a smaller image or lower export DPI"}
        val options=BitmapFactory.Options().apply{inSampleSize=sample;inPreferredConfig=Bitmap.Config.ARGB_8888;inMutable=whiteThreshold>0}
        val original=BitmapFactory.decodeFile(file(hash).path,options) ?: throw IOException("Image decode failed")
        if(whiteThreshold>0){
            val row=IntArray(original.width)
            for(y in 0 until original.height){
                original.getPixels(row,0,row.size,0,y,row.size,1)
                for(x in row.indices){
                    val c=row[x]
                    if(((c ushr 16) and 255)>=whiteThreshold && ((c ushr 8) and 255)>=whiteThreshold && (c and 255)>=whiteThreshold)
                        row[x]=c and 0x00FFFFFF
                }
                original.setPixels(row,0,row.size,0,y,row.size,1)
            }
        }
        val matrix=Matrix()
        when(orientation(hash)){
            2->matrix.setScale(-1f,1f)
            3->matrix.setRotate(180f)
            4->matrix.setScale(1f,-1f)
            5->{matrix.setRotate(90f);matrix.postScale(-1f,1f)}
            6->matrix.setRotate(90f)
            7->{matrix.setRotate(-90f);matrix.postScale(-1f,1f)}
            8->matrix.setRotate(-90f)
            else->return original
        }
        return try{Bitmap.createBitmap(original,0,0,original.width,original.height,matrix,true).also{
            if(it!==original)original.recycle()
        }}catch(t:Throwable){original.recycle();throw t}

    }
    fun typeface(hash:String?,system:String="sans-serif"):Typeface{
        if(hash==null)return systemFace(system)
        fonts.get(hash)?.let{return it}
        val face=Typeface.createFromFile(file(hash))
        fonts.put(hash,face)
        return face
    }
    fun references(doc:StudioDocument)=doc.pages().flatMap{it.layers}.flatMap{listOfNotNull(it.asset,it.font)}.distinct()
    fun writeProject(doc:StudioDocument,out:OutputStream){
        ZipOutputStream(out).use{zip->
            zip.putNextEntry(ZipEntry("project.json"));zip.write(DocumentCodec.encode(doc).toByteArray());zip.closeEntry()
            references(doc).forEach{hash->
                zip.putNextEntry(ZipEntry("assets/$hash"));file(hash).inputStream().use{it.copyTo(zip)};zip.closeEntry()
            }
        }
    }
    fun readProject(input:InputStream):StudioDocument {
        var raw:String?=null
        ZipInputStream(input).use{zip->
            while(true){
                val entry=zip.nextEntry ?: break
                if(entry.name=="project.json"){
                    require(raw==null){"Duplicate project manifest"}
                    val out=ByteArrayOutputStream();val buffer=ByteArray(8192)
                    while(true){val n=zip.read(buffer);if(n<0)break
                        require(out.size()+n<=16*1024*1024){"Project manifest exceeds safe memory budget"}
                        out.write(buffer,0,n)}
                    raw=out.toString(Charsets.UTF_8.name())
                }else if(entry.name.startsWith("assets/") && hashPattern.matches(entry.name.removePrefix("assets/"))){
                    store(zip,entry.name.removePrefix("assets/"))
                }else throw IOException("Unexpected archive entry")
                zip.closeEntry()
            }
        }
        val doc=DocumentCodec.decode(raw ?: throw IOException("Missing project manifest"))
        references(doc).forEach{require(file(it).isFile){"Missing project asset"}}
        doc.pages().flatMap{it.layers}.forEach{l->l.asset?.let{imageSize(it)};l.font?.let{hash->
            typeface(hash);if(!fontNames.contains(hash))fontNames.edit().putString(hash,"Project font "+hash.take(8)).apply()
        }}
        return doc
    }
}

internal fun systemFace(system:String):Typeface {
    val style=when(system.substringAfter(":", "").trim()){
        "bold"->Typeface.BOLD
        "italic"->Typeface.ITALIC
        "bold italic"->Typeface.BOLD_ITALIC
        else->Typeface.NORMAL
    }
    return Typeface.create(system.substringBefore(":"),style)
}
