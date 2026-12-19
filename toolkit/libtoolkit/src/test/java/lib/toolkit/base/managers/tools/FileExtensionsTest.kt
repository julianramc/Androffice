package lib.toolkit.base.managers.tools

import org.junit.Assert.assertEquals
import org.junit.Test

class FileExtensionsTest {

    @Test
    fun `the PDF type is a pdf file`() {
        assertEquals(FileExtensions.PDF, FileExtensions.fromMime("application/pdf"))
    }

    @Test
    fun `other names of a type are known`() {
        assertEquals(FileExtensions.MD, FileExtensions.fromMime("text/x-markdown"))
        assertEquals(FileExtensions.CSV, FileExtensions.fromMime("text/comma-separated-values"))
        assertEquals(FileExtensions.RTF, FileExtensions.fromMime("text/rtf"))
    }

    @Test
    fun `parameters and case of a type don't matter`() {
        assertEquals(FileExtensions.TXT, FileExtensions.fromMime("Text/Plain; charset=utf-8"))
    }

    @Test
    fun `an unknown type is unknown`() {
        assertEquals(FileExtensions.UNKNOWN, FileExtensions.fromMime("application/octet-stream"))
        assertEquals(FileExtensions.UNKNOWN, FileExtensions.fromMime(""))
    }
}
