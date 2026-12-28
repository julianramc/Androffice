package lib.home.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.material.AlertDialog
import androidx.compose.material.MaterialTheme
import androidx.compose.material.OutlinedTextField
import androidx.compose.material.Text
import androidx.compose.material.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.sp
import lib.home.R

/** Asks for a name; [onName] says whether nothing else has it, and if so it [onClose]s. */
@Composable
internal fun NameDialog(action: Int, current: String, takenText: Int, onName: (String) -> Boolean, onClose: () -> Unit) {
    // The keyboard is ready, and what is typed takes the place of the name it had
    var name by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue(current, TextRange(0, current.length))) }
    val field = remember { FocusRequester() }
    var isTaken by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(action)) },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        isTaken = false
                    },
                    label = { Text(stringResource(R.string.home_name)) },
                    singleLine = true,
                    isError = isTaken,
                    modifier = Modifier.focusRequester(field)
                )
                LaunchedEffect(Unit) { field.requestFocus() }
                if (isTaken) Text(stringResource(takenText), color = MaterialTheme.colors.error, fontSize = 13.sp)
            }
        },
        confirmButton = {
            TextButton(enabled = name.text.isNotBlank(), onClick = {
                if (onName(name.text)) onClose() else isTaken = true
            }) { Text(stringResource(action)) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text(stringResource(android.R.string.cancel)) } }
    )
}

@Composable
internal fun DeleteDialog(question: String, onDelete: () -> Unit, onClose: () -> Unit) = AlertDialog(
    onDismissRequest = onClose,
    text = { Text(question) },
    confirmButton = {
        TextButton(onClick = {
            onClose()
            onDelete()
        }) { Text(stringResource(R.string.home_delete), color = MaterialTheme.colors.error) }
    },
    dismissButton = { TextButton(onClick = onClose) { Text(stringResource(android.R.string.cancel)) } }
)
