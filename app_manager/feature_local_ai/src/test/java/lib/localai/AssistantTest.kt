package lib.localai

import kotlinx.coroutines.test.runTest
import lib.localai.text.Assistant
import lib.localai.text.TextGenerator
import lib.localai.text.Tone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AssistantTest {

    private class Generator(override val maxTokens: Int = 1000, val answer: (String) -> String) : TextGenerator {
        val prompts = mutableListOf<String>()
        override fun countTokens(text: String) = text.split(Regex("\\s+")).count { it.isNotEmpty() }
        override suspend fun generate(system: String, prompt: String, onText: (String) -> Unit): String {
            assertTrue("too long: ${countTokens(system + prompt)}", countTokens("$system $prompt") < maxTokens)
            prompts += prompt
            return answer(prompt).also(onText)
        }
    }

    private val long = (1..3000).joinToString(" ") { if (it % 10 == 0) "word$it." else "word$it" }

    @Test
    fun `a short text is summarized at once`() = runTest {
        val generator = Generator { "short" }
        assertEquals("short", Assistant(generator, "Spanish").summarize("Some text.") { _, _, _ -> })
        assertEquals(1, generator.prompts.size)
        assertTrue("Some text." in generator.prompts.single())
    }

    @Test
    fun `a long text is summarized in parts and then as a whole`() = runTest {
        val generator = Generator { if ("word" in it) "part" else "all" }
        assertEquals("all", Assistant(generator, "Spanish").summarize(long) { _, _, _ -> })
        assertTrue(generator.prompts.size > 2)
        assertTrue("word3000" in generator.prompts[generator.prompts.size - 2])
    }

    @Test
    fun `summaries that don't get shorter end too`() = runTest {
        val generator = Generator { prompt -> prompt.split(" ").take(300).joinToString(" ") }
        assertTrue(Assistant(generator, "Spanish").summarize(long) { _, _, _ -> }.isNotEmpty())
    }

    @Test
    fun `an answer gets the parts about the question`() = runTest {
        val generator = Generator { "42" }
        val text = "$long\nThe password is elephant."
        assertEquals("42", Assistant(generator, "Spanish").answer(text, "Which password?") { _, _, _ -> })
        assertTrue("elephant" in generator.prompts.single() && "Which password?" in generator.prompts.single())
    }

    @Test
    fun `all of a text is corrected and translated, with the progress`() = runTest {
        val generator = Generator { "ok" }
        val progress = mutableListOf<Triple<String, Int, Int>>()
        val result = Assistant(generator, "Spanish").correct(long) { text, part, parts -> progress += Triple(text, part, parts) }
        // One paragraph stays one
        assertEquals(List(generator.prompts.size) { "ok" }.joinToString(" "), result)
        assertEquals(Triple("ok", 1, generator.prompts.size), progress.first())
        assertEquals(Triple(result, generator.prompts.size, generator.prompts.size), progress.last())

        val translator = Generator { "si" }
        Assistant(translator, "Spanish").translate(long, "English") { _, _, _ -> }
        assertTrue(translator.prompts.all { "English" in it })
    }

    @Test
    fun `what is rewritten keeps its paragraphs and lines`() = runTest {
        val sentence = (1..60).joinToString(" ") { "word" } + "."
        val generator = Generator { prompt -> prompt.substringAfter("Text:\n").substringBefore("\n\nWrite").uppercase() }
        val text = "  $sentence $sentence\n\n$sentence\n$sentence\n"
        assertEquals(text.trim().uppercase(), Assistant(generator, "Spanish").correct(text) { _, _, _ -> })
        assertEquals(4, generator.prompts.size)
    }

    @Test
    fun `an answer finds another form of the words asked`() = runTest {
        val generator = Generator { "" }
        val text = "$long\nEl vencimiento es el 5 de marzo.\n$long"
        Assistant(generator, "Spanish").answer(text, "¿Cuándo vence?") { _, _, _ -> }
        assertTrue("5 de marzo" in generator.prompts.single())
    }

    @Test
    fun `a correction stays in the language of the text`() = runTest {
        val generator = Generator { "ok" }
        Assistant(generator, "English").correct("Ayer fuimos a la reunion y el pago no estaba.") { _, _, _ -> }
        assertTrue(generator.prompts.single().substringAfter("estaba.").contains("Spanish"))
    }

    @Test
    fun `there is nothing to correct or translate without letters`() = runTest {
        val generator = Generator { "nonsense" }
        assertEquals(",", Assistant(generator, "Spanish").translate(",", "English") { _, _, _ -> })
        assertEquals("850", Assistant(generator, "Spanish").correct("850") { _, _, _ -> })
    }

    @Test
    fun `the facts of every part of a long text are listed`() = runTest {
        val generator = Generator { "- one" }
        val result = Assistant(generator, "Spanish").facts(long) { _, _, _ -> }
        assertTrue(generator.prompts.size > 1)
        assertEquals(List(generator.prompts.size) { "- one" }.joinToString("\n"), result)
        assertTrue(generator.prompts.all { "Spanish" in it })
    }

    @Test
    fun `a long text is explained from what its parts say`() = runTest {
        val generator = Generator { if (Regex("word\\d") in it) "part" else "simple" }
        assertEquals("simple", Assistant(generator, "Spanish").explain(long) { _, _, _ -> })
        assertTrue("part" in generator.prompts.last() && "simple words" in generator.prompts.last())
        // A short one, at once
        val once = Generator { "simple" }
        Assistant(once, "Spanish").explain("Some text.") { _, _, _ -> }
        assertTrue("Some text." in once.prompts.single() && "simple words" in once.prompts.single())
    }

    @Test
    fun `cells are read as a table, and slides get questions`() = runTest {
        val generator = Generator { "ok" }
        val assistant = Assistant(generator, "Spanish")
        assistant.insights("City\tSales\nCali\t20") { _, _, _ -> }
        assertTrue("| City | Sales |\n| Cali | 20 |" in generator.prompts.last())
        assistant.questions("Our plan for the year") { _, _, _ -> }
        assertTrue("Our plan for the year" in generator.prompts.last() && "five questions" in generator.prompts.last())
    }

    @Test
    fun `another tone keeps the paragraphs and the language`() = runTest {
        val generator = Generator { "ok" }
        val letter = (1..40).joinToString(" ") { "Hola, mañana no puedo ir a la reunión." }
        assertEquals("ok\n\nok", Assistant(generator, "English").tone("$letter\n\n$letter".take(2 * letter.length + 2), Tone.FORMAL) { _, _, _ -> }.replace("ok ok", "ok"))
        assertTrue(generator.prompts.all { "Spanish" in it && "formal" in it })
    }

    @Test
    fun `the facts of a long document are looked for until they are found`() = runTest {
        val generator = Generator { prompt -> if ("word1 " in prompt) "Seller: Acme\nTotal: -" else if ("Total:" in prompt) "Total: 119\nSeller: Other" else "-" }
        assertEquals("Seller: Acme\nTotal: 119", Assistant(generator, "Spanish").data(long, listOf("Seller", "Total", "Due date")) { _, _, _ -> })
        assertTrue("Seller:" !in generator.prompts[1])
    }

    @Test
    fun `a formula is asked for with the cells and what it should do`() = runTest {
        val generator = Generator { "=SUM(B2:B9)" }
        assertEquals("=SUM(B2:B9)", Assistant(generator, "Spanish").formula("Column B: Price", "the total of the prices") { _, _, _ -> })
        assertTrue("Column B: Price" in generator.prompts.single() && generator.prompts.single().endsWith("the total of the prices"))
        Assistant(generator, "Spanish").explainFormula("F2: =SUM(B2:B9)") { _, _, _ -> }
        assertTrue("in Spanish" in generator.prompts.last())
    }

    @Test
    fun `slides are made of what a long text says`() = runTest {
        val generator = Generator { if ("Make the slides" in it) "# T\n## S\n- p" else "short" }
        assertEquals("# T\n## S\n- p", Assistant(generator, "Spanish").outline(long) { _, _, _ -> })
        assertTrue(generator.prompts.size > 2)
    }

    @Test
    fun `free writing answers a prompt without a document`() = runTest {
        val generator = Generator { "Estimado equipo:" }
        assertEquals("Estimado equipo:", Assistant(generator, "Spanish").answer("", "Redacta un correo formal") { _, _, _ -> })
        assertTrue("Redacta un correo formal" in generator.prompts.single() && "Spanish" in generator.prompts.single())
    }

    @Test
    fun `slides about a subject, without a text`() = runTest {
        val generator = Generator { "# Rain" }
        assertEquals("# Rain", Assistant(generator, "Spanish").outline("", "The water cycle") { _, _, _ -> })
        val prompt = generator.prompts.single()
        assertTrue("The water cycle" in prompt && "Spanish" in prompt && "## " in prompt)
    }

    @Test
    fun `slides about a text don't need a subject`() = runTest {
        val generator = Generator { "# Rain" }
        Assistant(generator, "Spanish").outline("Water falls.", "") { _, _, _ -> }
        assertTrue("Water falls." in generator.prompts.single())
    }
}
