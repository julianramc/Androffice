package lib.home.vault

import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.AlertDialog
import androidx.compose.material.Button
import androidx.compose.material.Icon
import androidx.compose.material.IconButton
import androidx.compose.material.LinearProgressIndicator
import androidx.compose.material.MaterialTheme
import androidx.compose.material.OutlinedTextField
import androidx.compose.material.Text
import androidx.compose.material.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import lib.compose.ui.theme.colorTextSecondary
import lib.home.DocumentKind
import lib.home.R
import lib.home.ui.color
import lib.home.ui.icon

private const val SHORTEST = 6

/** The first time: what it is and its password, twice. */
@Composable
internal fun NewVault(isWorking: Boolean, onPassword: (String) -> Unit) = Page(isWorking) {
    Text(stringResource(R.string.vault_what), textAlign = TextAlign.Center, color = MaterialTheme.colors.onBackground)
    var isReady by remember { mutableStateOf<String?>(null) }
    NewPassword(!isWorking) { isReady = it }
    Text(stringResource(R.string.vault_warning), textAlign = TextAlign.Center, style = MaterialTheme.typography.body2, color = MaterialTheme.colors.error)
    Button(enabled = isReady != null && !isWorking, onClick = { isReady?.let(onPassword) }) { Text(stringResource(R.string.vault_create)) }
}

@Composable
internal fun ClosedVault(isWorking: Boolean, isWrong: Boolean, onPassword: (String) -> Unit, onTyping: () -> Unit, onFingerprint: (() -> Unit)?) = Page(isWorking) {
    // Not saveable: it must not be written anywhere
    var password by remember { mutableStateOf("") }
    val open = { if (password.isNotEmpty() && !isWorking) onPassword(password) }
    Password(R.string.vault_password, password, !isWorking, isWrong, ImeAction.Done, open) {
        password = it
        if (isWrong) onTyping()
    }
    if (isWrong) Text(stringResource(R.string.vault_wrong), color = MaterialTheme.colors.error, style = MaterialTheme.typography.body2)
    Button(enabled = password.isNotEmpty() && !isWorking, onClick = open) { Text(stringResource(R.string.vault_open)) }
    if (onFingerprint != null) TextButton(onClick = onFingerprint) { Text(stringResource(R.string.vault_fingerprint)) }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun OpenVault(state: VaultViewModel.State, onOpen: (Vault.Entry) -> Unit, menu: @Composable (Vault.Entry, onClose: () -> Unit) -> Unit) {
    Box(modifier = Modifier.fillMaxSize()) {
        if (state.entries.isEmpty() && !state.isWorking) Page(isWorking = false) {
            Text(stringResource(R.string.vault_empty), textAlign = TextAlign.Center, color = MaterialTheme.colors.onBackground)
        }
        LazyColumn(contentPadding = PaddingValues(top = 8.dp, bottom = 96.dp)) {
            items(state.entries, key = { it.id }) { entry ->
                var isMenuShown by remember { mutableStateOf(false) }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .combinedClickable(role = Role.Button, onLongClick = { isMenuShown = true }, onClick = { onOpen(entry) })
                        .padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    val kind = DocumentKind.of(entry.name)
                    Box(modifier = Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(kind.color().copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
                        Icon(painterResource(kind.icon), contentDescription = null, tint = kind.color())
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(entry.name, maxLines = 1, overflow = TextOverflow.MiddleEllipsis, color = MaterialTheme.colors.onBackground)
                        val context = LocalContext.current
                        Text(
                            Formatter.formatShortFileSize(context, entry.size) + " · " +
                                DateUtils.formatDateTime(context, entry.date, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_ALL),
                            fontSize = 13.sp,
                            color = MaterialTheme.colors.colorTextSecondary
                        )
                    }
                    IconButton(onClick = { isMenuShown = true }) {
                        Icon(painterResource(R.drawable.ic_home_more), stringResource(R.string.home_more), tint = MaterialTheme.colors.colorTextSecondary)
                        if (isMenuShown) menu(entry) { isMenuShown = false }
                    }
                }
            }
        }
        if (state.isWorking) LinearProgressIndicator(modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter))
    }
}

@Composable
internal fun NewPasswordDialog(onPassword: (String) -> Unit, onClose: () -> Unit) {
    var ready by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.vault_password_change)) },
        text = { Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { NewPassword(isEnabled = true) { ready = it } } },
        confirmButton = {
            TextButton(enabled = ready != null, onClick = {
                ready?.let(onPassword)
                onClose()
            }) { Text(stringResource(R.string.vault_password_change)) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text(stringResource(android.R.string.cancel)) } }
    )
}

/** A password written twice; [onReady] gets it once it can be used, or null. */
@Composable
private fun NewPassword(isEnabled: Boolean, onReady: (String?) -> Unit) {
    var password by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    val tell = { onReady(password.takeIf { it.length >= SHORTEST && it == again }) }
    Password(R.string.vault_password_new, password, isEnabled, isWrong = false, ImeAction.Next, onDone = {}) {
        password = it
        tell()
    }
    val isOther = again.isNotEmpty() && !password.startsWith(again)
    Password(R.string.vault_password_again, again, isEnabled, isWrong = isOther, ImeAction.Done, onDone = {}) {
        again = it
        tell()
    }
    val hint = when {
        isOther -> R.string.vault_password_other
        password.length < SHORTEST -> R.string.vault_password_short
        else -> return
    }
    Text(
        stringResource(hint, SHORTEST), style = MaterialTheme.typography.body2,
        color = if (isOther) MaterialTheme.colors.error else MaterialTheme.colors.colorTextSecondary
    )
}

@Composable
private fun Password(label: Int, value: String, isEnabled: Boolean, isWrong: Boolean, action: ImeAction, onDone: () -> Unit, onChange: (String) -> Unit) = OutlinedTextField(
    value = value,
    onValueChange = onChange,
    enabled = isEnabled,
    label = { Text(stringResource(label)) },
    singleLine = true,
    isError = isWrong,
    visualTransformation = PasswordVisualTransformation(),
    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = action),
    keyboardActions = KeyboardActions(onDone = { onDone() }),
    modifier = Modifier.fillMaxWidth().widthIn(max = 420.dp)
)

@Composable
private fun Page(isWorking: Boolean, content: @Composable ColumnScope.() -> Unit) = Box(modifier = Modifier.fillMaxSize()) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(modifier = Modifier.size(88.dp).background(MaterialTheme.colors.primary.copy(alpha = 0.12f), CircleShape), contentAlignment = Alignment.Center) {
            Icon(painterResource(R.drawable.ic_home_lock), contentDescription = null, modifier = Modifier.size(40.dp), tint = MaterialTheme.colors.primary)
        }
        content()
    }
    if (isWorking) LinearProgressIndicator(modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter))
}
