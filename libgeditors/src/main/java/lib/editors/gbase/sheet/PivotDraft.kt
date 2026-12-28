package lib.editors.gbase.sheet

import lib.editors.base.engine.PivotData
import lib.editors.base.engine.PivotFunction
import lib.editors.base.engine.PivotLayout

/** Where a field of a pivot table is. */
sealed interface PivotPlace {
    data object None : PivotPlace
    data object Rows : PivotPlace
    data object Columns : PivotPlace
    data object Filters : PivotPlace
    data class Values(val function: PivotFunction) : PivotPlace
}

/** The fields of a pivot table while they are chosen, each in one place (values can have a field more than once if they came so). */
class PivotDraft private constructor(private val layout: PivotLayout) {

    fun place(field: Int): PivotPlace = when (field) {
        in layout.rows -> PivotPlace.Rows
        in layout.columns -> PivotPlace.Columns
        in layout.filters -> PivotPlace.Filters
        else -> layout.values.firstOrNull { it.field == field }?.let { PivotPlace.Values(it.function) } ?: PivotPlace.None
    }

    /** A pivot table without values shows nothing. */
    val isComplete get() = layout.values.isNotEmpty()

    fun put(field: Int, place: PivotPlace): PivotDraft {
        val index = layout.values.indexOfFirst { it.field == field }
        // Another function in the same place, with a name of its own again
        if (place is PivotPlace.Values && index >= 0) {
            return PivotDraft(layout.copy(values = layout.values.mapIndexed { i, value -> if (i == index) PivotLayout.Value(field, place.function) else value }))
        }
        return PivotDraft(
            PivotLayout(
                layout.rows - field + if (place == PivotPlace.Rows) listOf(field) else emptyList(),
                layout.columns - field + if (place == PivotPlace.Columns) listOf(field) else emptyList(),
                layout.filters - field + if (place == PivotPlace.Filters) listOf(field) else emptyList(),
                layout.values.filter { it.field != field } + if (place is PivotPlace.Values) listOf(PivotLayout.Value(field, place.function)) else emptyList()
            )
        )
    }

    /** What the engine gets; values without a name get [nameOf] their function and field, none twice. */
    fun layout(fields: List<PivotData.Field>, nameOf: (PivotFunction, String) -> String): PivotLayout {
        val taken = (fields.map { it.name } + layout.values.map { it.name }).map { it.lowercase() }.toMutableSet()
        return layout.copy(values = layout.values.map { value ->
            if (value.name.isNotEmpty()) return@map value
            val name = nameOf(value.function, fields.getOrNull(value.field)?.name.orEmpty())
            val free = generateSequence(1) { it + 1 }.map { if (it == 1) name else "$name $it" }.first { it.lowercase() !in taken }
            taken += free.lowercase()
            value.copy(name = free)
        })
    }

    companion object {
        /** Of an existing pivot table. */
        fun of(layout: PivotLayout) = PivotDraft(layout)

        /** A row for each value of the first field that isn't a number, and the sum of the first one that is. */
        fun begin(fields: List<PivotData.Field>): PivotDraft {
            val row = fields.indexOfFirst { !it.isNumber }.coerceAtLeast(0)
            val number = fields.indices.firstOrNull { fields[it].isNumber && it != row }
            val value = if (number != null) PivotLayout.Value(number, PivotFunction.SUM) else PivotLayout.Value(row, PivotFunction.COUNT)
            return PivotDraft(PivotLayout(rows = listOf(row), values = listOf(value)))
        }
    }
}
