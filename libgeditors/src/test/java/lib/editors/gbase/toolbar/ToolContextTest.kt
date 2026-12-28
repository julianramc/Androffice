package lib.editors.gbase.toolbar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ToolContextTest {

    @Test
    fun `a document that is read has what one reads with`() {
        assertEquals(ToolContext.READING, toolContext(editing = false, isPdf = false, drawing = false, inTable = false, inText = false))
        // PDFs too, before they are changed
        assertEquals(ToolContext.READING, toolContext(editing = false, isPdf = true, drawing = false, inTable = false, inText = false))
    }

    @Test
    fun `what is selected brings its own tools`() {
        assertEquals(ToolContext.TEXT, toolContext(editing = true, isPdf = false, drawing = false, inTable = false, inText = true))
        assertEquals(ToolContext.DRAWING, toolContext(editing = true, isPdf = false, drawing = true, inTable = false, inText = false))
        assertEquals(ToolContext.TABLE, toolContext(editing = true, isPdf = false, drawing = false, inTable = true, inText = true))
        // A table on a slide is a drawing too, and writing in a shape is writing
        assertEquals(ToolContext.TABLE, toolContext(editing = true, isPdf = false, drawing = true, inTable = true, inText = false))
        assertEquals(ToolContext.TEXT, toolContext(editing = true, isPdf = false, drawing = true, inTable = false, inText = true))
    }

    @Test
    fun `a PDF that is changed has its own tools`() {
        assertEquals(ToolContext.PDF, toolContext(editing = true, isPdf = true, drawing = true, inTable = false, inText = false))
    }

    @Test
    fun `the text's tools stay in a table, not with a picture`() {
        assertTrue(ToolContext.TABLE.hasText)
        assertTrue(ToolContext.TEXT.hasText)
        assertFalse(ToolContext.DRAWING.hasText)
    }
}
