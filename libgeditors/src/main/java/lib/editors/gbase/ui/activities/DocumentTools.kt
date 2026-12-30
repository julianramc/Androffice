package lib.editors.gbase.ui.activities

import android.content.Context
import lib.editors.gbase.sidebar.SideTab
import lib.editors.resources.R.drawable as Icon
import lib.editors.resources.R.string as Name

/** The tools at the side for text documents. */
internal class DocumentTools(private val context: Context, private val host: EditorTools.Host, private val dialogs: ToolDialogs) {

    fun fill(groups: SideGroups, tab: SideTab) = groups.run {
        when (tab) {
            SideTab.TABLE -> table()
            SideTab.HOME -> home()
            SideTab.INSERT -> insert()
            SideTab.PAGE -> page()
            SideTab.REFERENCES -> references()
            SideTab.REVIEW -> review()
            else -> Unit
        }
    }

    private fun SideGroups.home() {
        val format = host.textFormat
        letters {
            switch(Name.editors_tool_double_strikeout, Icon.ic_editor_strikeout, "doubleStrikeout")
            textLooks()
            choice(Name.editors_tool_letter_spacing, Icon.ic_editor_letter_spacing, SPACINGS.map { it.first }) { index ->
                host.edit { runTool("letterSpacing", SPACINGS[index].second) }
            }
        }
        paragraph {
            tool(Name.editors_tool_spacing, Icon.ic_editor_height) { host.showSpacing() }
            color(Name.editors_tool_shading, Icon.ic_editor_fill, Name.editors_color_none, format.shading) { setParagraphShading(it) }
            choice(Name.editors_tool_paragraph_borders, Icon.ic_editor_border_outer, BORDERS.map { it.first }) { index ->
                host.edit { runTool("paragraphBorders", BORDERS[index].second, "000000", 0.5) }
            }
            choice(Name.editors_tool_drop_cap, Icon.ic_editor_drop_cap, DROP_CAPS.map { it.first }, DROP_CAPS.indexOfFirst { it.second == host.states.text("dropCap") }) { index ->
                host.edit { runTool("dropCap", DROP_CAPS[index].second) }
            }
        }
        group(Name.editors_group_styles) {
            command(Name.editors_tool_normal_text, Icon.ic_editor_to_text, isOn = format.style == "Normal", stays = false) { setStyle("Normal") }
            for (level in 1..3) named(context.getString(Name.editors_tool_heading, level), Icon.ic_editor_format_text, isOn = format.style == "Heading $level", stays = false) {
                host.edit { setStyle("Heading $level") }
            }
            tool(Name.editors_tool_all_styles, Icon.ic_editor_list) { host.chooseStyle(format.style) }
        }
        group(Name.editors_group_clipboard) { clipboard() }
        group(Name.editors_group_again) { history() }
    }

    private fun SideGroups.insert() {
        group(Name.editors_group_pictures) { pictures() }
        group(Name.editors_group_content) {
            tool(Name.editors_table_insert, Icon.ic_editor_table) { host.drawing.chooseTable() }
            tool(Name.editors_tool_text_to_table, Icon.ic_editor_to_table) { dialogs.textToTable() }
            chart()
        }
        group(Name.editors_group_breaks) {
            command(Name.editors_doc_break_page, Icon.ic_editor_page_break) { insertBreak("page") }
            command(Name.editors_tool_blank_page, Icon.ic_editor_page_blank) { runTool("blankPage") }
            command(Name.editors_doc_break_line, Icon.ic_editor_line_break) { insertBreak("line") }
            command(Name.editors_doc_break_column, Icon.ic_editor_columns_two) { insertBreak("column") }
            command(Name.editors_doc_break_section_page, Icon.ic_editor_section_break) { insertBreak("sectionNextPage") }
            command(Name.editors_doc_break_section_continuous, Icon.ic_editor_section_break) { insertBreak("sectionContinuous") }
        }
        group(Name.editors_group_text) {
            tool(Name.editors_link_insert, Icon.ic_editor_link) { host.inserting.showLink() }
            tool(Name.editors_bookmark, Icon.ic_editor_name) { host.document?.showBookmarks() }
            tool(Name.editors_symbol, Icon.ic_editor_symbol) { host.inserting.showSymbols() }
            tool(Name.editors_equation, Icon.ic_editor_equation) { host.inserting.showEquation() }
            tool(Name.editors_insert_date, Icon.ic_editor_date) { host.inserting.insertDate() }
        }
        // Mobile view has no headers and footers
        if (host.mobileView != true) group(Name.editors_group_header) {
            tool(Name.editors_doc_edit_header, Icon.ic_editor_valign_top) { host.document?.editHeader() }
            tool(Name.editors_doc_edit_footer, Icon.ic_editor_valign_bottom) { host.document?.editFooter() }
            command(Name.editors_doc_page_number_footer, Icon.ic_editor_page_number) { insertPageNumber(2, 2) }
            command(Name.editors_doc_page_number_header, Icon.ic_editor_page_number) { insertPageNumber(1, 0) }
            command(Name.editors_doc_page_number_here, Icon.ic_editor_page_number) { insertPageNumber(-1, 0) }
            command(Name.editors_tool_page_count, Icon.ic_editor_count) { runTool("pageCount") }
        }
        host.letters?.let { letters ->
            group(Name.editors_group_letters_list, edits = false) {
                tool(Name.editors_letters_list, Icon.ic_editor_people) { letters.chooseList() }
                tool(Name.editors_letters_field, Icon.ic_editor_add_detail) {
                    host.startEditing()
                    letters.insertField()
                }
                tool(Name.editors_letters_create, Icon.ic_editor_letters) { letters.create() }
            }
        }
        group(Name.editors_group_forms) {
            command(Name.editors_tool_check_box, Icon.ic_editor_checkbox) { runTool("checkBox") }
            tool(Name.editors_tool_drop_down, Icon.ic_editor_choice_list) { dialogs.dropDown() }
            command(Name.editors_tool_date_picker, Icon.ic_editor_date) { runTool("datePicker") }
            command(Name.editors_tool_text_field, Icon.ic_editor_field) { runTool("textField") }
        }
    }

    private fun SideGroups.page() {
        group(Name.editors_group_page) {
            tool(Name.editors_tool_page_size, Icon.ic_editor_page_setup) { host.document?.showPageSetup() }
            command(Name.editors_doc_portrait, Icon.ic_editor_page_portrait) { setPageSetup(landscape = false) }
            command(Name.editors_doc_landscape, Icon.ic_editor_page_landscape) { setPageSetup(landscape = true) }
        }
        group(Name.editors_group_margins, isPart = true) {
            for ((name, mm) in DocumentUi.MARGINS) command(name, Icon.ic_editor_margins) { setPageSetup(margins = doubleArrayOf(mm, mm, mm, mm)) }
        }
        group(Name.editors_group_columns, isPart = true) {
            val names = listOf(Name.editors_tool_one_column, Name.editors_tool_two_columns, Name.editors_tool_three_columns)
            for ((count, icon) in DocumentUi.COLUMNS) command(names[count - 1], icon) { setPageSetup(columns = count) }
        }
        group(Name.editors_group_look) {
            tool(Name.editors_page_look, Icon.ic_editor_watermark) { host.document?.showPageLook() }
            tool(Name.editors_tool_color_scheme, Icon.ic_editor_palette) { host.pages.chooseColorScheme(host.panels::dismiss) }
            tool(Name.editors_slide_design, Icon.ic_editor_format_text) { host.chooseStyle(host.textFormat.style) }
            switch(Name.editors_tool_line_numbers, Icon.ic_editor_numbering, "lineNumbers")
            switch(Name.editors_tool_hyphenation, Icon.ic_editor_hyphens, "hyphenation")
        }
    }

    private fun SideGroups.references() {
        host.sources?.let { sources ->
            group(Name.editors_group_sources) {
                tool(Name.editors_sources_cite, Icon.ic_editor_reference) { sources.cite() }
                tool(Name.editors_sources_manage, Icon.ic_editor_list) { sources.manage() }
                tool(Name.editors_sources_bibliography, Icon.ic_editor_table_contents) { sources.updateBibliography() }
            }
        }
        group(Name.editors_group_contents) {
            command(Name.editors_tool_contents_insert, Icon.ic_editor_table_contents) { addTableOfContents() }
            command(Name.editors_tool_contents_update, Icon.ic_editor_refresh) { updateTableOfContents() }
        }
        group(Name.editors_group_notes) {
            tool(Name.editors_doc_footnote, Icon.ic_editor_footnote) { host.document?.addNote(endnote = false) }
            tool(Name.editors_doc_endnote, Icon.ic_editor_footnote) { host.document?.addNote(endnote = true) }
            tool(Name.editors_notes_footnote_settings, Icon.ic_editor_format) { host.document?.showNoteSettings(endnote = false) }
            tool(Name.editors_notes_endnote_settings, Icon.ic_editor_format) { host.document?.showNoteSettings(endnote = true) }
        }
        group(Name.editors_group_captions) {
            tool(Name.editors_caption, Icon.ic_editor_image) { host.inserting.showCaption() }
            command(Name.editors_tool_figure_list, Icon.ic_editor_list) { runTool("captionList", context.getString(Name.editors_caption_figure)) }
            command(Name.editors_tool_table_list, Icon.ic_editor_list) { runTool("captionList", context.getString(Name.editors_caption_table)) }
            tool(Name.editors_tool_cross_reference, Icon.ic_editor_reference) { dialogs.crossReference() }
            tool(Name.editors_bookmark, Icon.ic_editor_name) { host.document?.showBookmarks() }
            command(Name.editors_tool_update_fields, Icon.ic_editor_refresh) { runTool("updateFields") }
        }
    }

    private fun SideGroups.review() {
        commenting()
        group(Name.editors_group_changes) {
            val tracks = host.state?.structure?.trackChanges == true
            if (!host.changesAreForced()) command(Name.editors_doc_track_changes, Icon.ic_editor_review, isOn = tracks) { setTrackChanges(!tracks) }
            command(Name.editors_doc_previous_change, Icon.ic_editor_up, stays = true) { reviewAction("previous") }
            command(Name.editors_doc_next_change, Icon.ic_editor_down, stays = true) { reviewAction("next") }
            command(Name.editors_doc_accept_all, Icon.ic_editor_done_all) { reviewAction("acceptAll") }
            command(Name.editors_doc_reject_all, Icon.ic_editor_remove_done) { reviewAction("rejectAll") }
            command(Name.editors_doc_show_markup, Icon.ic_editor_view) { setReviewMode(0) }
            command(Name.editors_doc_show_final, Icon.ic_editor_check) { setReviewMode(1) }
            command(Name.editors_doc_show_original, Icon.ic_editor_history) { setReviewMode(2) }
        }
        group(Name.editors_group_language) {
            host.spellCheck?.let { on -> tool(Name.editors_spell_check, Icon.ic_editor_spellcheck, isOn = on) { host.setSpellCheck(!on) } }
            tool(Name.editors_document_language, Icon.ic_editor_language) { host.chooseDocumentLanguage() }
            tool(Name.editors_doc_statistics, Icon.ic_editor_count) { host.document?.showStatistics() }
        }
    }

    private fun SideGroups.table() {
        tableCells(host.state?.structure?.canMergeCells == true, inDocument = true)
        group(Name.editors_group_whole_table) {
            tableLook()
            val repeats = host.states.isOn("repeatsHeader")
            command(Name.editors_tool_repeat_header, Icon.ic_editor_repeat, isOn = repeats) { setTableHeaderRow(!repeats) }
            command(Name.editors_tool_table_left, Icon.ic_editor_align_left, isOn = host.states.number("tablePlace") == 0.0) { runTool("tablePlace", 0) }
            command(Name.editors_tool_table_center, Icon.ic_editor_align_center, isOn = host.states.number("tablePlace") == 1.0) { runTool("tablePlace", 1) }
            command(Name.editors_tool_table_right, Icon.ic_editor_align_right, isOn = host.states.number("tablePlace") == 2.0) { runTool("tablePlace", 2) }
            command(Name.editors_tool_table_sum, Icon.ic_editor_sum) { runTool("tableFormula", "=SUM(ABOVE)") }
            command(Name.editors_tool_table_average, Icon.ic_editor_function) { runTool("tableFormula", "=AVERAGE(ABOVE)") }
            command(Name.editors_tool_table_to_text, Icon.ic_editor_to_text) { runTool("tableToText", "tab") }
            command(Name.editors_doc_delete_table, Icon.ic_editor_delete) { tableAction("deleteTable") }
        }
    }

    private companion object {
        val SPACINGS = listOf(
            Name.editors_tool_letter_spacing_tight to -0.3, Name.editors_tool_letter_spacing_normal to 0.0,
            Name.editors_tool_letter_spacing_wide to 0.5, Name.editors_tool_letter_spacing_wider to 1.5
        )
        val BORDERS = listOf(
            Name.editors_tool_borders_box to listOf("left", "top", "right", "bottom"), Name.editors_tool_borders_top_bottom to listOf("top", "bottom"),
            Name.editors_cells_borders_top to listOf("top"), Name.editors_cells_borders_bottom to listOf("bottom"),
            Name.editors_cells_borders_left to listOf("left"), Name.editors_cells_borders_right to listOf("right"), Name.editors_cells_borders_none to emptyList()
        )
        val DROP_CAPS = listOf(Name.editors_tool_drop_cap_none to "", Name.editors_tool_drop_cap_text to "text", Name.editors_tool_drop_cap_margin to "margin")
    }
}

/** Rows, columns and cells of the table at the cursor, of a document or a slide. */
internal fun SideGroups.tableCells(canMerge: Boolean, inDocument: Boolean) {
    group(Name.editors_group_rows) {
        command(Name.editors_doc_row_above, Icon.ic_editor_table_row_above, stays = true) { tableAction("rowAbove") }
        command(Name.editors_doc_row_below, Icon.ic_editor_table_row_below, stays = true) { tableAction("rowBelow") }
        command(Name.editors_doc_column_left, Icon.ic_editor_table_column_left, stays = true) { tableAction("columnLeft") }
        command(Name.editors_doc_column_right, Icon.ic_editor_table_column_right, stays = true) { tableAction("columnRight") }
        command(Name.editors_doc_delete_row, Icon.ic_editor_table_delete_row, stays = true) { tableAction("deleteRow") }
        command(Name.editors_doc_delete_column, Icon.ic_editor_table_delete_column, stays = true) { tableAction("deleteColumn") }
        command(Name.editors_table_even_columns, Icon.ic_editor_width) { evenTableCells(columns = true) }
        command(Name.editors_table_even_rows, Icon.ic_editor_height) { evenTableCells(columns = false) }
    }
    group(Name.editors_group_cells) {
        command(Name.editors_doc_merge_cells, Icon.ic_editor_merge_cells, isEnabled = canMerge) { tableAction("merge") }
        splitCells()
        color(Name.editors_tool_cell_color, Icon.ic_editor_fill, Name.editors_color_none) { setTableCellFill(it) }
        choice(Name.editors_cells_borders, Icon.ic_editor_border_all, FormatPanel.TABLE_BORDERS.map { it.second }) { index -> applyBorders(FormatPanel.TABLE_BORDERS[index].third) }
    }
    group(Name.editors_group_in_cells, isPart = true) {
        cellPlaces()
        if (inDocument) {
            command(Name.editors_tool_text_level, Icon.ic_editor_format_text) { runTool("cellTextTurn", 0) }
            command(Name.editors_text_rotate_up, Icon.ic_editor_rotate_left) { runTool("cellTextTurn", 90) }
            command(Name.editors_text_rotate_down, Icon.ic_editor_rotate) { runTool("cellTextTurn", -90) }
        }
    }
}
