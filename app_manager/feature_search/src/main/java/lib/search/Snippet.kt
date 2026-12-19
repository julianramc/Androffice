package lib.search

/** A short part of a document around what was found, and where the words found are in it. */
data class Snippet(val text: String, val marks: List<Pair<Int, Int>>) {

    companion object {

        /** Around the first of [words] (folded) in [text], [around] characters to each side. */
        fun of(text: String, words: List<String>, around: Int = 80): Snippet {
            val composed = Folding.compose(text)
            val folded = Folding.fold(composed)
            val found = words.filter { it.isNotEmpty() }.flatMap { word -> starts(folded, word).map { it to it + word.length } }.sortedBy { it.first }
            val first = found.firstOrNull()
            var start = if (first == null) 0 else maxOf(0, first.first - around)
            var end = minOf(composed.length, (first?.second ?: 0) + around)
            // Whole words at the ends
            if (start > 0 && !composed[start - 1].isWhitespace()) {
                val space = composed.indexOfFirst(start) { it.isWhitespace() }
                if (space >= 0 && (first == null || space < first.first)) start = space + 1
            }
            if (end < composed.length && !composed[end].isWhitespace()) {
                val space = composed.lastIndexOfBefore(end) { it.isWhitespace() }
                if (space > start && (first == null || space >= first.second)) end = space
            }
            val prefix = if (start > 0) "…" else ""
            val suffix = if (end < composed.length) "…" else ""
            val part = composed.substring(start, end).map { if (it == '\n' || it == '\t' || it == '\r') ' ' else it }.joinToString("")
            val marks = found.filter { it.first >= start && it.second <= end }
                .map { it.first - start + prefix.length to it.second - start + prefix.length }
            return Snippet(prefix + part + suffix, marks)
        }

        // Where [word] starts a word of [folded]
        private fun starts(folded: String, word: String): List<Int> {
            val result = mutableListOf<Int>()
            var index = folded.indexOf(word)
            while (index >= 0) {
                if (index == 0 || !folded[index - 1].isLetterOrDigit()) result += index
                index = folded.indexOf(word, index + 1)
            }
            return result
        }

        private fun String.indexOfFirst(from: Int, predicate: (Char) -> Boolean): Int {
            for (index in from until length) if (predicate(this[index])) return index
            return -1
        }

        private fun String.lastIndexOfBefore(before: Int, predicate: (Char) -> Boolean): Int {
            for (index in before - 1 downTo 0) if (predicate(this[index])) return index
            return -1
        }
    }
}
