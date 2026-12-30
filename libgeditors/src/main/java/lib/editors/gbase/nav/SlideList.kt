package lib.editors.gbase.nav

/** Where a slide goes to be one further up, or down; null at the ends. */
fun slideAbove(index: Int): Int? = (index - 1).takeIf { it >= 0 }

fun slideBelow(index: Int, count: Int): Int? = (index + 1).takeIf { it < count }

/** The notes of [slide] while they are written: the presentation gets them once, if they changed. */
data class NotesDraft(val slide: Int, private val before: String) {

    /** What to write to the slide, or null. */
    fun changed(now: String): String? = now.takeIf { it.lines() != before.lines() }

    /** After [now] was written. */
    fun kept(now: String) = copy(before = now)

    // The engine ends the last line too
    private fun String.lines() = replace("\r\n", "\n").replace('\r', '\n').trimEnd('\n')
}

private const val LONGEST_TOPIC = 300

/** Whether [text] only names what slides are to be about; otherwise they are made of what it says. */
fun isTopic(text: String): Boolean = text.trim().let { it.isNotEmpty() && '\n' !in it && it.length <= LONGEST_TOPIC }
