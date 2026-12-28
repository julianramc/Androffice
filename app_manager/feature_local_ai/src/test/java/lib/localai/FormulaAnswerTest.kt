package lib.localai

import lib.localai.text.FormulaAnswer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FormulaAnswerTest {

    private fun formula(answer: String, cell: String = "F2") = FormulaAnswer.of(answer, cell)?.formula

    @Test
    fun `finds the formula among words and marks`() {
        assertEquals("=SUM(B2:B40)", formula("=SUM(B2:B40)"))
        assertEquals("=SUM(B2:B40)", formula("Here it is:\n```\n=SUM(B2:B40)\n```\nIt adds them."))
        assertEquals("=SUMIFS(D2:D9,B2:B9,\"Bello, Antioquia\")", formula("Formula: `=SUMIFS(D2:D9,B2:B9,\"Bello, Antioquia\")`."))
        assertEquals("=B2*1.19", formula("= B2*1.19 which adds the tax"))
        assertEquals("=IF(C2>10,\"yes\",\"no\")", formula("Use =IF(C2>10,“yes”,“no”)."))
        assertEquals("=A2 & \" \" & B2", formula("=A2 & \" \" & B2"))
        assertNull(formula("I can't write one, as x = 3"))
    }

    @Test
    fun `closes the last parentheses, and tells one that isn't whole`() {
        assertEquals("=ROUND(SUM(B2:B4),2)", formula("=ROUND(SUM(B2:B4),2"))
        assertFalse(FormulaAnswer.of("=IF(A1=\"x,1,2)", "F2")!!.isUsable)
    }

    @Test
    fun `tells one that counts its own cell`() {
        fun isCircular(answer: String) = FormulaAnswer.of(answer, "F2")!!.isCircular
        assertTrue(isCircular("=SUM(F1:F9)"))
        assertTrue(isCircular("=\$F\$2+1"))
        assertTrue(isCircular("=SUM(A:Z)"))
        assertFalse(isCircular("=SUM(B2:E2)"))
        assertFalse(isCircular("=COUNTIF(A1:A9,\"F2\")+F20"))
        assertFalse(isCircular("=LOG10(B1)+Hoja2!F2"))
    }
}
