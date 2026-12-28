package lib.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LabelsTest {

    @Test
    fun `a document has the color it was given last`() {
        val labels = Labels().labelled("a", LabelColor.RED).labelled("b", LabelColor.BLUE).labelled("a", LabelColor.GREEN)
        assertEquals(LabelColor.GREEN, labels.of("a"))
        assertEquals(LabelColor.BLUE, labels.of("b"))
        assertNull(labels.of("c"))
    }

    @Test
    fun `without a color it has no label`() {
        val labels = Labels().labelled("a", LabelColor.RED).labelled("a", null)
        assertNull(labels.of("a"))
        assertEquals("", labels.encode())
    }

    @Test
    fun `the label follows a document to its new name`() {
        val labels = Labels().labelled("a", LabelColor.RED).labelled("b", LabelColor.BLUE).moved("a", "b")
        assertNull(labels.of("a"))
        assertEquals(LabelColor.RED, labels.of("b"))
        // One without a label takes the place of one with it
        assertNull(labels.moved("c", "b").of("b"))
    }

    @Test
    fun `the colors in use, in their order`() {
        val labels = Labels().labelled("a", LabelColor.PURPLE).labelled("b", LabelColor.RED).labelled("c", LabelColor.PURPLE)
        assertEquals(listOf(LabelColor.RED, LabelColor.PURPLE), labels.used(listOf("a", "b", "c", "d")))
        assertEquals(emptyList<LabelColor>(), labels.used(listOf("d")))
    }

    @Test
    fun `they are kept and read again`() {
        val labels = Labels().labelled("a b", LabelColor.YELLOW).labelled("c", LabelColor.ORANGE)
        val read = Labels.decode(labels.encode())
        assertEquals(LabelColor.YELLOW, read.of("a b"))
        assertEquals(LabelColor.ORANGE, read.of("c"))
        assertNull(Labels.decode(null).of("a"))
        assertNull(Labels.decode("PINK\ta\nnonsense").of("a"))
    }
}
