package lib.editors.gbase.sheet

import lib.editors.base.engine.PivotData.Field
import lib.editors.base.engine.PivotFunction
import lib.editors.base.engine.PivotLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PivotDraftTest {

    private val fields = listOf(Field("City"), Field("Month"), Field("Sales", true), Field("Cost", true))
    private val name = { function: PivotFunction, field: String -> "$function of $field" }

    @Test
    fun `begins with a row for each value and the sum of the first numbers`() {
        val draft = PivotDraft.begin(fields)
        assertEquals(PivotPlace.Rows, draft.place(0))
        assertEquals(PivotPlace.None, draft.place(1))
        assertEquals(PivotPlace.Values(PivotFunction.SUM), draft.place(2))
        assertEquals(PivotLayout(listOf(0), values = listOf(PivotLayout.Value(2, PivotFunction.SUM, "SUM of Sales"))), draft.layout(fields, name))
    }

    @Test
    fun `without numbers it counts the first field`() {
        val layout = PivotDraft.begin(listOf(Field("City"), Field("Month"))).layout(fields, name)
        assertEquals(listOf(0), layout.rows)
        assertEquals(listOf(PivotFunction.COUNT to 0), layout.values.map { it.function to it.field })
    }

    @Test
    fun `a field moves to another place, after the others there`() {
        val draft = PivotDraft.begin(fields).put(1, PivotPlace.Rows).put(0, PivotPlace.Columns).put(0, PivotPlace.Rows)
        assertEquals(listOf(1, 0), draft.layout(fields, name).rows)
        assertEquals(emptyList<Int>(), draft.layout(fields, name).columns)
        val changed = draft.put(2, PivotPlace.Values(PivotFunction.AVERAGE)).put(3, PivotPlace.Values(PivotFunction.MAX))
        assertEquals(listOf("AVERAGE of Sales", "MAX of Cost"), changed.layout(fields, name).values.map { it.name })
        assertEquals(listOf(3), changed.put(2, PivotPlace.Filters).layout(fields, name).values.map { it.field })
    }

    @Test
    fun `an existing one keeps what isn't touched`() {
        val layout = PivotLayout(
            listOf(1), listOf(0), emptyList(), listOf(PivotLayout.Value(2, PivotFunction.SUM, "Total"), PivotLayout.Value(2, PivotFunction.COUNT, "How many"))
        )
        val draft = PivotDraft.of(layout)
        assertEquals(layout, draft.layout(fields, name))
        assertEquals("its first one", PivotPlace.Values(PivotFunction.SUM), draft.place(2))
        assertEquals(layout.copy(rows = emptyList(), filters = listOf(1)), draft.put(1, PivotPlace.Filters).layout(fields, name))
        assertEquals(listOf("AVERAGE of Sales", "How many"), draft.put(2, PivotPlace.Values(PivotFunction.AVERAGE)).layout(fields, name).values.map { it.name })
        assertEquals("all of it goes", emptyList<PivotLayout.Value>(), draft.put(2, PivotPlace.None).layout(fields, name).values)
    }

    @Test
    fun `names of values differ from each other and from the fields`() {
        val same = { _: PivotFunction, field: String -> field }
        val names = PivotDraft.begin(fields).put(3, PivotPlace.Values(PivotFunction.SUM)).layout(listOf(Field("A"), Field("B"), Field("X", true), Field("X", true)), same).values.map { it.name }
        assertEquals(listOf("X 2", "X 3"), names)
    }

    @Test
    fun `it needs values and a row, column or filter isn't enough`() {
        val draft = PivotDraft.begin(fields)
        assertTrue(draft.isComplete)
        assertFalse(draft.put(2, PivotPlace.None).isComplete)
    }
}
