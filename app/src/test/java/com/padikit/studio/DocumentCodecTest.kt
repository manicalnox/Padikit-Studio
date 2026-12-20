package com.padikit.studio

import com.padikit.core.*
import org.junit.Assert.assertEquals
import org.junit.Test

class DocumentCodecTest {
    @Test fun marksAreDocumentSettings(){
        val d=StudioDocument(CanvasSpec(210.0,297.0,UnitOfMeasure.MM),registration=true)
        assertEquals(d,DocumentCodec.decode(DocumentCodec.encode(d)))
    }
    @Test fun multipleOffsetsSurviveResizeAndReload(){
        val l=Layer("x","Sticker",ShapeKind.RECTANGLE,5.0,5.0,20.0,10.0)
        val cut=l.offsetStack(VectorGeometry.source(l),listOf(2.0,-1.0,3.0),Corner.Round,3.0,false)
        val d=StudioDocument(CanvasSpec(100.0,100.0,UnitOfMeasure.MM),listOf(l.copy(cut=cut)))
        val saved=DocumentCodec.decode(DocumentCodec.encode(d))
        assertEquals(d,saved)
        val resized=saved.setLayer(saved.layers.single().anchored(0.0,0.0,5.0,5.0,40.0,25.0,0.0)).finishResize(saved)
        val result=requireNotNull(resized.layers.single().cut)
        assertEquals(1,result.fillCount)
        assertEquals(listOf(43.0,42.0,39.0),result.loops.map{ring->ring.maxOf{it.x}})
        assertEquals(3,CutExport.svg(resized).split("<path ").size-1)
    }
    @Test fun openCurveSurvivesReload(){
        val l=Layer("x","Cut",ShapeKind.RECTANGLE,1.0,2.0,10.0,15.0)
        val cut=CutOutline(0.0,0.0,VectorGeometry.source(l)).smoothAt(CutNode(0,2)).breakAfter(CutNode(0,0))
        val d=StudioDocument(CanvasSpec(50.0,50.0,UnitOfMeasure.MM),listOf(l.copy(cut=cut)))
        assertEquals(d,DocumentCodec.decode(DocumentCodec.encode(d)))
    }
    @Test fun roundTripPreservesLayersAndDimensions() {
        val cut=CutOutline(2.0,0.12,listOf(listOf(DocPoint(-2.0,-2.0),DocPoint(18.0,-2.0),DocPoint(18.0,26.0))))
        val doc=StudioDocument(CanvasSpec(86.0,54.0,UnitOfMeasure.MM,600), listOf(
            Layer("abc","Sticker",ShapeKind.ELLIPSE,2.5,-1.0,16.0,24.0,0x80FFDE59,false,true,cut=cut,rotation=123.0,flipX=true,opacity=0.5,aspectLocked=false),
            Layer("abc2","Imported",ShapeKind.IMAGE,0.0,0.0,16.0,24.0,asset="a".repeat(64)),
            Layer("abc3","Text",ShapeKind.TEXT,0.0,0.0,10.0,10.0,text="Hello",font="b".repeat(64)),
            Layer("abc4","Stroke",ShapeKind.STROKE,2.0,2.0,3.0,3.0,points=listOf(DocPoint(0.0,0.0),DocPoint(1.0,1.0)))))
        assertEquals(doc,DocumentCodec.decode(DocumentCodec.encode(doc)))
    }
    @Test fun precisionRoundTrip(){
        val l=Layer("a","A",ShapeKind.RECTANGLE,5.0,5.0,12.0,12.0,groupId="pair")
        val cut=CutOutline(-1.0,0.0,VectorGeometry.source(l)).smoothAt(CutNode(0,1))
        val d=StudioDocument(CanvasSpec(50.0,50.0,UnitOfMeasure.MM),listOf(l.copy(cut=cut,vector=VectorGeometry.source(l)),l.copy(id="b")))
        assertEquals(d,DocumentCodec.decode(DocumentCodec.encode(d)))
    }
    @Test fun schemaOneMigrates(){
        val raw="""{"schema":1,"canvas":{"width":86,"height":54,"unit":"MM","dpi":300},"layers":[{"id":"x","name":"rect","kind":"RECTANGLE","x":0,"y":0,"width":5,"height":5,"argb":4294967295,"visible":true,"locked":false}]}"""
        assertEquals(ShapeKind.RECTANGLE,DocumentCodec.decode(raw).layers.single().kind)
    }
    @Test(expected = IllegalArgumentException::class)
    fun unknownSchemaIsRejected() { DocumentCodec.decode("""{"schema":99}""") }
}
