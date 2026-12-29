package lib.toolkit.base.managers.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CrashReportsTest {

    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var reports: CrashReports

    @Before
    fun setUp() {
        reports = CrashReports(folder.root)
    }

    @Test
    fun `the newest comes first`() {
        reports.write("first", now = 1000, isCrash = true)
        reports.write("second", now = 2000, isCrash = true)
        assertEquals(listOf("second", "first"), reports.pending().map { it.readText() })
    }

    @Test
    fun `one shared is kept, though it isn't offered again`() {
        reports.write("first", now = 1000, isCrash = true)
        reports.share(reports.pending())
        assertTrue(reports.pending().isEmpty())
        assertEquals(listOf("first"), reports.all().map { it.readText() })
        // Sharing it again leaves it as it is
        reports.share(reports.all())
        assertEquals(1, reports.all().size)

        reports.write("second", now = 2000, isCrash = true)
        assertEquals(listOf("second"), reports.pending().map { it.readText() })
        assertEquals(listOf("second", "first"), reports.all().map { it.readText() })
    }

    @Test
    fun `two at once are both kept`() {
        reports.write("a", now = 1000, isCrash = true)
        reports.write("b", now = 1000, isCrash = true)
        assertEquals(setOf("a", "b"), reports.all().map { it.readText() }.toSet())
    }

    @Test
    fun `it tells whether the app stopped or only had a problem`() {
        reports.write("the engine didn't end", now = 1000, isCrash = false)
        assertFalse(reports.haveCrash(reports.pending()))
        reports.write("crash", now = 2000, isCrash = true)
        assertTrue(reports.haveCrash(reports.pending()))
        reports.share(reports.pending())
        assertTrue(reports.haveCrash(reports.all()))
    }

    @Test
    fun `only the last ones are kept, those shared the first to go`() {
        repeat(4) { reports.write("shared $it", now = 1000L + it, isCrash = true) }
        reports.share(reports.pending())
        repeat(3) { reports.write("new $it", now = 2000L + it, isCrash = true) }
        assertEquals(listOf("new 2", "new 1", "new 0", "shared 3", "shared 2"), reports.all().map { it.readText() })
    }

    @Test
    fun `reports of the versions before are offered`() {
        folder.newFile("crash-900.txt").writeText("old")
        assertEquals(listOf("old"), reports.pending().map { it.readText() })
        assertTrue(reports.haveCrash(reports.pending()))
        reports.delete()
        assertTrue(reports.all().isEmpty())
    }
}
