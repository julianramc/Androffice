package lib.localai.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import lib.compose.ui.theme.colorTextSecondary
import lib.localai.R
import lib.localai.text.Revision

/** A corrected text with what changes in it. A tap leaves a change out ([isLeftOut]), or takes it back. */
@Composable
internal fun RevisionView(revision: Revision, isLeftOut: (Int) -> Boolean, onTap: (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Hint(
            if (!revision.hasChanges) stringResource(R.string.ai_no_mistakes)
            else pluralStringResource(R.plurals.ai_changes, revision.changes.size, revision.changes.size)
        )
        val removed = SpanStyle(color = MaterialTheme.colors.error, textDecoration = TextDecoration.LineThrough)
        val added = SpanStyle(color = if (MaterialTheme.colors.isLight) ADDED else ADDED_DARK, fontWeight = FontWeight.Medium, textDecoration = TextDecoration.Underline)
        val leftOut = SpanStyle(color = MaterialTheme.colors.colorTextSecondary, textDecoration = TextDecoration.Underline)
        Text(
            style = MaterialTheme.typography.body1,
            text = buildAnnotatedString {
                var number = 0
                revision.pieces.forEach { piece ->
                    when (piece) {
                        is Revision.Same -> append(piece.text)
                        is Revision.Change -> {
                            val index = number++
                            withLink(LinkAnnotation.Clickable(index.toString()) { onTap(index) }) {
                                if (isLeftOut(index)) {
                                    // Something to tap, also where only something new was left out
                                    withStyle(leftOut) { append(piece.before.ifBlank { piece.before + LEFT_OUT }) }
                                } else {
                                    withStyle(removed) { append(piece.before) }
                                    if (piece.before.isNotEmpty() && piece.after.isNotEmpty()) append(THIN_SPACE)
                                    withStyle(added) { append(piece.after) }
                                }
                            }
                        }
                    }
                }
            }
        )
    }
}

/** A translation below what it is of, which is cut short until it's tapped. */
@Composable
internal fun BeforeAndAfter(before: String, after: String) {
    var isOpen by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Hint(stringResource(R.string.ai_before))
        Text(
            before,
            style = MaterialTheme.typography.body2,
            color = MaterialTheme.colors.colorTextSecondary,
            maxLines = if (isOpen) Int.MAX_VALUE else BEFORE_LINES,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.clickable { isOpen = !isOpen }
        )
        Hint(stringResource(R.string.ai_after))
        Text(after, style = MaterialTheme.typography.body1)
    }
}

@Composable
private fun Hint(text: String) = Text(text, style = MaterialTheme.typography.caption, color = MaterialTheme.colors.colorTextSecondary)

private const val BEFORE_LINES = 4
private const val LEFT_OUT = "[+]"
private const val THIN_SPACE = '\u2009'
private val ADDED = Color(0xFF1B7F3B)
private val ADDED_DARK = Color(0xFF7BD693)
