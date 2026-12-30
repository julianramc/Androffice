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
import lib.localai.model.AiModel
import lib.localai.model.ModelStore
import lib.localai.model.SharedModels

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
                        ModelsScreen(viewModel, onImport = { picker.launch(arrayOf("*/*")) }, onAllow = ::allowSharing)
                    }
                }
            }
        })
    }

    // The models may have changed meanwhile: in another app, or in the settings
    override fun onResume() {
        super.onResume()
        viewModel.refresh()
    }

    private fun allowSharing() {
        SharedModels.permissionScreens(this).any { screen -> runCatching { startActivity(screen) }.isSuccess }
    }

    companion object {
        fun show(context: Context) = context.startActivity(Intent(context, ModelsActivity::class.java))

        /** Human-readable name of the active offline AI model on this device, or null if none is installed yet. */
        suspend fun activeModelName(context: Context): String? {
            val active = ModelStore(context).active() ?: return null
            return when (active.offered) {
                null -> active.file.nameWithoutExtension
                AiModel.LIGHT -> context.getString(R.string.ai_model_light)
                AiModel.STANDARD -> context.getString(R.string.ai_model_standard)
                else -> active.offered.title
            }
        }
    }
}
