package lib.editors.gbase.tools

import lib.editors.base.engine.FilterValue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ToolsTest {

    @Test
    fun symbolsUsedLastComeFirst() {
        var recent = emptyList<String>()
        for (symbol in listOf("Ω", "π", "Ω")) recent = Symbols.use(recent, symbol)
        assertEquals(listOf("Ω", "π"), recent)
        for (symbol in Symbols.GREEK) recent = Symbols.use(recent, symbol)
        assertEquals(Symbols.RECENT_COUNT, recent.size)
        assertEquals(recent, Symbols.restore(Symbols.store(recent)))
        assertEquals(emptyList<String>(), Symbols.restore(""))
    }

    @Test
    fun symbolsAreNotRepeated() {
        for (group in listOf(Symbols.ELECTRICAL, Symbols.MATH, Symbols.GREEK, Symbols.ARROWS, Symbols.MARKS)) {
            assertEquals(group.toSet().size, group.size)
            assertTrue(group.none { it.isEmpty() })
        }
    }

    private fun choice() = FilterChoice(listOf(FilterValue("Bello", true), FilterValue("Cali", false), FilterValue("Medellín", true)))

    @Test
    fun choosesValues() {
        val choice = choice()
        assertNull(choice.all)
        choice.toggle(1)
        assertEquals(true, choice.all)
        choice.chooseAll(false)
        assertFalse(choice.canApply)
        choice.toggle(2)
        assertEquals(listOf(false, false, true), choice.result())
    }

    @Test
    fun searchingChoosesWhatItFinds() {
        val choice = choice()
        choice.search("ALI")
        assertEquals(listOf(1), choice.visible)
        assertEquals(listOf(false, true, false), choice.result())
        choice.search("nothing")
        assertFalse(choice.canApply)
        choice.search("")
        assertEquals(3, choice.visible.size)
        assertTrue(choice.canApply)
    }

    @Test
    fun sizesGoByRoundSteps() {
        val size = ProportionalSize(62.0, 31.0)
        val wider = size.stepWidth(true)
        assertEquals(65.0, wider.widthMm, 0.001)
        assertEquals(32.5, wider.heightMm, 0.001)
        assertEquals(60.0, size.stepWidth(false).widthMm, 0.001)
        assertEquals(70.0, wider.stepWidth(true).widthMm, 0.001)
        assertEquals(31.0, size.copy(keepsRatio = false).stepWidth(true).heightMm, 0.001)
        assertEquals(5.0, ProportionalSize(5.0, 5.0).stepHeight(false).heightMm, 0.001)
    }
}
