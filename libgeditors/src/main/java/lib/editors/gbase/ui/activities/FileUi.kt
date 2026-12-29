package lib.editors.gbase.ui.activities

import android.content.ClipData
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.util.Log
import android.view.Menu
import android.view.View
import android.webkit.MimeTypeMap
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import lib.editors.base.engine.EditorDocument
import lib.editors.base.engine.EditorEngine
import lib.editors.gbase.share.CleanCopy
import lib.editors.resources.R as Resources
import lib.toolkit.base.managers.templates.OwnTemplates
import java.io.File
import java.io.FileOutputStream

/**
 * The file menu (the top bar's "⋮"): save a copy in another format (next to the document, see
 * [deliverCopy]), export as PDF, print and share; spell checking on or off and the document's
 * language while editing. The
 * editor puts its own items first ([moreItems]).
 */
internal class FileUi(
    private val activity: AppCompatActivity,
    private val scope: CoroutineScope,
    private val document: () -> EditorDocument?,
    /** Does what it gets once the document has all that was typed. */
    private val whenComplete: (() -> Unit) -> Unit,
    /** The file as it is, if the document is the same as in it: copies are made of it, without the engine. */
    private val unchangedFile: () -> File?,
    /** Formats a copy can be saved in, the document's own first. */
    private val formats: List<String>,
    /** The document's name without its extension. */
    private val baseName: () -> String,
    /** Removes the password of a copy of the PDF, in the app's tool; null where it has none. */
    private val unlock: () -> ((File) -> Unit)?,
    /** Puts a saved copy next to the document; returns a message for the user. */
    private val deliverCopy: (file: File, name: String) -> String,
    /** Whether spell checking is on; null where there is none (viewing, spreadsheets). */
    private val spellCheck: () -> Boolean? = { null },
    private val setSpellCheck: (Boolean) -> Unit = {},
    /** The document's language, where spell checking is. */
    private val chooseDocumentLanguage: () -> Unit = {},
    /** Shares a copy of a PDF without its author's data (and comments), in the app's tool; null where it has none. */
    private val cleanPdf: ((file: File, comments: Boolean) -> Unit)? = null,
    /** Where the copies to share or save are made. */
    private val cache: File = activity.cacheDir,
    /** The document's first page for its lists, drawn on the engine's thread; null for one with a password. */
    private val cover: () -> (() -> Bitmap?)? = { null },
    /** Items first in the menu, which do their actions themselves: finding, saving, the document's settings. */
    private val moreItems: (Menu) -> Unit = {}
) {

    private val density = activity.resources.displayMetrics.density

    fun showMenu(anchor: View) = PopupMenu(activity, anchor).apply {
        fillMenu(menu)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) setForceShowIcon(true)
    }.show()

    private val isPdf get() = formats.first() == "pdf"

    /** What can be done with the file: names, pictures and what they do. */
    fun actions(): List<Triple<Int, Int, () -> Unit>> {
        // XPS and DjVu files have no document that could be converted
        val converts = !isPdf && document() != null
        return listOfNotNull(
            Triple(Resources.string.editors_file_save_as, Resources.drawable.ic_editor_download) { saveAs() },
            Triple(Resources.string.editors_file_template, Resources.drawable.ic_editor_template) { saveAsTemplate() }
                .takeIf { converts && formats.any { it in OFFICE_FORMATS } },
            Triple(Resources.string.editors_file_export_pdf, Resources.drawable.ic_editor_download) { saveCopy(baseName(), "pdf") }.takeIf { converts },
            Triple(Resources.string.editors_file_print, Resources.drawable.ic_editor_print) { print() }.takeIf { converts || isPdf },
            unlockCopy?.let { Triple(Resources.string.editors_password_remove, Resources.drawable.ic_editor_lock_open, it) },
            Triple(Resources.string.editors_file_share, Resources.drawable.ic_editor_export) { share() },
            Triple(Resources.string.editors_file_share_pdf, Resources.drawable.ic_editor_export) { share("pdf") }.takeIf { converts },
            cleanCopy?.let { Triple(Resources.string.editors_file_share_clean, Resources.drawable.ic_editor_clean, it) }
        )
    }

    /** A copy without its password, in the app's tool; null for files without one. */
    val unlockCopy: (() -> Unit)? get() = unlock()?.let { unlock -> { export("pdf", unlock) } }

    /** Shares a copy without what tells who made it; null where that can't be taken out. */
    val cleanCopy: (() -> Unit)?
        get() {
            val can = unlock() == null && if (isPdf) cleanPdf != null else document() != null && formats.any { it in OFFICE_FORMATS }
            return if (can) ({ shareClean() }) else null
        }

    /** Puts what can be done with the file in a [menu]. */
    fun fillMenu(menu: Menu) {
        moreItems(menu)
        actions().forEach { (label, icon, action) -> menu.item(activity.getString(label), icon, FILE_ORDER) { action() } }
        spellCheck()?.let { on ->
            menu.item(activity.getString(Resources.string.editors_spell_check), Resources.drawable.ic_editor_spellcheck, FILE_ORDER) { setSpellCheck(!on) }.checked(on)
            menu.item(activity.getString(Resources.string.editors_document_language), Resources.drawable.ic_editor_language, FILE_ORDER) { chooseDocumentLanguage() }
        }
    }

    fun saveAs() {
        val name = EditText(activity).apply {
            setText(activity.getString(Resources.string.editors_file_copy_name, baseName()))
            setSingleLine()
            selectAll()
        }
        val group = RadioGroup(activity)
        formats.forEachIndexed { index, format ->
            group.addView(RadioButton(activity).apply {
                id = View.generateViewId()
                text = format.uppercase()
                isChecked = index == 0
                tag = format
            })
        }
        val padding = (20 * density).toInt()
        val content = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPaddingRelative(padding, 0, padding, 0)
            addView(name)
            addView(group)
        }
        EditorDialog(activity)
            .setTitle(Resources.string.editors_file_save_as)
            .setView(content)
            .setPositiveButton(Resources.string.editors_save) { _, _ ->
                val format = group.findViewById<RadioButton>(group.checkedRadioButtonId)?.tag as? String ?: formats.first()
                saveCopy(name.text.toString().trim().ifEmpty { baseName() }, format)
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    // One to start others from, in the app's gallery (lib.home)
    private fun saveAsTemplate() {
        val name = EditText(activity).apply {
            setText(baseName())
            setHint(Resources.string.editors_file_template_name)
            setSingleLine()
            selectAll()
        }
        val padding = (20 * density).toInt()
        EditorDialog(activity)
            .setTitle(Resources.string.editors_file_template)
            .setView(LinearLayout(activity).apply {
                setPaddingRelative(padding, 0, padding, 0)
                addView(name, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            })
            .setPositiveButton(Resources.string.editors_save) { _, _ -> keepTemplate(name.text.toString().ifBlank { baseName() }) }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun keepTemplate(name: String) {
        val format = formats.first { it in OFFICE_FORMATS }
        export(format) { file ->
            val picture = cover()
            scope.launch {
                val saved = withContext(EditorEngine.dispatcher) {
                    OwnTemplates(activity).add(name, format, file) { output -> CoverKeeper.write(picture?.invoke(), output) }
                }
                toast(activity.getString(if (saved != null) Resources.string.editors_file_template_saved else Resources.string.editors_file_template_failed))
            }
        }
    }

    private fun saveCopy(name: String, format: String) = export(format) { file ->
        toast(deliverCopy(file, "$name.$format"))
    }

    // The document with its edits in the format, in the cache; then onFile on the main thread
    fun export(format: String, onFile: (File) -> Unit) = whenComplete {
        val original = unchangedFile()?.takeIf { it.extension.equals(format, ignoreCase = true) }
        val document = document()
        if (original == null && document == null) return@whenComplete
        if (original == null) toast(activity.getString(Resources.string.editors_file_exporting))
        scope.launch {
            val dir = File(cache, "editor-export").apply { mkdirs() }
            val file = File(dir, "${baseName()}.$format")
            file.delete()
            val error = if (original != null) {
                withContext(Dispatchers.IO) { runCatching { original.copyTo(file) }.fold({ 0 }, { -1 }) }
            } else {
                withContext(EditorEngine.dispatcher) { runCatching { document!!.saveCopy(file.path, format) }.getOrDefault(-1) }
            }
            if (error != 0 || !file.exists()) {
                toast(activity.getString(Resources.string.editors_save_failed, error))
                return@launch
            }
            onFile(file)
        }
    }

    fun print() = export("pdf") { file ->
        val printManager = activity.getSystemService(PrintManager::class.java) ?: return@export
        printManager.print(baseName(), PdfPrintAdapter(file, baseName()), PrintAttributes.Builder().build())
    }

    /** Shares the document in its own format, or another one. A PDF with a password may go without it. */
    fun share(format: String = formats.first()) {
        val unlock = unlock() ?: return send(format)
        EditorDialog(activity)
            .setTitle(Resources.string.editors_share_locked_title)
            .setItems(
                arrayOf(activity.getString(Resources.string.editors_share_without_password), activity.getString(Resources.string.editors_share_with_password))
            ) { _, choice -> if (choice == 0) export("pdf", unlock) else send(format) }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    // A copy without what tells who made it and how: what it has is told, and what goes is chosen
    private fun shareClean() {
        val format = if (formats.first() == "pdf") "pdf" else formats.first { it in OFFICE_FORMATS }
        export(format) { file ->
            scope.launch {
                val found = if (format == "pdf") null else withContext(Dispatchers.IO) { runCatching { CleanCopy.find(file) }.getOrNull() }
                askWhatToClean(file, format, found)
            }
        }
    }

    private fun askWhatToClean(file: File, format: String, found: CleanCopy.Found?) {
        fun choice(text: String) = CheckBox(activity).apply {
            this.text = text
            isChecked = true
            minHeight = (48 * density).toInt()
        }
        fun counted(name: Int, count: Int?) = activity.getString(name) + if (count == null) "" else " ($count)"
        val author = found?.author.orEmpty()
        val properties = choice(activity.getString(Resources.string.editors_clean_properties) + if (author.isEmpty()) "" else " ($author)")
        val comments = choice(counted(Resources.string.editors_clean_comments, found?.comments))
        val changes = choice(counted(Resources.string.editors_clean_changes, found?.changes))
        val padding = (20 * density).toInt()
        EditorDialog(activity)
            .setTitle(Resources.string.editors_file_share_clean)
            .setMessage(Resources.string.editors_clean_message)
            .setView(LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                setPaddingRelative(padding, 0, padding, 0)
                if (format != "pdf") addView(properties)
                addView(comments)
                if (format == "docx") addView(changes)
            })
            .setPositiveButton(Resources.string.editors_file_share) { _, _ ->
                if (format == "pdf") cleanPdf?.invoke(file, comments.isChecked)
                else scope.launch { sendClean(file, CleanCopy.What(properties.isChecked, comments.isChecked, changes.isChecked)) }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private suspend fun sendClean(file: File, what: CleanCopy.What) {
        val clean = File(file.parentFile, "clean.${file.extension}")
        val isClean = withContext(Dispatchers.IO) {
            runCatching { CleanCopy.write(file, clean, what) }.onFailure { Log.w("EditorViewer", "can't clean the copy", it) }.isSuccess
        }
        if (isClean) hand(listOf(clean), "${baseName()}.${file.extension}") else toast(activity.getString(Resources.string.editors_clean_failed))
        clean.delete()
    }

    private fun send(format: String) = export(format) { hand(listOf(it), "${baseName()}.$format") }

    /** Files (all of one [type], or of the first one's) to another app; one under a [name] of its own. */
    fun hand(files: List<File>, name: String? = null, type: String? = null) {
        val dir = File(cache, "editor-share").apply {
            deleteRecursively()
            mkdirs()
        }
        val shared = files.map { file -> File(dir, name ?: file.name).also { file.copyTo(it, overwrite = true) } }
        // The app's FileProvider (documents-app-android) shares the cache directory
        val uris = shared.map { FileProvider.getUriForFile(activity, "${activity.packageName}.asc.provider", it) }
        val intent = Intent(if (uris.size == 1) Intent.ACTION_SEND else Intent.ACTION_SEND_MULTIPLE)
            .setType(type ?: MimeTypeMap.getSingleton().getMimeTypeFromExtension(shared.first().extension) ?: "application/octet-stream")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        if (uris.size == 1) intent.putExtra(Intent.EXTRA_STREAM, uris[0]) else intent.putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
        intent.clipData = ClipData.newRawUri(shared.first().name, uris.first()).apply { uris.drop(1).forEach { addItem(ClipData.Item(it)) } }
        activity.startActivity(Intent.createChooser(intent, activity.getString(Resources.string.editors_file_share)))
    }

    private fun toast(text: String) = Toast.makeText(activity, text, Toast.LENGTH_SHORT).show()

    private companion object {
        val OFFICE_FORMATS = setOf("docx", "xlsx", "pptx")
        // After moreItems
        const val FILE_ORDER = 100
    }

    /** Prints a PDF file as it is. */
    private class PdfPrintAdapter(private val file: File, private val name: String) : PrintDocumentAdapter() {
        override fun onLayout(
            oldAttributes: PrintAttributes?, newAttributes: PrintAttributes?, cancellationSignal: CancellationSignal?,
            callback: LayoutResultCallback, extras: Bundle?
        ) {
            if (cancellationSignal?.isCanceled == true) return callback.onLayoutCancelled()
            callback.onLayoutFinished(
                PrintDocumentInfo.Builder("$name.pdf").setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT).build(),
                true
            )
        }

        override fun onWrite(
            pages: Array<out PageRange>?, destination: ParcelFileDescriptor, cancellationSignal: CancellationSignal?,
            callback: WriteResultCallback
        ) {
            runCatching {
                file.inputStream().use { input -> FileOutputStream(destination.fileDescriptor).use { input.copyTo(it) } }
            }.onSuccess { callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES)) }
                .onFailure { callback.onWriteFailed(it.message) }
        }
    }
}
