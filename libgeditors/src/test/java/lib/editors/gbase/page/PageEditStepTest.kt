package lib.editors.gbase.page

import lib.editors.base.engine.PageEditProblem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PageEditStepTest {

    @Test
    fun `there is always something to do`() {
        for (problem in PageEditProblem.entries) for (canRead in listOf(true, false)) {
            val steps = PageEditStep.of(problem, canRead)
            assertTrue("$problem", steps.isNotEmpty() && steps.size <= 2 && steps.toSet().size == steps.size)
            assertTrue("$problem", PageEditStep.WRITE_ON_TOP in steps)
        }
    }

    @Test
    fun `a page that would look different can be edited anyway`() {
        assertEquals(PageEditStep.EDIT_ANYWAY, PageEditStep.of(PageEditProblem.CHANGED, canRead = true).first())
        assertTrue((PageEditProblem.entries - PageEditProblem.CHANGED).none { PageEditStep.EDIT_ANYWAY in PageEditStep.of(it, canRead = true) })
    }

    @Test
    fun `a picture is read where the app can`() {
        assertEquals(PageEditStep.READ_PICTURE, PageEditStep.of(PageEditProblem.PICTURE, canRead = true).first())
        assertEquals(listOf(PageEditStep.WRITE_ON_TOP), PageEditStep.of(PageEditProblem.PICTURE, canRead = false))
        assertEquals(PageEditStep.READ_PICTURE, PageEditStep.of(PageEditProblem.UNREADABLE, canRead = true).first())
    }

    @Test
    fun `what failed can be told`() {
        assertTrue(PageEditStep.SEND_REPORT in PageEditStep.of(PageEditProblem.FAILED, canRead = true))
        assertTrue(PageEditStep.SEND_REPORT in PageEditStep.of(PageEditProblem.SLOW, canRead = false))
    }
}
