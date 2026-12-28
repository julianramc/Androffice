package lib.editors.gbase.topbar

import org.junit.Assert.assertEquals
import org.junit.Test

class FoldingTest {

    // Undo, redo, navigation, comments, share and the menu, 48 wide each; comments go first, the menu stays
    private val widths = listOf(48, 48, 48, 48, 48, 48)
    private val order = listOf(3, 2, 4)

    @Test
    fun `nothing is folded where everything fits`() {
        assertEquals(emptySet<Int>(), foldedButtons(widths, order, room = 288))
    }

    @Test
    fun `the least needed ones go into the menu, only as many as it takes`() {
        assertEquals(setOf(3), foldedButtons(widths, order, room = 287))
        assertEquals(setOf(3, 2), foldedButtons(widths, order, room = 200))
    }

    @Test
    fun `what has to stay stays, however little room there is`() {
        assertEquals(setOf(3, 2, 4), foldedButtons(widths, order, room = 0))
    }

    @Test
    fun `buttons that aren't shown don't take room`() {
        assertEquals(emptySet<Int>(), foldedButtons(listOf(48, 48, 0, 0, 0, 48), order, room = 150))
        assertEquals(setOf(4), foldedButtons(listOf(48, 48, 0, 0, 48, 48), order, room = 150))
    }
}
