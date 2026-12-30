package lib.localai.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.ui.platform.ComposeView
import lib.compose.ui.theme.Accent
import lib.compose.ui.theme.AccentTheme
import lib.localai.R
import lib.localai.text.DocumentKind
import lib.localai.text.HandedText
import lib.localai.text.PagedText
import lib.toolkit.base.managers.utils.EditorsContract
import java.io.File

/**
 * The assistant over an open document, whose text an editor hands over in a file (see
 * [EditorsContract]) that is gone once this closes. The model works in another process, never in
 * the one of a screen: if a process with this one died, the system would also close the editor
 * that is seen behind it.
 */
class AssistantActivity : AppCompatActivity() {

    private val viewModel by viewModels<AssistantViewModel>()
    private val models by viewModels<ModelsViewModel>()

    private var text: HandedText? = null

    private val picker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(models::import) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // So that the editor knows this from a crash, which is RESULT_CANCELED
        setResult(EditorsContract.RESULT_ASSISTANT_CLOSED)
        val fileExtra = intent.getStringExtra(EditorsContract.KEY_ASSISTANT_FILE)
        text = fileExtra?.let { HandedText(File(it)) }
        val document = if (fileExtra != null) {
            text?.read() ?: run {
                finish()
                return
            }
        } else {
            ""
        }
        val handed = Handed(
            document = PagedText.of(document),
            kind = DocumentKind.of(intent.getStringExtra(EditorsContract.KEY_ASSISTANT_KIND)),
            isSelection = intent.getBooleanExtra(EditorsContract.KEY_ASSISTANT_IS_SELECTION, false),
            isEditable = intent.getBooleanExtra(EditorsContract.KEY_ASSISTANT_CAN_INSERT, false),
            cell = intent.getStringExtra(EditorsContract.KEY_ASSISTANT_CELL).orEmpty(),
            cells = intent.getStringExtra(EditorsContract.KEY_ASSISTANT_CELLS).orEmpty(),
            hasFormula = intent.getBooleanExtra(EditorsContract.KEY_ASSISTANT_HAS_FORMULA, false),
            initialTask = intent.getStringExtra(EXTRA_INITIAL_TASK),
            initialPrompt = intent.getStringExtra(EXTRA_INITIAL_PROMPT).orEmpty()
        )
        setContentView(ComposeView(this).apply {
            setContent {
                AccentTheme(Accent.ASSISTANT) {
                    AssistantPanel(
                        viewModel = viewModel,
                        models = models,
                        handed = handed,
                        onImport = { picker.launch(arrayOf("*/*")) },
                        onCopy = ::copy,
                        onInsert = ::insert,
                        onPage = ::showPage,
                        onClose = ::finish
                    )
                }
            }
        })
    }

    override fun finish() {
        text?.close()
        super.finish()
    }

    override fun onDestroy() {
        // Closed by the system or from the recent apps, without finish()
        if (isFinishing) text?.close()
        super.onDestroy()
    }

    private fun copy(text: String) =
        getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(null, text))

    private fun showPage(page: Int) {
        setResult(EditorsContract.RESULT_ASSISTANT_PAGE, Intent().putExtra(EditorsContract.KEY_ASSISTANT_PAGE, page))
        finish()
    }

    private fun insert(result: String, form: Form) {
        if (text?.giveBack(result) != true) {
            Toast.makeText(this, R.string.ai_no_room, Toast.LENGTH_LONG).show()
            return
        }
        setResult(RESULT_OK, Intent().putExtra(EditorsContract.KEY_ASSISTANT_RESULT, form.name))
        finish()
    }

    companion object {
        const val EXTRA_INITIAL_TASK = EditorsContract.KEY_ASSISTANT_TASK
        const val EXTRA_INITIAL_PROMPT = EditorsContract.KEY_ASSISTANT_PROMPT

        /** Launches the offline AI assistant in standalone writing/chat mode without requiring an open editor. */
        fun showStandalone(context: Context, initialPrompt: String = "") {
            context.startActivity(
                Intent(context, AssistantActivity::class.java).apply {
                    if (initialPrompt.isNotBlank()) putExtra(EXTRA_INITIAL_PROMPT, initialPrompt)
                }
            )
        }

        /** Launches the offline AI assistant over extracted document [content] with an optional initial task. */
        fun showForText(
            context: Context,
            content: String,
            kind: String = "TEXT",
            initialTask: String? = null,
            initialPrompt: String = ""
        ) {
            val folder = File(context.cacheDir, "assistant-hub").apply { mkdirs() }
            val file = File(folder, "doc-${System.nanoTime()}.txt")
            runCatching { file.writeText(content) }.onFailure {
                showStandalone(context, initialPrompt)
                return
            }
            context.startActivity(
                Intent(context, AssistantActivity::class.java).apply {
                    putExtra(EditorsContract.KEY_ASSISTANT_FILE, file.path)
                    putExtra(EditorsContract.KEY_ASSISTANT_KIND, kind)
                    putExtra(EditorsContract.KEY_ASSISTANT_IS_SELECTION, false)
                    putExtra(EditorsContract.KEY_ASSISTANT_CAN_INSERT, false)
                    if (!initialTask.isNullOrBlank()) putExtra(EXTRA_INITIAL_TASK, initialTask)
                    if (initialPrompt.isNotBlank()) putExtra(EXTRA_INITIAL_PROMPT, initialPrompt)
                }
            )
        }
    }
}
