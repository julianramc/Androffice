package lib.editors.gbase.formula

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FormulaReferencesTest {

    private fun texts(formula: String) = formulaReferences(formula).map { formula.substring(it.start, it.end) }

    @Test
    fun `cells and ranges are found with their cells`() {
        val (range, cell) = formulaReferences("=SUM(A1:B10) - c2")
        assertEquals(listOf(0, 0, 1, 9), listOf(range.c1, range.r1, range.c2, range.r2))
        assertEquals(listOf(2, 1, 2, 1), listOf(cell.c1, cell.r1, cell.c2, cell.r2))
        assertEquals(listOf("A1:B10", "c2"), texts("=SUM(A1:B10) - c2"))
    }

    @Test
    fun `fixed ones and ranges written backwards are the same cells`() {
        val fixed = formulaReferences("=\$B\$3:A1").single()
        assertEquals(listOf(0, 0, 1, 2), listOf(fixed.c1, fixed.r1, fixed.c2, fixed.r2))
    }

    @Test
    fun `whole columns and rows`() {
        val (columns, rows) = formulaReferences("=SUM(B:C, 2:4)")
        assertEquals(listOf(1, 0, 2, MAX_ROW), listOf(columns.c1, columns.r1, columns.c2, columns.r2))
        assertEquals(listOf(0, 1, MAX_COLUMN, 3), listOf(rows.c1, rows.r1, rows.c2, rows.r2))
    }

    @Test
    fun `sheets go with their cells`() {
        val found = formulaReferences("=Ventas!A1+'Año 2026, l''original'!B2:B3+C4")
        assertEquals(listOf("Ventas", "Año 2026, l'original", null), found.map { it.sheet })
        assertEquals(listOf("Ventas!A1", "'Año 2026, l''original'!B2:B3", "C4"), texts("=Ventas!A1+'Año 2026, l''original'!B2:B3+C4"))
    }

    @Test
    fun `text, functions, names and numbers aren't cells`() {
        assertTrue(texts("=\"A1 y B2\"&LOG10(5)&IMPUESTO1&TOTAL&3.5E7&A1B2&XFE1&A0").isEmpty())
        assertEquals(listOf("B1"), texts("=\"dijo \"\"A1\"\"\"&B1"))
        assertTrue(texts("=Tabla1[A1]").isEmpty())
    }

    @Test
    fun `only formulas have them`() {
        assertTrue(formulaReferences("A1").isEmpty())
        assertTrue(formulaReferences("").isEmpty())
        assertEquals(1, formulaReferences("=\"sin cerrar&A1").size + 1)
    }

    @Test
    fun `the same cells have the same colour, others the next one`() {
        assertEquals(listOf(0, 1, 0, 2), formulaReferences("=A1+B1*\$A\$1-Hoja2!A1").map { it.color })
    }

    @Test
    fun `the reference at the cursor`() {
        val formula = "=A1+B22"
        assertEquals("A1", referenceAt(formula, 3)?.let { formula.substring(it.start, it.end) })
        assertEquals("B22", referenceAt(formula, 5)?.let { formula.substring(it.start, it.end) })
        assertNull(referenceAt(formula, 0))
    }

    @Test
    fun `fixing a reference goes round the four ways`() {
        assertEquals("=\$A\$1+B2" to 5, cycleFixed("=A1+B2", 3))
        assertEquals("=A\$1+B2" to 4, cycleFixed("=\$A\$1+B2", 5))
        assertEquals("=\$A1+B2" to 4, cycleFixed("=A\$1+B2", 4))
        assertEquals("=A1+B2" to 3, cycleFixed("=\$A1+B2", 4))
        assertEquals("=SUM(\$A\$1:\$B\$4)" to 14, cycleFixed("=SUM(A1:B4)", 8))
        assertEquals("=Hoja!\$A\$1" to 10, cycleFixed("=Hoja!A1", 8))
        assertNull(cycleFixed("=1+2", 2))
    }
}
