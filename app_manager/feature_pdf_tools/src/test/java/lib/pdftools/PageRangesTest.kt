package lib.pdftools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PageRangesTest {

    @Test
    fun `nothing means all pages`() = assertEquals(setOf(1, 2, 3), PageRanges.parse(" ", 3))

    @Test
    fun `pages and ranges`() {
        assertEquals(setOf(1, 2, 3, 5), PageRanges.parse("1-3, 5", 6))
        assertEquals(setOf(2, 4), PageRanges.parse("4;2 2", 4))
        assertEquals(setOf(4, 5, 6), PageRanges.parse("4-", 6))
        assertEquals(setOf(1, 2), PageRanges.parse("-2", 6))
        assertEquals(setOf(1, 2, 3), PageRanges.parse("1 - 3", 6))
    }

    @Test
    fun `what isn't there is an error`() {
        listOf("0", "7", "3-1", "a", "1-2-3", "-", "5-9", "99999999999").forEach { assertNull(it, PageRanges.parse(it, 6)) }
    }

    @Test
    fun `pages are written as people do`() {
        assertEquals("1-3, 5", PageRanges.format(setOf(5, 1, 2, 3), 6))
        assertEquals("1, 3-4", PageRanges.format(setOf(1, 3, 4), 4))
        assertEquals("2, 3", PageRanges.format(setOf(2, 3), 4).replace("-", ", "))
        // All of them need no words
        assertEquals("", PageRanges.format(setOf(1, 2), 2))
    }
}
