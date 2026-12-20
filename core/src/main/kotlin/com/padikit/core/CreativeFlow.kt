package com.padikit.core

/** Mode-specific tools match the approved Creative Flow concept. */
enum class FlowTool(val label:String,val panelTitle:String) {
    SELECT("Select","Selection"), TRACE("Trace","Trace Studio"), DRAW("Draw","S Pen / line correction"),
    OFFSET("Offset","Sticker offset"), LAYERS("Layers","Layers"), SIZE("Size","Canvas dimensions"),
    IMAGE("Image","Image tools"), TEXT("Text","Typography"), SHAPES("Shapes","Shapes"),
    ENHANCE("Enhance","Enhance image"), ADJUST("Adjust","Image adjustment"),
    ARRANGE("Arrange","Sheet arrangement"), OUTPUT("Output","Output formats")
}
fun Workspace.flowTools():List<FlowTool> = when(this){
    Workspace.STUDIO -> listOf(FlowTool.SELECT,FlowTool.TRACE,FlowTool.DRAW,FlowTool.OFFSET,FlowTool.LAYERS,FlowTool.SIZE)
    Workspace.CREATIVE -> listOf(FlowTool.SELECT,FlowTool.IMAGE,FlowTool.TEXT,FlowTool.SHAPES,FlowTool.LAYERS)
    Workspace.HYBRID -> listOf(FlowTool.SELECT,FlowTool.TRACE,FlowTool.DRAW,FlowTool.OFFSET,FlowTool.TEXT,FlowTool.LAYERS)
    Workspace.ENHANCE -> listOf(FlowTool.SELECT,FlowTool.ENHANCE,FlowTool.ADJUST,FlowTool.LAYERS)
    Workspace.PRODUCTION -> listOf(FlowTool.SELECT,FlowTool.ARRANGE,FlowTool.OFFSET,FlowTool.LAYERS,FlowTool.OUTPUT)
}
