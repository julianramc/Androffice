package lib.editors.gbase.ui.activities

import android.content.Context
import lib.editors.base.engine.Alignment
import lib.editors.base.engine.CellFormat
import lib.editors.base.engine.DrawingAlign
import lib.editors.base.engine.DrawingOrder
import lib.editors.base.engine.EditorDocument
import lib.editors.base.engine.EditorState
import lib.editors.base.engine.ListKind
import lib.editors.base.engine.TextFormat
import lib.editors.base.engine.ToolStates
import lib.editors.gbase.pdf.PageNumberFormat
import lib.editors.gbase.pdf.PdfContinuousTool
import lib.editors.gbase.pdf.StampPosition
import lib.editors.gbase.ribbon.RibbonFormat
import lib.editors.gbase.ribbon.RibbonTool
import lib.editors.gbase.sidebar.SideGroup
import lib.editors.gbase.sidebar.SideKind
import lib.editors.gbase.sidebar.SideTab
import lib.editors.gbase.sidebar.SideTool
import lib.editors.resources.R.drawable as Icon
import lib.editors.resources.R.string as Name
import java.io.File

/**
 * What the tools at the side ([SideToolsUi]) do, by the kind of document and the theme: everything
 * the editor has in its menus and panels, and the tools that are only here ([EditorDocument.runTool]).
 */
internal class EditorTools(private val context: Context, private val host: Host) {

    /** The editor as the tools use it. What may be null can't be done with this document, or not now. */
    interface Host {
        val kind: SideKind
        val isEditing: Boolean

        /** From viewing to editing, if it isn't yet. */
        fun startEditing()

        val state: EditorState?
        val textFormat: TextFormat
        val cellFormat: CellFormat?

        /** What is on of the tools ([EditorDocument.toolStates]), read while they show. */
        val states: ToolStates

        fun edit(command: EditorDocument.() -> EditorState)

        fun <T> read(query: EditorDocument.() -> T?, onResult: (T?) -> Unit)

        val panels: PanelHost
        val colors: ColorPicker
        val previews: PreviewPicker

        val document: DocumentUi?
        val letters: LettersUi?
        val sources: SourcesUi?
        val slides: SlidesUi?
        val sheet: SpreadsheetUi?
        val data: DataUi
        val drawing: DrawingUi
        val inserting: EditingToolsUi
        val charts: ChartUi
        val pages: PageSettingsUi
        val comments: CommentsUi?
        val file: FileUi
        val pdf: PdfHost?

        fun paste(textOnly: Boolean)
        fun copy(cut: Boolean)
        fun showFormat()
        fun showSpacing()
        fun chooseStyle(current: String)
        fun chooseCellStyle(current: String)
        fun chooseList(kind: ListKind)
        fun chooseTableStyle()
        fun chooseDesign()
        fun chooseBackground()
        fun cropPicture()
        fun changesAreForced(): Boolean

        /** The format brush: on until something was painted. */
        val isPainting: Boolean
        fun togglePainting()

        val isPenOn: Boolean
        val pen: (() -> Unit)?
        val search: (() -> Unit)?
        val commands: () -> Unit
        val addComment: (() -> Unit)?
        val contents: (() -> Unit)?
        val goToPage: (() -> Unit)?

        /** Null where there is none. */
        val spellCheck: Boolean?
        fun setSpellCheck(on: Boolean)
        fun chooseDocumentLanguage()

        val mobileView: Boolean?
        fun toggleMobileView()
        val ruler: Boolean?
        fun toggleRuler()
        val pageColors: (() -> Unit)?
        var screenStaysOn: Boolean
        val openBeside: (() -> Unit)?

        val assistant: (() -> Unit)?
        val ocr: Pair<Int, () -> Unit>?
        val dictate: (() -> Unit)?
        val readAloud: (() -> Unit)?

        val save: (() -> Unit)?
        val isModified: Boolean
        val versions: (() -> Unit)?
        val setPassword: (() -> Unit)?
        val removePassword: (() -> Unit)?
        val encoding: Pair<Int, () -> Unit>?
        val homeIcon: (() -> Unit)?
        val exports: SlidesExport?
    }

    /** What is only for PDFs. */
    interface PdfHost {
        val page: Int
        val pageCount: Int
        fun editText()
        val canEditText: Boolean
        fun addTextBox()
        fun addCallout()
        fun drawSignature()
        /** Puts a picture on the page shown, so wide, selected to be moved. */
        fun place(picture: File, widthMm: Double)
        /** A picture of the device, no wider or higher than that. */
        fun insertPicture(sizeMm: Double)
        fun takePhoto()
        /** Where to draw what is put on the page. */
        val pictures: File
        fun changePages(command: EditorDocument.(page: Int) -> EditorState)
        val redact: (() -> Unit)?
        /** The app's own tools for PDF files; null without them. */
        fun open(tool: PdfTool): (() -> Unit)?
        val activeContinuousTool: PdfContinuousTool?
        val activeMarkupColor: String
        fun toggleContinuousTool(tool: PdfContinuousTool)
        fun setMarkupColor(hex: String)
        fun clearPageInk()
        fun addLink(target: String)
        val isFormDesignMode: Boolean
        fun setFormDesignMode(on: Boolean)
        fun addFormField(kind: String, options: List<String> = emptyList())
        fun applyWatermark(text: String, color: Int, diagonal: Boolean, allPages: Boolean)
        fun applyPageNumbers(format: PageNumberFormat, position: StampPosition, prefix: String, startAt: Int)
        fun openNavDrawer(tab: PdfNavDrawerUi.Tab = PdfNavDrawerUi.Tab.PAGES)
    }

    /** Screens of the app that take a PDF. */
    enum class PdfTool { ORGANIZE, CERTIFICATE, CONVERT }

    private val dialogs by lazy { ToolDialogs(context, host) }
    private val header by lazy { HomeTools(context, host) }
    private val documents by lazy { DocumentTools(context, host, dialogs) }
    private val sheets by lazy { SheetTools(context, host, dialogs) }
    private val slides by lazy { SlideTools(context, host, dialogs) }
    private val pdfs by lazy { PdfTools(context, host, dialogs) }

    private var headerCreated = false

    fun header(tab: SideTab) = if (tab != SideTab.HOME) null else header.view.also {
        headerCreated = true
        header.update()
    }

    /** Shows the current format above the tools. */
    fun updateHeader() {
        if (headerCreated) header.update()
    }

    fun groups(tab: SideTab): List<SideGroup> {
        return SideGroups(context, host, dialogs).apply {
            when (tab) {
                SideTab.DRAWING -> drawing()
                SideTab.VIEW -> viewing()
                SideTab.ASSISTANT -> assisting()
                SideTab.FILE -> filing()
                else -> when (host.kind) {
                    SideKind.DOCUMENT -> documents.fill(this, tab)
                    SideKind.SHEET -> sheets.fill(this, tab)
                    SideKind.SLIDES -> slides.fill(this, tab)
                    SideKind.PDF -> pdfs.fill(this, tab)
                    SideKind.READER -> Unit
                }
            }
        }.groups
    }

    // ---------------------------------------------------------------------------------
    // What is selected: pictures, shapes, charts

    private fun SideGroups.drawing() {
        val chart = host.state?.chart
        val isPdf = host.kind == SideKind.PDF
        val drawings = host.state?.drawings.orEmpty().count { !it.tracking }
        if (chart != null) group(Name.editors_group_chart) {
            tool(Name.editors_tool_chart_type, Icon.ic_editor_chart) {
                host.charts.chooseType(Name.editors_chart_type, chart.type) { type -> host.edit { setChartType(type) } }
            }
            tool(Name.editors_chart_data, Icon.ic_editor_table) { if (chart.dataInCells) host.charts.editRange(chart) { } else host.charts.editData { } }
            tool(Name.editors_chart_titles, Icon.ic_editor_format_text) { host.charts.showTitles(chart) { } }
            command(Name.editors_chart_switch, Icon.ic_editor_transpose, stays = true) { switchChartRowCol() }
        }
        group(Name.editors_group_object) {
            tool(Name.editors_tool_more_settings, Icon.ic_editor_format) { host.showFormat() }
            color(Name.editors_shape_fill, Icon.ic_editor_fill, Name.editors_color_none) { color -> setShapeFill(color) }
            color(Name.editors_shape_outline, Icon.ic_editor_border_outer, Name.editors_color_none) { color -> setShapeOutline(color) }
            if (chart == null && !isPdf) {
                tool(Name.editors_crop, Icon.ic_editor_crop) { host.cropPicture() }
                tool(Name.editors_tool_change_shape, Icon.ic_editor_shapes) { host.drawing.chooseShape { preset -> runTool("changeShape", preset) } }
            }
            command(Name.editors_tool_delete_object, Icon.ic_editor_delete) { deleteDrawing() }
        }
        group(Name.editors_group_order) {
            command(Name.editors_tool_to_front, Icon.ic_editor_to_front, stays = true) { arrange(DrawingOrder.TO_FRONT) }
            command(Name.editors_tool_forward, Icon.ic_editor_up, stays = true) { arrange(DrawingOrder.FORWARD) }
            command(Name.editors_tool_backward, Icon.ic_editor_down, stays = true) { arrange(DrawingOrder.BACKWARD) }
            command(Name.editors_tool_to_back, Icon.ic_editor_to_back, stays = true) { arrange(DrawingOrder.TO_BACK) }
            if (!isPdf) {
                command(Name.editors_tool_group, Icon.ic_editor_cells_group, isEnabled = drawings > 1) { group(true) }
                command(Name.editors_tool_ungroup, Icon.ic_editor_cells_ungroup) { group(false) }
            }
        }
        if (!isPdf) {
            group(Name.editors_group_turn) {
                command(Name.editors_drawing_turn_left, Icon.ic_editor_rotate_left, stays = true) { rotateDrawing(-QUARTER) }
                command(Name.editors_drawing_turn_right, Icon.ic_editor_rotate, stays = true) { rotateDrawing(QUARTER) }
                command(Name.editors_drawing_flip_horizontal, Icon.ic_editor_flip, stays = true) { flipDrawing(true) }
                command(Name.editors_drawing_flip_vertical, Icon.ic_editor_flip_vertical, stays = true) { flipDrawing(false) }
            }
            group(Name.editors_objects_align) {
                for ((name, icon, how) in ALIGNS) command(name, icon, stays = true) { alignDrawings(how) }
            }
            if (chart == null) {
                group(Name.editors_group_shapes) {
                    for ((name, icon, how) in JOINS) tool(name, icon) { host.asking("mergeShapes", how) { if (it != true) dialogs.toast(Name.editors_tool_merge_shapes_two) } }
                }
                group(Name.editors_group_shape_text, isPart = true) {
                    for ((name, icon, place) in PLACES) command(name, icon, stays = true) { runTool("shapeTextPlace", place) }
                }
            }
        }
    }

    // As the Delete key does
    private fun EditorDocument.deleteDrawing() = if (host.kind == SideKind.PDF) deleteSelection() else keyDown(DELETE_KEY)

    // ---------------------------------------------------------------------------------
    // The same in every document

    private fun SideGroups.viewing() {
        when (host.kind) {
            SideKind.SHEET -> sheets.view(this)
            else -> group(Name.editors_group_reading, edits = false) {
                host.mobileView?.let { on -> tool(Name.editors_doc_mobile_view, Icon.ic_editor_mobile_view, isOn = on) { host.toggleMobileView() } }
                host.ruler?.let { on -> tool(Name.editors_ruler, Icon.ic_editor_ruler, isOn = on) { host.toggleRuler() } }
                if (host.kind == SideKind.DOCUMENT && host.isEditing) command(Name.editors_tool_marks, Icon.ic_editor_marks, isOn = host.states.isOn("marks")) { runTool("marks", !host.states.isOn("marks")) }
                host.pageColors?.let { tool(Name.editors_page_colors, Icon.ic_editor_night, run = it) }
            }
        }
        group(Name.editors_group_moving, edits = false) {
            host.search?.let { tool(Name.editors_search, Icon.ic_editor_search, run = it) }
            host.contents?.let { tool(Name.editors_pages_contents, Icon.ic_editor_outline, run = it) }
            host.goToPage?.let { tool(Name.editors_tool_go_to_page, Icon.ic_editor_page_find, run = it) }
            if (host.kind == SideKind.SHEET) {
                tool(Name.editors_tool_go_to_cell, Icon.ic_editor_place) { dialogs.goToCell() }
                tool(Name.editors_tool_names, Icon.ic_editor_name) { dialogs.chooseName() }
            }
            tool(Name.editors_command, Icon.ic_editor_bolt, run = host.commands)
        }
        group(Name.editors_group_window, edits = false) {
            tool(Name.editors_keep_screen_on, Icon.ic_editor_screen_on, isOn = host.screenStaysOn) { host.screenStaysOn = !host.screenStaysOn }
            host.openBeside?.let { tool(Name.editors_open_beside, Icon.ic_editor_beside, run = it) }
        }
    }

    private fun SideGroups.assisting() {
        group(Name.editors_group_ai, edits = false) {
            host.assistant?.let { tool(Name.editors_assistant, Icon.ic_editor_assistant, run = it) }
            host.ocr?.let { (name, run) -> tool(name, Icon.ic_editor_ocr, run = run) }
        }
        group(Name.editors_group_voice, edits = false) {
            host.readAloud?.let { tool(Name.editors_read_aloud, Icon.ic_editor_read_aloud, run = it) }
            host.dictate?.let { tool(Name.editors_dictate, Icon.ic_editor_mic, run = it) }
        }
    }

    private fun SideGroups.filing() {
        group(Name.editors_group_save, edits = false) {
            host.save?.let { tool(Name.editors_save, Icon.ic_editor_save, isEnabled = host.isModified, run = it) }
            for ((name, icon, run) in host.file.actions()) tool(name, icon, run = run)
            host.exports?.let { exports(it) }
        }
        group(Name.editors_group_document, edits = false) {
            if (host.kind != SideKind.PDF && host.kind != SideKind.READER && host.isEditing) {
                tool(Name.editors_tool_properties, Icon.ic_editor_info) { dialogs.editProperties() }
            }
            host.versions?.let { tool(Name.editors_versions, Icon.ic_editor_history, run = it) }
            host.setPassword?.let {
                tool(if (host.removePassword == null) Name.editors_password_protect else Name.editors_password_change, Icon.ic_editor_lock, run = it)
            }
            host.removePassword?.let { tool(Name.editors_password_remove, Icon.ic_editor_lock_open, run = it) }
            host.encoding?.let { (name, run) -> tool(name, Icon.ic_editor_encoding, run = run) }
            host.homeIcon?.let { tool(Name.editors_file_icon, Icon.ic_editor_icon, run = it) }
        }
    }

    companion object {
        private const val QUARTER = 90
        private const val DELETE_KEY = 46

        private val ALIGNS = listOf(
            Triple(Name.editors_objects_left, Icon.ic_editor_objects_left, DrawingAlign.LEFT),
            Triple(Name.editors_objects_center, Icon.ic_editor_objects_center, DrawingAlign.CENTER),
            Triple(Name.editors_objects_right, Icon.ic_editor_objects_right, DrawingAlign.RIGHT),
            Triple(Name.editors_objects_top, Icon.ic_editor_objects_top, DrawingAlign.TOP),
            Triple(Name.editors_objects_middle, Icon.ic_editor_objects_middle, DrawingAlign.MIDDLE),
            Triple(Name.editors_objects_bottom, Icon.ic_editor_objects_bottom, DrawingAlign.BOTTOM),
            Triple(Name.editors_objects_across, Icon.ic_editor_objects_across, DrawingAlign.ACROSS),
            Triple(Name.editors_objects_down, Icon.ic_editor_objects_down, DrawingAlign.DOWN)
        )
        private val JOINS = listOf(
            Triple(Name.editors_tool_unite, Icon.ic_editor_join_unite, "unite"),
            Triple(Name.editors_tool_subtract, Icon.ic_editor_join_subtract, "subtract"),
            Triple(Name.editors_tool_intersect, Icon.ic_editor_join_intersect, "intersect"),
            Triple(Name.editors_tool_exclude, Icon.ic_editor_join_exclude, "exclude"),
            Triple(Name.editors_tool_divide, Icon.ic_editor_shapes, "divide")
        )

        /** Where text goes in its cell or shape. */
        val PLACES = listOf(
            Triple(Name.editors_tool_cell_top, Icon.ic_editor_valign_top, "top"),
            Triple(Name.editors_tool_cell_middle, Icon.ic_editor_valign_middle, "middle"),
            Triple(Name.editors_tool_cell_bottom, Icon.ic_editor_valign_bottom, "bottom")
        )
    }
}

/** Runs a tool that tells something ([EditorDocument.toolResult]), then gives it on. */
internal fun EditorTools.Host.asking(name: String, vararg arguments: Any?, onResult: (Any?) -> Unit) {
    edit { runTool(name, *arguments) }
    read({ toolResult() }, onResult)
}

/** The format at the cursor as tools show it. */
internal val EditorTools.Host.format: RibbonFormat get() = cellFormat?.let { RibbonFormat.of(it) } ?: RibbonFormat.of(textFormat)

/** Fills the groups of a theme. While the document is only viewed, a tool that changes it starts editing first. */
internal class SideGroups(private val context: Context, private val host: EditorTools.Host, private val dialogs: ToolDialogs) {

    val groups = mutableListOf<SideGroup>()

    /** [edits]: its tools change the document; [isPart]: see [SideGroup]. */
    fun group(title: Int, edits: Boolean = true, isPart: Boolean = false, fill: Tools.() -> Unit) {
        groups += SideGroup(context.getString(title), Tools(edits).apply(fill).tools, isPart)
    }

    inner class Tools(private val edits: Boolean) {

        val tools = mutableListOf<SideTool>()

        fun tool(name: Int, icon: Int, isOn: Boolean? = null, isEnabled: Boolean = true, stays: Boolean = isOn != null, run: () -> Unit) =
            named(context.getString(name), icon, isOn, isEnabled, stays, run)

        fun named(name: String, icon: Int, isOn: Boolean? = null, isEnabled: Boolean = true, stays: Boolean = isOn != null, run: () -> Unit) {
            tools += SideTool(name, icon, isOn, isEnabled, stays) {
                if (edits) host.startEditing()
                run()
            }
        }

        /** A tool that is one command. */
        fun command(
            name: Int, icon: Int, isOn: Boolean? = null, isEnabled: Boolean = true, stays: Boolean = isOn != null, command: EditorDocument.() -> EditorState
        ) = tool(name, icon, isOn, isEnabled, stays) { host.edit(command) }

        /** One of [EditorDocument.runTool]'s that is on or off, by its state's name. */
        fun switch(name: Int, icon: Int, tool: String, state: String = tool) {
            val on = host.states.isOn(state)
            command(name, icon, isOn = on) { runTool(tool, !on) }
        }

        /** Of the format's: on or off at the cursor. */
        fun mark(name: Int, icon: Int, mark: RibbonTool, command: EditorDocument.(on: Boolean) -> EditorState) {
            val on = host.format.isOn(mark)
            command(name, icon, isOn = on) { command(!on) }
        }

        fun align(name: Int, icon: Int, alignment: Alignment) = command(name, icon, isOn = host.format.alignment == alignment) { setAlignment(alignment) }

        /** A colour to choose; [none] names no colour. */
        fun color(name: Int, icon: Int, none: Int?, current: String = "", command: EditorDocument.(String?) -> EditorState) = tool(name, icon) {
            host.colors.load { host.colors.choose(context.getString(name), current, none, host.panels::dismiss) { color -> host.edit { command(color) } } }
        }

        /** A few things to choose one from. */
        fun choice(name: Int, icon: Int, options: List<Int>, selected: Int = -1, onChoose: (Int) -> Unit) = tool(name, icon) {
            host.panels.choose(context.getString(name), options.map { context.getString(it) }, selected, onChoose = onChoose)
        }

        fun exports(exports: SlidesExport) {
            tool(Name.editors_tool_pictures_of_slides, Icon.ic_editor_pictures) { exports.choosePictures() }
            tool(Name.editors_tool_notes_pdf, Icon.ic_editor_to_text) { exports.notes() }
        }

        fun clipboard() {
            tool(Name.editors_tool_cut, Icon.ic_editor_cut) { host.copy(cut = true) }
            tool(Name.editors_tool_copy, Icon.ic_editor_copy) { host.copy(cut = false) }
            tool(Name.editors_tool_paste, Icon.ic_editor_paste) { host.paste(textOnly = false) }
            tool(Name.editors_paste_text, Icon.ic_editor_paste_text) { host.paste(textOnly = true) }
            tool(Name.editors_painter, Icon.ic_editor_painter, isOn = host.isPainting, stays = false) { host.togglePainting() }
            tool(Name.editors_painter_paste, Icon.ic_editor_format) { host.inserting.pasteFormat() }
            command(Name.editors_tool_select_all, Icon.ic_editor_select) { selectAll() }
        }

        fun history() {
            val toolbar = host.state?.toolbar
            command(Name.editors_undo, Icon.ic_editor_undo, isEnabled = toolbar?.canUndo == true, stays = true) { undo() }
            command(Name.editors_redo, Icon.ic_editor_redo, isEnabled = toolbar?.canRedo == true, stays = true) { redo() }
            host.search?.let { tool(Name.editors_search_replace, Icon.ic_editor_find_replace, run = it) }
        }

        fun pictures(textBox: Boolean = true) {
            tool(Name.editors_insert_picture, Icon.ic_editor_image) { host.drawing.pickPicture() }
            tool(Name.editors_insert_photo, Icon.ic_editor_camera) { host.drawing.takePhoto() }
            tool(Name.editors_insert_shape, Icon.ic_editor_shapes) { host.drawing.chooseShape { preset -> insertShape(preset) } }
            if (textBox) host.drawing.insertTextBox?.let { insert -> tool(Name.editors_text_box, Icon.ic_editor_text_box) { insert() } }
            tool(Name.editors_tool_wordart, Icon.ic_editor_wordart) {
                host.previews.show(context.getString(Name.editors_tool_wordart), "wordArt", columnWidthDp = WORD_ART_DP) { style -> host.edit { runTool("wordArt", style.id.toInt()) } }
            }
            tool(Name.editors_smartart_insert, Icon.ic_editor_smartart) { host.charts.chooseSmartArt() }
            host.pen?.let { tool(Name.editors_pdf_pen, Icon.ic_editor_pen, isOn = host.isPenOn, stays = false, run = it) }
        }

        fun splitCells() = tool(Name.editors_doc_split_cell, Icon.ic_editor_columns_three) { dialogs.splitCells() }

        fun applyBorders(kind: String) = host.edit { setTableBorders(kind) }

        /** Where the text is in a table's cells. */
        fun cellPlaces() {
            val current = host.states.text("cellPlace")
            for ((name, icon, place) in EditorTools.PLACES) command(name, icon, isOn = place == current) { runTool("cellPlace", place) }
        }

        fun tableLook() {
            tool(Name.editors_table_style, Icon.ic_editor_palette) { host.chooseTableStyle() }
            tool(Name.editors_table_size, Icon.ic_editor_format) { host.showFormat() }
        }

        fun chart() = tool(Name.editors_chart_insert, Icon.ic_editor_chart) {
            host.charts.chooseType(Name.editors_chart_insert) { type -> host.edit { insertChart(type) } }
        }
    }

    /** Bold and its like, as text and cells have them. */
    fun letters(more: Tools.() -> Unit) = group(Name.editors_group_letters) {
        mark(Name.editors_bold, Icon.ic_editor_bold, RibbonTool.BOLD) { setBold(it) }
        mark(Name.editors_italic, Icon.ic_editor_italic, RibbonTool.ITALIC) { setItalic(it) }
        mark(Name.editors_underline, Icon.ic_editor_underline, RibbonTool.UNDERLINE) { setUnderline(it) }
        mark(Name.editors_tool_strikeout, Icon.ic_editor_strikeout, RibbonTool.STRIKEOUT) { setStrikeout(it) }
        more()
    }

    /** Alignment, lists and indents of text. */
    fun paragraph(more: Tools.() -> Unit) = group(Name.editors_group_paragraph) {
        align(Name.editors_align_left, Icon.ic_editor_align_left, Alignment.LEFT)
        align(Name.editors_align_center, Icon.ic_editor_align_center, Alignment.CENTER)
        align(Name.editors_align_right, Icon.ic_editor_align_right, Alignment.RIGHT)
        align(Name.editors_align_justify, Icon.ic_editor_align_justify, Alignment.JUSTIFY)
        mark(Name.editors_tool_bullets, Icon.ic_editor_bullets, RibbonTool.BULLETS) { setList(0, if (it) 1 else -1) }
        mark(Name.editors_tool_numbering, Icon.ic_editor_numbering, RibbonTool.NUMBERS) { setList(1, if (it) 1 else -1) }
        tool(Name.editors_list_bullet_styles, Icon.ic_editor_list) { host.chooseList(ListKind.BULLETS) }
        tool(Name.editors_list_numbering_styles, Icon.ic_editor_multilevel) { host.chooseList(ListKind.NUMBERS) }
        command(Name.editors_format_indent_less, Icon.ic_editor_indent_less, stays = true) { indent(false) }
        command(Name.editors_format_indent_more, Icon.ic_editor_indent_more, stays = true) { indent(true) }
        tool(Name.editors_format_line_spacing, Icon.ic_editor_line_spacing) { host.showSpacing() }
        more()
    }

    /** Colours, small letters and the like of text. */
    fun Tools.textLooks() {
        val format = host.textFormat
        color(Name.editors_format_color, Icon.ic_editor_text_color, Name.editors_color_automatic, format.color) { setTextColor(it) }
        color(Name.editors_format_highlight, Icon.ic_editor_marker, Name.editors_color_none, format.highlight) { setHighlight(it) }
        mark(Name.editors_tool_subscript, Icon.ic_editor_subscript, RibbonTool.SUBSCRIPT) { setBaseline(if (it) 1 else 0) }
        mark(Name.editors_tool_superscript, Icon.ic_editor_superscript, RibbonTool.SUPERSCRIPT) { setBaseline(if (it) 2 else 0) }
        tool(Name.editors_case, Icon.ic_editor_case) { host.inserting.showCase() }
        command(Name.editors_format_all_caps, Icon.ic_editor_caps, isOn = format.caps) { setCaps(!format.caps) }
        command(Name.editors_format_small_caps, Icon.ic_editor_format_text, isOn = format.smallCaps) { setSmallCaps(!format.smallCaps) }
        command(Name.editors_tool_clear_format, Icon.ic_editor_clear_format) { clearFormatting() }
    }

    /** Notes of others, with [more] of them. */
    fun commenting() = group(Name.editors_group_comments, edits = false) {
        host.addComment?.let { tool(Name.editors_comments_add, Icon.ic_editor_comment, run = it) }
        host.comments?.let { comments -> tool(Name.editors_comments_all, Icon.ic_editor_outline) { comments.show() } }
        if (host.comments?.canComment == true && host.kind != SideKind.PDF) {
            command(Name.editors_tool_resolve_comments, Icon.ic_editor_done_all) { runTool("resolveComments") }
            tool(Name.editors_tool_delete_comments, Icon.ic_editor_comments_off) {
                EditorDialog(context)
                    .setMessage(Name.editors_tool_delete_comments_ask)
                    .setPositiveButton(Name.editors_delete) { _, _ -> host.edit { runTool("removeComments") } }
                    .setNegativeButton(android.R.string.cancel, null)
                    .show()
            }
        }
    }

    private companion object {
        const val WORD_ART_DP = 104
    }
}
