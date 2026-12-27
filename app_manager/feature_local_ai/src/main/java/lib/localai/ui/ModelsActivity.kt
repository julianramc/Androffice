package lib.localai.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import lib.compose.ui.theme.ManagerTheme
import lib.compose.ui.views.AppScaffold
import lib.compose.ui.views.AppTopBar
import lib.localai.R

/** The settings of the AI on the device: its models, and what runs them. */
class ModelsActivity : AppCompatActivity() {

    private val viewModel by viewModels<ModelsViewModel>()

    private val picker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(viewModel::import) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(ComposeView(this).apply {
            setContent {
                ManagerTheme {
                    AppScaffold(
                        modifier = Modifier.safeDrawingPadding(),
                        topBar = { AppTopBar(title = R.string.ai_title, backListener = ::finish) }
                    ) {
                        ModelsScreen(viewModel, onImport = { picker.launch(arrayOf("*/*")) })
                    }
                }
            }
        })
    }

    companion object {
        fun show(context: Context) = context.startActivity(Intent(context, ModelsActivity::class.java))
    }
}
