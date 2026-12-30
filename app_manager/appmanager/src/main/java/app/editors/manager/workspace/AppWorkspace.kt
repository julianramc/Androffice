package app.editors.manager.workspace

import java.text.Normalizer
import java.util.Locale
import kotlin.math.roundToInt

/** High-level functional categories for the Tools Hub and workspace sidebars. */
enum class ToolCategory {
    PDF_STUDIO,
    LOCAL_AI,
    SCAN_CONVERT,
    SECURITY_WORKSPACE
}

/** Identifiers for all direct tools exposed in the Tools Hub and collapsible sidebars. */
enum class WorkspaceToolId {
    PDF_EDIT,
    PDF_ORGANIZE,
    PDF_SIGN,
    PDF_UNLOCK,
    PDF_CLEAN,
    AI_DRAFT,
    AI_ANALYZE_DOC,
    AI_EXTRACT_DATA,
    AI_MODELS,
    FULL_TEXT_SEARCH,
    SCAN_CAMERA,
    OCR_EXTRACT,
    CONVERT_UNIVERSAL,
    VOICE_NOTE,
    VAULT,
    TEMPLATES,
    APPEARANCE
}

data class WorkspaceTool(
    val id: WorkspaceToolId,
    val category: ToolCategory,
    val isOffline: Boolean = true
)

/** Pure catalog and accent-insensitive search filter for the Tools Hub. */
object WorkspaceTools {

    fun catalog(): List<WorkspaceTool> = listOf(
        WorkspaceTool(WorkspaceToolId.PDF_EDIT, ToolCategory.PDF_STUDIO),
        WorkspaceTool(WorkspaceToolId.PDF_ORGANIZE, ToolCategory.PDF_STUDIO),
        WorkspaceTool(WorkspaceToolId.PDF_SIGN, ToolCategory.PDF_STUDIO),
        WorkspaceTool(WorkspaceToolId.PDF_UNLOCK, ToolCategory.PDF_STUDIO),
        WorkspaceTool(WorkspaceToolId.PDF_CLEAN, ToolCategory.PDF_STUDIO),

        WorkspaceTool(WorkspaceToolId.AI_DRAFT, ToolCategory.LOCAL_AI),
        WorkspaceTool(WorkspaceToolId.AI_ANALYZE_DOC, ToolCategory.LOCAL_AI),
        WorkspaceTool(WorkspaceToolId.AI_EXTRACT_DATA, ToolCategory.LOCAL_AI),
        WorkspaceTool(WorkspaceToolId.FULL_TEXT_SEARCH, ToolCategory.LOCAL_AI),
        WorkspaceTool(WorkspaceToolId.AI_MODELS, ToolCategory.LOCAL_AI),

        WorkspaceTool(WorkspaceToolId.SCAN_CAMERA, ToolCategory.SCAN_CONVERT),
        WorkspaceTool(WorkspaceToolId.OCR_EXTRACT, ToolCategory.SCAN_CONVERT),
        WorkspaceTool(WorkspaceToolId.CONVERT_UNIVERSAL, ToolCategory.SCAN_CONVERT),
        WorkspaceTool(WorkspaceToolId.VOICE_NOTE, ToolCategory.SCAN_CONVERT),

        WorkspaceTool(WorkspaceToolId.VAULT, ToolCategory.SECURITY_WORKSPACE),
        WorkspaceTool(WorkspaceToolId.TEMPLATES, ToolCategory.SECURITY_WORKSPACE),
        WorkspaceTool(WorkspaceToolId.APPEARANCE, ToolCategory.SECURITY_WORKSPACE)
    )

    fun filter(
        tools: List<WorkspaceTool>,
        query: String,
        category: ToolCategory?,
        labels: (WorkspaceToolId) -> Pair<String, String>
    ): List<WorkspaceTool> {
        val cleanQuery = normalize(query)
        return tools.filter { tool ->
            if (category != null && tool.category != category) return@filter false
            if (cleanQuery.isEmpty()) return@filter true
            val (title, subtitle) = labels(tool.id)
            val haystack = normalize("$title $subtitle ${tool.id.name}")
            cleanQuery.split(' ').filter { it.isNotEmpty() }.all { token -> haystack.contains(token) }
        }
    }

    private fun normalize(input: String): String {
        val lower = input.trim().lowercase(Locale.ROOT)
        val decomposed = Normalizer.normalize(lower, Normalizer.Form.NFD)
        return decomposed.replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
    }
}

data class WorkspaceFileSummary(
    val name: String,
    val path: String,
    val page: Int = 0,
    val pages: Int = 0,
    val openedAt: Long = 0L
)

enum class SmartSuggestionKind {
    CONTINUE_PDF,
    EXTRACT_INVOICE,
    SUMMARIZE_LAST,
    SIGN_CONTRACT,
    SCAN_TO_PDF,
    SEARCH_ALL
}

data class SmartSuggestion(
    val kind: SmartSuggestionKind,
    val targetName: String = "",
    val targetPath: String = "",
    val page: Int = 0,
    val pages: Int = 0
)

data class WorkspaceBrief(
    val pdfCount: Int,
    val documentCount: Int,
    val spreadsheetCount: Int,
    val presentationCount: Int,
    val continueReading: WorkspaceFileSummary?,
    val continueReadingPercent: Int,
    val suggestions: List<SmartSuggestion>
)

/**
 * Pure offline intelligence advisor for the collapsible right sidebar: inspects recent file
 * metadata locally (100% on-device) and proposes context-aware one-tap workflows.
 */
object SmartWorkspaceAdvisor {

    private val DOC_EXTENSIONS = setOf("docx", "doc", "odt", "rtf", "txt", "md", "epub")
    private val SHEET_EXTENSIONS = setOf("xlsx", "xls", "ods", "csv")
    private val SLIDE_EXTENSIONS = setOf("pptx", "ppt", "ppsx", "odp")
    private val INVOICE_HINTS = listOf("factura", "invoice", "recibo", "receipt", "boleta", "cuenta", "cotizacion", "quote")
    private val CONTRACT_HINTS = listOf("contrato", "contract", "acuerdo", "convenio", "acta", "nda", "firma")

    fun analyze(items: List<WorkspaceFileSummary>): WorkspaceBrief {
        val sorted = items.sortedByDescending { it.openedAt }
        var pdfCount = 0
        var documentCount = 0
        var spreadsheetCount = 0
        var presentationCount = 0

        for (item in sorted) {
            when (extensionOf(item.name)) {
                "pdf" -> pdfCount++
                in DOC_EXTENSIONS -> documentCount++
                in SHEET_EXTENSIONS -> spreadsheetCount++
                in SLIDE_EXTENSIONS -> presentationCount++
            }
        }

        val continueFile = sorted.firstOrNull {
            extensionOf(it.name) == "pdf" && it.pages > 1 && it.page in 1 until it.pages
        }
        val continuePercent = if (continueFile != null && continueFile.pages > 0) {
            ((continueFile.page.toDouble() / continueFile.pages.toDouble()) * 100.0).roundToInt().coerceIn(1, 99)
        } else {
            0
        }

        val suggestions = mutableListOf<SmartSuggestion>()

        if (continueFile != null) {
            suggestions += SmartSuggestion(
                kind = SmartSuggestionKind.CONTINUE_PDF,
                targetName = continueFile.name,
                targetPath = continueFile.path,
                page = continueFile.page,
                pages = continueFile.pages
            )
        }

        val invoiceFile = sorted.firstOrNull { file ->
            val lower = file.name.lowercase(Locale.ROOT)
            INVOICE_HINTS.any { lower.contains(it) }
        }
        if (invoiceFile != null) {
            suggestions += SmartSuggestion(
                kind = SmartSuggestionKind.EXTRACT_INVOICE,
                targetName = invoiceFile.name,
                targetPath = invoiceFile.path
            )
        }

        val contractFile = sorted.firstOrNull { file ->
            extensionOf(file.name) == "pdf" && CONTRACT_HINTS.any { file.name.lowercase(Locale.ROOT).contains(it) }
        }
        if (contractFile != null) {
            suggestions += SmartSuggestion(
                kind = SmartSuggestionKind.SIGN_CONTRACT,
                targetName = contractFile.name,
                targetPath = contractFile.path
            )
        }

        val latest = sorted.firstOrNull()
        if (latest != null) {
            suggestions += SmartSuggestion(
                kind = SmartSuggestionKind.SUMMARIZE_LAST,
                targetName = latest.name,
                targetPath = latest.path
            )
        }

        if (suggestions.size < 3) {
            suggestions += SmartSuggestion(kind = SmartSuggestionKind.SCAN_TO_PDF)
        }
        if (suggestions.size < 4) {
            suggestions += SmartSuggestion(kind = SmartSuggestionKind.SEARCH_ALL)
        }

        return WorkspaceBrief(
            pdfCount = pdfCount,
            documentCount = documentCount,
            spreadsheetCount = spreadsheetCount,
            presentationCount = presentationCount,
            continueReading = continueFile,
            continueReadingPercent = continuePercent,
            suggestions = suggestions
        )
    }

    private fun extensionOf(name: String): String =
        name.substringAfterLast('.', "").lowercase(Locale.ROOT)
}
