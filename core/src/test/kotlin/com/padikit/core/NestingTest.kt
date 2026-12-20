package com.padikit.core
import kotlin.test.*

class NestingTest {
    private val a=Layer("a","Label",ShapeKind.RECTANGLE,0.0,0.0,30.0,18.0)
    private val page=CanvasSpec(210.0,297.0,UnitOfMeasure.MM)
    @Test fun clearCornersAndLeaveLockedInPlace(){
        val fixed=a.copy(id="fixed",locked=true,x=80.0,y=50.0)
        val hidden=a.copy(id="original",visible=false)
        val d=StudioDocument(page,listOf(a,fixed,hidden,a.copy(id="b")),true)
        assertFailsWith<IllegalArgumentException>{Registration.validate(d)}
        val placed=Nesting.arrange(d,5.0,3.0,true)
        Registration.validate(placed)
        assertEquals(fixed,placed.layers[1]);assertEquals(hidden,placed.layers[2])
        val first=placed.layers.first().worldBounds()
        val last=placed.layers.last().worldBounds()
        assertTrue(last.left-first.right>=2.999||last.top-first.bottom>=2.999)
        assertEquals(d,EditorHistory(d).record(placed).undo().current)
    }
    @Test fun rotationAndFailure(){
        val d=StudioDocument(CanvasSpec(22.0,36.0,UnitOfMeasure.MM),listOf(a))
        assertFailsWith<IllegalArgumentException>{Nesting.arrange(d,1.0,2.0,false)}
        assertEquals(90.0,Nesting.arrange(d,1.0,2.0,true).layers.single().rotation)
        assertEquals(0.0,d.layers.single().rotation)
    }
    @Test fun interlockingTrianglesFitWhereBoxesDoNot(){
        val t=a.copy(kind=ShapeKind.TRIANGLE,width=20.0,height=20.0)
        val d=StudioDocument(CanvasSpec(31.0,21.0,UnitOfMeasure.MM),listOf(t,t.copy(id="b",rotation=180.0)))
        val out=Nesting.arrange(d,0.0,0.25,false)
        val x=out.layers[1].x
        assertTrue(x in 10.0..11.0)
    }
    @Test fun printTargetsNeverEnterCutGeometry(){
        val item=a.copy(x=50.0,y=50.0,cut=CutOutline(0.0,0.0,VectorGeometry.source(a)))
        val d=StudioDocument(page,listOf(item))
        assertEquals(CutExport.svg(d),CutExport.svg(d.copy(registration=true)))
        assertEquals(CutExport.dxf(d),CutExport.dxf(d.copy(registration=true)))
    }
}
