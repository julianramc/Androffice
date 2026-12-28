package lib.editors.base.engine

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SheetDataTest {

    @Test
    fun `reads a filter's condition`() {
        assertNull(FilterCondition.parse("null"))
        val empty = FilterCondition.parse("""{"kind":"date","and":true,"first":null,"second":null,"top":null,"dynamic":null}""")!!
        assertEquals(FilterCondition.Kind.DATE, empty.kind)
        assertTrue(empty.isEmpty)
        val both = FilterCondition.parse(
            """{"kind":"number","and":false,"first":{"op":"greaterEqual","value":"20"},"second":{"op":"less","value":"5"},"top":null,"dynamic":null}"""
        )
        assertEquals(
            FilterCondition(
                FilterCondition.Kind.NUMBER, false, FilterCondition.Test(Comparison.GREATER_OR_EQUAL, "20"), FilterCondition.Test(Comparison.LESS, "5")
            ), both
        )
        assertEquals(FilterCondition.Top(3, percent = true), FilterCondition.parse("""{"kind":"text","top":{"count":3,"percent":true,"bottom":false}}""")!!.top)
        assertEquals("today", FilterCondition.parse("""{"kind":"date","dynamic":"today"}""")!!.dynamic)
    }

    @Test
    fun `gives the engine only what a condition has`() {
        val json = JSONObject(FilterCondition(first = FilterCondition.Test(Comparison.CONTAINS, "a \"b\"")).toJson())
        assertEquals("a \"b\"", json.getJSONObject("first").getString("value"))
        assertEquals("contains", json.getJSONObject("first").getString("op"))
        assertFalse(json.has("second") || json.has("top") || json.has("dynamic"))
        assertTrue(JSONObject(FilterCondition(top = FilterCondition.Top(5, bottom = true)).toJson()).getJSONObject("top").getBoolean("bottom"))
    }

    @Test
    fun `limits go to the engine and back`() {
        val limits = CellLimits(
            CellLimits.Type.LIST, Comparison.BETWEEN, values = listOf("Yes", "No"), blank = false,
            prompt = CellNote("Answer", "Choose one"), error = CellNote("", "Only these")
        )
        val json = JSONObject(limits.toJson())
        assertEquals("""["Yes","No"]""", json.getJSONArray("values").toString())
        assertEquals("Choose one", json.getString("promptText"))
        assertEquals(limits, CellLimits.parse(limits.toJson()))
        assertTrue(CellLimits.parse("""{"type":"none","mixed":true}""").mixed)
    }

    @Test
    fun `reads formats by value`() {
        val rules = CellRule.parse(
            """[{"id":"7","type":"cellIs","range":"C2:C6","op":"greater","value1":"=25","fill":"FFC7CE","color":"9C0006","above":true,"scale":[],"icons":-1},
            {"id":"8","type":"colorScale","op":"","scale":["F8696B","63BE7B"],"icons":-1},{"id":"9","type":"iconSet","icons":4},{"id":"10","type":"new"}]"""
        )
        assertEquals(CellRule(CellRule.Type.COMPARE, "7", "C2:C6", Comparison.GREATER, "=25", fill = "FFC7CE", color = "9C0006"), rules[0])
        assertEquals("from the highest value", listOf("63BE7B", "F8696B"), rules[1].scale)
        assertEquals(4, rules[2].icons)
        assertEquals(CellRule.Type.OTHER, rules[3].type)
        assertEquals("top10", JSONObject(CellRule(CellRule.Type.TOP, rank = 3).toJson()).getString("type"))
    }

    @Test
    fun `reads the presets`() {
        val presets = RulePresets.parse("""{"bars":[{"color":"638EC6","gradient":true}],"scales":[["63BE7B","FFEB84"]],"icons":[3,5]}""")
        assertEquals(RulePresets(listOf(RulePresets.Bar("638EC6", true)), listOf(listOf("63BE7B", "FFEB84")), listOf(3, 5)), presets)
    }

    @Test
    fun `reads pivot tables and their data`() {
        assertNull(PivotData.parse("null"))
        val source = PivotData.parse("""{"range":"Sheet1!${'$'}A${'$'}1:${'$'}C${'$'}6","fields":[{"name":"City","number":false},{"name":"Sales","number":true}]}""")!!
        assertEquals(listOf(PivotData.Field("City"), PivotData.Field("Sales", true)), source.fields)
        assertNull(source.layout)
        val layout = PivotLayout(listOf(0), listOf(2), emptyList(), listOf(PivotLayout.Value(1, PivotFunction.AVERAGE, "Mean")))
        val json = JSONObject(layout.toJson()).put("range", "").put("fields", org.json.JSONArray())
        assertEquals(layout, PivotData.parse(json.toString())!!.layout)
    }

    @Test
    fun `reads functions and the region`() {
        val groups = FunctionGroup.parse("""[{"group":"Mathematic","functions":[{"name":"SUMA","english":"SUM"}]}]""")
        assertEquals(listOf(FunctionGroup("Mathematic", listOf(FunctionGroup.Function("SUMA", "SUM")))), groups)
        assertEquals(SheetRegion(",", ";"), SheetRegion.parse("""{"decimal":",","separator":";","functions":true}"""))
    }
}
