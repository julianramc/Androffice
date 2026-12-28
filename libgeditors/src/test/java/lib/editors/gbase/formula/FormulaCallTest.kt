package lib.editors.gbase.formula

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FormulaCallTest {

    private fun call(text: String): FormulaCall? = formulaCall(text.replace("|", ""), text.indexOf('|'))

    @Test
    fun `the function whose arguments are being written`() {
        assertEquals(FormulaCall("SUM", 0), call("=SUM(|"))
        assertEquals(FormulaCall("SUM", 0), call("=SUM(A1:A5|)"))
        assertEquals(FormulaCall("IF", 1), call("=IF(A1>5;|"))
        assertEquals(FormulaCall("IF", 2), call("=IF(A1>5,\"a;b,(\",|)"))
        assertEquals(FormulaCall("SUMAR.SI", 1), call("=2*sumar.si(A1:A9; \">5\"|"))
        assertEquals(FormulaCall("AÑO", 0), call("=AÑO(B2|"))
    }

    @Test
    fun `inside another one`() {
        assertEquals(FormulaCall("SUM", 1), call("=IF(A1;SUM(1;2|);3)"))
        assertEquals(FormulaCall("IF", 1), call("=IF(A1;SUM(1;2)|;3)"))
        assertEquals("brackets of a sum", FormulaCall("IF", 0), call("=IF((A1+2|)*3;1;2)"))
        assertEquals("an array's rows aren't arguments", FormulaCall("SUM", 1), call("=SUM({1,2;3,4},|)"))
        assertEquals("a table's column", FormulaCall("SUM", 0), call("=SUM(Table1[a,b]|)"))
    }

    @Test
    fun `none outside of one`() {
        assertNull(call("SUM(|"))
        assertNull(call("=SUM(1)|"))
        assertNull(call("=SU|M(1)"))
        assertNull(call("=(A1+|"))
    }

    @Test
    fun `reads the help and finds an argument in it`() {
        val help = FunctionHelp.parse(listOf("SUM|number1; [number2]; …|Adds numbers.", "IF|test; value; [other]|One or the other.", "PI||Pi."))
        val sum = help.getValue("SUM")
        assertEquals("Adds numbers.", sum.text)
        assertEquals("number1, [number2], …", sum.arguments(","))
        assertEquals(0 to 7, sum.argumentAt(0, ","))
        assertEquals("the ones that repeat", 9 to 18, sum.argumentAt(1, ","))
        assertEquals("any more are at the dots", 20 to 21, sum.argumentAt(7, ","))
        assertEquals(6 to 11, help.getValue("IF").argumentAt(1, ";"))
        assertNull("too many", help.getValue("IF").argumentAt(3, ";"))
        assertNull(help.getValue("PI").argumentAt(0, ";"))
        assertEquals("", help.getValue("PI").arguments(";"))
    }

    @Test
    fun `reads the names of functions`() {
        assertEquals(mapOf("SUM" to "SUMA", "YEAR" to "AÑO"), functionNames("SUM=SUMA  YEAR=AÑO"))
        assertEquals(emptyMap<String, String>(), functionNames(""))
    }
}
