package lib.editors.gbase.window

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HandoverTest {

    private val closed = mutableListOf<String>()
    private val handover = Handover<String> { closed += it }

    @Test
    fun `what is kept is taken once, open`() {
        handover.keep("document")
        assertEquals("document", handover.take())
        assertNull(handover.take())
        handover.clear()
        assertEquals(emptyList<String>(), closed)
    }

    @Test
    fun `nothing is there at first`() {
        assertNull(handover.take())
        handover.clear()
        assertEquals(emptyList<String>(), closed)
    }

    @Test
    fun `what nobody takes is closed, once`() {
        handover.keep("document")
        handover.clear()
        handover.clear()
        assertEquals(listOf("document"), closed)
        assertNull(handover.take())
    }

    @Test
    fun `another one kept closes the one before`() {
        handover.keep("first")
        handover.keep("second")
        assertEquals(listOf("first"), closed)
        assertEquals("second", handover.take())
    }

    @Test
    fun `it can go from one to the next again and again`() {
        repeat(3) {
            handover.keep("document")
            assertEquals("document", handover.take())
        }
        assertEquals(emptyList<String>(), closed)
    }
}
