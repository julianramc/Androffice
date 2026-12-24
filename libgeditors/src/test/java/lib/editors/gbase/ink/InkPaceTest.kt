package lib.editors.gbase.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InkPaceTest {

    private val pace = InkPace()

    @Test
    fun picturesWaitWhileThePenWritesAndAMomentAfter() {
        assertFalse(pace.isWriting(1000))
        pace.begin(erasing = false)
        assertTrue(pace.isWriting(1000))
        pace.end(2000)
        assertTrue(pace.isWriting(2000 + InkPace.PAUSE_MS - 1))
        assertFalse(pace.isWriting(2000 + InkPace.PAUSE_MS))
    }

    @Test
    fun whatIsErasedShowsAtOnce() {
        pace.begin(erasing = true)
        assertFalse(pace.isWriting(1000))
        pace.end(1500)
        assertFalse(pace.isWriting(1500))
    }

    @Test
    fun aDroppedStrokeHoldsNothing() {
        pace.begin(erasing = false)
        pace.cancel()
        assertFalse(pace.isWriting(1000))
    }

    @Test
    fun leavingWaitsForWhatTheDocumentHasNotTaken() {
        var left = 0
        // Nothing on its way
        pace.whenTaken { left++ }
        assertEquals(1, left)
        pace.given()
        pace.given()
        assertTrue(pace.isDelivering)
        pace.whenTaken { left++ }
        // Asked again meanwhile: once is enough
        pace.whenTaken { left++ }
        pace.taken()
        assertEquals(1, left)
        pace.taken()
        assertEquals(2, left)
        assertFalse(pace.isDelivering)
        pace.given()
        pace.taken()
        assertEquals(2, left)
    }

    @Test
    fun aDocumentOpenedAgainStartsAnew() {
        pace.begin(erasing = false)
        pace.given()
        pace.clear()
        assertFalse(pace.isDelivering)
        assertFalse(pace.isWriting(1000))
        // What was given to the former one
        pace.taken()
        assertFalse(pace.isDelivering)
    }
}
