package com.padikit.studio

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import com.padikit.core.*
import com.padikit.vector.MaskContours
import java.io.*
import java.util.zip.*
import kotlin.math.*

internal class StudioRenderer(private val assets:AssetStore) {
    private fun path(points:List<DocPoint>,closed:Boolean):Path = Path().apply{
        if(points.isNotEmpty()){
            moveTo(points.first().x.toFloat(),points.first().y.toFloat())
            points.drop(1).forEach{lineTo(it.x.toFloat(),it.y.toFloat())}
            if(closed)close()
        }
    }
    private fun outlines(cut:CutOutline,guide:Boolean=false):Path=Path().apply{
        fillType=Path.FillType.EVEN_ODD
        cut.flattened().forEachIndexed{i,pts->if(guide||(i<cut.fillCount&&i !in cut.open))addPath(path(pts,i !in cut.open))}
    }
    fun drawDocument(canvas:Canvas,doc:StudioDocument,pxPerMm:Double,preview:Boolean,
                     transparent:Boolean=false,guides:Boolean=false){
        if(!preview)Registration.validate(doc)
        if(!transparent)canvas.drawColor(Color.WHITE)
        canvas.save()
        canvas.clipRect(0f,0f,doc.canvas.widthMm().toFloat(),doc.canvas.heightMm().toFloat())
        for(l in doc.layers.filter{it.visible}){
            canvas.save();applyLayerTransform(canvas,l)
            l.cut?.let{canvas.drawPath(outlines(it),Paint(Paint.ANTI_ALIAS_FLAG).apply{color=l.borderArgb.toInt()})}
            if(l.look.bleed>0 && l.kind==ShapeKind.IMAGE){
                val b=l.look.bleed/10f
                canvas.translate(-b,-b)
                canvas.scale(1+2*b/l.width.toFloat(),1+2*b/l.height.toFloat())
            }
            drawArtwork(canvas,l,pxPerMm,preview)
            canvas.restore()
        }
        if(guides)for(l in doc.layers.filter{it.visible && it.cut!=null}){
            canvas.save();applyLayerTransform(canvas,l)
            canvas.drawPath(outlines(l.cut!!,true),Paint(Paint.ANTI_ALIAS_FLAG).apply{
                color=Color.RED;style=Paint.Style.STROKE;strokeWidth=(1.4/pxPerMm).toFloat()
            });canvas.restore()
        }
        if(doc.registration)drawRegistration(canvas,doc.canvas,preview)
        canvas.restore()
    }
    private fun drawRegistration(canvas:Canvas,sheet:CanvasSpec,preview:Boolean){
        val paint=Paint(Paint.ANTI_ALIAS_FLAG)
        if(preview){
            paint.color=0x24E94966
            for(zone in Registration.reserved(sheet)){
                canvas.drawRect(zone.left.toFloat(),zone.top.toFloat(),zone.right.toFloat(),zone.bottom.toFloat(),paint)
            }
        }
        val inset=Registration.inset.toFloat()
        val right=sheet.widthMm().toFloat()-inset
        val bottom=sheet.heightMm().toFloat()-inset
        val arm=Registration.arm.toFloat()
        val side=Registration.square.toFloat()
        paint.color=Color.BLACK
        canvas.drawRect(inset,inset,inset+side,inset+side,paint)
        paint.style=Paint.Style.STROKE
        paint.strokeWidth=.5f
        canvas.drawPath(Path().apply{
            moveTo(right-arm,inset);lineTo(right,inset);lineTo(right,inset+arm)
            moveTo(inset,bottom-arm);lineTo(inset,bottom);lineTo(inset+arm,bottom)
        },paint)
    }
    private fun applyLayerTransform(canvas:Canvas,l:Layer){
        canvas.translate((l.x+l.width/2).toFloat(),(l.y+l.height/2).toFloat())
        canvas.rotate(l.rotation.toFloat())
        canvas.scale(if(l.flipX)-1f else 1f,if(l.flipY)-1f else 1f)
        canvas.translate((-l.width/2).toFloat(),(-l.height/2).toFloat())
    }
    /** Cover every nontransparent pixel. Group rows into bands and allow
     * one pixel of filtering at each edge. Reuse identical image copies. */
    fun imageBands(doc:StudioDocument):Map<String,List<List<DocPoint>>> {
        val cache=mutableMapOf<Pair<String,Int>,List<Bounds>>()
        return doc.layers.filter{it.visible&&it.kind==ShapeKind.IMAGE}.associate{l->
            val key=requireNotNull(l.asset) to l.whiteThreshold
            val spans=cache.getOrPut(key){
                val (w,h)=assets.imageSize(key.first)
                val image=assets.decode(key.first,w,h,whiteThreshold=key.second)
                try{
                    val row=IntArray(w)
                    val stride=(h+47)/48
                    (0 until h step stride).mapNotNull{top->
                        var left=w;var right=0
                        val bottom=minOf(h,top+stride)
                        for(y in top until bottom){
                            image.getPixels(row,0,w,0,y,w,1)
                            val first=row.indexOfFirst{(it ushr 24)>0}
                            if(first>=0){
                                left=minOf(first,left)
                                right=maxOf(right,row.indexOfLast{(it ushr 24)>0}+1)
                            }
                        }
                        if(left>=right)null else Bounds(maxOf(0,left-1).toDouble()/w,maxOf(0,top-1).toDouble()/h,
                            minOf(w,right+1).toDouble()/w,minOf(h,bottom+1).toDouble()/h)
                    }
                }finally{image.recycle()}
            }
            l.id to spans.map{b->
                val x=b.left*l.width;val y=b.top*l.height;val r=b.right*l.width;val bottom=b.bottom*l.height
                listOf(DocPoint(x,y),DocPoint(r,y),DocPoint(r,bottom),DocPoint(x,bottom))
            }
        }
    }
    fun localRaster(l:Layer,maxSide:Int=720):TraceRaster{
        val sample=maxOf(l.width,l.height)/maxSide.coerceIn(160,1200)
        val w=ceil(l.width/sample).toInt().coerceAtLeast(1);val h=ceil(l.height/sample).toInt().coerceAtLeast(1)
        val bitmap=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
        val pixels=IntArray(w*h)
        val c=Canvas(bitmap);c.scale((1/sample).toFloat(),(1/sample).toFloat())
        drawArtwork(c,l.copy(opacity=1.0),1/sample,false)
        bitmap.getPixels(pixels,0,w,0,0,w,h)
        return TraceRaster(bitmap,pixels,w,h,sample)
    }
    /** Layer-local mm coordinates. Original image is never edited. */
    private fun drawArtwork(canvas:Canvas,l:Layer,pxPerMm:Double,preview:Boolean){
        val w=l.width.toFloat();val h=l.height.toFloat()
        val rect=RectF(0f,0f,w,h)
        val p=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply{color=l.argb.toInt();alpha=(alpha*l.opacity).roundToInt()}
        if(l.vector.isNotEmpty()){
            val compound=Path().apply{fillType=Path.FillType.EVEN_ODD}
            l.vector.forEach{ring->compound.addPath(path(ring.map{DocPoint(it.x*l.width,it.y*l.height)},true))}
            canvas.drawPath(compound,p);return
        }
        when(l.kind){
            ShapeKind.RECTANGLE->canvas.drawRect(rect,p)
            ShapeKind.ELLIPSE->canvas.drawOval(rect,p)
            ShapeKind.TRIANGLE->canvas.drawPath(path(listOf(DocPoint(l.width/2,0.0),DocPoint(l.width,l.height),DocPoint(0.0,l.height)),true),p)
            ShapeKind.STAR->canvas.drawPath(path(List(10){i->
                val a=i*PI/5-PI/2;val r=if(i%2==0)1.0 else 0.43
                DocPoint(l.width/2+cos(a)*l.width/2*r,l.height/2+sin(a)*l.height/2*r)
            },true),p)
            ShapeKind.CUT_PATH->Unit
            ShapeKind.IMAGE->{
                val hash=requireNotNull(l.asset)
                val bitmap=if(preview) assets.preview(hash,l.whiteThreshold)
                else assets.decode(hash,ceil(l.width*pxPerMm).coerceIn(1.0,Int.MAX_VALUE.toDouble()).toInt(),
                    ceil(l.height*pxPerMm).coerceIn(1.0,Int.MAX_VALUE.toDouble()).toInt(),whiteThreshold=l.whiteThreshold)
                if(bitmap==null){
                    p.color=0xFFBBBBBB.toInt();canvas.drawRect(rect,p)
                }else{
                    try{
                        canvas.save()
                        val look=l.look
                        if(look.frame!="None"){
                            val mask=Path().apply{
                                when(look.frame){
                                    "Oval"->addOval(rect,Path.Direction.CW)
                                    "Round"->{val r=minOf(w,h)*.18f;addRoundRect(rect,r,r,Path.Direction.CW)}
                                    else->{moveTo(w/2,0f);lineTo(w,h/2);lineTo(w/2,h);lineTo(0f,h/2);close()}
                                }
                            }
                            canvas.clipPath(mask)
                        }
                        if(look!=Look()){
                            val m=android.graphics.ColorMatrix()
                            m.setSaturation(1f+look.saturation/100f)
                            val gain=1f+look.contrast/100f
                            val base=128f*(1f-gain)+look.light*1.5f
                            val temp=look.warmth*.7f
                            m.postConcat(android.graphics.ColorMatrix(floatArrayOf(
                                gain,0f,0f,0f,base+temp, 0f,gain,0f,0f,base,
                                0f,0f,gain,0f,base-temp, 0f,0f,0f,1f,0f)))
                            p.colorFilter=android.graphics.ColorMatrixColorFilter(m)
                        }
                        p.alpha=(255*l.opacity).roundToInt()
                        canvas.drawBitmap(bitmap,null,rect,p)
                        canvas.restore()
                    }
                    finally{if(!preview)bitmap.recycle()}
                }
            }
            ShapeKind.TEXT->{
                p.typeface=runCatching{assets.typeface(l.font,l.systemFont)}.getOrElse{
                    if(preview)android.graphics.Typeface.DEFAULT else throw it
                }
                p.letterSpacing=l.look.tracking/100f
                p.textSize=10f
                val lines=l.text.split('\n')
                val maxWidth=lines.maxOfOrNull{p.measureText(it)}?.coerceAtLeast(0.001f) ?: 1f
                val lineHeight=p.fontSpacing
                p.textSize=10f*minOf(w/maxWidth,h/(lineHeight*lines.size)).coerceAtLeast(0.00001f)
                canvas.save();canvas.clipRect(rect)
                val effect=l.look.effect
                if(effect!="None")p.textSize*=if(effect=="Curve").72f else .87f
                val inset=if(effect=="None")0f else minOf(w,h)*.045f
                var y=inset-p.fontMetrics.ascent
                lines.forEach{line->
                    when(effect){
                        "Curve"->{
                            val bend=p.fontSpacing*.25f
                            val arc=Path().apply{moveTo(inset,y+bend);quadTo(w/2,y-bend,w-inset,y+bend)}
                            canvas.drawTextOnPath(line,arc,0f,0f,p)
                        }
                        else->{
                            if(effect!="None"){
                                val edge=Paint(p).apply{
                                    color=l.borderArgb.toInt()
                                    alpha=(alpha*l.opacity).roundToInt()
                                    strokeJoin=Paint.Join.ROUND
                                }
                                val r=p.textSize*.05f
                                if(effect=="Shadow")canvas.drawText(line,inset+r,y+r,edge)
                                else {
                                    edge.style=Paint.Style.STROKE
                                    if(effect=="Glow")edge.alpha=edge.alpha/5
                                    for(i in (if(effect=="Glow")6 else 1) downTo 1){
                                        edge.strokeWidth=r*i
                                        canvas.drawText(line,inset,y,edge)
                                    }
                                }
                            }
                            canvas.drawText(line,inset,y,p)
                        }
                    }
                    y+=p.fontSpacing
                }
                canvas.restore()
            }
            ShapeKind.STROKE->{
                p.style=Paint.Style.STROKE;p.strokeCap=Paint.Cap.ROUND;p.strokeJoin=Paint.Join.ROUND
                p.strokeWidth=l.strokeMm.toFloat()
                canvas.drawPath(path(l.points.map{DocPoint(it.x*l.width,it.y*l.height)},false),p)
            }
        }
    }
    fun quickOutline(l:Layer,offset:Double,threshold:Int,holes:Boolean):CutOutline{
            val sample=if(l.kind in listOf(ShapeKind.IMAGE,ShapeKind.TEXT,ShapeKind.STROKE))
                trace(l,0.0,threshold,true) else null
            return l.offsetStack(sample?.loops?:VectorGeometry.source(l),listOf(offset),Corner.Round,3.0,holes)
                .copy(sampleMm=sample?.sampleMm?:0.0)
    }
    fun trace(l:Layer,offset:Double,threshold:Int=32,includeHoles:Boolean=false):CutOutline{
        require(offset.isFinite() && offset>=0 && offset<=50.0){"Offset must be between 0 and 50 mm"}
        require(threshold in 1..255)
        val extra=if(l.kind==ShapeKind.STROKE)l.strokeMm/2 else 0.0
        // 0.12 mm target samples; adapt larger designs to the memory-safe tracing grid.
        val extentX=l.width+2*(offset+extra);val extentY=l.height+2*(offset+extra)
        val sample=maxOf(0.12,maxOf(extentX,extentY)/1200)
        val margin=offset+extra+sample*2
        val w=ceil((l.width+margin*2)/sample).toInt()
        val h=ceil((l.height+margin*2)/sample).toInt()
        require(w>0&&h>0&&w.toLong()*h<2_000_000){"Tracing grid exceeds memory budget"}
        val bitmap=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
        val pixels=IntArray(w*h)
        try {
            val c=Canvas(bitmap);c.scale((1/sample).toFloat(),(1/sample).toFloat())
            c.translate(margin.toFloat(),margin.toFloat())
            drawArtwork(c,l,1/sample,false)
            bitmap.getPixels(pixels,0,w,0,0,w,h)
        }finally{bitmap.recycle()}
        val binary=BooleanArray(w*h){(pixels[it] ushr 24)>=threshold}
        val loops=MaskContours.extract(binary,w,h,offset/sample,includeHoles).map{loop->
            loop.map{DocPoint(it.x*sample-margin,it.y*sample-margin)}
        }
        require(loops.isNotEmpty()){"No visible artwork to trace"}
        return CutOutline(offset,sample,loops)
    }
    fun png(doc:StudioDocument,out:OutputStream,transparent:Boolean){
        val (w,h)=doc.canvas.pixelSize()
        val available=Runtime.getRuntime().maxMemory()-(Runtime.getRuntime().totalMemory()-Runtime.getRuntime().freeMemory())
        require(w.toLong()*h<=available/8){"Export resolution exceeds available memory. Use a lower DPI or smaller page."}
        val bitmap=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
        try{
            val c=Canvas(bitmap)
            c.scale((w/doc.canvas.widthMm()).toFloat(),(h/doc.canvas.heightMm()).toFloat())
            if(!transparent)c.drawColor(Color.WHITE)
            drawDocument(c,doc,doc.canvas.dpi/25.4,false,transparent=true)
            val raw=assets.tempPng()
            try{
                raw.outputStream().buffered().use{check(bitmap.compress(Bitmap.CompressFormat.PNG,100,it)){"PNG encoding failed"}}
                raw.inputStream().buffered().use{PngDensity.apply(it,out,doc.canvas.dpi)}
            }finally{raw.delete()}
        }finally{bitmap.recycle()}
    }
    fun pdf(doc:StudioDocument,out:OutputStream){
        val pdf=PdfDocument()
        try{
            doc.pages().forEachIndexed{i,sheet->
                val w=(sheet.canvas.widthMm()*72/25.4).roundToInt()
                val h=(sheet.canvas.heightMm()*72/25.4).roundToInt()
                require(w in 1..14400 && h in 1..14400){"Unsupported size on page ${i+1}"}
                val page=pdf.startPage(PdfDocument.PageInfo.Builder(w,h,i+1).create())
                try{
                    page.canvas.scale((w/sheet.canvas.widthMm()).toFloat(),(h/sheet.canvas.heightMm()).toFloat())
                    drawDocument(page.canvas,sheet,sheet.canvas.dpi/25.4,false,transparent=true)
                }finally{pdf.finishPage(page)}
            }
            pdf.writeTo(out)
        }finally{pdf.close()}
    }
    fun validateCuts(doc:StudioDocument) {
        Registration.validate(doc)
        val layers=doc.layers.filter{it.visible && it.cut!=null}
        require(layers.isNotEmpty()){"Generate a cut path first"}
        require(layers.all{l->l.cut!!.flattened().flatten().all{p->
            l.localToWorld(p).let{q->q.x in -1e-7..doc.canvas.widthMm()+1e-7 &&
            q.y in -1e-7..doc.canvas.heightMm()+1e-7}
        }}){"A cut path extends outside the sheet. Move or arrange the artwork before export."}
    }
    fun bundle(doc:StudioDocument,out:OutputStream,transparent:Boolean) {
        validateCuts(doc)
        ZipOutputStream(out).use{zip->
            fun write(name:String,writer:(OutputStream)->Unit){
                zip.putNextEntry(ZipEntry(name));writer(zip);zip.closeEntry()
            }
            write("artwork.png"){png(doc,it,transparent)}
            write("print.pdf"){pdf(doc.pages()[doc.page],it)}
            write("cut.svg"){it.write(CutExport.svg(doc).toByteArray())}
            write("cut.dxf"){it.write(CutExport.dxf(doc).toByteArray())}
        }
    }
}
