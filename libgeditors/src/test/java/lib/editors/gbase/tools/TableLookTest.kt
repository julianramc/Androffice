package lib.editors.gbase.tools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class TableLookTest {

    @Test
    fun `styles by the names files have`() {
        assertEquals(28, TableLook.ALL.map { it.style }.distinct().size)
        // Excel's first one: headings in the first accent
        val usual = TableLook.ALL.first { it.style == "TableStyleMedium2" }
        assertEquals(0, usual.accent)
        assertEquals(TableLook.Kind.HEADER, usual.kind)
        assertNull(TableLook.ALL.first { it.style == "TableStyleLight1" }.accent)
        assertEquals(5, TableLook.ALL.first { it.style == "TableStyleDark7" }.accent)
        assertFalse(TableLook.ALL.first { it.style == "TableStyleLight3" }.solidHeader)
    }
}
