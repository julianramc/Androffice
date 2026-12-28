package lib.editors.gbase.theme

import lib.toolkit.base.managers.utils.EditorsType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.pow

class EditorAccentTest {

    @Test
    fun `each editor has its own accent`() {
        assertEquals(EditorAccent.DOCS, EditorAccent.of(EditorsType.DOCS, "Report.docx"))
        assertEquals(EditorAccent.CELLS, EditorAccent.of(EditorsType.CELLS, "Budget.xlsx"))
        assertEquals(EditorAccent.SLIDES, EditorAccent.of(EditorsType.PRESENTATION, "Talk.pptx"))
        assertEquals(EditorAccent.PDF, EditorAccent.of(EditorsType.PDF, "Book.djvu"))
    }

    @Test
    fun `a pdf keeps the accent of pdfs in the document editor`() {
        assertEquals(EditorAccent.PDF, EditorAccent.of(EditorsType.DOCS, "Contract.PDF"))
        assertEquals(EditorAccent.DOCS, EditorAccent.of(EditorsType.DOCS, null))
        assertEquals(EditorAccent.DOCS, EditorAccent.of(EditorsType.DOCS, "about pdf.docx"))
    }

    // Icons and text in the accent, and text on it, have to be read (WCAG AA)
    @Test
    fun `accents can be read on the bars in light and dark`() {
        for (folder in listOf("values", "values-night")) {
            val colors = colorsOf(folder)
            for (accent in EditorAccent.entries) {
                val color = colors.getValue("editors_accent_${accent.name.lowercase()}")
                for (behind in listOf("editors_bar", "editors_on_accent")) {
                    val contrast = contrast(color, colors.getValue(behind))
                    assertTrue("$folder ${accent.name} on $behind: $contrast", contrast >= 4.5)
                }
            }
        }
    }

    private fun colorsOf(folder: String): Map<String, Int> =
        Regex("<color name=\"(\\w+)\">#([0-9A-Fa-f]{6})</color>").findAll(File("../libresources/src/main/res/$folder/colors.xml").readText())
            .associate { it.groupValues[1] to it.groupValues[2].toInt(16) }

    private fun contrast(one: Int, other: Int): Double {
        val (light, dark) = listOf(luminance(one), luminance(other)).sortedDescending()
        return (light + 0.05) / (dark + 0.05)
    }

    private fun luminance(color: Int): Double {
        fun part(shift: Int): Double {
            val value = (color shr shift and 0xFF) / 255.0
            return if (value <= 0.03928) value / 12.92 else ((value + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * part(16) + 0.7152 * part(8) + 0.0722 * part(0)
    }
}
