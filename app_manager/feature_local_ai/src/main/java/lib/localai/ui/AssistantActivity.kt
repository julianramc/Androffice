package lib.localai.ui

import android.content.ClipData
import android.content.ClipboardManager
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
        text = intent.getStringExtra(EditorsContract.KEY_ASSISTANT_FILE)?.let { HandedText(File(it)) }
        val document = text?.read()
        if (document == null) {
            finish()
            return
        }
        val isSelection = intent.getBooleanExtra(EditorsContract.KEY_ASSISTANT_IS_SELECTION, false)
        val isEditable = intent.getBooleanExtra(EditorsContract.KEY_ASSISTANT_CAN_INSERT, false)
        val kind = DocumentKind.of(intent.getStringExtra(EditorsContract.KEY_ASSISTANT_KIND))
        setContentView(ComposeView(this).apply {
            setContent {
                AccentTheme(Accent.ASSISTANT) {
                    AssistantPanel(
                        viewModel = viewModel,
                        models = models,
                        document = document,
                        kind = kind,
                        isSelection = isSelection,
                        isEditable = isEditable,
                        onImport = { picker.launch(arrayOf("*/*")) },
                        onCopy = ::copy,
                        onInsert = ::insert,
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

    private fun insert(result: String) {
        if (text?.giveBack(result) != true) {
            Toast.makeText(this, R.string.ai_no_room, Toast.LENGTH_LONG).show()
            return
        }
        setResult(RESULT_OK)
        finish()
    }
}
