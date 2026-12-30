package app.editors.manager.workspace

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppWorkspaceTest {

    @Test
    fun `catalog covers PDF studio, offline AI, scanner-OCR and security tools and filters by query`() {
        val all = WorkspaceTools.catalog()
        assertTrue(all.size >= 14)
        assertTrue(all.any { it.category == ToolCategory.PDF_STUDIO && it.id == WorkspaceToolId.PDF_EDIT })
        assertTrue(all.any { it.category == ToolCategory.LOCAL_AI && it.id == WorkspaceToolId.AI_DRAFT })
        assertTrue(all.any { it.category == ToolCategory.SCAN_CONVERT && it.id == WorkspaceToolId.SCAN_CAMERA })
        assertTrue(all.any { it.category == ToolCategory.SECURITY_WORKSPACE && it.id == WorkspaceToolId.VAULT })

        val filtered = WorkspaceTools.filter(all, query = "contraseña", category = null) { id ->
            when (id) {
                WorkspaceToolId.PDF_UNLOCK -> "Quitar contraseña PDF" to "Desbloquea un PDF cuya clave conoces"
                else -> id.name to ""
            }
        }
        assertEquals(listOf(WorkspaceToolId.PDF_UNLOCK), filtered.map { it.id })

        val pdfOnly = WorkspaceTools.filter(all, query = "", category = ToolCategory.PDF_STUDIO) { it.name to "" }
        assertTrue(pdfOnly.all { it.category == ToolCategory.PDF_STUDIO })
    }

    @Test
    fun `builds smart insights and contextual AI recommendations from recent files`() {
        val items = listOf(
            WorkspaceFileSummary(name = "Contrato_2026.pdf", path = "/storage/Contrato_2026.pdf", page = 3, pages = 12, openedAt = 3000L),
            WorkspaceFileSummary(name = "Factura_Enero.pdf", path = "/storage/Factura_Enero.pdf", page = 1, pages = 1, openedAt = 2000L),
            WorkspaceFileSummary(name = "Ventas_Q4.xlsx", path = "/storage/Ventas_Q4.xlsx", page = 0, pages = 0, openedAt = 1000L)
        )

        val brief = SmartWorkspaceAdvisor.analyze(items)
        assertEquals(2, brief.pdfCount)
        assertEquals(1, brief.spreadsheetCount)
        assertEquals(0, brief.documentCount)
        assertNotNull(brief.continueReading)
        assertEquals("Contrato_2026.pdf", brief.continueReading?.name)
        assertEquals(25, brief.continueReadingPercent)
        // Recognizes an invoice/receipt PDF and recommends extracting data + continuing reading + signing/summarizing
        assertTrue(brief.suggestions.any { it.kind == SmartSuggestionKind.CONTINUE_PDF })
        assertTrue(brief.suggestions.any { it.kind == SmartSuggestionKind.EXTRACT_INVOICE })
        assertTrue(brief.suggestions.any { it.kind == SmartSuggestionKind.SUMMARIZE_LAST })
    }
}
