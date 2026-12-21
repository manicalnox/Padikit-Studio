package com.padikit.studio

import com.padikit.core.*
import org.junit.Assert.*
import org.junit.Test

class DesignTest {
    private val sheet=CanvasSpec(100.0,100.0,UnitOfMeasure.MM)
    private val layer=Layer("one","Poster",ShapeKind.RECTANGLE,10.0,10.0,20.0,20.0)
    private val doc=StudioDocument(sheet,listOf(layer))
    @Test fun archiveOrderAndUndo(){
        val styled=doc.setLayer(layer.copy(look=Look(10,-8,30,7,"Oval","Glow",5,3)))
        val both=listOf(doc,styled).atPage(1)
        assertEquals(both,DocumentCodec.decode(DocumentCodec.encode(both)))
        assertEquals(listOf(doc,styled),both.pages().atPage(0).pages())
        assertEquals(doc,EditorHistory(doc).record(both).undo().current)
    }
    @Test fun fitCentersAndScales(){
        val scaled=doc.fitTo(sheet.copy(width=300.0,height=200.0)).layers.single()
        assertEquals(70.0,scaled.x,1e-6)
        assertEquals(40.0,scaled.width,1e-6)
        assertTrue(runCatching{doc.setLayer(layer.copy(locked=true)).fitTo(sheet)}.isFailure)
    }
    @Test fun crossingCutsAndLowResolution(){
        val box=layer.copy(cut=CutOutline(0.0,0.0,VectorGeometry.source(layer)))
        val d=doc.setLayer(box).add(box.copy(id="two",x=20.0,y=20.0))
        assertTrue(d.inspectPrint{error("no images")}.any{"cross" in it})
        val photo=layer.copy(kind=ShapeKind.IMAGE,asset="0".repeat(64))
        assertTrue(doc.setLayer(photo).inspectPrint{10 to 10}.any{"DPI" in it})
        assertTrue(doc.setLayer(photo).inspectPrint{600 to 600}.isEmpty())
    }
    @Test fun styleLeavesContentIntact(){
        val other=layer.copy(id="other",opacity=.4,x=22.0)
        assertEquals(layer.copy(opacity=.4),layer.styled(other))
    }
}
