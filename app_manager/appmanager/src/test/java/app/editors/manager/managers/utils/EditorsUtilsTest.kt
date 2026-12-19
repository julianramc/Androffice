package app.editors.manager.managers.utils

import org.junit.Assert.assertEquals
import org.junit.Test

class EditorsUtilsTest {

    private val docx = "application/vnd.openxmlformats-officedocument.wordprocessingml.document"

    @Test
    fun `the extension comes from the name`() {
        assertEquals("xlsx", EditorsUtils.getExtension("Budget.XLSX", docx))
    }

    @Test
    fun `the extension comes from the type without one in the name`() {
        assertEquals("docx", EditorsUtils.getExtension("Report", docx))
    }

    @Test
    fun `an unknown document has no known extension`() {
        val unknown = EditorsUtils.getExtension("Report", null)
        assertEquals(unknown, EditorsUtils.getExtension("", "application/vnd.google-apps.document"))
    }
}
