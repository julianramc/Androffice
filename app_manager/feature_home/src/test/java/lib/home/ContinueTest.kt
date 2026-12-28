package lib.home

import org.junit.Assert.assertEquals
import org.junit.Test

class ContinueTest {

    private fun opened(address: String, time: Long) = OpenedDocument(address, address.substringAfterLast('/'), time)

    @Test
    fun `the documents opened last come first`() {
        val documents = continueWith(listOf(opened("/a.docx", 1), opened("/c.pdf", 3), opened("/b.xlsx", 2))) { it }
        assertEquals(listOf("c.pdf", "b.xlsx", "a.docx"), documents.map { it.name })
    }

    @Test
    fun `a document opened in two ways is there once, as it was opened last`() {
        val documents = continueWith(
            listOf(opened("/a.docx", 1), opened("content://picker/a.docx", 5), opened("/b.docx", 3))
        ) { it.substringAfterLast('/') }
        assertEquals(listOf("content://picker/a.docx", "/b.docx"), documents.map { it.address })
    }

    @Test
    fun `there are only a few`() {
        assertEquals(10, continueWith((1..50).map { opened("/$it.docx", it.toLong()) }) { it }.size)
    }

    @Test
    fun `the pinned ones are always there, and first`() {
        val many = (1..50).map { opened("/$it.docx", it.toLong()) }
        val documents = continueWith(many, pinned = setOf("/3.docx", "/50.docx", "/gone.docx")) { it }
        assertEquals(listOf("/50.docx", "/3.docx", "/49.docx"), documents.take(3).map { it.address })
        assertEquals(10, documents.size)
    }

    @Test
    fun `more pinned than there are places are all there`() {
        val many = (1..15).map { opened("/$it.docx", it.toLong()) }
        assertEquals(15, continueWith(many, pinned = many.map { it.address }.toSet()) { it }.size)
    }
}
