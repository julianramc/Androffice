package lib.localai.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import lib.compose.ui.theme.ManagerTheme
import lib.compose.ui.views.AppScaffold
import lib.compose.ui.views.AppTopBar
import lib.localai.R
import lib.localai.model.ModelStore

/** The settings of the AI on the device: its models. */
class ModelsActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val store = ModelStore(this)
        setContentView(ComposeView(this).apply {
            setContent {
                ManagerTheme {
                    AppScaffold(
                        modifier = Modifier.safeDrawingPadding(),
                        topBar = { AppTopBar(title = R.string.ai_title, backListener = ::finish) }
                    ) {
                        ModelsScreen(store)
                    }
                }
            }
        })
    }

    companion object {
        fun show(context: Context) = context.startActivity(Intent(context, ModelsActivity::class.java))
    }
}
