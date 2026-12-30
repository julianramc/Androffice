package lib.editors.gbase.nav

import lib.editors.base.engine.OutlineItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OutlineTreeTest {

    // The engine's levels are from 0; the numbers are its own and may have gaps
    private val items = listOf(
        OutlineItem(1, "Introduction", 0, page = 0, yMm = 20f),
        OutlineItem(2, "Aims", 1, page = 0, yMm = 120f),
        OutlineItem(4, "In detail", 3, page = 1, yMm = 30f),
        OutlineItem(5, "Scope", 1, page = 2, yMm = 40f),
        OutlineItem(7, "Results", 0, page = 3, yMm = 20f)
    )

    private fun OutlineTree.texts() = rows().map { it.item.text }

    @Test
    fun `everything shows at first, as deep as it is in the tree`() {
        val rows = OutlineTree(items).rows()
        assertEquals(items, rows.map { it.item })
        // A heading 4 right under a heading 2 is only one step further in, but it says what it is
        assertEquals(listOf(0, 1, 2, 1, 0), rows.map { it.depth })
        assertEquals(listOf(1, 2, 4, 2, 1), rows.map { it.heading })
        assertEquals(listOf(true, true, false, false, false), rows.map { it.hasChildren })
    }

    @Test
    fun `a folded chapter hides all that is in it`() {
        val tree = OutlineTree(items)
        tree.toggle(1)
        assertEquals(listOf("Introduction", "Results"), tree.texts())
        assertTrue(tree.rows().first().isFolded)
        tree.toggle(1)
        assertEquals(items.size, tree.rows().size)
    }

    @Test
    fun `chapters inside a folded one stay as they were`() {
        val tree = OutlineTree(items)
        tree.toggle(2)
        tree.toggle(1)
        tree.toggle(1)
        assertEquals(listOf("Introduction", "Aims", "Scope", "Results"), tree.texts())
    }

    @Test
    fun `all can be folded and unfolded at once`() {
        val tree = OutlineTree(items)
        assertFalse(tree.isAllFolded)
        tree.foldAll()
        assertEquals(listOf("Introduction", "Results"), tree.texts())
        assertTrue(tree.isAllFolded)
        tree.unfoldAll()
        assertEquals(items.size, tree.rows().size)
    }

    @Test
    fun `after a change the folded ones that are still there stay folded`() {
        val tree = OutlineTree(items)
        tree.toggle(1)
        tree.items = items.dropLast(1)
        assertEquals(listOf("Introduction"), tree.texts())
    }

    @Test
    fun `a document that begins with a deeper heading`() {
        val tree = OutlineTree(listOf(OutlineItem(0, "Deep", 2), OutlineItem(1, "Top", 0), OutlineItem(2, "Under", 1)))
        assertEquals(listOf(0, 0, 1), tree.rows().map { it.depth })
    }

    @Test
    fun `the chapter one is in is the last one that began`() {
        val tree = OutlineTree(items)
        assertEquals(2, tree.current(page = 0)?.index)
        assertEquals(4, tree.current(page = 1)?.index)
        assertEquals(7, tree.current(page = 9)?.index)
        // Before the first heading, and with headings not laid out yet
        assertEquals(null, OutlineTree(items.drop(3)).current(page = 0))
        assertEquals(null, OutlineTree(listOf(OutlineItem(0, "?", 0))).current(page = 3))
    }

    @Test
    fun `the chapter one is in shows as its folded one`() {
        val tree = OutlineTree(items)
        tree.toggle(1)
        assertEquals(1, tree.shownFor(4))
        assertEquals(7, tree.shownFor(7))
    }
}
