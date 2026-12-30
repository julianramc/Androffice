package lib.editors.gbase.ui.activities

import android.content.Context
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.Toast
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import lib.editors.base.engine.EditorDocument
import lib.editors.base.engine.EditorEngine
import lib.editors.base.engine.EditorState
import lib.editors.gbase.sources.Apa
import lib.editors.gbase.sources.Source
import lib.editors.gbase.sources.SourceKind
import lib.editors.gbase.sources.SourcesXml
import lib.editors.gbase.sources.newTag
import lib.editors.resources.R as Resources
import java.util.Locale

/**
 * APA 7th edition citations and bibliography manager for Word documents, backed by Word OpenXML
 * `customXml` ([SourcesXml]) and `CITATION` / `BIBLIOGRAPHY` complex fields.
 */
internal class SourcesUi(
    private val context: Context,
    private val scope: CoroutineScope,
    private val document: () -> EditorDocument?,
    private val edit: (EditorDocument.() -> EditorState) -> Unit
) {

    fun cite() {
        val doc = document() ?: return
        scope.launch {
            val existing = withContext(EditorEngine.dispatcher) { SourcesXml.parse(doc.sourcesXml()) }
            if (existing.isEmpty()) {
                showSourceEditor(null, existing) { updated, added ->
                    askCitationPages(added, updated)
                }
                return@launch
            }
            val apa = Apa(Locale.getDefault())
            val items = existing.map { "${apa.citation(it)} — ${it.title}" } + context.getString(Resources.string.editors_sources_add)
            EditorDialog(context)
                .setTitle(Resources.string.editors_sources_cite)
                .setItems(items.toTypedArray()) { _, which ->
                    if (which == existing.size) {
                        showSourceEditor(null, existing) { updated, added -> askCitationPages(added, updated) }
                    } else {
                        askCitationPages(existing[which], existing)
                    }
                }
                .show()
        }
    }

    fun manage() {
        val doc = document() ?: return
        scope.launch {
            val existing = withContext(EditorEngine.dispatcher) { SourcesXml.parse(doc.sourcesXml()) }
            if (existing.isEmpty()) {
                Toast.makeText(context, Resources.string.editors_sources_empty, Toast.LENGTH_SHORT).show()
                showSourceEditor(null, existing) { updated, _ ->
                    val xml = SourcesXml.write(updated)
                    edit { runTool("keepSources", xml) }
                }
                return@launch
            }
            val apa = Apa(Locale.getDefault())
            val items = existing.map { "${apa.citation(it)} — ${it.title}" } + context.getString(Resources.string.editors_sources_add)
            EditorDialog(context)
                .setTitle(Resources.string.editors_sources_manage)
                .setItems(items.toTypedArray()) { _, which ->
                    if (which == existing.size) {
                        showSourceEditor(null, existing) { updated, _ ->
                            val xml = SourcesXml.write(updated)
                            edit { runTool("keepSources", xml) }
                        }
                    } else {
                        showSourceEditor(existing[which], existing) { updated, _ ->
                            val xml = SourcesXml.write(updated)
                            edit { runTool("keepSources", xml) }
                        }
                    }
                }
                .show()
        }
    }

    fun updateBibliography() {
        val doc = document() ?: return
        scope.launch {
            val (sources, cited) = withContext(EditorEngine.dispatcher) {
                SourcesXml.parse(doc.sourcesXml()) to doc.citations()
            }
            if (sources.isEmpty()) {
                Toast.makeText(context, Resources.string.editors_sources_empty, Toast.LENGTH_SHORT).show()
                return@launch
            }
            val apa = Apa(Locale.getDefault())
            val ordered = apa.apart(sources)
            val byTag = ordered.associateBy { it.tag }
            val citationTexts = cited.map { (tag, pages) ->
                val src = byTag[tag]
                if (src != null) apa.citation(src, pages) else "($tag)"
            }
            val references = ordered.map { source ->
                apa.reference(source).map { piece -> mapOf("text" to piece.text, "italic" to piece.isItalic) }
            }
            val heading = context.getString(Resources.string.editors_sources_heading)
            edit { runTool("renewReferences", citationTexts, references, heading) }
        }
    }

    private fun askCitationPages(source: Source, allSources: List<Source>) {
        val pad = dp(20)
        val pagesInput = EditText(context).apply {
            setHint(Resources.string.editors_sources_cite_pages_hint)
        }
        val apa = Apa(Locale.getDefault())
        EditorDialog(context)
            .setTitle(apa.citation(source))
            .setView(FrameLayout(context).apply {
                setPaddingRelative(pad, dp(8), pad, 0)
                addView(pagesInput)
            })
            .setPositiveButton(android.R.string.ok) { _, _ ->
                val pages = pagesInput.text.toString().trim()
                val ordered = apa.apart(allSources)
                val effective = ordered.firstOrNull { it.tag == source.tag } ?: source
                val text = apa.citation(effective, pages)
                val xml = SourcesXml.write(allSources)
                edit { runTool("cite", source.tag, text, pages, xml) }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun showSourceEditor(
        editing: Source?,
        existing: List<Source>,
        onSaved: (all: List<Source>, saved: Source) -> Unit
    ) {
        val pad = dp(20)
        val kinds = listOf(
            SourceKind.BOOK to Resources.string.editors_sources_kind_book,
            SourceKind.ARTICLE to Resources.string.editors_sources_kind_article,
            SourceKind.SITE to Resources.string.editors_sources_kind_site,
            SourceKind.REPORT to Resources.string.editors_sources_kind_report
        )
        val kindSpinner = Spinner(context).apply {
            adapter = ArrayAdapter(context, android.R.layout.simple_spinner_dropdown_item, kinds.map { context.getString(it.second) })
            if (editing != null) {
                val idx = kinds.indexOfFirst { it.first == editing.kind }
                if (idx >= 0) setSelection(idx)
            }
        }
        fun field(hint: Int, initial: String) = EditText(context).apply {
            setHint(hint)
            setText(initial)
        }
        val authors = field(Resources.string.editors_sources_authors_hint, editing?.authors.orEmpty())
        val year = field(Resources.string.editors_sources_year_hint, editing?.year.orEmpty())
        val title = field(Resources.string.editors_sources_title_hint, editing?.title.orEmpty())
        val within = field(Resources.string.editors_sources_within_hint, editing?.within.orEmpty())
        val publisher = field(Resources.string.editors_sources_publisher_hint, editing?.publisher.orEmpty())
        val volume = field(Resources.string.editors_sources_volume_hint, editing?.volume.orEmpty())
        val issue = field(Resources.string.editors_sources_issue_hint, editing?.issue.orEmpty())
        val pages = field(Resources.string.editors_sources_pages_hint, editing?.pages.orEmpty())
        val url = field(Resources.string.editors_sources_url_hint, editing?.url.orEmpty())

        val form = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPaddingRelative(pad, dp(8), pad, dp(8))
            addView(kindSpinner)
            listOf(authors, year, title, within, publisher, volume, issue, pages, url).forEach { input ->
                addView(input, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            }
        }
        val builder = EditorDialog(context)
            .setTitle(if (editing == null) Resources.string.editors_sources_add else Resources.string.editors_sources_edit)
            .setView(ScrollView(context).apply { addView(form) })
            .setPositiveButton(android.R.string.ok) { _, _ ->
                val cleanTitle = title.text.toString().trim()
                val cleanAuthors = authors.text.toString().trim()
                if (cleanTitle.isEmpty() && cleanAuthors.isEmpty()) return@setPositiveButton
                val chosenKind = kinds[kindSpinner.selectedItemPosition.coerceIn(0, kinds.lastIndex)].first
                val draft = Source(
                    tag = editing?.tag.orEmpty(),
                    kind = chosenKind,
                    authors = cleanAuthors,
                    year = year.text.toString().trim(),
                    title = cleanTitle.ifEmpty { cleanAuthors },
                    within = within.text.toString().trim(),
                    volume = volume.text.toString().trim(),
                    issue = issue.text.toString().trim(),
                    pages = pages.text.toString().trim(),
                    publisher = publisher.text.toString().trim(),
                    url = url.text.toString().trim()
                )
                val finalSource = if (editing != null) draft else draft.copy(tag = newTag(draft, existing.map { it.tag }.toSet()))
                val updated = if (editing != null) existing.map { if (it.tag == editing.tag) finalSource else it } else existing + finalSource
                onSaved(updated, finalSource)
            }
            .setNegativeButton(android.R.string.cancel, null)

        if (editing != null) {
            builder.setNeutralButton(Resources.string.editors_delete) { _, _ ->
                val remaining = existing.filter { it.tag != editing.tag }
                val xml = SourcesXml.write(remaining)
                edit { runTool("keepSources", xml) }
            }
        }
        builder.show()
    }

    private fun dp(value: Int) = (value * context.resources.displayMetrics.density).toInt()
}
