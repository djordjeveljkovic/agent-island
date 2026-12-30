package io.github.djordjeveljkovic.agentisland

import org.junit.Assert.*
import org.junit.Test

class CameraLayoutTest {
    private fun layout(box:Opening?,shape:Shape=Shape.AUTO,anchor:Anchor=Anchor.AUTO,
                       offset:Int=0,screen:Int=1080) =
        placeCamera(screen,90,box,shape,anchor,64,200,4,offset,0,152,62)

    @Test fun hiddenAndMissingCameras() {
        val g=layout(null)
        assertEquals(Shape.BAR,g.shape)
        assertTrue(g.y>=90)
        assertEquals(g,layout(Opening(70,30,55,55,1),Shape.BAR))
    }

    @Test fun adaptsToHardware() {
        val circle=layout(Opening(124,45,55,55,18))
        assertEquals(Shape.CIRCLE,circle.shape)
        assertEquals(circle.height,circle.width)
        assertEquals(124,circle.x+circle.width/2)
        assertEquals(Shape.PILL,layout(Opening(520,47,164,66,14)).shape)
        assertEquals(Shape.NOTCH,layout(Opening(540,40,350,80,0)).shape)
    }

    @Test fun staysOnScreen() {
        for(screen in listOf(320,720,1080,1440,2208))
        for(anchor in Anchor.entries) for(shape in Shape.entries)
        for(offset in listOf(-999,0,999)) {
            val g=layout(null,shape,anchor,offset,screen)
            assertTrue(g.x>=0 && g.x+g.width<=screen)
            assertTrue(g.touchX>=0 && g.touchX+g.touchWidth<=screen)
            assertTrue(g.touchY>=90 && g.bottom>=g.y+g.height)
            assertEquals(152,g.touchWidth)
        }
    }
}
