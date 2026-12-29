package lib.toolkit.base.managers.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class KeptStepsTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val file by lazy { File(folder.root, "steps") }

    @Test
    fun `the file has them at once, with the one that didn't end`() {
        val steps = KeptSteps.open(file)
        steps.start("open")
        steps.end()
        steps.start("eoEngine.editPage")
        // As another start of the app reads it, with this one ended by a crash
        assertEquals(listOf("open", "eoEngine.editPage (it didn't end)"), KeptSteps.read(file))
        steps.end()
        assertEquals(listOf("open", "eoEngine.editPage"), KeptSteps.read(file))
    }

    @Test
    fun `only the last ones are kept, in their order`() {
        val steps = KeptSteps.open(file)
        for (i in 1..30) { steps.start("step $i"); steps.end() }
        assertEquals((30 - KeptSteps.MOST + 1..30).map { "step $it" }, KeptSteps.read(file))
    }

    @Test
    fun `one after another of the same takes one place`() {
        val steps = KeptSteps.open(file)
        steps.start("open")
        steps.end()
        repeat(40) { steps.start("draw"); steps.end() }
        steps.start("draw")
        assertEquals(listOf("open", "draw (it didn't end)"), KeptSteps.read(file))
    }

    @Test
    fun `the ones of the start before are gone`() {
        KeptSteps.open(file).start("open")
        val steps = KeptSteps.open(file)
        assertEquals(emptyList<String>(), KeptSteps.read(file))
        steps.start("save")
        assertEquals(listOf("save (it didn't end)"), KeptSteps.read(file))
    }

    @Test
    fun `a name of any length fits`() {
        val steps = KeptSteps.open(file)
        steps.start("ñ".repeat(500))
        steps.end()
        assertTrue(KeptSteps.read(file).single().startsWith("ñññ"))
        steps.start("")
        steps.end()
        assertEquals("", KeptSteps.read(file).last())
    }

    @Test
    fun `without a file, or with another thing in it, there are none`() {
        assertEquals(emptyList<String>(), KeptSteps.read(file))
        file.writeText("something else")
        assertEquals(emptyList<String>(), KeptSteps.read(file))
        file.writeBytes(ByteArray(4096) { -1 })
        KeptSteps.read(file)
        KeptSteps.open(file).start("open")
        assertEquals(1, KeptSteps.read(file).size)
    }
}
