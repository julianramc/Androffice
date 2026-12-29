package lib.editors.gbase.ui.activities

import android.content.Context
import android.net.Uri
import android.text.TextUtils
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.TextView
import android.widget.Toast
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import lib.editors.base.engine.EditorDocument
import lib.editors.base.engine.EditorEngine
import lib.editors.base.engine.EditorState
import lib.editors.gbase.letters.PeopleList
import lib.editors.gbase.letters.cellsOf
import lib.editors.gbase.letters.cellsOfWorkbook
import lib.editors.gbase.letters.isWorkbook
import lib.editors.gbase.letters.peopleOf
import lib.editors.gbase.letters.textOf
import lib.editors.gbase.ui.clipboard.EditorClipboard
import java.io.File
import java.util.Locale
import lib.editors.resources.R as Resources

/**
 * The same letter for each person of a list (letters, invitations, certificates): the list is
 * chosen from a file or pasted, its columns are put in the text by their names, and a copy is
 * written with a letter for each of its rows. The document stays as it is.
 */
internal class LettersUi(
    private val context: Context,
    private val scope: CoroutineScope,
    private val document: () -> EditorDocument?,
    private val panels: PanelHost,
    private val edit: (EditorDocument.() -> EditorState) -> Unit,
    /** The system's list of files; [read] takes the one chosen. */
    private val pickFile: () -> Unit,
    /** Runs what follows once what is being typed is in the document. */
    private val whenComplete: (() -> Unit) -> Unit,
    private val baseName: () -> String,
    /** Puts a copy next to the document; returns a message for the user. */
    private val deliver: (file: File, name: String) -> String,
    private val share: (File) -> Unit,
    private val cache: File
) {

    private var list: PeopleList? = null
    private var isWriting = false

    fun chooseList() {
        val options = listOf(Resources.string.editors_letters_from_file, Resources.string.editors_letters_pasted)
        panels.choose(text(Resources.string.editors_letters_list), options.map(::text), -1) { index ->
            if (index == 0) pickFile() else show(EditorClipboard.get(context)?.text?.let { peopleOf(cellsOf(it)) })
        }
    }

    fun read(uri: Uri) {
        scope.launch {
            show(withContext(Dispatchers.IO) {
                runCatching {
                    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@runCatching null
                    peopleOf(if (isWorkbook(bytes)) cellsOfWorkbook(bytes, Locale.getDefault()) else cellsOf(textOf(bytes)))
                }.getOrNull()
            })
        }
    }

    private fun show(read: PeopleList?) = when {
        read == null -> toast(text(Resources.string.editors_letters_none))
        read.rows.size > MOST -> toast(context.getString(Resources.string.editors_letters_most, MOST))
        else -> {
            list = read
            toast(context.resources.getQuantityString(Resources.plurals.editors_letters_loaded, read.rows.size, read.rows.size, read.names.joinToString()))
        }
    }

    /** One of the list's columns in the text, at the cursor. */
    fun insertField() {
        val names = list?.names ?: return chooseFirst()
        panels.choose(text(Resources.string.editors_letters_field), names, -1) { index -> edit { runTool("listField", names[index]) } }
    }

    private fun chooseFirst() {
        toast(text(Resources.string.editors_letters_list_first))
        chooseList()
    }

    fun create() {
        val people = list ?: return chooseFirst()
        val document = document() ?: return
        whenComplete {
            scope.launch {
                val used = withContext(EditorEngine.dispatcher) { runCatching { document.listFields() }.getOrDefault(emptyList()) }
                if (used.isEmpty()) toast(text(Resources.string.editors_letters_field_first)) else ask(people, used - people.names.toSet())
            }
        }
    }

    private fun ask(people: PeopleList, missing: List<String>) {
        val padding = (20 * context.resources.displayMetrics.density).toInt()
        val formats = listOf("docx" to "Word (.docx)", "pdf" to "PDF")
        val group = RadioGroup(context)
        for ((_, name) in formats) group.addView(RadioButton(context).apply {
            id = android.view.View.generateViewId()
            text = name
        })
        group.check(group.getChildAt(0).id)
        val content = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPaddingRelative(padding, 0, padding, 0)
            addView(group)
            if (missing.isNotEmpty()) addView(TextView(context).apply {
                text = context.getString(Resources.string.editors_letters_missing, missing.joinToString())
                maxLines = 4
                ellipsize = TextUtils.TruncateAt.END
            })
        }
        fun chosen() = formats[group.indexOfChild(group.findViewById(group.checkedRadioButtonId))].first
        EditorDialog(context)
            .setTitle(context.resources.getQuantityString(Resources.plurals.editors_letters_count, people.rows.size, people.rows.size))
            .setView(content)
            .setPositiveButton(Resources.string.editors_file_share) { _, _ -> write(people, chosen(), isShared = true) }
            .setNeutralButton(Resources.string.editors_save) { _, _ -> write(people, chosen(), isShared = false) }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun write(people: PeopleList, format: String, isShared: Boolean) {
        val document = document() ?: return
        if (isWriting) return
        isWriting = true
        toast(text(Resources.string.editors_letters_writing))
        scope.launch {
            try {
                val file = File(File(cache, "editor-letters").apply { mkdirs() }, "${context.getString(Resources.string.editors_letters_name, baseName())}.$format")
                file.delete()
                val error = withContext(EditorEngine.dispatcher) { runCatching { document.saveLetters(file.path, format, people.rows) }.getOrDefault(-1) }
                when {
                    error != 0 || !file.exists() -> toast(context.getString(Resources.string.editors_save_failed, error))
                    isShared -> share(file)
                    else -> toast(withContext(Dispatchers.IO) { deliver(file, file.name) })
                }
            } finally {
                isWriting = false
            }
        }
    }

    private fun text(name: Int) = context.getString(name)

    private fun toast(message: String) = Toast.makeText(context, message, Toast.LENGTH_LONG).show()

    companion object {
        // What a phone lays out in a moment
        private const val MOST = 500

        /** What the list may be in, for the system's list of files. */
        val TYPES = arrayOf("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "text/*", "application/csv", "application/octet-stream")
    }
}
