package lib.editors.gbase.sheet

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ListValuesTest {

    @Test
    fun `one value on each line, or separated in one line`() {
        assertEquals(listOf("Yes", "No", "Not yet"), listValues("Yes\n No \n\nNot yet\nYes"))
        assertEquals(listOf("Yes", "No"), listValues("Yes, No"))
        assertEquals(listOf("1,5", "2,5"), listValues("1,5; 2,5"))
        assertEquals("a comma in lines is a separator in files too", listOf("Cali", "Valle", "Bello"), listValues("Cali, Valle\nBello"))
        assertEquals(emptyList<String>(), listValues(" \n"))
    }

    @Test
    fun `cells for a list are fixed`() {
        assertEquals("=\$A\$2:\$A\$9", listSource("a2:A9"))
        assertEquals("=\$A\$2:\$A\$9", listSource("=\$A2:A\$9"))
        assertEquals("=List!\$B\$1:\$B\$4", listSource("List!B1:B4"))
        assertEquals("='My list'!\$B\$1:\$B\$4", listSource("'My list'!B1:B4"))
        assertEquals("=\$C\$3", listSource("C3"))
        assertEquals("a name given to cells", "=Cities", listSource("Cities"))
        assertNull(listSource(""))
        assertNull(listSource("two words"))
        assertNull("not in one row or column", listSource("A1:B4"))
    }
}
