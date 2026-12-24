package lib.editors.gbase.ink

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PalmGuardTest {

    private val guard = PalmGuard()

    @Test
    fun fingersCountWithoutAPen() {
        assertTrue(guard.fingersDown(1000, 9f, onDocument = true))
        assertFalse(guard.fingersMove(9f))
        assertFalse(guard.fingersUp())
        // Nobody writes: a wide thumb scrolls
        assertTrue(guard.fingersDown(2000, 20f, onDocument = true))
    }

    @Test
    fun theHandIsIgnoredWhileThePenWrites() {
        guard.penDown(1000)
        assertFalse(guard.fingersDown(1100, 9f, onDocument = true))
        guard.penUp(1500)
        // Still the same hand
        assertTrue(guard.isIgnoringFingers)
        assertTrue(guard.fingersUp())
        assertFalse(guard.isIgnoringFingers)
    }

    @Test
    fun theHandIsIgnoredWhileThePenHovers() {
        guard.penHover(1000)
        assertFalse(guard.fingersDown(4000, 9f, onDocument = true))
        guard.fingersUp()
        guard.penHover(4500)
        guard.penHoverEnd(5000)
        assertFalse(guard.fingersDown(5000 + PalmGuard.LINGER_MS - 1, 9f, onDocument = true))
        guard.fingersUp()
        assertTrue(guard.fingersDown(5000 + PalmGuard.LINGER_MS, 9f, onDocument = true))
    }

    @Test
    fun aPenThatLeftUnnoticedDoesNotBlockTheFingers() {
        guard.penHover(1000)
        assertTrue(guard.fingersDown(1000 + PalmGuard.HOVER_TIMEOUT_MS, 9f, onDocument = true))
    }

    @Test
    fun aHandThatRestedFirstIsTakenBack() {
        assertTrue(guard.fingersDown(1000, 9f, onDocument = true))
        assertTrue(guard.penDown(1300))
        assertTrue(guard.isIgnoringFingers)
        // Told once
        guard.penUp(1400)
        assertFalse(guard.penDown(1500))
        assertTrue(guard.fingersUp())
    }

    @Test
    fun thePenAloneCancelsNothing() {
        assertFalse(guard.penDown(1000))
        guard.penUp(1100)
        assertFalse(guard.penDown(1200))
    }

    @Test
    fun theOtherHandUsesTheToolsWhileThePenHovers() {
        guard.penHover(1000)
        assertTrue(guard.fingersDown(1100, 9f, onDocument = false))
        guard.fingersUp()
        guard.penDown(1200)
        assertFalse(guard.fingersDown(1300, 9f, onDocument = false))
        guard.fingersUp()
        guard.penUp(1400)
        assertFalse(guard.fingersDown(1400 + PalmGuard.TOOLS_LINGER_MS - 1, 9f, onDocument = false))
        guard.fingersUp()
        assertTrue(guard.fingersDown(1400 + PalmGuard.TOOLS_LINGER_MS, 9f, onDocument = false))
    }

    @Test
    fun aLargeContactIsAHandOnceAPenWasUsed() {
        guard.penDown(1000)
        guard.penUp(1100)
        guard.penHoverEnd(1200)
        assertFalse(guard.fingersDown(60_000, 25f, onDocument = true))
        guard.fingersUp()
        // It lies down after its edge touched
        assertTrue(guard.fingersDown(70_000, 8f, onDocument = true))
        assertTrue(guard.fingersMove(25f))
        assertFalse(guard.fingersMove(25f))
        assertTrue(guard.fingersUp())
    }

    @Test
    fun whatThePenWroteStaysWhenItsGestureIsCancelled() {
        // The hand comes down while the pen writes, and the system gives the gesture to the hand
        assertTrue(PalmGuard.keepsCancelled(byPen = true, lengthMm = 12.0))
        // It only touched
        assertFalse(PalmGuard.keepsCancelled(byPen = true, lengthMm = 0.4))
        // A finger that drew: a second one came, to scroll or zoom, or it was a hand
        assertFalse(PalmGuard.keepsCancelled(byPen = false, lengthMm = 12.0))
    }
}
