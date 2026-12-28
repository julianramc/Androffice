package lib.localai.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import lib.compose.ui.theme.colorTextSecondary
import lib.compose.ui.views.AppDivider
import lib.localai.R
import lib.localai.text.Citation
import lib.localai.text.FormulaAnswer
import lib.localai.text.FoundFact
import lib.localai.text.SlideOutline

/** A formula, or why there is none that can be used in the [cell]. */
@Composable
internal fun FormulaView(formula: FormulaAnswer?, cell: String) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (formula != null) SelectionContainer {
            Text(
                formula.formula,
                style = MaterialTheme.typography.body1.copy(fontFamily = FontFamily.Monospace),
                modifier = Modifier.fillMaxWidth().background(MaterialTheme.colors.primary.copy(alpha = 0.10f), CARD).padding(14.dp)
            )
        }
        val problem = when {
            formula == null -> stringResource(R.string.ai_formula_none)
            !formula.isWhole -> stringResource(R.string.ai_formula_broken)
            formula.isCircular -> stringResource(R.string.ai_formula_circular, cell)
            else -> null
        }
        if (problem != null) Text(problem, color = MaterialTheme.colors.error, style = MaterialTheme.typography.body2)
    }
}

/** What was found in an invoice or a contract, each fact with the page that has it. */
@Composable
internal fun FactsView(facts: List<FoundFact>, hasPages: Boolean, onPage: ((Int) -> Unit)?) {
    if (facts.isEmpty()) return Text(stringResource(R.string.ai_data_none), style = MaterialTheme.typography.body1)
    Column {
        facts.forEach { fact ->
            Row(modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(fact.name, style = MaterialTheme.typography.caption, color = MaterialTheme.colors.colorTextSecondary)
                    SelectionContainer { Text(fact.value, style = MaterialTheme.typography.body1) }
                    if (fact.page == null) Text(stringResource(R.string.ai_not_in_text), style = MaterialTheme.typography.caption, color = MaterialTheme.colors.error)
                }
                if (hasPages) fact.page?.let { PageChip(it, onPage) }
            }
            AppDivider()
        }
    }
}

/** Where the document says what an answer tells: a tap shows the page. */
@Composable
internal fun SourcesView(sources: List<Citation>, onPage: ((Int) -> Unit)?) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(stringResource(R.string.ai_sources), style = MaterialTheme.typography.body2.copy(fontWeight = FontWeight.Medium))
        sources.forEach { source ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(CARD)
                    .border(1.dp, MaterialTheme.colors.onSurface.copy(alpha = 0.12f), CARD)
                    .clickable(enabled = onPage != null) { onPage?.invoke(source.page) }
                    .heightIn(min = 48.dp)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(stringResource(R.string.ai_page, source.page), color = MaterialTheme.colors.primary, style = MaterialTheme.typography.body2.copy(fontWeight = FontWeight.Medium))
                Text(source.quote, style = MaterialTheme.typography.body2, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun PageChip(page: Int, onPage: ((Int) -> Unit)?) = Text(
    stringResource(R.string.ai_page, page),
    color = MaterialTheme.colors.primary,
    style = MaterialTheme.typography.body2,
    modifier = Modifier.clip(CARD).clickable(enabled = onPage != null) { onPage?.invoke(page) }.padding(horizontal = 10.dp, vertical = 12.dp)
)

/** The slides, side by side as in a presentation's strip. */
@Composable
internal fun OutlineView(outline: SlideOutline) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(outline.title, style = MaterialTheme.typography.h6)
        Text(stringResource(R.string.ai_slides_count, outline.slides.size), style = MaterialTheme.typography.caption, color = MaterialTheme.colors.colorTextSecondary)
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            outline.slides.forEachIndexed { index, slide ->
                Column(
                    modifier = Modifier
                        .widthIn(min = 220.dp, max = 260.dp)
                        .border(1.dp, MaterialTheme.colors.onSurface.copy(alpha = 0.16f), CARD)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text("${index + 1}. ${slide.title}", style = MaterialTheme.typography.body2.copy(fontWeight = FontWeight.Bold))
                    slide.points.forEach { point ->
                        Text("• ${point.text}", style = MaterialTheme.typography.caption, modifier = Modifier.padding(start = (point.level * 10).dp))
                    }
                }
            }
        }
    }
}

private val CARD = RoundedCornerShape(10.dp)
