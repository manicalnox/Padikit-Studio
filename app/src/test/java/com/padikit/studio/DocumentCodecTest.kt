package com.padikit.studio

import com.padikit.core.*
import org.junit.Assert.assertEquals
import org.junit.Test

class DocumentCodecTest {
    @Test fun roundTripPreservesLayersAndDimensions() {
        val doc = StudioDocument(CanvasSpec(86.0,54.0,UnitOfMeasure.MM,600), listOf(
            Layer("abc","Sticker",ShapeKind.ELLIPSE,2.5,-1.0,16.0,24.0,0x80FFDE59,false,true)))
        assertEquals(doc,DocumentCodec.decode(DocumentCodec.encode(doc)))
    }
    @Test(expected = IllegalArgumentException::class)
    fun unknownSchemaIsRejected() { DocumentCodec.decode("""{"schema":99}""") }
}
