package lib.editors.base.engine

import org.json.JSONArray
import org.json.JSONObject

/**
 * What a link goes on ([EditorDocument.linkTarget]): the link there ([exists]), with its web
 * address ([url]) or its place in the document ([anchor]), or the selected text a new one would
 * go on. [text] is what it shows: "" for none yet, null where it can't change (a picture).
 */
data class LinkTarget(val url: String, val anchor: String, val text: String?, val exists: Boolean) {

    companion object {
        fun parse(json: String): LinkTarget? {
            if (json.isEmpty() || json == "null") return null
            val root = JSONObject(json)
            return LinkTarget(root.optString("url"), root.optString("anchor"), if (root.isNull("text")) null else root.optString("text"), root.optBoolean("exists"))
        }
    }
}

/** Upper and lower case ([EditorDocument.changeCase]), with sdkjs' values (Asc.c_oAscChangeTextCaseType). */
enum class TextCase(val value: Int) { SENTENCE(0), LOWER(1), UPPER(2), EACH_WORD(3), TOGGLE(4) }

/** How text goes around a picture or shape, with sdkjs' values (Asc.c_oAscWrapStyle2). */
enum class DrawingWrap(val value: Int) { INLINE(0), SQUARE(1), TOP_AND_BOTTOM(4), BEHIND(5), IN_FRONT(6) }

/** The selected picture's or shape's place in the text of a document ([inText]; [wrap] null for another one), size in mm and angle. */
data class DrawingLayout(val inText: Boolean, val wrap: DrawingWrap?, val widthMm: Double, val heightMm: Double, val angle: Int) {

    companion object {
        fun parse(json: String): DrawingLayout? {
            if (json.isEmpty() || json == "null") return null
            val root = JSONObject(json)
            return DrawingLayout(
                !root.isNull("wrap"),
                DrawingWrap.entries.firstOrNull { it.value == root.optInt("wrap", -1) },
                root.optDouble("width", 0.0), root.optDouble("height", 0.0), root.optInt("angle")
            )
        }
    }
}

/** A filter's headings: row [row], the columns [firstCol] to [lastCol]; [filtered] (from 0) hide rows. */
data class FilterRange(val row: Int, val firstCol: Int, val lastCol: Int, val filtered: Set<Int>)

/** Spreadsheets: the active sheet's filters (its own and its tables'), whether the active cell is in one ([here]) and whether one hides rows ([active]). */
data class FilterState(val here: Boolean = false, val active: Boolean = false, val ranges: List<FilterRange> = emptyList()) {

    companion object {
        internal fun parse(json: JSONObject): FilterState {
            val ranges = json.optJSONArray("ranges") ?: JSONArray()
            return FilterState(json.optBoolean("here"), json.optBoolean("active"), List(ranges.length()) { index ->
                val range = ranges.getJSONObject(index)
                val filtered = range.optJSONArray("filtered") ?: JSONArray()
                FilterRange(range.optInt("r"), range.optInt("c1"), range.optInt("c2"), List(filtered.length()) { filtered.getInt(it) }.toSet())
            })
        }
    }
}

/** A value in a filter's column; its rows are [shown] or hidden. */
data class FilterValue(val text: String, val shown: Boolean)

/** The filter of the active cell's column: its heading ([name]) and values. */
data class ColumnFilter(val name: String, val values: List<FilterValue>) {

    companion object {
        fun parse(json: String): ColumnFilter? {
            if (json.isEmpty() || json == "null") return null
            val root = JSONObject(json)
            val values = root.optJSONArray("values") ?: JSONArray()
            return ColumnFilter(root.optString("name"), List(values.length()) { index ->
                values.getJSONObject(index).let { FilterValue(it.optString("text"), it.optBoolean("shown")) }
            })
        }
    }
}
