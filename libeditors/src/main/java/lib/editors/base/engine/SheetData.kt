package lib.editors.base.engine

import org.json.JSONArray
import org.json.JSONObject

/** How a value is compared, in filters, limits and formats by value; [key] is the engine's name. */
enum class Comparison(val key: String) {
    EQUALS("equals"), NOT_EQUALS("notEquals"), GREATER("greater"), GREATER_OR_EQUAL("greaterEqual"), LESS("less"), LESS_OR_EQUAL("lessEqual"),
    BETWEEN("between"), NOT_BETWEEN("notBetween"),
    CONTAINS("contains"), NOT_CONTAINS("notContains"), BEGINS("begins"), NOT_BEGINS("notBegins"), ENDS("ends"), NOT_ENDS("notEnds");

    companion object {
        fun of(key: String?): Comparison? = entries.firstOrNull { it.key == key }
    }
}

/** A column's filter by condition: [first] (and or or [second]), the [top] ones, or [dynamic] ("aboveAverage", "thisMonth", ...). */
data class FilterCondition(
    val kind: Kind = Kind.TEXT,
    val and: Boolean = true,
    val first: Test? = null,
    val second: Test? = null,
    val top: Top? = null,
    val dynamic: String? = null
) {
    /** What the column mostly has. */
    enum class Kind { TEXT, NUMBER, DATE }

    data class Test(val comparison: Comparison, val value: String)

    data class Top(val count: Int, val percent: Boolean = false, val bottom: Boolean = false)

    val isEmpty get() = first == null && top == null && dynamic == null

    fun toJson(): String = JSONObject().apply {
        put("and", and)
        fun test(test: Test?) = test?.let { JSONObject().put("op", it.comparison.key).put("value", it.value) }
        test(first)?.let { put("first", it) }
        test(second)?.let { put("second", it) }
        top?.let { put("top", JSONObject().put("count", it.count).put("percent", it.percent).put("bottom", it.bottom)) }
        dynamic?.let { put("dynamic", it) }
    }.toString()

    companion object {
        fun parse(text: String): FilterCondition? {
            val json = if (text == "null") return null else JSONObject(text)
            fun test(name: String) = json.optJSONObject(name)?.let { Test(Comparison.of(it.optString("op")) ?: Comparison.EQUALS, it.optString("value")) }
            return FilterCondition(
                when (json.optString("kind")) {
                    "number" -> Kind.NUMBER
                    "date" -> Kind.DATE
                    else -> Kind.TEXT
                },
                json.optBoolean("and", true), test("first"), test("second"),
                json.optJSONObject("top")?.let { Top(it.optInt("count"), it.optBoolean("percent"), it.optBoolean("bottom")) },
                if (json.isNull("dynamic")) null else json.optString("dynamic").ifEmpty { null }
            )
        }
    }
}

/** A title and a text about a cell: the message it shows, or why it refused what was typed. */
data class CellNote(val title: String, val text: String) {
    companion object {
        fun parse(json: JSONObject?): CellNote? = json?.let { CellNote(it.optString("title"), it.optString("text")) }
    }
}

/**
 * What cells take: a list ([values] typed, or the cells of [value1], "=$A$1:$A$9"), numbers, dates,
 * texts of a length, or what a formula says. [mixed]: the selected cells don't have the same.
 */
data class CellLimits(
    val type: Type = Type.NONE,
    val comparison: Comparison = Comparison.BETWEEN,
    val value1: String = "",
    val value2: String = "",
    val values: List<String> = emptyList(),
    val blank: Boolean = true,
    val prompt: CellNote = CellNote("", ""),
    val error: CellNote = CellNote("", ""),
    val mixed: Boolean = false
) {
    enum class Type(val key: String) {
        NONE("none"), LIST("list"), WHOLE("whole"), DECIMAL("decimal"), DATE("date"), TIME("time"), LENGTH("length"), CUSTOM("custom")
    }

    fun toJson(): String = JSONObject().apply {
        put("type", type.key)
        put("op", comparison.key)
        put("value1", value1)
        put("value2", value2)
        put("values", JSONArray(values))
        put("blank", blank)
        put("prompt", prompt.title)
        put("promptText", prompt.text)
        put("error", error.title)
        put("errorText", error.text)
    }.toString()

    companion object {
        fun parse(text: String): CellLimits = JSONObject(text).run {
            CellLimits(
                Type.entries.firstOrNull { it.key == optString("type") } ?: Type.NONE,
                Comparison.of(optString("op")) ?: Comparison.BETWEEN,
                optString("value1"), optString("value2"), strings(optJSONArray("values")), optBoolean("blank", true),
                CellNote(optString("prompt"), optString("promptText")), CellNote(optString("error"), optString("errorText")),
                optBoolean("mixed")
            )
        }
    }
}

/** A format by value. Colors as "RRGGBB" ("" for none); [scale] from the highest value; [icons] an icon set of sdkjs or -1. */
data class CellRule(
    val type: Type,
    val id: String = "",
    val range: String = "",
    val comparison: Comparison? = null,
    val value1: String = "",
    val value2: String = "",
    val text: String = "",
    val rank: Int = 0,
    val percent: Boolean = false,
    val bottom: Boolean = false,
    val above: Boolean = true,
    val period: String = "",
    val fill: String = "",
    val color: String = "",
    val bold: Boolean = false,
    val scale: List<String> = emptyList(),
    val bar: String = "",
    val icons: Int = -1
) {
    /** sdkjs' names. */
    enum class Type(val key: String) {
        COMPARE("cellIs"), FORMULA("expression"), CONTAINS("containsText"), NOT_CONTAINS("notContainsText"), BEGINS("beginsWith"), ENDS("endsWith"),
        TOP("top10"), AVERAGE("aboveAverage"), PERIOD("timePeriod"), DUPLICATE("duplicateValues"), UNIQUE("uniqueValues"),
        BLANK("containsBlanks"), NOT_BLANK("notContainsBlanks"), ERROR("containsErrors"), NOT_ERROR("notContainsErrors"),
        SCALE("colorScale"), BAR("dataBar"), ICONS("iconSet"), OTHER("")
    }

    fun toJson(): String = JSONObject().apply {
        put("type", type.key)
        comparison?.let { put("op", it.key) }
        put("value1", value1)
        put("value2", value2)
        put("text", text)
        put("rank", rank)
        put("percent", percent)
        put("bottom", bottom)
        put("above", above)
        put("period", period)
        put("fill", fill)
        put("color", color)
        put("bold", bold)
    }.toString()

    companion object {
        fun parse(text: String): List<CellRule> = objects(JSONArray(text)) {
            CellRule(
                Type.entries.firstOrNull { type -> type.key == it.optString("type") } ?: Type.OTHER,
                it.optString("id"), it.optString("range"), Comparison.of(it.optString("op")), it.optString("value1"), it.optString("value2"),
                it.optString("text"), it.optInt("rank"), it.optBoolean("percent"), it.optBoolean("bottom"), it.optBoolean("above", true),
                it.optString("period"), it.optString("fill"), it.optString("color"), it.optBoolean("bold"),
                strings(it.optJSONArray("scale")).reversed(), it.optString("bar"), it.optInt("icons", -1)
            )
        }
    }
}

/** sdkjs' formats by value to choose from: data bars, color scales (from the highest value) and icon sets (how many icons each has). */
data class RulePresets(val bars: List<Bar>, val scales: List<List<String>>, val icons: List<Int>) {

    data class Bar(val color: String, val gradient: Boolean)

    companion object {
        fun parse(text: String): RulePresets = JSONObject(text).run {
            val scales = getJSONArray("scales")
            val icons = getJSONArray("icons")
            RulePresets(
                objects(getJSONArray("bars")) { Bar(it.getString("color"), it.getBoolean("gradient")) },
                (0 until scales.length()).map { strings(scales.getJSONArray(it)) },
                (0 until icons.length()).map { icons.getInt(it) }
            )
        }
    }
}

/** What a pivot table does with the values of a field; [key] is sdkjs' name. */
enum class PivotFunction(val key: String) {
    SUM("Sum"), COUNT("Count"), AVERAGE("Average"), MAX("Max"), MIN("Min"), PRODUCT("Product"), COUNT_NUMBERS("CountNums"), DEVIATION("StdDev"), VARIANCE("Var");

    companion object {
        fun of(key: String): PivotFunction = entries.firstOrNull { it.key == key } ?: SUM
    }
}

/** Which fields (by index) a pivot table has where. */
data class PivotLayout(
    val rows: List<Int> = emptyList(),
    val columns: List<Int> = emptyList(),
    val filters: List<Int> = emptyList(),
    val values: List<Value> = emptyList()
) {
    data class Value(val field: Int, val function: PivotFunction, val name: String = "")

    fun toJson(): String = JSONObject().apply {
        put("rows", JSONArray(rows))
        put("columns", JSONArray(columns))
        put("filters", JSONArray(filters))
        put("values", JSONArray(values.map { JSONObject().put("field", it.field).put("function", it.function.key).put("name", it.name) }))
    }.toString()
}

/** The data a pivot table sums up (its cells and their headings), and a pivot table's [layout] if there is one. */
data class PivotData(val range: String, val fields: List<Field>, val layout: PivotLayout? = null) {

    data class Field(val name: String, val isNumber: Boolean = false)

    companion object {
        fun parse(text: String): PivotData? {
            val json = if (text == "null") return null else JSONObject(text)
            fun indexes(name: String) = json.optJSONArray(name)?.let { array -> (0 until array.length()).map { array.getInt(it) } }.orEmpty()
            return PivotData(
                json.optString("range"),
                objects(json.getJSONArray("fields")) { Field(it.optString("name"), it.optBoolean("number")) },
                json.optJSONArray("values")?.let { values ->
                    PivotLayout(
                        indexes("rows"), indexes("columns"), indexes("filters"),
                        objects(values) { PivotLayout.Value(it.getInt("field"), PivotFunction.of(it.optString("function")), it.optString("name")) }
                    )
                }
            )
        }
    }
}

/** Functions of one of sdkjs' groups ("Mathematic", ...), each by the name to type and its English one. */
data class FunctionGroup(val group: String, val functions: List<Function>) {

    data class Function(val name: String, val english: String)

    companion object {
        fun parse(text: String): List<FunctionGroup> = objects(JSONArray(text)) { group ->
            FunctionGroup(group.optString("group"), objects(group.getJSONArray("functions")) { Function(it.getString("name"), it.getString("english")) })
        }
    }
}

/** How the region writes numbers and formulas: the [decimal] sign and what is between a function's arguments. */
data class SheetRegion(val decimal: String = ".", val separator: String = ",") {
    companion object {
        fun parse(text: String): SheetRegion = JSONObject(text).run { SheetRegion(optString("decimal", "."), optString("separator", ",")) }
    }
}

private fun strings(array: JSONArray?): List<String> = array?.let { (0 until it.length()).map { index -> it.getString(index) } }.orEmpty()

private fun <T> objects(array: JSONArray, read: (JSONObject) -> T): List<T> = (0 until array.length()).map { read(array.getJSONObject(it)) }
