package com.padikit.core
import kotlin.test.*

class CreativeFlowTest {
    @Test fun workspaceAliasesKeepStoredNames(){
        assertEquals("Canva",Workspace.valueOf("CREATIVE").label)
        assertEquals("Cameo",Workspace.valueOf("STUDIO").label)
    }
    @Test fun modeToolsMatchApprovedConcept(){
        assertEquals(listOf(FlowTool.SELECT,FlowTool.TRACE,FlowTool.DRAW,FlowTool.OFFSET,FlowTool.LAYERS,FlowTool.SIZE),Workspace.STUDIO.flowTools())
        assertEquals(listOf(FlowTool.SELECT,FlowTool.IMAGE,FlowTool.TEXT,FlowTool.SHAPES,FlowTool.LAYERS),Workspace.CREATIVE.flowTools())
        assertEquals(listOf(FlowTool.SELECT,FlowTool.TRACE,FlowTool.DRAW,FlowTool.OFFSET,FlowTool.TEXT,FlowTool.LAYERS),Workspace.HYBRID.flowTools())
        assertEquals(listOf(FlowTool.SELECT,FlowTool.ENHANCE,FlowTool.ADJUST,FlowTool.LAYERS),Workspace.ENHANCE.flowTools())
        assertEquals(listOf(FlowTool.SELECT,FlowTool.ARRANGE,FlowTool.OFFSET,FlowTool.LAYERS,FlowTool.OUTPUT),Workspace.PRODUCTION.flowTools())
    }
    @Test fun essentialNavigationAvailableInEveryMode(){
        Workspace.entries.forEach{mode->
            val tools=mode.flowTools()
            assertEquals(FlowTool.SELECT,tools.first())
            assertTrue(FlowTool.LAYERS in tools)
            assertEquals(tools.size,tools.distinct().size)
        }
        assertEquals(FlowTool.entries.toSet(),Workspace.entries.flatMap{it.flowTools()}.toSet())
    }
}
