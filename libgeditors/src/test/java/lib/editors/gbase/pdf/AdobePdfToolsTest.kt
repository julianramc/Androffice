package lib.editors.gbase.pdf

import lib.editors.base.engine.PageSize
import lib.editors.base.engine.PdfMarkupKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AdobePdfToolsTest {

    @Test
    fun `tapping markup when text is already selected applies immediately without locking mode`() {
        val controller = PdfMarkupController()
        val outcome = controller.onToolTapped(PdfContinuousTool.HIGHLIGHT, hasSelection = true)
        assertEquals(PdfToolAction.ApplyMarkupNow(PdfMarkupKind.HIGHLIGHT, "FFEB3B"), outcome)
        assertNull(controller.activeTool)
    }

    @Test
    fun `tapping markup without selection toggles continuous Adobe marker mode and auto-applies on drag`() {
        val controller = PdfMarkupController()
        val started = controller.onToolTapped(PdfContinuousTool.HIGHLIGHT, hasSelection = false)
        assertEquals(PdfToolAction.ModeChanged(PdfContinuousTool.HIGHLIGHT), started)
        assertEquals(PdfContinuousTool.HIGHLIGHT, controller.activeTool)

        controller.setColor("81C784")
        assertEquals("81C784", controller.activeColor)
        assertEquals(
            PdfToolAction.ApplyMarkupNow(PdfMarkupKind.HIGHLIGHT, "81C784"),
            controller.onSelectionFinished(hasSelection = true)
        )
        // Still active for the next paragraph!
        assertEquals(PdfContinuousTool.HIGHLIGHT, controller.activeTool)

        // Tapping same tool turns it off
        val stopped = controller.onToolTapped(PdfContinuousTool.HIGHLIGHT, hasSelection = false)
        assertEquals(PdfToolAction.ModeChanged(null), stopped)
        assertNull(controller.activeTool)
    }

    @Test
    fun `sticky note mode places note at tapped page coordinates`() {
        val controller = PdfMarkupController()
        controller.onToolTapped(PdfContinuousTool.STICKY_NOTE, hasSelection = false)
        assertTrue(controller.isActive)

        val tap = controller.onPageTapped(page = 2, xMm = 45.5, yMm = 120.0)
        assertEquals(PdfToolAction.PlaceNoteAt(2, 45.5, 120.0), tap)
        assertTrue(controller.clear())
        assertFalse(controller.isActive)
    }

    @Test
    fun `formats Bates and page numbers across pages and computes corner coordinates`() {
        val pages = listOf(PageSize(210.0, 297.0), PageSize(297.0, 210.0))
        val bates = PdfStampPlanner.planPageNumbers(
            pages = pages,
            format = PageNumberFormat.BATES,
            position = StampPosition.BOTTOM_RIGHT,
            prefix = "EXP-",
            startAt = 41,
            isSpanish = true
        )
        assertEquals(2, bates.size)
        assertEquals("EXP-0041", bates[0].text)
        assertEquals("EXP-0042", bates[1].text)
        assertTrue(bates[0].xMm > 150.0 && bates[0].yMm > 270.0)
        // Landscape second page places bottom-right further right and higher up
        assertTrue(bates[1].xMm > bates[0].xMm)
        assertTrue(bates[1].yMm < bates[0].yMm)

        val ofTotal = PdfStampPlanner.planPageNumbers(
            pages = pages,
            format = PageNumberFormat.PAGE_OF_TOTAL,
            position = StampPosition.BOTTOM_CENTER,
            isSpanish = true
        )
        assertEquals("Página 1 de 2", ofTotal[0].text)
        assertEquals("Página 2 de 2", ofTotal[1].text)
    }

    @Test
    fun `plans centered watermark across all pages or single page`() {
        val pages = listOf(PageSize(210.0, 297.0), PageSize(210.0, 297.0), PageSize(297.0, 210.0))
        val single = PdfStampPlanner.planWatermark(pages, aspect = 3.0, currentPage = 1, allPages = false)
        assertEquals(1, single.size)
        assertEquals(1, single[0].page)

        val all = PdfStampPlanner.planWatermark(pages, aspect = 3.0, currentPage = 1, allPages = true)
        assertEquals(3, all.size)
        all.forEachIndexed { index, box ->
            val p = pages[index]
            assertEquals(p.widthMm / 2, box.xMm + box.widthMm / 2, 0.01)
            assertEquals(p.heightMm / 2, box.yMm + box.heightMm / 2, 0.01)
        }
    }

    @Test
    fun `formats official dynamic stamp subtitle and normalizes PDF links`() {
        assertEquals(
            "APROBADO" to "Por Julián · 29/12/2026",
            DynamicStampFormatter.lines("Aprobado", "Julián", "29/12/2026", isSpanish = true)
        )
        assertEquals(
            "CONFIDENTIAL" to "2026-12-29",
            DynamicStampFormatter.lines("Confidential", "  ", "2026-12-29", isSpanish = false)
        )

        assertEquals("ppaction://hlinksldjumpslide0", PdfLinkTarget.normalize("1", pageCount = 10, isPageJump = true))
        assertEquals("ppaction://hlinksldjumpslide9", PdfLinkTarget.normalize("99", pageCount = 10, isPageJump = true))
        assertEquals("https://androffice.app", PdfLinkTarget.normalize("androffice.app", pageCount = 10, isPageJump = false))
        assertEquals("mailto:info@androffice.app", PdfLinkTarget.normalize("mailto:info@androffice.app", pageCount = 10, isPageJump = false))
    }
}
