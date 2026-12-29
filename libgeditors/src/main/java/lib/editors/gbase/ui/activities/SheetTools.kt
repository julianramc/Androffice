package lib.editors.gbase.ui.activities

import android.content.Context
import lib.editors.base.engine.Alignment
import lib.editors.base.engine.CellFormat
import lib.editors.base.engine.EditorState
import lib.editors.gbase.ribbon.RibbonTool
import lib.editors.gbase.sidebar.SideTab
import lib.editors.resources.R.drawable as Icon
import lib.editors.resources.R.string as Name

/** The tools at the side for spreadsheets. */
internal class SheetTools(private val context: Context, private val host: EditorTools.Host, private val dialogs: ToolDialogs) {

    private val sheet get() = host.state?.sheet
    private val format get() = host.cellFormat ?: CellFormat()
    private val states get() = host.states

    fun fill(groups: SideGroups, tab: SideTab) = groups.run {
        when (tab) {
            SideTab.HOME -> home()
            SideTab.INSERT -> insert()
            SideTab.FORMULAS -> formulas()
            SideTab.DATA -> data()
            SideTab.PAGE -> page()
            SideTab.REVIEW -> review()
            else -> Unit
        }
    }

    private fun SideGroups.home() {
        letters {
            command(Name.editors_tool_subscript, Icon.ic_editor_subscript, stays = true) { runTool("cellBaseline", 1) }
            command(Name.editors_tool_superscript, Icon.ic_editor_superscript, stays = true) { runTool("cellBaseline", 2) }
            color(Name.editors_format_color, Icon.ic_editor_text_color, null, format.color) { setTextColor(it) }
            tool(Name.editors_case, Icon.ic_editor_case) { host.inserting.showCase() }
        }
        group(Name.editors_group_cells) {
            color(Name.editors_tool_cell_color, Icon.ic_editor_fill, Name.editors_color_none, format.fill) { setCellFill(it) }
            choice(Name.editors_cells_borders, Icon.ic_editor_border_all, CellFormatPanel.BORDERS.map { it.second }) { index ->
                host.edit { setBorders(CellFormatPanel.BORDERS[index].third) }
            }
            mark(Name.editors_cells_merge, Icon.ic_editor_merge_cells, RibbonTool.MERGE) { setMerge(it) }
            mark(Name.editors_cells_wrap, Icon.ic_editor_wrap_text, RibbonTool.WRAP) { setWrap(it) }
            tool(Name.editors_cells_cell_style, Icon.ic_editor_palette) { host.chooseCellStyle(format.style) }
            choice(Name.editors_tool_text_direction, Icon.ic_editor_rotate_left, CellFormatPanel.TEXT_ANGLES.map { it.first }, CellFormatPanel.TEXT_ANGLES.indexOfFirst { it.second == format.angle }) { index ->
                host.edit { setTextAngle(CellFormatPanel.TEXT_ANGLES[index].second) }
            }
            tool(Name.editors_tool_more_settings, Icon.ic_editor_format) { host.showFormat() }
        }
        group(Name.editors_group_align) {
            align(Name.editors_align_left, Icon.ic_editor_align_left, Alignment.LEFT)
            align(Name.editors_align_center, Icon.ic_editor_align_center, Alignment.CENTER)
            align(Name.editors_align_right, Icon.ic_editor_align_right, Alignment.RIGHT)
            for ((icon, name, value) in CellFormatPanel.VERTICAL_ALIGNS) command(name, icon, isOn = format.verticalAlign == value) { setVerticalAlign(value) }
            command(Name.editors_format_indent_less, Icon.ic_editor_indent_less, stays = true) { runTool("cellIndent", -1) }
            command(Name.editors_format_indent_more, Icon.ic_editor_indent_more, stays = true) { runTool("cellIndent", 1) }
        }
        group(Name.editors_group_numbers) {
            for ((name, type, icon) in CellFormatPanel.NUMBER_FORMATS) command(name, icon, isOn = format.numFormatType == type) { setNumberFormatType(type) }
            command(Name.editors_tool_fewer_decimals, Icon.ic_editor_decimals_less, stays = true) { changeDecimals(false) }
            command(Name.editors_tool_more_decimals, Icon.ic_editor_decimals_more, stays = true) { changeDecimals(true) }
            tool(Name.editors_tool_number_formats, Icon.ic_editor_list) { dialogs.chooseNumberFormat(format.numFormat) }
        }
        group(Name.editors_group_clipboard) {
            clipboard()
            for ((name, icon, what) in PASTES) tool(name, icon) { dialogs.pasteSpecial(what) }
        }
        group(Name.editors_group_clear) {
            command(Name.editors_tool_clear_all, Icon.ic_editor_eraser) { runTool("clear", "all") }
            command(Name.editors_tool_clear_content, Icon.ic_editor_delete) { clearCells() }
            command(Name.editors_tool_clear_format, Icon.ic_editor_clear_format) { runTool("clear", "format") }
            command(Name.editors_tool_clear_links, Icon.ic_editor_link) { runTool("clear", "links") }
        }
        group(Name.editors_group_again) { history() }
    }

    private fun SideGroups.insert() {
        group(Name.editors_group_rows) {
            command(Name.editors_cells_insert_above, Icon.ic_editor_table_row_above, stays = true) { insertCells(ROWS) }
            command(Name.editors_cells_insert_left, Icon.ic_editor_table_column_left, stays = true) { insertCells(COLUMNS) }
            choice(Name.editors_tool_insert_cells, Icon.ic_editor_cells_group, listOf(Name.editors_tool_shift_right, Name.editors_tool_shift_down)) { index -> host.edit { insertCells(index + 1) } }
            command(Name.editors_cells_delete_row, Icon.ic_editor_table_delete_row, stays = true) { deleteCells(ROWS) }
            command(Name.editors_cells_delete_column, Icon.ic_editor_table_delete_column, stays = true) { deleteCells(COLUMNS) }
            choice(Name.editors_tool_delete_cells, Icon.ic_editor_delete, listOf(Name.editors_tool_shift_left, Name.editors_tool_shift_up)) { index -> host.edit { deleteCells(index + 1) } }
        }
        group(Name.editors_group_content) {
            chart()
            tool(Name.editors_pivot, Icon.ic_editor_table_contents) { host.data.showPivot() }
            tool(Name.editors_tool_format_as_table, Icon.ic_editor_table) { dialogs.formatAsTable() }
            tool(Name.editors_sparklines, Icon.ic_editor_animation) { host.data.chooseSparklines() }
        }
        group(Name.editors_group_pictures) { pictures() }
        group(Name.editors_group_text) {
            tool(Name.editors_link_insert, Icon.ic_editor_link) { host.inserting.showLink() }
            tool(Name.editors_symbol, Icon.ic_editor_symbol) { host.inserting.showSymbols() }
            command(Name.editors_insert_date, Icon.ic_editor_date) { insertDate(time = false) }
            command(Name.editors_tool_time, Icon.ic_editor_transition_clock) { insertDate(time = true) }
            host.addComment?.let { tool(Name.editors_comment, Icon.ic_editor_comment, run = it) }
            command(Name.editors_tool_check_box, Icon.ic_editor_checkbox) { runTool("checkBox") }
            tool(Name.editors_tool_list_in_cell, Icon.ic_editor_choice_list) { host.data.showLimits() }
        }
    }

    private fun SideGroups.formulas() {
        group(Name.editors_group_sums) {
            command(Name.editors_sum_sum, Icon.ic_editor_sum) { insertSum("SUM") }
            command(Name.editors_sum_average, Icon.ic_editor_function) { insertSum("AVERAGE") }
            command(Name.editors_sum_count, Icon.ic_editor_count) { insertSum("COUNT") }
            command(Name.editors_sum_max, Icon.ic_editor_maximum) { insertSum("MAX") }
            command(Name.editors_sum_min, Icon.ic_editor_minimum) { insertSum("MIN") }
        }
        group(Name.editors_group_functions) {
            for ((name, icon, group) in FUNCTIONS) tool(name, icon) { host.sheet?.showFunctions(group) }
        }
        group(Name.editors_group_names) {
            tool(Name.editors_tool_name_cells, Icon.ic_editor_name) { dialogs.nameCells() }
            tool(Name.editors_tool_names, Icon.ic_editor_place) { dialogs.chooseName() }
            tool(Name.editors_tool_name_remove, Icon.ic_editor_delete) { dialogs.removeName() }
        }
        group(Name.editors_group_calculation) {
            switch(Name.editors_tool_show_formulas, Icon.ic_editor_function, "showFormulas")
            tool(Name.editors_tool_goal_seek, Icon.ic_editor_goal) { dialogs.seekGoal(sheet?.name.orEmpty()) }
            command(Name.editors_tool_recalculate, Icon.ic_editor_calculate) { runTool("recalculate") }
        }
    }

    private fun SideGroups.data() {
        group(Name.editors_group_sort) {
            tool(Name.editors_tool_sort_up, Icon.ic_editor_sort) { host.data.sort(descending = false) }
            tool(Name.editors_tool_sort_down, Icon.ic_editor_sort) { host.data.sort(descending = true) }
            tool(Name.editors_tool_sort_by, Icon.ic_editor_list) { dialogs.sortBySeveral() }
        }
        group(Name.editors_group_filter) {
            val filters = host.data.filters
            command(Name.editors_tool_filter, Icon.ic_editor_filter, isOn = filters.here || filters.ranges.isNotEmpty()) { toggleFilter() }
            tool(Name.editors_filter_column, Icon.ic_editor_choice_list) { host.data.filterHere() }
            command(Name.editors_filter_clear, Icon.ic_editor_view, isEnabled = filters.active) { clearFilters() }
        }
        group(Name.editors_group_data_tools) {
            tool(Name.editors_tool_remove_duplicates, Icon.ic_editor_duplicates) { dialogs.removeDuplicates() }
            tool(Name.editors_tool_text_to_columns, Icon.ic_editor_columns_three) { dialogs.textToColumns() }
            tool(Name.editors_rules, Icon.ic_editor_palette) { host.data.showRules() }
            tool(Name.editors_limits_menu, Icon.ic_editor_choice_list) { host.data.showLimits() }
            tool(Name.editors_pivot, Icon.ic_editor_table_contents) { host.data.showPivot() }
            command(Name.editors_pivot_refresh, Icon.ic_editor_refresh, isEnabled = host.data.inPivot) { refreshPivots() }
        }
        group(Name.editors_group_fill, isPart = true) {
            for ((name, icon, way) in FILLS) command(name, icon) { runTool("fill", way) }
            command(Name.editors_tool_fill_series, Icon.ic_editor_numbering) { fillCells(down = true) }
        }
        group(Name.editors_group_outline) {
            command(Name.editors_tool_group_rows, Icon.ic_editor_cells_group) { runTool("group", true) }
            command(Name.editors_tool_group_columns, Icon.ic_editor_cells_group) { runTool("group", false) }
            command(Name.editors_tool_fold, Icon.ic_editor_fold, stays = true) { runTool("foldGroups", true) }
            command(Name.editors_tool_unfold, Icon.ic_editor_unfold, stays = true) { runTool("foldGroups", false) }
            command(Name.editors_tool_ungroup_rows, Icon.ic_editor_cells_ungroup) { runTool("ungroup", true) }
            command(Name.editors_tool_ungroup_columns, Icon.ic_editor_cells_ungroup) { runTool("ungroup", false) }
            command(Name.editors_tool_groups_clear, Icon.ic_editor_delete) { runTool("clearGroups") }
        }
        group(Name.editors_group_table_format) {
            tool(Name.editors_tool_format_as_table, Icon.ic_editor_table) { dialogs.formatAsTable() }
            states.table?.let { table ->
                for ((part, name, icon) in TABLE_PARTS) {
                    val on = part in table.parts
                    command(name, icon, isOn = on) { runTool("tablePart", part, !on) }
                }
                command(Name.editors_tool_table_to_cells, Icon.ic_editor_grid) { runTool("tableToCells") }
            }
        }
    }

    private fun SideGroups.page() {
        group(Name.editors_group_page) {
            tool(Name.editors_tool_page_size, Icon.ic_editor_page_setup) { host.pages.showSheet() }
            command(Name.editors_doc_portrait, Icon.ic_editor_page_portrait) { setSheetPage(landscape = false) }
            command(Name.editors_doc_landscape, Icon.ic_editor_page_landscape) { setSheetPage(landscape = true) }
            tool(Name.editors_file_print, Icon.ic_editor_print) { host.file.print() }
            tool(Name.editors_file_share_pdf, Icon.ic_editor_export) { host.file.share("pdf") }
        }
        group(Name.editors_group_print) {
            command(Name.editors_tool_print_area, Icon.ic_editor_area) { runTool("printArea", "set") }
            command(Name.editors_tool_print_area_add, Icon.ic_editor_page_blank) { runTool("printArea", "add") }
            command(Name.editors_tool_print_area_clear, Icon.ic_editor_deselect) { runTool("printArea", "clear") }
            command(Name.editors_tool_print_titles, Icon.ic_editor_repeat) { runTool("printTitles", "first") }
            command(Name.editors_tool_print_titles_these, Icon.ic_editor_repeat) { runTool("printTitles", "selection") }
            command(Name.editors_tool_print_titles_none, Icon.ic_editor_close) { runTool("printTitles", "") }
        }
        group(Name.editors_group_print_fit) {
            val wide = states.number("fitWidth").toInt()
            val high = states.number("fitHeight").toInt()
            command(Name.editors_tool_fit_width, Icon.ic_editor_fit_width, isOn = wide == 1 && high == 0) { runTool("printFit", 1, 0, 100) }
            command(Name.editors_tool_fit_page, Icon.ic_editor_fit_page, isOn = wide == 1 && high == 1) { runTool("printFit", 1, 1, 100) }
            command(Name.editors_tool_fit_none, Icon.ic_editor_fit_screen, isOn = wide == 0 && high == 0) { runTool("printFit", 0, 0, 100) }
            switch(Name.editors_tool_print_centered, Icon.ic_editor_align_center, "printCentered")
            switch(Name.editors_tool_print_gridlines, Icon.ic_editor_grid, "printGridlines")
            switch(Name.editors_tool_print_headings, Icon.ic_editor_headings, "printHeadings")
        }
        group(Name.editors_group_margins, isPart = true) {
            command(Name.editors_doc_margins_narrow, Icon.ic_editor_margins) { runTool("printMargins", "narrow") }
            command(Name.editors_doc_margins_normal, Icon.ic_editor_margins) { runTool("printMargins", "normal") }
            command(Name.editors_doc_margins_wide, Icon.ic_editor_margins) { runTool("printMargins", "wide") }
        }
        group(Name.editors_group_page_breaks) {
            command(Name.editors_tool_break_insert, Icon.ic_editor_page_break) { runTool("pageBreak", "insert") }
            command(Name.editors_tool_break_remove, Icon.ic_editor_close) { runTool("pageBreak", "remove") }
            command(Name.editors_tool_break_clear, Icon.ic_editor_delete) { runTool("pageBreak", "clear") }
        }
    }

    private fun SideGroups.review() {
        commenting()
        group(Name.editors_group_protection) {
            val protects = states.isOn("protected")
            tool(Name.editors_tool_protect_sheet, Icon.ic_editor_lock, isOn = protects) {
                host.asking("protectSheet", !protects) { done ->
                    dialogs.toast(if (done == false) Name.editors_tool_sheet_password else if (protects) return@asking else Name.editors_tool_protected)
                }
            }
            switch(Name.editors_tool_lock_cells, Icon.ic_editor_lock_open, "lockCells", state = "locked")
        }
    }

    /** How the sheet looks, for the theme that every document has. */
    fun view(groups: SideGroups) = groups.run {
        group(Name.editors_group_sheet_view) {
            tool(Name.editors_cells_gridlines, Icon.ic_editor_grid) { dialogs.toggleGridlines() }
            switch(Name.editors_tool_show_formulas, Icon.ic_editor_function, "showFormulas")
            switch(Name.editors_tool_show_zeros, Icon.ic_editor_zero, "showZeros")
            switch(Name.editors_tool_sheet_rtl, Icon.ic_editor_text_rtl, "sheetRtl")
        }
        group(Name.editors_group_freeze, isPart = true) {
            val (col, row) = (sheet?.frozenCol ?: 0) to (sheet?.frozenRow ?: 0)
            command(Name.editors_tool_freeze_row, Icon.ic_editor_freeze, isOn = col == 0 && row == 1, stays = false) { runTool("freeze", "row") }
            command(Name.editors_tool_freeze_column, Icon.ic_editor_freeze, isOn = col == 1 && row == 0, stays = false) { runTool("freeze", "column") }
            tool(Name.editors_tool_freeze_here, Icon.ic_editor_freeze) { sheet?.let { host.edit { freezePanes(it.col, it.row) } } }
            command(Name.editors_tool_freeze_none, Icon.ic_editor_close, isEnabled = col > 0 || row > 0) { freezePanes(0, 0) }
        }
        group(Name.editors_group_rows) {
            command(Name.editors_cells_autofit, Icon.ic_editor_width) { autoFitColumns() }
            command(Name.editors_tool_hide_rows, Icon.ic_editor_hidden) { hideRows(true) }
            command(Name.editors_tool_show_rows, Icon.ic_editor_view) { hideRows(false) }
            command(Name.editors_tool_hide_columns, Icon.ic_editor_hidden) { hideColumns(true) }
            command(Name.editors_tool_show_columns, Icon.ic_editor_view) { hideColumns(false) }
        }
        group(Name.editors_group_sheets) {
            tool(Name.editors_cells_add_sheet, Icon.ic_editor_page_blank) { host.sheet?.addSheet() }
            tool(Name.editors_tool_rename_sheet, Icon.ic_editor_edit) { host.sheet?.renameActiveSheet() }
            tool(Name.editors_tab_color, Icon.ic_editor_palette) { host.sheet?.colorActiveSheet() }
            tool(Name.editors_tool_hide_sheet, Icon.ic_editor_hidden, isEnabled = sheet?.sheets.orEmpty().count { !it.hidden } > 1) { host.edit { hideSheet() } }
            tool(Name.editors_cells_show_sheets, Icon.ic_editor_view, isEnabled = sheet?.sheets.orEmpty().any { it.hidden }) { host.sheet?.showHiddenSheets() }
        }
    }

    private companion object {
        // EditorDocument.insertCells and deleteCells
        const val COLUMNS = 3
        const val ROWS = 4
        val PASTES = listOf(
            Triple(Name.editors_tool_paste_values, Icon.ic_editor_count, "values"), Triple(Name.editors_tool_paste_formulas, Icon.ic_editor_function, "formulas"),
            Triple(Name.editors_tool_paste_format, Icon.ic_editor_painter, "format"), Triple(Name.editors_tool_paste_transpose, Icon.ic_editor_transpose, "transpose"),
            Triple(Name.editors_tool_paste_widths, Icon.ic_editor_width, "widths")
        )
        val FILLS = listOf(
            Triple(Name.editors_tool_fill_down, Icon.ic_editor_down, "down"), Triple(Name.editors_tool_fill_right, Icon.ic_editor_right, "right"),
            Triple(Name.editors_tool_fill_up, Icon.ic_editor_up, "up"), Triple(Name.editors_tool_fill_left, Icon.ic_editor_back, "left")
        )
        // The groups of the functions' catalog
        val FUNCTIONS = listOf<Triple<Int, Int, String?>>(
            Triple(Name.editors_functions, Icon.ic_editor_function, null), Triple(Name.editors_functions_group_math, Icon.ic_editor_calculate, "Mathematic"),
            Triple(Name.editors_functions_group_logical, Icon.ic_editor_check, "Logical"), Triple(Name.editors_functions_group_lookup, Icon.ic_editor_page_find, "LookupAndReference"),
            Triple(Name.editors_functions_group_date, Icon.ic_editor_date, "DateAndTime"), Triple(Name.editors_functions_group_text, Icon.ic_editor_text_field, "TextAndData"),
            Triple(Name.editors_functions_group_statistical, Icon.ic_editor_chart, "Statistical"), Triple(Name.editors_functions_group_financial, Icon.ic_editor_format_currency, "Financial")
        )
        val TABLE_PARTS = listOf(
            Triple("total", Name.editors_table_part_total, Icon.ic_editor_sum), Triple("header", Name.editors_table_part_header, Icon.ic_editor_valign_top),
            Triple("rows", Name.editors_table_part_banded_rows, Icon.ic_editor_to_text), Triple("columns", Name.editors_table_part_banded_columns, Icon.ic_editor_columns_three),
            Triple("first", Name.editors_table_part_first_column, Icon.ic_editor_first), Triple("last", Name.editors_table_part_last_column, Icon.ic_editor_last),
            Triple("filter", Name.editors_tool_table_filter, Icon.ic_editor_filter)
        )
    }
}
