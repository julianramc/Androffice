package lib.editors.gbase.share

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

class CleanCopyTest {

    @get:Rule
    val files = TemporaryFolder()

    private val everything = CleanCopy.What(properties = true, comments = true, changes = true)

    private fun zip(vararg parts: Pair<String, String>): File = files.newFile().also { file ->
        ZipOutputStream(file.outputStream()).use { zip ->
            parts.forEach { (name, text) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(text.toByteArray())
            }
        }
    }

    private fun clean(what: CleanCopy.What, vararg parts: Pair<String, String>): Map<String, String> {
        val target = files.newFile()
        CleanCopy.write(zip(*parts), target, what)
        return ZipFile(target).use { zip -> zip.entries().asSequence().associate { it.name to zip.getInputStream(it).readBytes().toString(Charsets.UTF_8) } }
    }

    private val core = """<?xml version="1.0"?><cp:coreProperties xmlns:cp="c" xmlns:dc="d"><dc:creator>Ana Ruiz</dc:creator><cp:lastModifiedBy>Luis</cp:lastModifiedBy><dc:title>Plan</dc:title><cp:revision>8</cp:revision></cp:coreProperties>"""
    private val app = "<Properties><TotalTime>214</TotalTime><Company>Acme</Company><Manager>Eva</Manager><Pages>3</Pages></Properties>"

    @Test
    fun `the author, the company and the time of editing go, the pages stay`() {
        val parts = clean(CleanCopy.What(properties = true), "docProps/core.xml" to core, "docProps/app.xml" to app, "word/document.xml" to "<w:document><w:ins w:author=\"Ana\"><w:r/></w:ins></w:document>")
        for (word in listOf("Ana Ruiz", "Luis", "Plan", ">8<")) assertFalse(word, word in parts.getValue("docProps/core.xml"))
        for (word in listOf("214", "Acme", "Eva")) assertFalse(word, word in parts.getValue("docProps/app.xml"))
        assertTrue("<Pages>3</Pages>" in parts.getValue("docProps/app.xml"))
        // Only what was asked for
        assertTrue("w:ins" in parts.getValue("word/document.xml"))
    }

    @Test
    fun `comments go with their marks and their parts`() {
        val parts = clean(
            CleanCopy.What(comments = true),
            "[Content_Types].xml" to """<Types><Override PartName="/word/document.xml" ContentType="x"/><Override PartName="/word/comments.xml" ContentType="y"/></Types>""",
            "word/_rels/document.xml.rels" to """<Relationships><Relationship Id="rId1" Type="t/styles" Target="styles.xml"/><Relationship Id="rId2" Type="t/comments" Target="comments.xml"/></Relationships>""",
            "word/comments.xml" to "<w:comments><w:comment w:author=\"Ana\"/></w:comments>",
            "word/document.xml" to """<w:document><w:p><w:commentRangeStart w:id="0"/><w:r><w:t>Text</w:t></w:r><w:commentRangeEnd w:id="0"/><w:r><w:rPr/><w:commentReference w:id="0"/></w:r></w:p></w:document>"""
        )
        assertNull(parts["word/comments.xml"])
        assertEquals("""<w:document><w:p><w:r><w:t>Text</w:t></w:r><w:r><w:rPr/></w:r></w:p></w:document>""", parts["word/document.xml"])
        assertFalse("comments" in parts.getValue("[Content_Types].xml"))
        assertFalse("comments" in parts.getValue("word/_rels/document.xml.rels"))
        assertTrue("styles.xml" in parts.getValue("word/_rels/document.xml.rels"))
    }

    @Test
    fun `changes are as if they had been accepted`() {
        val document = """<w:body>""" +
            """<w:p><w:pPr><w:pPrChange w:author="Ana"><w:pPr/></w:pPrChange></w:pPr><w:r><w:t>Old </w:t></w:r><w:ins w:author="Ana"><w:r><w:t>new</w:t></w:r></w:ins><w:del w:author="Ana"><w:r><w:delText>gone</w:delText></w:r></w:del></w:p>""" +
            """<w:p><w:pPr><w:rPr><w:del w:author="Ana"/></w:rPr></w:pPr><w:del w:author="Ana"><w:r><w:delText>All of it</w:delText></w:r></w:del></w:p>""" +
            """<w:tbl><w:tr><w:trPr><w:del w:author="Ana"/></w:trPr><w:tc/></w:tr><w:tr><w:trPr><w:ins w:author="Ana"/></w:trPr><w:tc/></w:tr></w:tbl>""" +
            """</w:body>"""
        val parts = clean(CleanCopy.What(changes = true), "word/document.xml" to document, "word/settings.xml" to "<w:settings><w:trackRevisions/><w:zoom/></w:settings>")
        assertEquals(
            """<w:body><w:p><w:pPr></w:pPr><w:r><w:t>Old </w:t></w:r><w:r><w:t>new</w:t></w:r></w:p><w:tbl><w:tr><w:trPr></w:trPr><w:tc/></w:tr></w:tbl></w:body>""",
            parts["word/document.xml"]
        )
        assertEquals("<w:settings><w:zoom/></w:settings>", parts["word/settings.xml"])
    }

    @Test
    fun `cells' comments go with their boxes`() {
        val parts = clean(
            everything,
            "xl/worksheets/sheet1.xml" to """<worksheet><sheetData/><legacyDrawing r:id="rId2"/><tableParts/></worksheet>""",
            "xl/worksheets/_rels/sheet1.xml.rels" to """<Relationships><Relationship Id="rId1" Type="t/comments" Target="../comments1.xml"/><Relationship Id="rId2" Type="t/vmlDrawing" Target="../drawings/vmlDrawing1.vml"/><Relationship Id="rId3" Type="t/drawing" Target="../drawings/drawing1.xml"/><Relationship Id="rId4" Type="m/threadedComment" Target="../threadedComments/threadedComment1.xml"/></Relationships>""",
            "xl/comments1.xml" to "<comments/>", "xl/drawings/vmlDrawing1.vml" to "<xml/>", "xl/drawings/drawing1.xml" to "<d/>",
            "xl/threadedComments/threadedComment1.xml" to "<t/>", "xl/persons/person.xml" to "<p/>"
        )
        assertEquals(setOf("xl/worksheets/sheet1.xml", "xl/worksheets/_rels/sheet1.xml.rels", "xl/drawings/drawing1.xml"), parts.keys)
        assertEquals("<worksheet><sheetData/><tableParts/></worksheet>", parts["xl/worksheets/sheet1.xml"])
        assertTrue("drawing1.xml" in parts.getValue("xl/worksheets/_rels/sheet1.xml.rels"))
        assertFalse("comment" in parts.getValue("xl/worksheets/_rels/sheet1.xml.rels").lowercase())
    }

    @Test
    fun `slides' comments and their authors go`() {
        val parts = clean(
            everything,
            "ppt/_rels/presentation.xml.rels" to """<Relationships><Relationship Id="rId9" Type="t/commentAuthors" Target="commentAuthors.xml"/></Relationships>""",
            "ppt/commentAuthors.xml" to "<a/>", "ppt/comments/comment1.xml" to "<c/>", "ppt/slides/slide1.xml" to "<p:sld/>"
        )
        assertEquals(setOf("ppt/_rels/presentation.xml.rels", "ppt/slides/slide1.xml"), parts.keys)
        assertFalse("commentAuthors" in parts.getValue("ppt/_rels/presentation.xml.rels"))
    }

    @Test
    fun `pictures and other parts are the same`() {
        val source = zip("word/media/image1.png" to "\u0000\u0001binary", "word/document.xml" to "<w:document><w:t> a &lt; b </w:t><!-- note --></w:document>")
        val target = files.newFile()
        CleanCopy.write(source, target, everything)
        ZipFile(target).use { zip ->
            assertEquals("\u0000\u0001binary", zip.getInputStream(zip.getEntry("word/media/image1.png")).readBytes().toString(Charsets.UTF_8))
            assertEquals("<w:document><w:t> a &lt; b </w:t><!-- note --></w:document>", zip.getInputStream(zip.getEntry("word/document.xml")).readBytes().toString(Charsets.UTF_8))
        }
    }

    @Test
    fun `it tells what there is to take out`() {
        val file = zip(
            "docProps/core.xml" to core,
            "word/comments.xml" to "<w:comments><w:comment/><w:comment w:id=\"1\"><w:p/></w:comment></w:comments>",
            "word/document.xml" to "<w:document><w:ins/><w:p><w:del w:id=\"3\"/></w:p></w:document>"
        )
        val found = CleanCopy.find(file)
        assertEquals("Ana Ruiz", found.author)
        assertEquals(2, found.comments)
        assertEquals(2, found.changes)
        assertEquals(0, CleanCopy.find(zip("xl/workbook.xml" to "<workbook/>")).comments)
    }
}
