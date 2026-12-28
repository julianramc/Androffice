package lib.editors.base.engine

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** [EditorDocument.execute] gives only texts: a boolean of the engine comes back empty, as if it was false. */
class EngineAnswersTest {

    private val lines = File("src/main/java/lib/editors/base/engine/EditorDocument.kt").readLines()

    @Test
    fun `yes or no is asked for as a text`() {
        val asked = lines.filter { "execute(" in it && Regex("""[!=]= "true"""") in it }
        assertTrue(asked.size > 5)
        assertEquals(emptyList<String>(), asked.filter { "execute(\"String(" !in it }.map { it.trim() })
    }
}
