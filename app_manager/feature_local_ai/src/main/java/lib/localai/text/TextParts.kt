package lib.localai.text

import kotlin.math.abs

/** A part of a text: from its character [start] to [end], about [tokens] for the model. */
internal data class TextRange(val start: Int, val end: Int, val tokens: Int)

/** Parts of a document that fit into the model. */
internal object TextParts {

    // At paragraphs, else at sentences, else at words
    private val borders = listOf(Regex("\n+"), Regex("(?<=[.!?…;:])\\s+"), Regex("\\s+"))

    // Of a passage, what it shares with the one before: something said there is whole in one of them
    private const val OVERLAP_MIN = 0.10
    private const val OVERLAP = 0.125
    private const val OVERLAP_MAX = 0.15

    /** Splits [text] into parts of up to [maxTokens], measured by [count]. Nothing is left out. */
    fun split(text: String, maxTokens: Int, count: (String) -> Int): List<String> =
        ranges(text, maxTokens, count).map { text.substring(it.start, it.end) }

    /** As [split], with the place of each part: only white space is between them. */
    fun ranges(text: String, maxTokens: Int, count: (String) -> Int): List<TextRange> {
        val whole = trimmed(text, 0, text.length) ?: return emptyList()
        val tokens = count(text.substring(whole.first, whole.second))
        if (tokens <= maxTokens) return listOf(TextRange(whole.first, whole.second, tokens))
        return ranges(text, whole.first, whole.second, maxTokens, count, 0)
    }

    private fun ranges(text: String, from: Int, to: Int, maxTokens: Int, count: (String) -> Int, level: Int): List<TextRange> {
        if (level == borders.size) return halves(text, from, to, maxTokens, count)
        val parts = mutableListOf<TextRange>()
        // Counting is slow: the tokens of the pieces are added up, which is at least about the whole's
        var current: TextRange? = null
        for ((start, end) in pieces(text, from, to, borders[level])) {
            val size = count(text.substring(start, end))
            if (size > maxTokens) {
                current?.let { parts += it }
                current = null
                parts += ranges(text, start, end, maxTokens, count, level + 1)
                continue
            }
            val before = current
            current = if (before != null && before.tokens + size <= maxTokens) TextRange(before.start, end, before.tokens + size) else {
                before?.let { parts += it }
                TextRange(start, end, size)
            }
        }
        current?.let { parts += it }
        return parts
    }

    private fun pieces(text: String, from: Int, to: Int, border: Regex): List<Pair<Int, Int>> {
        val pieces = mutableListOf<Pair<Int, Int>>()
        var start = from
        var match = border.find(text, from)
        while (match != null && match.range.first < to) {
            trimmed(text, start, match.range.first)?.let { pieces += it }
            start = match.range.last + 1
            match = match.next()
        }
        trimmed(text, start, to)?.let { pieces += it }
        return pieces
    }

    private fun trimmed(text: String, from: Int, to: Int): Pair<Int, Int>? {
        var start = from
        var end = to
        while (start < end && text[start].isWhitespace()) start++
        while (end > start && text[end - 1].isWhitespace()) end--
        return if (start < end) start to end else null
    }

    private fun halves(text: String, from: Int, to: Int, maxTokens: Int, count: (String) -> Int): List<TextRange> {
        val tokens = count(text.substring(from, to))
        if (to - from < 2 || tokens <= maxTokens) return listOf(TextRange(from, to, tokens))
        val middle = atCharacter(text, (from + to) / 2).let { if (it > from) it else to }
        if (middle == to) return listOf(TextRange(from, to, tokens))
        return halves(text, from, middle, maxTokens, count) + halves(text, middle, to, maxTokens, count)
    }

    // Not between the two halves of a character
    private fun atCharacter(text: String, index: Int) = if (index > 0 && index < text.length && text[index].isLowSurrogate()) index - 1 else index

    /** Parts of up to [maxTokens] that each begin with the end of the one before. */
    fun passages(text: String, maxTokens: Int, count: (String) -> Int): List<TextRange> {
        // Pieces that leave room for it
        val pieces = sentences(text, maxTokens - (maxTokens * OVERLAP_MAX).toInt(), count)
        val passages = mutableListOf<TextRange>()
        var current: TextRange? = null
        pieces.forEachIndexed { index, piece ->
            val before = current
            current = when {
                before == null -> piece
                before.tokens + piece.tokens <= maxTokens -> TextRange(before.start, piece.end, before.tokens + piece.tokens)
                else -> {
                    passages += before
                    val shared = ending(text, pieces, index, before.start, maxTokens)
                    TextRange(shared.start, piece.end, shared.tokens + piece.tokens)
                }
            }
        }
        current?.let { passages += it }
        return passages
    }

    private fun sentences(text: String, maxTokens: Int, count: (String) -> Int): List<TextRange> =
        pieces(text, 0, text.length, borders[0]).flatMap { (start, end) -> pieces(text, start, end, borders[1]) }.flatMap { (start, end) ->
            val tokens = count(text.substring(start, end))
            if (tokens <= maxTokens) listOf(TextRange(start, end, tokens)) else ranges(text, start, end, maxTokens, count, 2)
        }

    /** The last tokens before the piece at [next], from a sentence's start if one is near, else from a word's. */
    private fun ending(text: String, pieces: List<TextRange>, next: Int, from: Int, maxTokens: Int): TextRange {
        var start = pieces[next].start
        var tokens = 0
        for (index in next - 1 downTo 0) {
            val piece = pieces[index]
            if (piece.start < from) break
            if (tokens + piece.tokens <= maxTokens * OVERLAP_MAX) {
                start = piece.start
                tokens += piece.tokens
                if (tokens >= maxTokens * OVERLAP_MIN) break
                continue
            }
            val length = piece.end - piece.start
            fun tokensFrom(place: Int) = (piece.tokens * (piece.end - place) + length - 1) / length
            val place = (piece.end - length * (maxTokens * OVERLAP - tokens) / piece.tokens).toInt()
            val cut = cuts(text, piece, place).firstOrNull { tokens + tokensFrom(it) <= maxTokens * OVERLAP_MAX } ?: break
            start = cut
            tokens += tokensFrom(cut)
            break
        }
        return TextRange(start, pieces[next].start, tokens)
    }

    // Where words begin, the nearest to the [place] first; any place in a text without spaces
    private fun cuts(text: String, piece: TextRange, place: Int): List<Int> {
        val words = (piece.start + 1 until piece.end).filter { !text[it].isWhitespace() && text[it - 1].isWhitespace() }
        return words.sortedBy { abs(it - place) }.ifEmpty { listOf(place, place + 1).map { atCharacter(text, it.coerceIn(piece.start, piece.end - 1)) } }
    }

    /**
     * What [text] says about the [question]: its passages of up to [passageTokens] that match it
     * best, as many as fit into [maxTokens], in their order. Without any, the beginning.
     */
    fun about(text: String, question: String, maxTokens: Int, passageTokens: Int, count: (String) -> Int): String {
        val passages = passages(text, passageTokens, count)
        val scores = Bm25.scores(question, passages.map { text.substring(it.start, it.end) })
        // Sorting is stable: the first ones win among equals
        val ranked = passages.indices.sortedByDescending { scores[it] }.filter { scores[it] > 0 || scores.all { score -> score == 0.0 } }
        val chosen = mutableListOf<Int>()
        var tokens = 0
        for (index in ranked) {
            if (tokens + passages[index].tokens > maxTokens) continue
            tokens += passages[index].tokens
            chosen += index
        }
        val given = mutableListOf<Pair<Int, Int>>()
        for (passage in chosen.sorted().map { passages[it] }) {
            val before = given.lastOrNull()
            // Neighbors share their edges
            if (before != null && passage.start <= before.second) given[given.lastIndex] = before.first to passage.end
            else given += passage.start to passage.end
        }
        return given.joinToString("\n") { (start, end) -> text.substring(start, end) }
    }
}
