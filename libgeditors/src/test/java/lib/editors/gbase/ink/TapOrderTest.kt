package lib.editors.gbase.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TapOrderTest {

    private val taps = TapOrder()
    private val done = mutableListOf<String>()
    private val eraser = { done += "eraser" }
    private val green = { done += "green" }

    @Test
    fun aClickDoesWhatWasTapped() {
        taps.lifted(eraser)
        taps.clicked(eraser)
        assertEquals(listOf("eraser"), done)
        assertFalse(taps.finish())
        assertEquals(listOf("eraser"), done)
    }

    @Test
    fun thePenFindsTheToolThatWasTappedThoughTheClickIsStillToCome() {
        taps.lifted(eraser)
        assertTrue(taps.finish())
        assertEquals(listOf("eraser"), done)
        // The click comes while the pen writes: it is done already
        taps.clicked(eraser)
        assertEquals(listOf("eraser"), done)
    }

    @Test
    fun theNextTapCounts() {
        taps.lifted(eraser)
        taps.finish()
        taps.clicked(eraser)
        taps.lifted(eraser)
        taps.clicked(eraser)
        assertEquals(listOf("eraser", "eraser"), done)
    }

    @Test
    fun aClickWithoutATouchCounts() {
        // Screen readers and keyboards
        taps.clicked(green)
        assertEquals(listOf("green"), done)
        assertFalse(taps.finish())
    }

    @Test
    fun aClickThatNeverComesTakesNoOtherAway() {
        taps.lifted(eraser)
        taps.finish()
        // What waited when the pen came was delivered since, and the click wasn't there
        taps.delivered()
        taps.clicked(eraser)
        assertEquals(listOf("eraser", "eraser"), done)
    }

    @Test
    fun anotherToolsClickCounts() {
        taps.lifted(eraser)
        taps.finish()
        taps.clicked(green)
        assertEquals(listOf("eraser", "green"), done)
    }
}
