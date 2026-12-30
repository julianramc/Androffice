package lib.editors.gbase.page

import lib.editors.base.engine.PageEditProblem
import org.junit.Assert.assertEquals
import org.junit.Test

class PageEditReportTest {

    @Test
    fun `tells what happened in numbers`() {
        val report = PageEditReport(PageEditProblem.CHANGED, 1, 3, 215.9, 279.4, 812, "boxes 12, letters 340\nfonts 3")
        assertEquals(
            "Androffice, edit text: CHANGED\napp 1.0, Android 17\npage 2 of 3, 216 x 279 mm, 812 ms\nboxes 12, letters 340\nfonts 3",
            report.text("app 1.0, Android 17")
        )
    }

    @Test
    fun `also a page that was made editable`() {
        assertEquals("Androffice, edit text: OK\napp\npage 1 of 1, 100 x 100 mm, 5 ms", PageEditReport(null, 0, 1, 100.0, 100.0, 5, "").text("app"))
    }
}
