package lib.editors.gbase.sidebar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SideToolsTest {

    private fun tool(label: String, isOn: Boolean? = null, isEnabled: Boolean = true) = SideTool(label, 1, isOn, isEnabled) {}

    @Test
    fun `the same tools only show other marks`() {
        val before = listOf(SideGroup("Letters", listOf(tool("Bold", isOn = false), tool("Italic", isOn = false))))
        assertTrue(sameTools(before, listOf(SideGroup("Letters", listOf(tool("Bold", isOn = true), tool("Italic", isOn = false, isEnabled = false))))))
        assertFalse(sameTools(before, listOf(SideGroup("Letters", listOf(tool("Bold", isOn = true))))))
        assertFalse(sameTools(before, listOf(SideGroup("Words", listOf(tool("Bold"), tool("Italic"))))))
        assertFalse(sameTools(before, emptyList()))
    }

    @Test
    fun `marks leave the tools in place`() {
        // One that is on or off is used again and again; the others lead somewhere
        assertTrue(tool("Bold", isOn = true).stays)
        assertFalse(tool("Table").stays)
        assertTrue(SideTool("Larger", 1, stays = true) {}.stays)
    }

    @Test
    fun `groups without tools don't show`() {
        val groups = listOf(SideGroup("Letters", emptyList()), SideGroup("Lists", listOf(tool("Bullets"))))
        assertEquals(listOf("Lists"), groups.shown().map { it.title })
    }

    @Test
    fun `they are found by their names`() {
        val groups = listOf(
            SideGroup("Letters", listOf(tool("Bold"), tool("Gone", isEnabled = false))),
            SideGroup("Columns", listOf(tool("Two")), isPart = true)
        )
        assertEquals(listOf("Bold", "Columns: Two"), groups.usable().map { (name, _) -> name })
    }
}
