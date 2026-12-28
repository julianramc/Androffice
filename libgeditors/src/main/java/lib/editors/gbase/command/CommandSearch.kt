package lib.editors.gbase.command

import java.text.Normalizer

/** Something the editor does: its [label] and the [group] it is in, and other [words] people call it. */
class Command(val label: String, val group: String, words: String, val run: () -> Unit = {}, val icon: Any? = null) {
    internal val name = wordsOf(label)
    internal val others = wordsOf(words)
}

/**
 * The commands for what was typed, the best first: each of its words begins one of the command's
 * name or other words, with a mistake in the longer ones. The [recent] ones (labels, the last
 * first) go before others that fit as well.
 */
fun searchCommands(query: String, commands: List<Command>, recent: List<String> = emptyList()): List<Command> {
    val all = commands.distinctBy { it.label }
    val used = recent.withIndex().associate { it.value to it.index }
    val typed = wordsOf(query)
    if (typed.isEmpty()) return all.sortedBy { used[it.label] ?: Int.MAX_VALUE }
    return all.mapNotNull { command ->
        val worst = typed.map { word -> score(word, command, isFirst = word === typed.first()) ?: return@mapNotNull null }
        command to worst.sum().toDouble() / typed.size
    }.sortedWith(compareBy({ (command, score) -> if (command.label in used) score - USED else score }, { used[it.first.label] ?: Int.MAX_VALUE }, { it.first.name.size }))
        .map { it.first }
}

// How far a word is from the command: 0 its name begins with it
private fun score(word: String, command: Command, isFirst: Boolean): Int? = when {
    isFirst && command.name.firstOrNull()?.startsWith(word) == true -> 0
    command.name.any { it.startsWith(word) } -> 1
    command.others.any { it.startsWith(word) } -> 2
    word.length >= FORGIVING && command.name.any { isAlmost(word, it) } -> 3
    word.length >= FORGIVING && command.others.any { isAlmost(word, it) } -> 4
    else -> null
}

private const val FORGIVING = 5
private const val USED = 1.5

// The word begins as the typed one, but for one letter more, less or another
private fun isAlmost(typed: String, word: String): Boolean {
    var row = IntArray(word.length + 1) { it }
    for (i in 1..typed.length) {
        val next = IntArray(word.length + 1)
        next[0] = i
        for (j in 1..word.length) {
            next[j] = minOf(row[j] + 1, next[j - 1] + 1, row[j - 1] + if (typed[i - 1] == word[j - 1]) 0 else 1)
        }
        row = next
    }
    // The end of the word may not be typed yet
    return row.min() <= 1
}

private val ACCENTS = Regex("\\p{M}+")
private val NO_LETTERS = Regex("[^\\p{L}\\p{N}]+")

internal fun wordsOf(text: String): List<String> =
    Normalizer.normalize(text, Normalizer.Form.NFD).replace(ACCENTS, "").lowercase().split(NO_LETTERS).filter { it.isNotEmpty() }
