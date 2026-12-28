package lib.editors.gbase.reader

import org.junit.Assert.assertEquals
import org.junit.Test

class AssistantTextTest {

    @Test
    fun `pages are joined in order`() {
        assertEquals("a\nb\n\u000C\u000Cc\n", AssistantText.join(listOf(listOf("a", "b"), emptyList(), listOf("c"))))
    }

    @Test
    fun `a paragraph on two pages is there once`() {
        assertEquals("a\nlong\n\u000Cb\n", AssistantText.join(listOf(listOf("a", "long"), listOf("long", "b"))))
    }

    @Test
    fun `equal paragraphs of a page stay`() {
        assertEquals("a\na\n", AssistantText.join(listOf(listOf("a", "a", " "))))
    }

    @Test
    fun `the space around a replaced selection stays`() {
        assertEquals("millions ", AssistantText.inPlaceOf("millones ", "millions"))
        assertEquals("\tb\n", AssistantText.inPlaceOf("\ta\n", " b "))
        assertEquals("b", AssistantText.inPlaceOf("", "b"))
    }
}
