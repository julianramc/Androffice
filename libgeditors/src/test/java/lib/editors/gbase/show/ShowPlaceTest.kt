package lib.editors.gbase.show

import lib.editors.gbase.show.ShowPlace.Move
import org.junit.Assert.assertEquals
import org.junit.Test

class ShowPlaceTest {

    @Test
    fun `plays the steps of a slide and then the next one`() {
        val place = ShowPlace(listOf(0, 2, 3), 1)
        assertEquals(2, place.slide)
        place.hasSteps(3)
        assertEquals(listOf(Move.STEP, Move.STEP, Move.SLIDE), List(3) { place.forward() })
        assertEquals(3, place.slide)
        assertEquals(null, place.next)
        place.hasSteps(1)
        assertEquals(Move.END, place.forward())
        assertEquals(3, place.slide)
    }

    @Test
    fun `goes back over the steps, then to the slide before at its end`() {
        val place = ShowPlace(listOf(0, 1), 1)
        place.hasSteps(2)
        place.forward()
        assertEquals(Move.STEP_BACK, place.back())
        assertEquals(0, place.step)
        assertEquals(Move.SLIDE_AT_END, place.back())
        place.hasSteps(3, atEnd = true)
        assertEquals(0 to 2, place.slide to place.step)
        assertEquals(listOf(Move.STEP_BACK, Move.STEP_BACK, Move.NOTHING), List(3) { place.back() })
    }

    @Test
    fun `straight to a slide, from its beginning`() {
        val place = ShowPlace(listOf(0, 1, 4), 0)
        place.hasSteps(5)
        place.forward()
        place.goTo(2)
        assertEquals(listOf(4, 0, 1), listOf(place.slide, place.step, place.steps))
        place.goTo(9)
        assertEquals(4, place.slide)
    }

    @Test
    fun `the keys of a keyboard and of a remote control`() {
        // Page down and up, as remote controls send; B, escape, and one it leaves to the app
        assertEquals(listOf(ShowKeys.FORWARD, ShowKeys.BACK, ShowKeys.BLACK, ShowKeys.END, null), listOf(93, 92, 30, 111, 24).map(ShowKeys::of))
    }

    @Test
    fun `starts at the first when the rest is hidden`() {
        assertEquals(0, ShowPlace(listOf(0, 1), 5).slide)
        assertEquals(0, ShowPlace(emptyList(), 5).slide)
    }
}
