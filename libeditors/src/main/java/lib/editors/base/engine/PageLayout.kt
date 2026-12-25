package lib.editors.base.engine

import org.json.JSONArray
import org.json.JSONObject

/** The parts of a table that its style formats apart, with the names of sdkjs' CTableLook. */
enum class TablePart(val key: String) {
    HEADER_ROW("FirstRow"), TOTAL_ROW("LastRow"), BANDED_ROWS("BandHor"),
    FIRST_COLUMN("FirstCol"), LAST_COLUMN("LastCol"), BANDED_COLUMNS("BandVer")
}

/**
 * The table at the cursor and its selected cells ([EditorDocument.tableLayout]): width and height
 * in mm, null where they differ (or can't be set); [repeatsHeader] null where the selected rows
 * can't be repeated on each page.
 */
data class TableLayout(
    val columnWidthMm: Double? = null, val rowHeightMm: Double? = null, val repeatsHeader: Boolean? = null,
    val canSplit: Boolean = false, val parts: Set<TablePart> = emptySet()
) {
    companion object {
        fun parse(json: String): TableLayout? {
            if (json.isEmpty() || json == "null") return null
            val root = JSONObject(json)
            val look = root.optJSONObject("look")
            return TableLayout(
                root.optDouble("columnWidth").takeUnless { it.isNaN() }, root.optDouble("rowHeight").takeUnless { it.isNaN() },
                if (root.isNull("headerRow")) null else root.optBoolean("headerRow"),
                root.optBoolean("canSplit"), TablePart.entries.filter { look?.optBoolean(it.key) == true }.toSet()
            )
        }
    }
}

/** Where the borders of the table at the cursor are on its [page], in mm: [columns] of the cursor's row, [rows] of those on the page. */
data class TableBorders(val page: Int, val columns: List<Double>, val rows: List<Double>) {
    companion object {
        internal fun parse(json: JSONObject) = TableBorders(json.optInt("page"), numbers(json.optJSONArray("columns")), numbers(json.optJSONArray("rows")))
            .takeIf { it.columns.size > 1 && it.rows.size > 1 }

        private fun numbers(array: JSONArray?) = List(array?.length() ?: 0) { array!!.getDouble(it) }
    }
}

/** What a paragraph style is like in the whole document: the text's, and the paragraph's spacing in mm (see [EditorDocument.setLineSpacing]). */
data class StyleFormat(
    val font: String = "", val size: Double = 0.0, val bold: Boolean = false, val italic: Boolean = false, val underline: Boolean = false,
    val color: String = "", val align: Alignment = Alignment.LEFT, val lineRule: Int = 1, val line: Double = 1.0,
    val beforeMm: Double = 0.0, val afterMm: Double = 0.0
) {
    /** The engine's names for what is not as in [old]; it changes only that. */
    fun changesFrom(old: StyleFormat): JSONObject = JSONObject().apply {
        if (font != old.font) put("font", font)
        if (size != old.size) put("size", size)
        if (bold != old.bold) put("bold", bold)
        if (italic != old.italic) put("italic", italic)
        if (underline != old.underline) put("underline", underline)
        if (color != old.color) put("color", color)
        if (align != old.align) put("align", align.value)
        if (line != old.line || lineRule != old.lineRule) put("lineRule", lineRule).put("line", line)
        if (beforeMm != old.beforeMm) put("before", beforeMm)
        if (afterMm != old.afterMm) put("after", afterMm)
    }

    companion object {
        fun parse(json: String): StyleFormat? {
            if (json.isEmpty() || json == "null") return null
            val root = JSONObject(json)
            return StyleFormat(
                root.optString("font"), root.optDouble("size", 0.0), root.optBoolean("bold"), root.optBoolean("italic"), root.optBoolean("underline"),
                root.optString("color"), Alignment.of(root.optInt("align", 1)) ?: Alignment.LEFT, root.optInt("lineRule", 1), root.optDouble("line", 1.0),
                root.optDouble("before", 0.0), root.optDouble("after", 0.0)
            )
        }
    }
}

/** Where a tab stops, in mm from the text's left side; [type] is Asc.c_oAscTabType's. */
data class TabStop(val atMm: Double, val type: Int) {
    companion object {
        const val CENTER = 1
        const val DECIMAL = 3
        const val RIGHT = 7
        const val LEFT = 8
    }
}

/**
 * The page with the cursor ([EditorDocument.ruler]), in mm from its left (top) edge: its size, the
 * [left] and [right] sides of the text at the cursor (of the page's, a column's or a cell's), the
 * page's margins; then the paragraph's indents from those sides ([first] line from [indentLeft])
 * and its [tabs]; without any, text stops [everyTabMm].
 */
data class PageRuler(
    val page: Int, val width: Double, val height: Double,
    val left: Double, val right: Double, val top: Double, val bottom: Double,
    val pageLeft: Double, val pageRight: Double,
    val indentLeft: Double, val indentRight: Double, val first: Double,
    val tabs: List<TabStop>, val everyTabMm: Double
) {
    companion object {
        fun parse(json: String): PageRuler? {
            if (json.isEmpty() || json == "null") return null
            val root = JSONObject(json)
            fun mm(name: String) = root.optDouble(name, 0.0)
            val tabs = root.optJSONArray("tabs") ?: JSONArray()
            return PageRuler(
                root.optInt("page"), mm("width"), mm("height"), mm("left"), mm("right"), mm("top"), mm("bottom"), mm("pageLeft"), mm("pageRight"),
                mm("indentLeft"), mm("indentRight"), mm("first"),
                List(tabs.length()) { index -> tabs.getJSONObject(index).let { TabStop(it.optDouble("at"), it.optInt("type")) } }.sortedBy { it.atMm },
                mm("everyTab")
            )
        }
    }
}
