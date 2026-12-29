package lib.editors.gbase.tools

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ListKeysTest {

    private val keys = ListKeys()

    @Test
    fun `Enter enters the formula while nothing of the list was gone to`() {
        assertFalse(keys.isPicking)
        keys.typed()
        assertFalse(keys.isPicking)
    }

    @Test
    fun `Enter takes the one gone to with the arrows`() {
        keys.typed()
        keys.moved()
        assertTrue(keys.isPicking)
        keys.moved()
        assertTrue(keys.isPicking)
    }

    @Test
    fun `what is typed after going to one isn't that one, though the list is still shown`() {
        keys.moved()
        keys.typed()
        assertFalse(keys.isPicking)
    }
}
