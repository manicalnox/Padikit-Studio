package com.padikit.core
import kotlin.test.*

class ProductionTest {
    private val sheet=CanvasSpec(210.0,297.0,UnitOfMeasure.MM)
    private val cut=CutOutline(2.0,0.1,listOf(listOf(DocPoint(-2.0,-2.0),DocPoint(42.0,-2.0),DocPoint(42.0,42.0),DocPoint(-2.0,42.0))))
    private val layer=Layer("a","Sticker",ShapeKind.RECTANGLE,0.0,0.0,40.0,40.0,cut=cut)
    @Test fun arrangementAccountsForCutAndGap(){
        assertEquals(4 to 6,SheetLayout.capacity(layer,sheet,5.0,3.0))
        var i=0
        val d=SheetLayout.arrange(layer,sheet,5.0,3.0,24){(++i).toString()}
        assertEquals(7.0,d.layers.first().x)
        assertEquals(54.0,d.layers[1].x)
        assertEquals(24,d.layers.size)
        assertFailsWith<IllegalArgumentException>{SheetLayout.arrange(layer,sheet,5.0,3.0,25){"x"}}
    }
    @Test fun svgAndDxfAreClosedAndPhysical(){
        val doc=StudioDocument(sheet,listOf(layer.copy(x=7.0,y=7.0)))
        val svg=CutExport.svg(doc)
        assertTrue(svg.contains("width=\"210mm\""))
        assertTrue(svg.contains("M 5 5 L 49 5"))
        assertTrue(svg.contains(" Z\""))
        val dxf=CutExport.dxf(doc)
        assertTrue(dxf.contains("\$INSUNITS\n70\n4"))
        assertTrue(dxf.contains("90\n4\n70\n1"))
        assertTrue(dxf.contains("20\n292"))
    }
    @Test fun hiddenLayerExcludedFromSvg(){
        assertFalse(CutExport.svg(StudioDocument(sheet,listOf(layer.copy(visible=false)))).contains("<path"))
    }
}
