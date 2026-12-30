package lib.editors.gbase.sidebar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SideTabsTest {

    @Test
    fun `each editor has its own themes`() {
        assertEquals(
            listOf(SideTab.HOME, SideTab.INSERT, SideTab.PAGE, SideTab.REFERENCES, SideTab.REVIEW, SideTab.VIEW, SideTab.ASSISTANT, SideTab.FILE),
            sideTabs(SideKind.DOCUMENT)
        )
        assertEquals(
            listOf(SideTab.HOME, SideTab.INSERT, SideTab.FORMULAS, SideTab.DATA, SideTab.PAGE, SideTab.REVIEW, SideTab.VIEW, SideTab.ASSISTANT, SideTab.FILE),
            sideTabs(SideKind.SHEET)
        )
        assertEquals(
            listOf(SideTab.HOME, SideTab.INSERT, SideTab.DESIGN, SideTab.EFFECTS, SideTab.SHOW, SideTab.REVIEW, SideTab.VIEW, SideTab.ASSISTANT, SideTab.FILE),
            sideTabs(SideKind.SLIDES)
        )
        assertEquals(
            listOf(SideTab.MARK, SideTab.EDIT, SideTab.FORMS, SideTab.SIGN, SideTab.PAGES, SideTab.PROTECT, SideTab.CONVERT, SideTab.VIEW, SideTab.ASSISTANT, SideTab.FILE),
            sideTabs(SideKind.PDF)
        )
    }

    @Test
    fun `what is only read has what one reads with`() {
        assertEquals(listOf(SideTab.VIEW, SideTab.ASSISTANT, SideTab.FILE), sideTabs(SideKind.READER))
    }

    @Test
    fun `what is selected brings its theme first`() {
        assertEquals(SideTab.TABLE, sideTabs(SideKind.DOCUMENT, inTable = true).first())
        assertEquals(SideTab.DRAWING, sideTabs(SideKind.SHEET, drawing = true).first())
        // A table on a slide is a drawing too
        assertEquals(listOf(SideTab.TABLE, SideTab.HOME), sideTabs(SideKind.SLIDES, inTable = true, drawing = true).take(2))
        assertEquals(sideTabs(SideKind.READER), sideTabs(SideKind.READER, drawing = true))
    }

    @Test
    fun `the tiles have room for their names`() {
        assertEquals(3, sideColumns(256f, fontScale = 1f))
        assertEquals(4, sideColumns(340f, fontScale = 1f))
        // Larger letters, fewer beside each other
        assertEquals(2, sideColumns(256f, fontScale = 1.3f))
        assertEquals(1, sideColumns(120f, fontScale = 2f))
    }

    @Test
    fun `some of the document stays in sight beside the tools`() {
        assertEquals(256, sideDrawerWidth(412))
        assertEquals(204, sideDrawerWidth(360))
        assertEquals(336, sideDrawerWidth(915))
        // A very narrow window: at least two tiles
        assertEquals(176, sideDrawerWidth(300))
    }

    @Test
    fun `low windows have the tools beside the document`() {
        assertTrue(sideDocked(widthDp = 915, heightDp = 412))
        assertFalse(sideDocked(widthDp = 412, heightDp = 915))
        assertTrue(sideDocked(widthDp = 1280, heightDp = 800))
        assertFalse(sideDocked(widthDp = 600, heightDp = 400))
    }
}
