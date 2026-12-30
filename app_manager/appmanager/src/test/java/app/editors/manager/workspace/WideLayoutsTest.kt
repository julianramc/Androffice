package app.editors.manager.workspace

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The main screen's layouts for wide screens have all that its code looks for: it ended the app there. */
class WideLayoutsTest {

    private val resources = File("src/main/res")

    private fun ids(file: File) = Regex("android:id=\"@\\+id/(\\w+)\"").findAll(file.readText()).map { it.groupValues[1] }.toSet()

    private fun missing(name: String, needed: (String) -> Boolean): Map<String, Set<String>> {
        val base = ids(File(resources, "layout/$name")).filter(needed).toSet()
        assertTrue("nothing to look for in $name", base.isNotEmpty())
        val variants = resources.listFiles().orEmpty().filter { it.name.startsWith("layout-") }.map { File(it, name) }.filter { it.isFile }
        assertTrue("no variant of $name", variants.isNotEmpty())
        return variants.associate { it.parentFile!!.name to base - ids(it) }.filterValues { it.isNotEmpty() }
    }

    @Test
    fun `the bar at the top has the same buttons on every screen`() {
        // The others are only for the layout itself
        assertEquals(emptyMap<String, Set<String>>(), missing("include_toolbar.xml") { it.startsWith("toolbar") || it == "accountContainer" })
    }

    @Test
    fun `the main screen has the same parts on every screen`() {
        assertEquals(emptyMap<String, Set<String>>(), missing("activity_main.xml") { true })
    }

    @Test
    fun `the button of the left drawer isn't white on a white bar`() {
        // The bar draws it as it is, without a color of its own
        assertTrue(File(resources, "drawable/ic_workspace_sidebar.xml").readText().contains("android:tint=\"@color/colorPrimary\""))
    }
}
