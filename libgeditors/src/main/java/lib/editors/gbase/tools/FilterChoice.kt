package lib.editors.gbase.tools

import lib.editors.base.engine.FilterValue

/** Choosing the values of a filter's column whose rows show, with a search as Excel's. */
internal class FilterChoice(private val values: List<FilterValue>) {

    private val shown = values.map { it.shown }.toBooleanArray()

    /** What the search leaves in the list, by their indices. */
    var visible: List<Int> = values.indices.toList()
        private set

    /** Whether everything in the list is chosen (null: some). */
    val all: Boolean? get() = when (visible.count { shown[it] }) {
        visible.size -> true
        0 -> false
        else -> null
    }

    /** Without any value no row would show. */
    val canApply: Boolean get() = shown.any { it }

    fun text(index: Int) = values[index].text

    fun isShown(index: Int) = shown[index]

    fun toggle(index: Int) {
        shown[index] = !shown[index]
    }

    /** All of the list or none of it. */
    fun chooseAll(choose: Boolean) = visible.forEach { shown[it] = choose }

    /** Searching chooses what it finds and nothing else; without a search, what was chosen before stays. */
    fun search(query: String) {
        val text = query.trim()
        if (text.isEmpty()) {
            val searched = visible.size < values.size
            visible = values.indices.toList()
            if (searched && !canApply) chooseAll(true)
            return
        }
        visible = values.indices.filter { values[it].text.contains(text, ignoreCase = true) }
        for (index in values.indices) shown[index] = index in visible
    }

    /** For [lib.editors.base.engine.EditorDocument.setColumnFilter]. */
    fun result(): List<Boolean> = shown.toList()
}
