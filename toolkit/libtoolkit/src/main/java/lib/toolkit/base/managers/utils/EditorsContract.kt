package lib.toolkit.base.managers.utils

import android.content.Intent
import androidx.activity.result.ActivityResult
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.contract.ActivityResultContracts
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.Serializable

object EditorsContract {

    const val KEY_HELP_URL = "KEY_HELP_URL"
    /**
     * The editor configuration (JSON: document, editorConfig, documentServerUrl, token) for
     * co-editing through a Document Server; with a file (the intent's data) the editors open it
     * first and then join the session (Nextcloud with the Euro-Office connector).
     */
    const val KEY_DOC_SERVER = "KEY_DOC_SERVER"
    const val KEY_EDIT_TYPE = "KEY_EDIT_TYPE"
    /** For IncomingFileActivity: a document just made, which is written at once instead of read. */
    const val KEY_NEW_DOCUMENT = "KEY_NEW_DOCUMENT"
    /** The document opens dictating (the launcher's shortcut for a dictated note, res/xml/shortcut.xml). */
    const val KEY_DICTATE = "KEY_DICTATE"
    const val KEY_EDIT_ACCESS = "KEY_EDIT_ACCESS"
    const val KEY_KEEP_SCREEN_ON = "KEY_KEEP_SCREEN_ON"
    /**
     * The document comes from another app, so there is no folder to add copies ([EXTRA_SAVED_FILES])
     * to: the user chooses where to save them when the editor closes.
     */
    const val KEY_EXTERNAL_FILE = "KEY_EXTERNAL_FILE"

    /**
     * The document is of the vault: the editor keeps no picture nor draft of it, the screen can't be
     * captured, and what it needs meanwhile is in the [PRIVATE_FOLDER] of the cache, which the vault
     * deletes when the document is closed.
     */
    const val KEY_PRIVATE = "KEY_PRIVATE"
    const val PRIVATE_FOLDER = "vault-open"

    /**
     * The AI on the device: gets the text of a document, or of the selection, in a file, and puts
     * what to insert into the same file (RESULT_OK). RESULT_CANCELED: it crashed.
     */
    const val ASSISTANT_CLASSNAME = "lib.localai.ui.AssistantActivity"
    const val KEY_ASSISTANT_FILE = "KEY_ASSISTANT_FILE"
    const val KEY_ASSISTANT_IS_SELECTION = "KEY_ASSISTANT_IS_SELECTION"
    const val KEY_ASSISTANT_CAN_INSERT = "KEY_ASSISTANT_CAN_INSERT"
    /** What the text is of: "TEXT" (also without it), "CELLS" (columns apart by tabs), "SLIDES" or "PDF". */
    const val KEY_ASSISTANT_KIND = "KEY_ASSISTANT_KIND"
    /**
     * Spreadsheets: the active cell ("F2"), what the cells around it have, in words for the model,
     * and whether it has a formula, which they begin with. The file with the text can be empty then.
     */
    const val KEY_ASSISTANT_CELL = "KEY_ASSISTANT_CELL"
    const val KEY_ASSISTANT_CELLS = "KEY_ASSISTANT_CELLS"
    const val KEY_ASSISTANT_HAS_FORMULA = "KEY_ASSISTANT_HAS_FORMULA"
    /**
     * What to do at once: the name of a task ("CORRECT", "TONE", "SUMMARIZE", "OUTLINE", "FORMULA",
     * "INSIGHTS", "QUESTIONS", ...) and what it is told: what a formula calculates, or, with an
     * empty file, what the slides are about.
     */
    const val KEY_ASSISTANT_TASK = "lib.localai.INITIAL_TASK"
    const val KEY_ASSISTANT_PROMPT = "lib.localai.INITIAL_PROMPT"
    /**
     * Of the result: what the file has. "TEXT" (also without it), "HTML", "FORMULA" (as files have
     * them) or "SLIDES" (an outline as JSON, for [KEY_OUTLINE]).
     */
    const val KEY_ASSISTANT_RESULT = "KEY_ASSISTANT_RESULT"
    /** With [RESULT_ASSISTANT_PAGE]: the page to show, from 1. */
    const val KEY_ASSISTANT_PAGE = "KEY_ASSISTANT_PAGE"

    /**
     * Reading text from photos and scanned PDFs on the device: reads the file [KEY_OCR_FILE] at
     * once, if there is one. With [KEY_OCR_RESULT_FILE] it can insert: it puts the text into that
     * file (RESULT_OK).
     */
    const val OCR_CLASSNAME = "lib.ocr.ui.OcrActivity"
    const val KEY_OCR_FILE = "KEY_OCR_FILE"
    const val KEY_OCR_RESULT_FILE = "KEY_OCR_RESULT_FILE"

    /**
     * Removing a PDF's password: of the file in the intent's data. [KEY_UNLOCK_PASSWORD]: what the
     * user wrote to open it, if it's open.
     */
    const val UNLOCK_CLASSNAME = "lib.pdftools.ui.UnlockPdfActivity"
    const val KEY_UNLOCK_PASSWORD = "KEY_UNLOCK_PASSWORD"
    /** The app's tools for PDFs: with the files of [Intent.EXTRA_STREAM] to begin with. */
    const val PDF_TOOLS_CLASSNAME = "lib.pdftools.ui.PdfToolsActivity"
    /** Signing a PDF with a certificate, and converting a file: of the intent's data. */
    const val SIGN_PDF_CLASSNAME = "lib.pdftools.ui.SignPdfActivity"
    const val CONVERT_CLASSNAME = "lib.convert.ui.ConvertActivity"
    /** Sharing a copy of a PDF (the intent's data) without its author's data, and without its comments with [KEY_CLEAN_COMMENTS]. */
    const val CLEAN_CLASSNAME = "lib.pdftools.ui.CleanPdfActivity"
    const val KEY_CLEAN_COMMENTS = "KEY_CLEAN_COMMENTS"
    /**
     * Writing a PDF again without what was deleted from it (redacted), which saving leaves in the
     * file: the provider of this authority (after the app's id), called with [FORGET_METHOD] and the
     * file's path. [FORGET_DONE] in what it gives: whether the file has it no more.
     */
    const val FORGET_AUTHORITY_SUFFIX = ".pdftools.forget"
    const val FORGET_METHOD = "forget"
    const val FORGET_DONE = "FORGET_DONE"

    /**
     * Converting a file: the editor opens it (the intent's data), saves it in the format
     * [KEY_CONVERT_TO] ("pdf", "docx", "odt"...: the formats of "Save as") into the file
     * [KEY_CONVERT_RESULT_FILE] and closes as soon as it is open: RESULT_OK if it was saved,
     * RESULT_CANCELED or RESULT_FAILED_OPEN if not.
     */
    const val KEY_CONVERT_TO = "KEY_CONVERT_TO"
    const val KEY_CONVERT_RESULT_FILE = "KEY_CONVERT_RESULT_FILE"
    /** Presentations being converted: slides to add first, {title, slides: [{title, points: [{text, level}]}]}. */
    const val KEY_OUTLINE = "KEY_OUTLINE"

    const val EDITOR_DOCUMENTS = "lib.editors.gdocs.ui.activities.DocsActivity"
    const val EDITOR_CELLS = "lib.editors.gcells.ui.activities.CellsActivity"
    const val EDITOR_SLIDES = "lib.editors.gslides.ui.activities.SlidesActivity"
    const val PDF = "lib.editors.gbase.ui.activities.PdfActivity"
    /** The same editors in the second window ([EditorWindow]). */
    const val EDITOR_DOCUMENTS_SECOND = "lib.editors.gdocs.ui.activities.DocsSecondActivity"
    const val EDITOR_CELLS_SECOND = "lib.editors.gcells.ui.activities.CellsSecondActivity"
    const val EDITOR_SLIDES_SECOND = "lib.editors.gslides.ui.activities.SlidesSecondActivity"
    const val PDF_SECOND = "lib.editors.gbase.ui.activities.PdfSecondActivity"

    /** Choosing a document to open beside the one that is open ([EditorWindow]). */
    const val INCOMING_CLASSNAME = "app.editors.manager.ui.activities.main.IncomingFileActivity"
    const val ACTION_OPEN_BESIDE = "app.androffice.action.OPEN_BESIDE"

    const val START_FILLING_CLASSNAME = "app.editors.manager.ui.activities.main.StartFillingActivity"
    const val SHARE_CLASSNAME = "app.editors.manager.ui.activities.main.ShareActivity"

    const val EXTRA_IS_MODIFIED = "EXTRA_IS_MODIFIED"
    /** The address the document had before it was renamed in the editor (String); the result's data has the one of now. */
    const val EXTRA_RENAMED_FROM = "EXTRA_RENAMED_FROM"
    /** Copies of the document the editor saved (ArrayList<Uri>), to add to the document's folder. */
    const val EXTRA_SAVED_FILES = "EXTRA_SAVED_FILES"
    const val EXTRA_IS_REFRESH = "EXTRA_IS_REFRESH"
    const val EXTRA_IS_SEND_FORM = "EXTRA_IS_SEND_FORM"
    const val EXTRA_FILL_SESSION = "EXTRA_FILL_SESSION"
    const val EXTRA_FORM_ROLES = "EXTRA_FORM_ROLES"
    const val EXTRA_THEME_COLOR = "EXTRA_THEME_COLOR"
    const val EXTRA_ITEM_ID = "EXTRA_ITEM_ID"
    const val EXTRA_ROOM_ID = "EXTRA_ROOM_ID"
    const val EXTRA_FILE_EXTENSION = "EXTRA_FILE_EXTENSION"

    const val RESULT_FAILED_OPEN = 4000
    const val RESULT_START_FILLING_COMPLETE = 4001
    const val RESULT_ASSISTANT_CLOSED = 4002
    const val RESULT_ASSISTANT_PAGE = 4003

    const val INTERNAL_EDIT_ACCESS_EDIT = 0
    const val INTERNAL_EDIT_ACCESS_READ = 1
    const val INTERNAL_EDIT_ACCESS_RESTRICT = 2
    const val INTERNAL_EDIT_ACCESS_COMMENT = 3
    const val INTERNAL_EDIT_ACCESS_FILLING_FORMS = 4
    const val INTERNAL_EDIT_ACCESS_TRACKED_CHANGES = 5
    const val INTERNAL_EDIT_ACCESS_CUSTOM_FILTER = 6
}

enum class EditorsType {
    DOCS, CELLS, PRESENTATION, PDF
}

sealed class EditType : Serializable {
    class Edit(val initialView: Boolean = true) : EditType()
    class Fill : EditType()
    class StartFilling : EditType()
    class View : EditType()

    companion object {

        fun from(mode: String): EditType {
            return when (mode) {
                "view" -> View()
                "fill" -> Fill()
                else -> Edit()
            }
        }
    }
}

class EditorsForResult(
    activityResultRegistry: ActivityResultRegistry,
    private val callback: (result: ActivityResult) -> Unit,
    private val intent: Intent
) {

    private val launchActivity: ActivityResultLauncher<Intent> =
        activityResultRegistry.register("ActivityForResult", ActivityResultContracts.StartActivityForResult()) { result ->
            callback.invoke(result)
        }

    fun show() {
        launchActivity.launch(intent)
    }

}

@kotlinx.serialization.Serializable
data class FormRole(
    val name: String,
    val color: Int,
    val fieldCount: Int
)

@kotlinx.serialization.Serializable
data class FormRoleList(
    val formRoles: List<FormRole> = emptyList()
) {

    fun toJson(): String =
        runCatching { Json.encodeToString(this) }
            .getOrDefault("")

    companion object {

        fun fromJson(string: String?): List<FormRole> =
            runCatching { Json.decodeFromString<FormRoleList>(string.orEmpty()).formRoles }
                .getOrDefault(emptyList())
    }
}