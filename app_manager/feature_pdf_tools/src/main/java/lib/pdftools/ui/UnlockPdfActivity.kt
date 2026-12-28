package lib.pdftools.ui

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.LinearProgressIndicator
import androidx.compose.material.MaterialTheme
import androidx.compose.material.OutlinedTextField
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import lib.compose.ui.theme.ManagerTheme
import lib.compose.ui.theme.colorTextSecondary
import lib.compose.ui.views.AppButton
import lib.compose.ui.views.AppScaffold
import lib.compose.ui.views.AppTextButton
import lib.compose.ui.views.AppTopBar
import lib.pdftools.R
import lib.pdftools.SharedFiles
import lib.pdftools.WorkFolder
import lib.pdftools.unlock.PdfUnlocker
import lib.pdftools.unlock.UnlockResult
import lib.toolkit.base.managers.utils.EditorsContract
import java.io.File
import java.io.IOException

/** [handing]: a copy of the result that is ready to go to another app, or to be put together with others. */
internal data class UnlockState(
    val name: String? = null,
    val result: UnlockResult? = null,
    val working: Boolean = false,
    val failed: Boolean = false,
    val saved: Uri? = null,
    val handing: Handing? = null
) {
    class Handing(val file: File, val isToShare: Boolean)

    val isDone get() = !working && when (result) {
        UnlockResult.UNLOCKED, UnlockResult.UNLOCKED_KEEPING_RESTRICTIONS, UnlockResult.NOT_PROTECTED -> true
        else -> false
    }
    val asksPassword get() = when (result) {
        UnlockResult.NEEDS_PASSWORD, UnlockResult.WRONG_PASSWORD, UnlockResult.NEEDS_OWNER_PASSWORD -> true
        else -> false
    }
}

internal class UnlockViewModel(application: Application) : AndroidViewModel(application) {

    private val _state = MutableStateFlow(UnlockState())
    val state = _state.asStateFlow()

    private val work = WorkFolder(application.cacheDir, "pdf-unlock")
    private val source = File(work.folder, "source.pdf")
    private val result = File(work.folder, "result.pdf")
    private val resolver = application.contentResolver

    init {
        PDFBoxResourceLoader.init(application)
        SharedFiles.forget(application.cacheDir)
    }

    private fun work(block: suspend () -> Unit) {
        viewModelScope.launch {
            _state.update { it.copy(working = true, failed = false) }
            try {
                withContext(Dispatchers.IO) { block() }
            } catch (_: Exception) {
                _state.update { it.copy(failed = true) }
            } catch (_: OutOfMemoryError) {
                _state.update { it.copy(failed = true) }
            }
            _state.update { it.copy(working = false) }
        }
    }

    /** Opens it without a password first, unless it's known: that tells whether it has one, and of which kind. */
    fun choose(uri: Uri, password: String = "") = work {
        _state.update { UnlockState(name = resolver.nameOf(uri) ?: "PDF", working = true) }
        resolver.copy(uri, source)
        remove(password)
    }

    fun unlock(password: String) = work { remove(password) }

    private fun remove(password: String) {
        result.delete()
        val outcome = PdfUnlocker.unlock(source, password, result, work.folder)
        if (outcome == UnlockResult.NOT_PROTECTED) source.copyTo(result, overwrite = true)
        _state.update { it.copy(result = outcome) }
    }

    fun save(target: Uri) = work {
        resolver.openOutputStream(target, "wt")?.use { output -> result.inputStream().use { it.copyTo(output) } } ?: throw IOException()
        _state.update { it.copy(saved = target) }
    }

    /** Under its own name: who gets it needs not know that it had a password. */
    fun hand(isToShare: Boolean) = work {
        val name = state.value.name.orEmpty().removeSuffix(".pdf") + ".pdf"
        val file = SharedFiles.put(getApplication<Application>().cacheDir, listOf(result to name)).single()
        _state.update { it.copy(handing = UnlockState.Handing(file, isToShare)) }
    }

    fun handed() = _state.update { it.copy(handing = null) }

    override fun onCleared() = work.close()
}

/**
 * Makes a copy of a PDF without the password the user knows, to share it, put it together with
 * others or keep it. It doesn't guess passwords, and the author's limits (printing, copying...) only
 * go with the author's password.
 */
class UnlockPdfActivity : AppCompatActivity() {

    private val viewModel by viewModels<UnlockViewModel>()

    private val file = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let { viewModel.choose(it) } }

    private val target = registerForActivityResult(ActivityResultContracts.CreateDocument(PDF)) { uri -> uri?.let(viewModel::save) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val uri = intent.data
        if (viewModel.state.value.name == null && uri != null) viewModel.choose(uri, intent.getStringExtra(EditorsContract.KEY_UNLOCK_PASSWORD).orEmpty())
        // It isn't kept
        intent.removeExtra(EditorsContract.KEY_UNLOCK_PASSWORD)
        setContentView(ComposeView(this).apply {
            setContent {
                ManagerTheme {
                    AppScaffold(
                        modifier = Modifier.safeDrawingPadding(),
                        topBar = { AppTopBar(title = R.string.pdf_unlock_title, backListener = ::finish) }
                    ) {
                        val state by viewModel.state.collectAsState()
                        LaunchedEffect(state.handing) {
                            state.handing?.let {
                                viewModel.handed()
                                if (it.isToShare) sharePdfs(listOf(it.file)) else PdfToolsActivity.show(this@UnlockPdfActivity, listOf(Uri.fromFile(it.file)))
                            }
                        }
                        Screen(state)
                    }
                }
            }
        })
    }

    @Composable
    private fun Screen(state: UnlockState) {
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (state.name == null) {
                Text(stringResource(R.string.pdf_unlock_description), style = MaterialTheme.typography.body2, color = MaterialTheme.colors.colorTextSecondary)
                AppButton(titleResId = R.string.pdf_choose, enabled = !state.working) { file.launch(arrayOf(PDF)) }
            } else {
                Text(state.name, style = MaterialTheme.typography.subtitle1)
            }
            if (state.working) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            message(state.result)?.let {
                Text(stringResource(it), color = if (state.isDone) MaterialTheme.colors.primary else MaterialTheme.colors.onBackground)
            }
            if (state.failed) Text(stringResource(R.string.pdf_unlock_failed), color = MaterialTheme.colors.error)
            if (state.asksPassword) Password(state)
            if (state.isDone) Done(state)
            if (state.name != null) AppTextButton(title = R.string.pdf_choose_another, enabled = !state.working) { file.launch(arrayOf(PDF)) }
        }
    }

    @Composable
    private fun Password(state: UnlockState) {
        // Not saveable: it must not be written anywhere
        var password by remember(state.name) { mutableStateOf("") }
        val focus = remember { FocusRequester() }
        val canUnlock = password.isNotEmpty() && !state.working
        LaunchedEffect(state.name) { focus.requestFocus() }
        OutlinedTextField(
            value = password,
            onValueChange = { password = it },
            label = { Text(stringResource(R.string.pdf_unlock_password)) },
            singleLine = true,
            isError = state.result == UnlockResult.WRONG_PASSWORD,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { if (canUnlock) viewModel.unlock(password) }),
            modifier = Modifier.fillMaxWidth().focusRequester(focus)
        )
        AppButton(titleResId = R.string.pdf_unlock_action, enabled = canUnlock) { viewModel.unlock(password) }
    }

    @Composable
    private fun Done(state: UnlockState) {
        AppButton(titleResId = R.string.pdf_share) { viewModel.hand(isToShare = true) }
        AppTextButton(title = R.string.pdf_unlock_merge) { viewModel.hand(isToShare = false) }
        val saved = state.saved
        if (saved != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.pdf_saved), modifier = Modifier.weight(1f), color = MaterialTheme.colors.primary)
                AppTextButton(title = R.string.pdf_open) { openPdf(saved) }
            }
        } else if (state.result != UnlockResult.NOT_PROTECTED) {
            AppTextButton(title = R.string.pdf_unlock_save) {
                target.launch(getString(R.string.pdf_unlock_new_name, state.name.orEmpty().removeSuffix(".pdf")) + ".pdf")
            }
        }
    }

    private fun message(result: UnlockResult?): Int? = when (result) {
        null -> null
        UnlockResult.NOT_PROTECTED -> R.string.pdf_unlock_not_protected
        UnlockResult.NEEDS_PASSWORD -> R.string.pdf_unlock_needs_password
        UnlockResult.WRONG_PASSWORD -> R.string.pdf_unlock_wrong
        UnlockResult.NEEDS_OWNER_PASSWORD -> R.string.pdf_unlock_needs_owner
        UnlockResult.UNLOCKED -> R.string.pdf_unlock_done
        UnlockResult.UNLOCKED_KEEPING_RESTRICTIONS -> R.string.pdf_unlock_done_limits
    }

    companion object {
        /** [uri]: the PDF, if it's known already. */
        fun show(context: Context, uri: Uri? = null) = context.startActivity(Intent(context, UnlockPdfActivity::class.java).setData(uri))
    }
}
