package lib.localai.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.os.Bundle
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.ui.platform.ComposeView
import lib.compose.ui.theme.ManagerTheme
import lib.toolkit.base.managers.utils.EditorsContract
import java.io.File

/**
 * The assistant over an open document, whose text an editor hands over in a file (see
 * [EditorsContract]). In its own process: a model takes much memory, and if there isn't enough,
 * only the assistant closes, not the editor with its changes.
 */
class AssistantActivity : AppCompatActivity() {

    private val viewModel by viewModels<AssistantViewModel>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // So that the editor knows this from a crash, which is RESULT_CANCELED
        setResult(EditorsContract.RESULT_ASSISTANT_CLOSED)
        val file = intent.getStringExtra(EditorsContract.KEY_ASSISTANT_FILE)?.let(::File)
        val document = file?.let { runCatching { it.readText() }.getOrNull() }
        if (file == null || document == null) {
            finish()
            return
        }
        val isSelection = intent.getBooleanExtra(EditorsContract.KEY_ASSISTANT_IS_SELECTION, false)
        val isEditable = intent.getBooleanExtra(EditorsContract.KEY_ASSISTANT_CAN_INSERT, false)
        setContentView(ComposeView(this).apply {
            setContent {
                ManagerTheme {
                    AssistantPanel(
                        viewModel = viewModel,
                        document = document,
                        isSelection = isSelection,
                        isEditable = isEditable,
                        onCopy = ::copy,
                        onInsert = { text -> insert(file, text) },
                        onClose = ::finish
                    )
                }
            }
        })
    }

    private fun copy(text: String) =
        getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(null, text))

    private fun insert(file: File, text: String) {
        file.writeText(text)
        setResult(RESULT_OK)
        finish()
    }
}
