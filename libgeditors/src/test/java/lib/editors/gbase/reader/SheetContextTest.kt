package lib.editors.gbase.reader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SheetContextTest {

    @Test
    fun `tells the table and where the formula goes`() {
        val context = SheetContext.of(
            """{"cell":"F2","sheet":"Ventas","range":"B2:C40","header":true,"formula":"","columns":[
                {"letter":"B","title":"Ciudad","samples":["Bello","Cali"]},{"letter":"C","title":"Valor","samples":[]}]}"""
        )!!
        assertEquals(
            "The sheet has a table in B2:C40. Row 2 has the titles, rows 3 to 40 the data:\n" +
                "Column B \"Ciudad\": for example \"Bello\", \"Cali\"\nColumn C \"Valor\": empty\nThe formula goes in cell F2",
            context.words
        )
        assertEquals("F2" to "", context.cell to context.formula)
    }

    @Test
    fun `begins with the formula there is`() {
        val context = SheetContext.of("""{"cell":"A1","range":"","header":false,"formula":"=SUM(B1:B3)","columns":[]}""")!!
        assertEquals("Cell A1 has the formula =SUM(B1:B3)", context.words)
        assertNull(SheetContext.of("null"))
    }
}
