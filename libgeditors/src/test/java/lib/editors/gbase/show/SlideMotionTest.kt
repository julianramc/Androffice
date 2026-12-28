package lib.editors.gbase.show

import lib.editors.gbase.show.SlideMotion.Area
import lib.editors.gbase.show.SlideMotion.Look
import lib.editors.gbase.show.SlideMotion.Mask
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SlideMotionTest {

    private val motion = SlideMotion.of(
        """{"layers":[null,[10,20,30,40],[1,2,3,4]],"steps":[
            [[0,[[1,false,null,1,null],[2,false,null,1,null]]]],
            [[40,[[1,true,null,1,["fade",0.1,false]]]],[80,[[1,true,null,1,null]]],[120,[[2,true,[1,0,0,1,5.5,6],0.5,null]]]],
            [[40,[[1,false,null,1,null]]]]
        ]}"""
    )!!

    @Test
    fun `reads the layers and steps`() {
        assertEquals(listOf(null, Area(10.0, 20.0, 30.0, 40.0), Area(1.0, 2.0, 3.0, 4.0)), motion.layers)
        assertEquals(listOf(0, 120, 40), motion.steps.map { it.duration })
        assertTrue(motion.moves)
        assertFalse(SlideMotion.STILL.moves)
        assertNull(SlideMotion.of("null"))
        assertNull(SlideMotion.of("""{"layers":[],"steps":[]}"""))
    }

    @Test
    fun `the layers at a moment have what came before too`() {
        assertEquals(listOf(true, false, false), motion.looksAt(0, 0).map { it.isVisible })
        assertEquals(Look(mask = Mask("fade", 0.1, false)), motion.looksAt(1, 79)[1])
        assertEquals(Look(place = listOf(1.0, 0.0, 0.0, 1.0, 5.5, 6.0), opacity = 0.5), motion.looksAt(1, 5000)[2])
        assertEquals(listOf(true, true, true), motion.looksAt(2, 0).map { it.isVisible })
        assertEquals(listOf(true, false, true), motion.looksAtEnd().map { it.isVisible })
    }
}
