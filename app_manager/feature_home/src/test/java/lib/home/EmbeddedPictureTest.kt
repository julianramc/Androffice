package lib.home

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class EmbeddedPictureTest {

    @get:Rule
    val folder = TemporaryFolder()

    private fun zip(vararg parts: Pair<String, ByteArray>): File {
        val file = folder.newFile()
        ZipOutputStream(file.outputStream()).use { zip ->
            parts.forEach { (name, content) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(content)
            }
        }
        return file
    }

    private val picture = byteArrayOf(1, 2, 3)

    @Test
    fun `the picture other apps saved in the document`() {
        assertArrayEquals(picture, embeddedPicture(zip("ppt/presentation.xml" to ByteArray(9), "docProps/thumbnail.jpeg" to picture)))
        assertArrayEquals(picture, embeddedPicture(zip("docProps/thumbnail.png" to picture)))
        assertArrayEquals(picture, embeddedPicture(zip("Thumbnails/thumbnail.png" to picture)))
    }

    @Test
    fun `none in a document without one, or that is no package`() {
        assertNull(embeddedPicture(zip("word/document.xml" to picture)))
        assertNull(embeddedPicture(zip("docProps/thumbnail.wmf" to picture)))
        assertNull(embeddedPicture(folder.newFile().apply { writeText("plain") }))
        assertNull(embeddedPicture(File(folder.root, "missing")))
    }

    @Test
    fun `a huge one is left alone`() {
        assertNull(embeddedPicture(zip("docProps/thumbnail.png" to ByteArray(9_000_000))))
    }
}
