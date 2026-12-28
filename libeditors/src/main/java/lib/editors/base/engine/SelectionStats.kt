package lib.editors.base.engine

import org.json.JSONObject

/**
 * What the selected cells add up to: how many have something ([count]) and how many of those
 * [numbers]; the rest as text in the active cell's format, "" without numbers.
 */
data class SelectionStats(
    val count: Int, val numbers: Int, val sum: String, val average: String, val min: String, val max: String
) {
    companion object {
        fun parse(json: String): SelectionStats = JSONObject(json).run {
            SelectionStats(getInt("count"), getInt("numbers"), getString("sum"), getString("average"), getString("min"), getString("max"))
        }
    }
}
