package app.editors.manager.workspace

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import app.editors.manager.R
import app.editors.manager.ui.activities.main.IMainActivity
import app.editors.manager.ui.activities.main.IncomingFileActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import lib.convert.ui.ConvertActivity
import lib.home.ui.AppearanceActivity
import lib.home.ui.TemplatesActivity
import lib.home.vault.VaultActivity
import lib.localai.ui.AssistantActivity
import lib.localai.ui.ModelsActivity
import lib.ocr.OfflineText
import lib.ocr.scan.ui.ScanActivity
import lib.ocr.ui.OcrActivity
import lib.pdftools.ui.CleanPdfActivity
import lib.pdftools.ui.PdfToolsActivity
import lib.pdftools.ui.SignPdfActivity
import lib.pdftools.ui.UnlockPdfActivity
import lib.search.Kind
import lib.search.OfficeText
import lib.search.ui.SearchActivity
import lib.toolkit.base.managers.utils.IncomingFile
import java.io.File
import java.util.Locale

/**
 * Launches all 17 tools of [WorkspaceTools] and context-aware [SmartSuggestion] workflows,
 * bridging file pickers, offline text extraction, PDF cleaning, and standalone AI drafting.
 */
object WorkspaceLauncher {

    val DOCUMENT_MIMES = arrayOf(
        "application/pdf",
        "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
        "application/vnd.openxmlformats-officedocument.presentationml.presentation",
        "application/vnd.oasis.opendocument.text",
        "application/vnd.oasis.opendocument.spreadsheet",
        "application/vnd.oasis.opendocument.presentation",
        "text/plain",
        "text/markdown",
        "text/csv",
        "image/*"
    )

    fun labels(context: Context, id: WorkspaceToolId): Pair<String, String> = when (id) {
        WorkspaceToolId.PDF_EDIT -> context.getString(R.string.tool_pdf_edit_title) to context.getString(R.string.tool_pdf_edit_desc)
        WorkspaceToolId.PDF_ORGANIZE -> context.getString(R.string.tool_pdf_organize_title) to context.getString(R.string.tool_pdf_organize_desc)
        WorkspaceToolId.PDF_SIGN -> context.getString(R.string.tool_pdf_sign_title) to context.getString(R.string.tool_pdf_sign_desc)
        WorkspaceToolId.PDF_UNLOCK -> context.getString(R.string.tool_pdf_unlock_title) to context.getString(R.string.tool_pdf_unlock_desc)
        WorkspaceToolId.PDF_CLEAN -> context.getString(R.string.tool_pdf_clean_title) to context.getString(R.string.tool_pdf_clean_desc)

        WorkspaceToolId.AI_DRAFT -> context.getString(R.string.tool_ai_draft_title) to context.getString(R.string.tool_ai_draft_desc)
        WorkspaceToolId.AI_ANALYZE_DOC -> context.getString(R.string.tool_ai_analyze_title) to context.getString(R.string.tool_ai_analyze_desc)
        WorkspaceToolId.AI_EXTRACT_DATA -> context.getString(R.string.tool_ai_extract_title) to context.getString(R.string.tool_ai_extract_desc)
        WorkspaceToolId.FULL_TEXT_SEARCH -> context.getString(R.string.tool_search_all_title) to context.getString(R.string.tool_search_all_desc)
        WorkspaceToolId.AI_MODELS -> context.getString(R.string.tool_ai_models_title) to context.getString(R.string.tool_ai_models_desc)

        WorkspaceToolId.SCAN_CAMERA -> context.getString(R.string.tool_scan_title) to context.getString(R.string.tool_scan_desc)
        WorkspaceToolId.OCR_EXTRACT -> context.getString(R.string.tool_ocr_title) to context.getString(R.string.tool_ocr_desc)
        WorkspaceToolId.CONVERT_UNIVERSAL -> context.getString(R.string.tool_convert_title) to context.getString(R.string.tool_convert_desc)
        WorkspaceToolId.VOICE_NOTE -> context.getString(R.string.tool_voice_title) to context.getString(R.string.tool_voice_desc)

        WorkspaceToolId.VAULT -> context.getString(R.string.tool_vault_title) to context.getString(R.string.tool_vault_desc)
        WorkspaceToolId.TEMPLATES -> context.getString(R.string.tool_templates_title) to context.getString(R.string.tool_templates_desc)
        WorkspaceToolId.APPEARANCE -> context.getString(R.string.tool_appearance_title) to context.getString(R.string.tool_appearance_desc)
    }

    fun launchDirectTool(
        context: Context,
        mainActivity: IMainActivity?,
        id: WorkspaceToolId,
        pickPdfForEdit: () -> Unit,
        pickPdfForClean: () -> Unit,
        pickFileForAi: (initialTask: String?) -> Unit
    ) {
        when (id) {
            WorkspaceToolId.PDF_EDIT -> pickPdfForEdit()
            WorkspaceToolId.PDF_ORGANIZE -> PdfToolsActivity.show(context)
            WorkspaceToolId.PDF_SIGN -> SignPdfActivity.show(context)
            WorkspaceToolId.PDF_UNLOCK -> UnlockPdfActivity.show(context)
            WorkspaceToolId.PDF_CLEAN -> pickPdfForClean()

            WorkspaceToolId.AI_DRAFT -> AssistantActivity.showStandalone(context)
            WorkspaceToolId.AI_ANALYZE_DOC -> pickFileForAi("SUMMARIZE")
            WorkspaceToolId.AI_EXTRACT_DATA -> pickFileForAi("DATA")
            WorkspaceToolId.FULL_TEXT_SEARCH -> SearchActivity.show(context)
            WorkspaceToolId.AI_MODELS -> ModelsActivity.show(context)

            WorkspaceToolId.SCAN_CAMERA -> ScanActivity.show(context)
            WorkspaceToolId.OCR_EXTRACT -> OcrActivity.show(context)
            WorkspaceToolId.CONVERT_UNIVERSAL -> ConvertActivity.show(context)
            WorkspaceToolId.VOICE_NOTE -> mainActivity?.createVoiceNote()

            WorkspaceToolId.VAULT -> VaultActivity.show(context)
            WorkspaceToolId.TEMPLATES -> TemplatesActivity.show(context)
            WorkspaceToolId.APPEARANCE -> AppearanceActivity.show(context)
        }
    }

    fun openAddressInEditor(context: Context, address: String) {
        if (address.isBlank()) return
        val uri = if (address.startsWith("content:") || address.startsWith("file:")) {
            Uri.parse(address)
        } else {
            val file = File(address)
            if (!file.exists()) return
            Uri.fromFile(file)
        }
        IncomingFileActivity.show(context, uri)
    }

    fun signAddressOrOpenTool(context: Context, address: String) {
        if (address.isBlank()) {
            SignPdfActivity.show(context)
            return
        }
        val uri = if (address.startsWith("content:") || address.startsWith("file:")) {
            Uri.parse(address)
        } else {
            val file = File(address)
            if (file.exists()) Uri.fromFile(file) else null
        }
        if (uri != null) {
            context.startActivity(
                Intent(context, SignPdfActivity::class.java)
                    .setData(uri)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            )
        } else {
            SignPdfActivity.show(context)
        }
    }

    fun cleanPdfFromUri(context: Context, scope: CoroutineScope, uri: Uri) {
        scope.launch {
            val tempFile = withContext(Dispatchers.IO) { copyUriToTempFile(context, uri, "clean-hub") }
            if (tempFile != null && tempFile.isFile) {
                context.startActivity(Intent(context, CleanPdfActivity::class.java).setData(Uri.fromFile(tempFile)))
            }
        }
    }

    fun analyzeAddressWithAi(
        context: Context,
        scope: CoroutineScope,
        address: String,
        initialTask: String? = "SUMMARIZE"
    ) {
        if (address.isBlank()) {
            AssistantActivity.showStandalone(context)
            return
        }
        if (address.startsWith("content:") || address.startsWith("file:")) {
            analyzeUriWithAi(context, scope, Uri.parse(address), initialTask)
        } else {
            val file = File(address)
            if (!file.exists()) {
                AssistantActivity.showStandalone(context)
                return
            }
            analyzeLocalFileWithAi(context, scope, file, initialTask)
        }
    }

    fun analyzeUriWithAi(
        context: Context,
        scope: CoroutineScope,
        uri: Uri,
        initialTask: String? = "SUMMARIZE"
    ) {
        Toast.makeText(context, R.string.workspace_reading_file, Toast.LENGTH_SHORT).show()
        scope.launch {
            val tempFile = withContext(Dispatchers.IO) { copyUriToTempFile(context, uri, "ai-hub") }
            if (tempFile == null) {
                AssistantActivity.showStandalone(context)
                return@launch
            }
            val (content, docKind) = withContext(Dispatchers.IO) { readOfflineText(context, tempFile) }
            tempFile.delete()
            if (content.isBlank()) {
                Toast.makeText(context, R.string.workspace_no_text_found, Toast.LENGTH_LONG).show()
                OcrActivity.show(context)
            } else {
                AssistantActivity.showForText(context, content, kind = docKind, initialTask = initialTask)
            }
        }
    }

    private fun analyzeLocalFileWithAi(
        context: Context,
        scope: CoroutineScope,
        file: File,
        initialTask: String?
    ) {
        Toast.makeText(context, R.string.workspace_reading_file, Toast.LENGTH_SHORT).show()
        scope.launch {
            val (content, docKind) = withContext(Dispatchers.IO) { readOfflineText(context, file) }
            if (content.isBlank()) {
                Toast.makeText(context, R.string.workspace_no_text_found, Toast.LENGTH_LONG).show()
                OcrActivity.show(context)
            } else {
                AssistantActivity.showForText(context, content, kind = docKind, initialTask = initialTask)
            }
        }
    }

    private suspend fun readOfflineText(context: Context, file: File): Pair<String, String> {
        val ext = file.extension.lowercase(Locale.ROOT)
        val assistantKind = when (ext) {
            "pdf" -> "PDF"
            "xlsx", "xls", "ods", "csv" -> "CELLS"
            "pptx", "ppt", "ppsx", "odp" -> "SLIDES"
            else -> "TEXT"
        }
        val searchKind = Kind.of(file.name)
        val tempDir = File(context.cacheDir, "ai-ocr-work").apply { mkdirs() }
        val text = runCatching {
            when (searchKind) {
                Kind.DOCX, Kind.XLSX, Kind.PPTX, Kind.ODF -> file.inputStream().use { OfficeText.read(searchKind, it) }
                Kind.PDF -> OfflineText(context).use { reader ->
                    reader.ofPdf(file, tempDir, readScans = true).joinToString("\n\n").take(OfficeText.LIMIT)
                }
                Kind.PICTURE -> OfflineText(context).use { reader -> reader.ofPicture(file) }
                else -> file.readText().take(OfficeText.LIMIT)
            }
        }.getOrDefault("")
        tempDir.deleteRecursively()
        return text.trim() to assistantKind
    }

    private fun copyUriToTempFile(context: Context, uri: Uri, folderName: String): File? {
        if (uri.scheme == "file") {
            return uri.path?.let(::File)?.takeIf { it.isFile }
        }
        val displayName = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        } ?: uri.lastPathSegment ?: "document.pdf"
        val dir = File(context.cacheDir, folderName).apply { mkdirs() }
        val target = File(dir, "${System.nanoTime()}-${IncomingFile.safeName(displayName)}")
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                target.outputStream().use { output -> input.copyTo(output) }
            }
            target.takeIf { it.length() > 0L }
        }.getOrNull()
    }
}
