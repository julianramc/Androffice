package lib.localai.text

/**
 * What a rewritten text changes in the one before, word by word, to see it before it takes its
 * place and to leave single changes out.
 */
internal class Revision private constructor(val pieces: List<Piece>) {

    sealed interface Piece
    data class Same(val text: String) : Piece
    data class Change(val before: String, val after: String) : Piece

    val changes: List<Change> = pieces.filterIsInstance<Change>()
    val hasChanges get() = changes.isNotEmpty()

    /** The text with the changes that are [accepted], by their number. */
    fun result(accepted: (Int) -> Boolean): String {
        var number = 0
        return pieces.joinToString("") { piece ->
            when (piece) {
                is Same -> piece.text
                is Change -> if (accepted(number++)) piece.after else piece.before
            }
        }
    }

    companion object {
        private val WORDS = Regex("[\\p{L}\\p{M}\\p{N}]+|\\s+|.", RegexOption.DOT_MATCHES_ALL)
        // With more differences than these it isn't the same text any more: it changes whole
        private const val MAX_DIFFERENCES = 2000

        fun of(before: String, after: String): Revision {
            val pieces = Pieces()
            val lines = before.split('\n').zip(after.split('\n'))
            // Line by line where there are as many: a long document has too many changes to compare at once
            if (lines.size > 1 && before.count { it == '\n' } == after.count { it == '\n' }) {
                lines.forEachIndexed { index, (old, new) ->
                    if (index > 0) pieces.same(listOf("\n"))
                    compareWords(old, new, pieces)
                }
            } else {
                compareWords(before, after, pieces)
            }
            return Revision(pieces.done())
        }

        private fun compareWords(before: String, after: String, pieces: Pieces) {
            val old = WORDS.findAll(before).map { it.value }.toList()
            val new = WORDS.findAll(after).map { it.value }.toList()
            var start = 0
            while (start < old.size && start < new.size && old[start] == new[start]) start++
            var end = 0
            while (end < old.size - start && end < new.size - start && old[old.size - 1 - end] == new[new.size - 1 - end]) end++

            pieces.same(old.subList(0, start))
            compare(old.subList(start, old.size - end), new.subList(start, new.size - end), pieces)
            pieces.same(old.subList(old.size - end, old.size))
        }

        // Myers' algorithm: the fewest words taken away and added
        private fun compare(old: List<String>, new: List<String>, pieces: Pieces) {
            val max = minOf(old.size + new.size, MAX_DIFFERENCES)
            // How far the paths with that many differences got, by diagonal
            val reached = IntArray(2 * max + 3)
            val history = ArrayList<IntArray>()
            for (differences in 0..max) {
                history += reached.copyOfRange(max + 1 - differences, max + 2 + differences)
                for (diagonal in -differences..differences step 2) {
                    val at = max + 1 + diagonal
                    var x = if (diagonal == -differences || diagonal != differences && reached[at - 1] < reached[at + 1]) reached[at + 1] else reached[at - 1] + 1
                    var y = x - diagonal
                    while (x < old.size && y < new.size && old[x] == new[y]) {
                        x++
                        y++
                    }
                    reached[at] = x
                    if (x >= old.size && y >= new.size) {
                        follow(old, new, history, pieces)
                        return
                    }
                }
            }
            pieces.removed(old)
            pieces.added(new)
        }

        private fun follow(old: List<String>, new: List<String>, history: List<IntArray>, pieces: Pieces) {
            // From the end to the start
            val steps = ArrayList<Pair<IntRange, IntRange>>()
            var x = old.size
            var y = new.size
            for (differences in history.indices.reversed()) {
                val before = history[differences]
                fun reached(diagonal: Int) = before.getOrElse(diagonal + differences) { 0 }
                val diagonal = x - y
                val from = if (diagonal == -differences || diagonal != differences && reached(diagonal - 1) < reached(diagonal + 1)) diagonal + 1 else diagonal - 1
                val fromX = if (differences == 0) 0 else reached(from)
                val fromY = if (differences == 0) 0 else fromX - from
                val changedX = if (differences == 0) 0 else if (from == diagonal - 1) fromX + 1 else fromX
                val changedY = changedX - diagonal
                steps += (changedX until x) to IntRange.EMPTY
                if (differences > 0) steps += (fromX until changedX) to (fromY until changedY)
                x = fromX
                y = fromY
            }
            steps.reversed().forEach { (olds, news) ->
                if (news === IntRange.EMPTY) pieces.same(old.slice(olds)) else {
                    pieces.removed(old.slice(olds))
                    pieces.added(new.slice(news))
                }
            }
        }
    }

    /** Puts single words together. */
    private class Pieces {
        private val pieces = ArrayList<Piece>()
        private val same = StringBuilder()
        private val before = StringBuilder()
        private val after = StringBuilder()

        fun same(words: List<String>) = words.forEach(same::append)

        fun removed(words: List<String>) = change(words, before)

        fun added(words: List<String>) = change(words, after)

        private fun change(words: List<String>, to: StringBuilder) {
            if (words.isEmpty()) return
            if (same.isNotEmpty()) {
                // Only a space since the last change: it's one, easier to read
                if ((before.isNotEmpty() || after.isNotEmpty()) && same.all { it == ' ' }) {
                    before.append(same)
                    after.append(same)
                    same.clear()
                } else {
                    flush()
                }
            }
            words.forEach(to::append)
        }

        // The last change, and what is the same after it
        private fun flush() {
            if (before.isNotEmpty() || after.isNotEmpty()) pieces += Change(before.toString(), after.toString())
            if (same.isNotEmpty()) pieces += Same(same.toString())
            before.clear()
            after.clear()
            same.clear()
        }

        fun done(): List<Piece> {
            flush()
            return pieces
        }
    }
}
