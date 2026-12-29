package lib.editors.base.engine

import org.json.JSONObject

/** What is on or off of the tools [EditorDocument.runTool] runs, by the engine's names for them. */
class ToolStates(private val json: JSONObject = JSONObject()) {

    fun isOn(name: String): Boolean = json.optBoolean(name)

    fun text(name: String): String = json.optString(name)

    fun number(name: String): Double = json.optDouble(name, 0.0)

    /** Spreadsheets: the table with a style that the active cell is in. */
    val table: SheetTable? = json.optJSONObject("table")?.let { table ->
        SheetTable(table.optString("name"), table.optString("style"), SheetTable.PARTS.filterTo(mutableSetOf()) { table.optBoolean(it) })
    }

    override fun equals(other: Any?): Boolean = other is ToolStates && other.json.toString() == json.toString()

    override fun hashCode(): Int = json.toString().hashCode()
}

/** A table of a sheet, as made by the tool "formatAsTable"; [parts] that show, by the names of the tool "tablePart". */
class SheetTable(val name: String, val style: String, val parts: Set<String>) {
    companion object {
        val PARTS = listOf("header", "total", "rows", "columns", "first", "last", "filter")
    }
}

/** The foot of the slides: the slide's [number], the [date] and a [text] ("" for none); [onTitle]: also on title slides. */
data class SlideFooter(val number: Boolean, val date: Boolean, val text: String, val onTitle: Boolean) {

    fun toMap(): Map<String, Any> = mapOf("number" to number, "date" to date, "footer" to text, "onTitle" to onTitle)

    companion object {
        fun parse(json: String): SlideFooter = runCatching { JSONObject(json) }.getOrDefault(JSONObject()).let {
            SlideFooter(it.optBoolean("number"), it.optBoolean("date"), it.optString("footer"), it.optBoolean("onTitle", true))
        }
    }
}
