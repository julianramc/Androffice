package lib.editors.base.engine

import org.json.JSONArray
import org.json.JSONObject

/**
 * A paragraph to read aloud: [text] in UTF-16 units, with spaces for what was deleted with tracked
 * changes and U+FFFC for pictures; [label] is its number in a list, [top] and [bottom] its place on
 * its page (mm).
 */
data class SpeechBlock(val id: String, val label: String, val text: String, val top: Double, val bottom: Double) {
    companion object {
        fun parseAll(json: String): List<SpeechBlock> = JSONArray(json.ifEmpty { "[]" }).objects().map {
            SpeechBlock(it.getString("id"), it.optString("label"), it.getString("text"), it.getDouble("top"), it.getDouble("bottom"))
        }
    }
}

/** Where to start reading: the cursor or the selection's start; [id] is empty without one. */
data class SpeechStart(val page: Int, val id: String, val offset: Int) {
    companion object {
        fun parse(json: String): SpeechStart = JSONObject(json).let { SpeechStart(it.getInt("page"), it.getString("id"), it.getInt("offset")) }
    }
}

/** A row of a sheet to read aloud: the text of its filled cells, by their columns, as it is shown. */
data class SpeechRow(val row: Int, val cells: List<Pair<Int, String>>) {
    companion object {
        fun parseAll(json: String): List<SpeechRow> = JSONArray(json.ifEmpty { "[]" }).objects().map { row ->
            SpeechRow(row.getInt("row"), row.getJSONArray("cells").objects().map { it.getInt("col") to it.getString("text") })
        }
    }
}

/** The cells of the active sheet to read aloud, and the [row] to start at. */
data class SpeechRange(val c1: Int, val r1: Int, val c2: Int, val r2: Int, val row: Int) {
    companion object {
        fun parse(json: String): SpeechRange =
            JSONObject(json).let { SpeechRange(it.getInt("c1"), it.getInt("r1"), it.getInt("c2"), it.getInt("r2"), it.getInt("row")) }
    }
}

private fun JSONArray.objects(): List<JSONObject> = (0 until length()).map { getJSONObject(it) }
