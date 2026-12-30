package lib.editors.gbase.nav

import org.json.JSONArray
import org.json.JSONObject

/** Slides as someone writes them down: a line for each title, and its points under it with a dash or further in. */
data class TypedOutline(val slides: List<Slide>) {

    data class Slide(val title: String, val points: List<Pair<String, Int>>)

    /** For EditorDocument.addOutline. */
    fun toJson(): String = JSONObject().put("title", slides.first().title).put("slides", JSONArray(slides.map { slide ->
        JSONObject().put("title", slide.title).put("points", JSONArray(slide.points.map { (text, level) -> JSONObject().put("text", text).put("level", level) }))
    })).toString()

    companion object {
        private val MARK = Regex("^(?:[-*•–]|\\d+[.)])\\s+")
        private val TITLE = Regex("^#+\\s+")
        private const val TAB = "    "

        /** Null if [text] has no points: then it is something else. */
        fun of(text: String): TypedOutline? {
            val slides = mutableListOf<Pair<String, MutableList<Pair<String, Int>>>>()
            for (line in text.lines()) {
                val words = line.trim()
                if (words.isEmpty()) continue
                val indent = line.replace("\t", TAB).takeWhile { it == ' ' }.length
                val isMarked = MARK.containsMatchIn(words)
                if (!isMarked && indent == 0 || TITLE.containsMatchIn(words)) {
                    slides += words.replace(TITLE, "") to mutableListOf()
                } else {
                    if (slides.isEmpty()) slides += "" to mutableListOf()
                    slides.last().second += words.replace(MARK, "") to if (isMarked && indent > 0) 1 else 0
                }
            }
            if (slides.all { it.second.isEmpty() }) return null
            return TypedOutline(slides.map { (title, points) -> Slide(title, points) })
        }
    }
}
