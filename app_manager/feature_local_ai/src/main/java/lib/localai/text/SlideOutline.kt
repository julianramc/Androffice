package lib.localai.text

import org.json.JSONArray
import org.json.JSONObject

/** What the slides of a presentation say: its [title], and each slide's title and points. */
data class SlideOutline(val title: String, val slides: List<Slide>) {

    data class Point(val text: String, val level: Int = 0)
    data class Slide(val title: String, val points: List<Point>)

    /** For the presentation editor (eoEngine.addOutline). */
    fun toJson(): String = JSONObject().put("title", title).put("slides", JSONArray(slides.map { slide ->
        JSONObject().put("title", slide.title).put("points", JSONArray(slide.points.map { JSONObject().put("text", it.text).put("level", it.level) }))
    })).toString()

    companion object {
        private const val MOST_SLIDES = 20
        private const val MOST_POINTS = 8
        private const val MOST_LEVELS = 2
        // "Slide 3: ...", which models write by themselves
        private val NUMBERED = Regex("(?i)^(?:slide|diapositiva|folie|diapo)\\s*\\d+\\s*[:.–-]?\\s*")

        /** From an answer written with marks: "# title", "## slide", "- point". Null without slides. */
        fun of(answer: String): SlideOutline? {
            var title = ""
            val slides = mutableListOf<Pair<String, MutableList<Point>>>()
            val blocks = Markdown.blocks(answer)
            val hasLevels = blocks.filterIsInstance<Markdown.Block.Heading>().map { it.level }.distinct().size > 1
            for (block in blocks) {
                when (block) {
                    is Markdown.Block.Heading -> {
                        val words = block.spans.words()
                        // The first one is the presentation's, unless the slides' are the same
                        if (title.isEmpty() && slides.isEmpty() && (block.level == 1 && hasLevels) && !NUMBERED.containsMatchIn(words)) title = words
                        else slides += words.replace(NUMBERED, "").ifEmpty { words } to mutableListOf()
                    }
                    is Markdown.Block.Item -> {
                        val words = block.spans.words()
                        if (slides.isEmpty()) slides += title to mutableListOf()
                        slides.last().second += Point(words, block.level.coerceAtMost(MOST_LEVELS))
                    }
                    is Markdown.Block.Paragraph -> {
                        val words = block.spans.words()
                        // Bold words alone are a title too
                        if (block.spans.all { it.bold } || NUMBERED.containsMatchIn(words)) slides += words.replace(NUMBERED, "").trimEnd(':') to mutableListOf()
                        else slides.lastOrNull()?.second?.add(Point(words))
                    }
                    else -> Unit
                }
            }
            val whole = slides.filter { (name, points) -> name.isNotBlank() || points.isNotEmpty() }.take(MOST_SLIDES).map { (name, points) ->
                Slide(name.trim(), points.filter { it.text.isNotBlank() }.take(MOST_POINTS).map { it.copy(text = it.text.trim()) })
            }
            if (whole.none { it.points.isNotEmpty() }) return null
            return SlideOutline(title.trim().ifEmpty { whole.first().title }, whole)
        }

        private fun List<Markdown.Span>.words() = joinToString("") { it.text }.trim()
    }
}
