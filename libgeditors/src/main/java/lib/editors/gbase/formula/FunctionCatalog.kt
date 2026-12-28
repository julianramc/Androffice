package lib.editors.gbase.formula

import lib.editors.base.engine.FunctionGroup
import lib.editors.gbase.command.wordsOf

/** The functions of spreadsheets by their groups, with the [help] there is by their English names. */
class FunctionCatalog(private val from: List<FunctionGroup> = emptyList(), private val help: Map<String, FunctionHelp> = emptyMap()) {

    /** [name]: what is typed, in the user's language. */
    class Entry(val name: String, val english: String, val help: FunctionHelp?) {
        internal val words = wordsOf("$name $english ${help?.text.orEmpty()}")
    }

    private val all: List<Entry> = from.flatMap { it.functions }.distinctBy { it.english }.map { Entry(it.name, it.english, help[it.english]) }.sortedBy { it.name }
    private val byName: Map<String, Entry> = all.associateBy { it.english } + all.associateBy { it.name }

    val groups: List<String> get() = from.map { it.group }

    fun inGroup(group: String): List<Entry> =
        from.firstOrNull { it.group == group }?.functions.orEmpty().mapNotNull { byName[it.name] }.sortedBy { it.name }

    /** By its name in the user's language or in English. */
    fun of(name: String): Entry? = byName[name.uppercase()]

    /** Those whose name begins with what is typed, in the user's language before those in English. */
    fun starting(prefix: String): List<Entry> {
        val typed = prefix.uppercase()
        if (typed.isEmpty()) return emptyList()
        val own = all.filter { it.name.startsWith(typed) }.sortedBy { it.name != typed }
        return own + all.filter { it.english.startsWith(typed) && it !in own }
    }

    /** By their names or what they do; all of them if nothing is typed. */
    fun search(query: String): List<Entry> {
        val typed = wordsOf(query)
        if (typed.isEmpty()) return all
        val named = starting(query.trim())
        return named + all.filter { entry -> entry !in named && typed.all { word -> entry.words.any { it.startsWith(word) } } }
    }
}
