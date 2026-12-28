package lib.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FolderEntriesTest {

    private fun file(name: String, date: Long = 0, type: String = "") = FolderEntry(id = name, name = name, type = type, date = date)
    private fun folder(name: String, date: Long = 0) = file(name, date, FolderEntry.FOLDER)

    @Test
    fun `folders first, then what the app opens, by name`() {
        val entries = listOf(file("b.docx"), folder("Zebra"), file("A.pdf"), folder("apples"), file("song.mp3"), file("C.xlsx"))
        assertEquals(listOf("apples", "Zebra", "A.pdf", "b.docx", "C.xlsx"), entries.shown(FolderOrder.NAME).map { it.name })
        assertEquals(1, entries.count { !it.isFolder && !it.opens })
    }

    @Test
    fun `numbers in names go by their value`() {
        val entries = listOf("Report 10.docx", "Report 2.docx", "Report 1.docx", "Report 02b.docx", "Report.docx").map { file(it) }
        assertEquals(
            listOf("Report 1.docx", "Report 2.docx", "Report 02b.docx", "Report 10.docx", "Report.docx"),
            entries.shown(FolderOrder.NAME).map { it.name }
        )
    }

    @Test
    fun `accents and capitals make no difference`() {
        val entries = listOf("Zulu.docx", "árbol.docx", "Agua.docx", "ñandú.docx", "Nube.docx").map { file(it) }
        assertEquals(
            listOf("Agua.docx", "árbol.docx", "ñandú.docx", "Nube.docx", "Zulu.docx"),
            entries.shown(FolderOrder.NAME).map { it.name }
        )
    }

    @Test
    fun `by date the newest first, folders before`() {
        val entries = listOf(file("old.docx", 1), file("new.docx", 9), folder("f", 5), file("mid.pdf", 5))
        assertEquals(listOf("f", "new.docx", "mid.pdf", "old.docx"), entries.shown(FolderOrder.DATE).map { it.name })
    }

    @Test
    fun `a cloud's own documents open without an extension`() {
        assertTrue(file("Budget", type = "application/vnd.google-apps.spreadsheet").opens)
        assertEquals(DocumentKind.CELLS, file("Budget", type = "application/vnd.google-apps.spreadsheet").kind)
        assertFalse(file("Form", type = "application/vnd.google-apps.form").opens)
        // The extension is missing, the type tells it
        assertEquals(DocumentKind.PDF, file("Invoice", type = "application/pdf").kind)
    }

    @Test
    fun `the kind of a document is in its name`() {
        assertEquals(DocumentKind.DOCS, DocumentKind.of("a.DOCX"))
        assertEquals(DocumentKind.CELLS, DocumentKind.of("a.b.csv"))
        assertEquals(DocumentKind.SLIDES, DocumentKind.of("a.odp"))
        assertEquals(DocumentKind.PDF, DocumentKind.of("a.pdf"))
        assertEquals(DocumentKind.OTHER, DocumentKind.of("a.zip"))
        assertEquals(DocumentKind.OTHER, DocumentKind.of("noname"))
    }

    @Test
    fun `a new document has a name no other one has`() {
        assertEquals("Document.docx", newName("Document", "docx", listOf("other.docx")))
        assertEquals("Document 2.docx", newName("Document", "docx", listOf("document.DOCX")))
        assertEquals("Document 3.docx", newName("Document", "docx", listOf("Document.docx", "Document 2.docx")))
    }

    @Test
    fun `a new name keeps the extension of a file, and a folder has none`() {
        assertEquals(NewName.Renamed("Plan 2027.docx"), NewName.of(file("Plan.docx"), "Plan 2027", listOf(file("Plan.docx"))))
        assertEquals(NewName.Renamed("v1.2"), NewName.of(folder("v1.1"), " v1.2 ", emptyList()))
        assertEquals(NewName.Same, NewName.of(folder("Bills"), "Bills", emptyList()))
        assertEquals(NewName.Same, NewName.of(file("Plan.docx"), "  ", emptyList()))
    }

    @Test
    fun `a name another one has is told, not used`() {
        val others = listOf(file("Plan.docx"), file("Bills.docx"), folder("Work"))
        assertEquals(NewName.Taken("bills.docx"), NewName.of(others[0], "bills", others))
        // Only its capitals change
        assertEquals(NewName.Renamed("plan.docx"), NewName.of(others[0], "plan", others))
    }

    @Test
    fun `how folders are shown is kept`() {
        val look = FolderLook(FolderOrder.DATE, isList = true)
        assertEquals(look, FolderLook.decode(look.encode()))
        assertEquals(FolderLook(), FolderLook.decode(FolderLook().encode()))
        assertEquals(FolderLook(), FolderLook.decode(null))
        assertEquals(FolderLook(), FolderLook.decode("nonsense"))
        assertEquals(FolderLook(FolderOrder.NAME, isList = true), FolderLook.decode("SIZE LIST"))
    }
}
