package app.editors.manager.workspace

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.IllegalFormatException

/** Texts that take values can be written with them: a lone "%" ended the app as it was opened. */
class FormattedTextsTest {

    private val string = Regex("<string name=\"(\\w+)\"[^>]*>(.*?)</string>", RegexOption.DOT_MATCHES_ALL)
    private val argument = Regex("%(\\d+)\\$[^a-zA-Z]*([a-zA-Z])")

    private fun fails(text: String): Boolean {
        val kinds = argument.findAll(text).associate { it.groupValues[1].toInt() to it.groupValues[2] }
        if (kinds.isEmpty()) return false
        val values = Array<Any>(kinds.keys.max()) { i ->
            when (kinds[i + 1]) {
                "d", "x" -> 1
                "f" -> 1.0
                else -> "x"
            }
        }
        return try {
            String.format(text, *values)
            false
        } catch (_: IllegalFormatException) {
            true
        }
    }

    @Test
    fun `texts with values can be written with them`() {
        val files = File("..").listFiles().orEmpty().map { File(it, "src/main/res") }.filter { it.isDirectory }
            .flatMap { it.listFiles().orEmpty().toList() }.filter { it.name.startsWith("values") }
            .flatMap { it.listFiles { file -> file.extension == "xml" }.orEmpty().toList() }
        assertTrue("texts to look at", files.any { it.path.contains("appmanager") } && files.any { it.path.contains("feature_local_ai") })
        val wrong = files.flatMap { file ->
            string.findAll(file.readText()).filter { fails(it.groupValues[2]) }.map { "${file.parentFile!!.name}/${it.groupValues[1]}" }
        }
        assertEquals(emptyList<String>(), wrong)
    }
}
