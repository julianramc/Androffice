package lib.localai.text

import java.text.Normalizer

/** What is looked for in a document: the usual facts of an invoice or a contract, or of any other one. */
enum class DataKind {
    INVOICE, CONTRACT, OTHER;

    companion object {
        private val INVOICE_WORDS = listOf("factura", "invoice", "subtotal", "iva", "vat", "nit", "total a pagar", "cuenta de cobro", "amount due", "remision")
        private val CONTRACT_WORDS = listOf(
            "contrato", "contract", "clausula", "clause", "contratante", "contratista", "arrendador", "arrendatario", "las partes", "the parties", "agreement", "convenio"
        )

        /** By the words it uses, mostly where it begins. */
        fun of(text: String): DataKind {
            val plain = " " + plain(text.take(20_000)) + " "
            fun count(words: List<String>) = words.sumOf { word -> Regex("(?<=[^\\p{L}])${Regex.escape(word)}(?=[^\\p{L}])").findAll(plain).take(6).count() }
            val invoice = count(INVOICE_WORDS)
            val contract = count(CONTRACT_WORDS)
            return if (maxOf(invoice, contract) < 2) OTHER else if (invoice > contract) INVOICE else CONTRACT
        }
    }
}

/**
 * A fact the model found: what it is, and its [value]. [page]: where the document has it, from 1;
 * null if it doesn't have it so, which may be a mistake of the model.
 */
data class FoundFact(val name: String, val value: String, val page: Int?)

internal object FoundData {

    private val NOTHING = Regex("(?i)[-–—.\\s]*|n/?a|none|null|no (aparece|se indica|indica|dice|especificad[oa]|menciona(do)?)\\.?|not (given|specified|mentioned|stated|in the text)\\.?")
    private val MARKS = Regex("^\\s*(?:[-*•]|\\d{1,2}[.)])?\\s*|[*_`]+")

    /** What the lines of an [answer] ("name: value") say of the facts asked for, by their [names]. */
    fun values(answer: String, names: List<String>): Map<String, String> {
        val byName = names.associateBy { plain(it) }
        val found = linkedMapOf<String, String>()
        for (line in answer.lines()) {
            val words = line.replace(MARKS, "").trim().trim('|')
            val end = words.indexOfFirst { it == ':' || it == '|' }
            if (end <= 0) continue
            val name = byName[plain(words.substring(0, end))] ?: continue
            val value = words.substring(end + 1).trim().trim('|', '"', '“', '”').trim()
            if (!NOTHING.matches(value)) found.putIfAbsent(name, value)
        }
        return found
    }

    /** The [values] in the order of the [names], with where the [document] has them. */
    fun located(values: Map<String, String>, names: List<String>, document: PagedText): List<FoundFact> {
        val pages = List(document.pages) { squeezed(document.page(it + 1)) }
        return names.mapNotNull { name -> values[name]?.let { FoundFact(name, it, pageOf(it, pages)) } }
    }

    private fun pageOf(value: String, pages: List<String>): Int? {
        val asked = squeezed(value)
        if (asked.isEmpty()) return null
        pages.indexOfFirst { asked in it }.takeIf { it >= 0 }?.let { return it + 1 }
        // An amount written with other separators, a date with other words: its numbers, one after another
        val numbers = Regex("\\d[\\d.,]*").findAll(plain(value)).map { it.value.filter(Char::isDigit) }.filter { it.length > 1 }.toList()
        if (numbers.isNotEmpty()) return pages.indexOfFirst { page -> numbers.all { it in digits(page) } }.takeIf { it >= 0 }?.plus(1)
        // Several names or a sentence: nearly all of its words
        val words = Terms.words(value).map(Terms::root).distinct()
        if (words.size < 2) return null
        return pages.indexOfFirst { page -> page.isNotEmpty() && Terms.words(page).map(Terms::root).toSet().let { own -> words.count { it in own } >= words.size * 0.8 } }.takeIf { it >= 0 }?.plus(1)
    }

    private val SPACE = Regex("\\s+")
    private fun squeezed(text: String) = plain(text).replace(SPACE, " ").trim().trimEnd('.')
    // The numbers of a page, without what separates their digits
    private fun digits(page: String) = Regex("(?<=\\d)[.,](?=\\d)").replace(page, "")
}

private val ACCENTS = Regex("\\p{M}+")
private fun plain(text: String) = Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD).replace(ACCENTS, "").trim()
