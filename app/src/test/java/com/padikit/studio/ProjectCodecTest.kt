package com.padikit.studio
import com.padikit.core.*
import org.junit.Assert.*
import org.junit.Test
class ProjectCodecTest{
    @Test fun persistsProjectAndView(){
        val p=LocalProject("project-1","Card",StudioDocument(CanvasSpec(86.0,54.0,UnitOfMeasure.MM)),Workspace.CREATIVE,123L,
            ProjectView(2f,.25f,-.1f,"layer-1"),true,"Clients",false)
        assertEquals(p,ProjectCodec.decode(ProjectCodec.encode(p)))
    }
    @Test(expected=IllegalArgumentException::class)fun rejectsInvalidProjectId(){
        LocalProject("../bad","Card",StudioDocument(CanvasSpec(86.0,54.0,UnitOfMeasure.MM)),Workspace.CREATIVE,0)
    }
}
