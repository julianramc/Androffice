package lib.editors.gbase.tools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EquationsTest {

    @Test
    fun insertsWithTheFirstSlotSelected() {
        val result = Equations.insert(EquationText("x=", 2, 2), "(□)/(□)")
        assertEquals("x=(□)/(□)", result.text)
        assertEquals(3 to 4, result.start to result.end)
    }

    @Test
    fun selectedTextGoesIntoTheFirstSlot() {
        val result = Equations.insert(EquationText("x=a+b", 2, 5), "(□)/(□)")
        assertEquals("x=(a+b)/(□)", result.text)
        assertEquals(9 to 10, result.start to result.end)
    }

    @Test
    fun aSelectedSlotIsReplaced() {
        val result = Equations.insert(EquationText("√(□)+1", 2, 3), "^(□)")
        assertEquals("√(^(□))+1", result.text)
        assertEquals(4 to 5, result.start to result.end)
        assertEquals(EquationText("√(π)+1", 3, 3), Equations.insert(EquationText("√(□)+1", 2, 3), "π"))
    }

    @Test
    fun goesFromSlotToSlot() {
        val equation = EquationText("(a)/(□)+√(□)", 2, 2)
        val first = Equations.nextSlot(equation)
        assertEquals(5 to 6, first.start to first.end)
        val second = Equations.nextSlot(first)
        assertEquals(10 to 11, second.start to second.end)
        // Around to the first again
        assertEquals(first, Equations.nextSlot(second))
        assertEquals(EquationText("ab", 2, 2), Equations.nextSlot(EquationText("ab", 0, 0)))
    }

    @Test
    fun knowsLatexFromTextOnALine() {
        assertTrue(Equations.isLinear("x=(a+b)/2"))
        assertFalse(Equations.isLinear("x=\\frac{a+b}{2}"))
        val key = Equations.KEYS.first().second
        assertEquals("(□)/(□)", Equations.keyText(key, "x="))
        assertEquals("\\frac{□}{□}", Equations.keyText(key, "\\alpha="))
    }

    @Test
    fun cleansWhatIsLeft() {
        assertEquals("(a)/()", Equations.clean(" (a)/(□)\n"))
    }

    @Test
    fun `LaTeX is told by its braces too`() {
        assertFalse(Equations.isLinear("x^{2}+y_{1}"))
    }

    @Test
    fun `copied from a page with its marks`() {
        assertEquals("x^{2}", Equations.clean("\$x^{2}\$"))
        assertEquals("\\frac{a}{b}", Equations.clean(" \$\$\\frac{a}{b}\$\$ "))
        assertEquals("a+b", Equations.clean("\\(a+b\\)"))
        assertEquals("a+b", Equations.clean("\\[ a+b \\]"))
        assertEquals("$", Equations.clean("$"))
    }
}
