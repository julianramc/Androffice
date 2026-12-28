package lib.localai.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Divider
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import lib.compose.ui.theme.colorTextSecondary
import lib.compose.ui.views.AppTextButton
import lib.localai.R
import lib.localai.text.Markdown
import lib.localai.text.Markdown.Block

/** An answer with the looks its marks ask for. While it's written ([isGrowing]) it ends with a cursor. */
@Composable
internal fun MarkdownView(text: String, isGrowing: Boolean, onCopy: (String) -> Unit) {
    val blocks = remember(text) { Markdown.blocks(text) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        blocks.forEachIndexed { index, block -> BlockView(block, end = if (isGrowing && index == blocks.lastIndex) CURSOR else "", onCopy) }
    }
}

@Composable
private fun BlockView(block: Block, end: String, onCopy: (String) -> Unit) {
    val body = MaterialTheme.typography.body1
    when (block) {
        is Block.Paragraph -> Words(block.spans, body, end)
        is Block.Heading -> Words(block.spans, if (block.level <= 2) MaterialTheme.typography.h6 else MaterialTheme.typography.subtitle1.copy(fontWeight = FontWeight.Bold), end)
        is Block.Item -> Row(modifier = Modifier.padding(start = (12 * block.level).dp)) {
            Text(block.number?.let { "$it." } ?: "•", style = body, color = MaterialTheme.colors.primary, modifier = Modifier.width(24.dp))
            Words(block.spans, body, end)
        }
        is Block.Quote -> Row(modifier = Modifier.height(IntrinsicSize.Min)) {
            Column(modifier = Modifier.width(3.dp).fillMaxHeight().background(MaterialTheme.colors.primary)) {}
            Words(block.spans, body.copy(color = MaterialTheme.colors.colorTextSecondary), end, Modifier.padding(start = 12.dp))
        }
        is Block.Code -> Column(
            modifier = Modifier.fillMaxWidth().clip(CORNERS).background(MaterialTheme.colors.onBackground.copy(alpha = 0.06f)).padding(start = 12.dp, bottom = 12.dp)
        ) {
            AppTextButton(modifier = Modifier.align(Alignment.End), title = R.string.ai_copy_code) { onCopy(block.text) }
            Text(block.text + end, style = body.copy(fontFamily = FontFamily.Monospace), softWrap = false, modifier = Modifier.horizontalScroll(rememberScrollState()))
        }
        is Block.Table -> Table(block)
        Block.Rule -> Divider()
    }
}

@Composable
private fun Table(table: Block.Table) {
    val columns = table.rows.maxOf { it.size }
    Row(modifier = Modifier.horizontalScroll(rememberScrollState()).clip(CORNERS).border(1.dp, MaterialTheme.colors.onBackground.copy(alpha = 0.12f), CORNERS)) {
        repeat(columns) { column ->
            Column(modifier = Modifier.width(IntrinsicSize.Max)) {
                table.rows.forEachIndexed { index, row ->
                    val isHeading = index == 0
                    Words(
                        row.getOrNull(column).orEmpty(),
                        MaterialTheme.typography.body2.copy(fontWeight = if (isHeading) FontWeight.Bold else null),
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colors.onBackground.copy(alpha = if (isHeading) 0.08f else 0f))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        isWhole = true
                    )
                    Divider()
                }
            }
        }
    }
}

@Composable
private fun Words(spans: List<Markdown.Span>, style: TextStyle, end: String = "", modifier: Modifier = Modifier, isWhole: Boolean = false) =
    Text(looks(spans, end), style = style, modifier = modifier, softWrap = !isWhole)

@Composable
private fun looks(spans: List<Markdown.Span>, end: String): AnnotatedString {
    val code = MaterialTheme.colors.onBackground.copy(alpha = 0.08f)
    return buildAnnotatedString {
        spans.forEach { span ->
            withStyle(
                SpanStyle(
                    fontWeight = if (span.bold) FontWeight.Bold else null,
                    fontStyle = if (span.italic) FontStyle.Italic else null,
                    textDecoration = if (span.strike) TextDecoration.LineThrough else null,
                    fontFamily = if (span.code) FontFamily.Monospace else null,
                    background = if (span.code) code else Color.Unspecified
                )
            ) { append(span.text) }
        }
        append(end)
    }
}

private const val CURSOR = " ▍"
private val CORNERS = RoundedCornerShape(10.dp)
