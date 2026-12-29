package lib.editors.gbase.ui.activities

import android.content.Context
import lib.editors.gbase.sidebar.SideTab
import lib.editors.resources.R.drawable as Icon
import lib.editors.resources.R.string as Name

/** The tools at the side for presentations. */
internal class SlideTools(private val context: Context, private val host: EditorTools.Host, private val dialogs: ToolDialogs) {

    fun fill(groups: SideGroups, tab: SideTab) = groups.run {
        when (tab) {
            SideTab.TABLE -> table()
            SideTab.HOME -> home()
            SideTab.INSERT -> insert()
            SideTab.DESIGN -> design()
            SideTab.EFFECTS -> effects()
            SideTab.SHOW -> show()
            SideTab.REVIEW -> review()
            else -> Unit
        }
    }

    private fun SideGroups.home() {
        group(Name.editors_group_slides) { slides() }
        letters { textLooks() }
        paragraph { tool(Name.editors_tool_spacing, Icon.ic_editor_height) { host.showSpacing() } }
        group(Name.editors_group_clipboard) { clipboard() }
        group(Name.editors_group_again) { history() }
    }

    private fun SideGroups.Tools.slides() {
        tool(Name.editors_slides_new, Icon.ic_editor_slide_add) { host.slides?.chooseLayout(forNewSlide = true) }
        command(Name.editors_tool_duplicate_slide, Icon.ic_editor_copy) { duplicateSlide() }
        tool(Name.editors_slides_layout, Icon.ic_editor_template) { host.slides?.chooseLayout(forNewSlide = false) }
        command(Name.editors_tool_slide_delete, Icon.ic_editor_delete) { deleteSlide() }
        command(Name.editors_tool_slide_first, Icon.ic_editor_first) { runTool("slideToStart") }
        command(Name.editors_tool_slide_last, Icon.ic_editor_last) { runTool("slideToEnd") }
    }

    private fun SideGroups.insert() {
        group(Name.editors_group_pictures) {
            pictures()
            command(Name.editors_tool_fit_picture, Icon.ic_editor_fit_screen) { runTool("fitPictures") }
        }
        group(Name.editors_group_content) {
            tool(Name.editors_table_insert, Icon.ic_editor_table) { host.drawing.chooseTable() }
            chart()
        }
        group(Name.editors_group_text) {
            tool(Name.editors_link_insert, Icon.ic_editor_link) { host.inserting.showLink() }
            tool(Name.editors_symbol, Icon.ic_editor_symbol) { host.inserting.showSymbols() }
            tool(Name.editors_equation, Icon.ic_editor_equation) { host.inserting.showEquation() }
            tool(Name.editors_insert_date, Icon.ic_editor_date) { host.inserting.insertDate() }
            tool(Name.editors_tool_slide_foot, Icon.ic_editor_slide_foot) { dialogs.slideFooter() }
        }
    }

    private fun SideGroups.design() {
        group(Name.editors_group_slide_look) {
            tool(Name.editors_slide_design, Icon.ic_editor_palette) { host.chooseDesign() }
            tool(Name.editors_tool_background, Icon.ic_editor_fill) { host.chooseBackground() }
            tool(Name.editors_tool_color_scheme, Icon.ic_editor_text_color) { host.pages.chooseColorScheme(host.panels::dismiss) }
            tool(Name.editors_tool_slide_size, Icon.ic_editor_page_setup) { host.pages.showSlides() }
            tool(Name.editors_slides_layout, Icon.ic_editor_template) { host.slides?.chooseLayout(forNewSlide = false) }
            command(Name.editors_tool_slide_reset, Icon.ic_editor_reset) { runTool("resetSlide") }
        }
        group(Name.editors_group_slide_foot) { tool(Name.editors_tool_slide_foot, Icon.ic_editor_slide_foot) { dialogs.slideFooter() } }
    }

    private fun SideGroups.effects() {
        group(Name.editors_group_effects) {
            tool(Name.editors_slides_transition, Icon.ic_editor_transition_fade) { host.slides?.chooseTransition() }
            tool(Name.editors_animations, Icon.ic_editor_animation) { host.slides?.chooseAnimations() }
            tool(Name.editors_animations_preview, Icon.ic_editor_play) { host.slides?.startSlideshow(single = true) }
        }
    }

    private fun SideGroups.show() {
        group(Name.editors_group_show, edits = false) {
            tool(Name.editors_tool_show_beginning, Icon.ic_editor_play) { host.slides?.startSlideshow(fromFirst = true) }
            tool(Name.editors_tool_show_start, Icon.ic_editor_slideshow) { host.slides?.startSlideshow() }
            tool(Name.editors_tool_show_single, Icon.ic_editor_page_landscape) { host.slides?.startSlideshow(single = true) }
        }
        group(Name.editors_group_slides) {
            val hidden = host.slides?.isHidden == true
            command(Name.editors_tool_hide_slide, Icon.ic_editor_hidden, isOn = hidden) { hideSlide(!hidden) }
            tool(Name.editors_slides_notes, Icon.ic_editor_to_text) { host.slides?.editNotes() }
        }
        host.exports?.let { exports -> group(Name.editors_group_export, edits = false) { exports(exports) } }
    }

    private fun SideGroups.review() {
        commenting()
        group(Name.editors_group_language) {
            host.spellCheck?.let { on -> tool(Name.editors_spell_check, Icon.ic_editor_spellcheck, isOn = on) { host.setSpellCheck(!on) } }
            tool(Name.editors_document_language, Icon.ic_editor_language) { host.chooseDocumentLanguage() }
        }
        group(Name.editors_group_write) { command(Name.editors_tool_eraser, Icon.ic_editor_eraser) { runTool("removeInk") } }
    }

    private fun SideGroups.table() {
        tableCells(host.state?.structure?.canMergeCells == true, inDocument = false)
        group(Name.editors_group_whole_table) {
            tableLook()
            command(Name.editors_doc_delete_table, Icon.ic_editor_delete) { tableAction("deleteTable") }
        }
    }
}
