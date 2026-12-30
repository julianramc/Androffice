package lib.editors.gbase.ui.activities

import android.content.Context
import lib.editors.base.engine.PdfMarkupKind
import lib.editors.gbase.pdf.PdfContinuousTool
import lib.editors.gbase.sidebar.SideTab
import lib.editors.resources.R.drawable as Icon
import lib.editors.resources.R.string as Name
import java.text.DateFormat
import java.util.Date

/** The tools at the side for PDFs (Adobe Acrobat Pro toolset). */
internal class PdfTools(private val context: Context, private val host: EditorTools.Host, private val dialogs: ToolDialogs) {

    private val pdf get() = host.pdf
    private val stamps by lazy { Stamps(context) }

    fun fill(groups: SideGroups, tab: SideTab) = groups.run {
        when (tab) {
            SideTab.MARK -> mark()
            SideTab.EDIT -> edit()
            SideTab.FORMS -> forms()
            SideTab.SIGN -> sign()
            SideTab.PAGES -> pages()
            SideTab.PROTECT -> protect()
            SideTab.CONVERT -> convert()
            else -> Unit
        }
    }

    private fun SideGroups.mark() {
        val active = pdf?.activeContinuousTool
        group(Name.editors_group_mark_text) {
            tool(Name.editors_pdf_highlight, Icon.ic_editor_marker, isOn = active == PdfContinuousTool.HIGHLIGHT, stays = false) {
                pdf?.toggleContinuousTool(PdfContinuousTool.HIGHLIGHT)
            }
            tool(Name.editors_pdf_underline, Icon.ic_editor_underline, isOn = active == PdfContinuousTool.UNDERLINE, stays = false) {
                pdf?.toggleContinuousTool(PdfContinuousTool.UNDERLINE)
            }
            tool(Name.editors_pdf_strikeout, Icon.ic_editor_strikeout, isOn = active == PdfContinuousTool.STRIKEOUT, stays = false) {
                pdf?.toggleContinuousTool(PdfContinuousTool.STRIKEOUT)
            }
            tool(Name.editors_tool_colors, Icon.ic_editor_palette) {
                host.colors.load {
                    host.colors.choose(context.getString(Name.editors_tool_colors), pdf?.activeMarkupColor, null, host.panels::dismiss) { color ->
                        host.colors.colors.hexOf(color)?.let { hex ->
                            pdf?.setMarkupColor(hex)
                            if (host.state?.pdf?.textSelected == true) {
                                val kind = active?.markupKind ?: PdfMarkupKind.HIGHLIGHT
                                host.edit { markup(kind, hex) }
                            }
                        }
                    }
                }
            }
            command(Name.editors_tool_copy, Icon.ic_editor_copy, isEnabled = host.state?.pdf?.textSelected == true) {
                host.copy(cut = false)
                state()
            }
        }
        group(Name.editors_group_write) {
            tool(Name.editors_pdf_sticky_note, Icon.ic_editor_comment, isOn = active == PdfContinuousTool.STICKY_NOTE, stays = false) {
                pdf?.toggleContinuousTool(PdfContinuousTool.STICKY_NOTE)
            }
            tool(Name.editors_pdf_callout, Icon.ic_editor_reference) { pdf?.addCallout() }
            tool(Name.editors_text_box, Icon.ic_editor_text_box) { pdf?.addTextBox() }
            host.pen?.let { tool(Name.editors_pdf_pen, Icon.ic_editor_pen, isOn = host.isPenOn, stays = false, run = it) }
            tool(Name.editors_pdf_clear_ink, Icon.ic_editor_eraser) { pdf?.clearPageInk() }
            shapes()
        }
        group(Name.editors_group_stamps, isPart = true) {
            tool(Name.editors_pdf_stamp_dynamic, Icon.ic_editor_stamp) {
                PdfProDialogs.showDynamicStamp(context, stamps, STAMPS) { head, sub, color ->
                    pdf?.let { it.place(stamps.dynamicStamp(head, sub, color, it.pictures), widthMm = DYNAMIC_STAMP_MM) }
                }
            }
            for ((name, color) in STAMPS) tool(name, Icon.ic_editor_stamp) { stamp(context.getString(name), color) }
            tool(Name.editors_tool_stamp_own, Icon.ic_editor_stamp_text) {
                dialogs.ask(Name.editors_tool_stamp_own, Name.editors_tool_stamp_own_hint) { text -> if (text.isNotBlank()) stamp(text.trim(), OWN) }
            }
        }
        group(Name.editors_group_comments, edits = false) {
            host.addComment?.let { tool(Name.editors_comments_add, Icon.ic_editor_comment, run = it) }
            tool(Name.editors_comments_all, Icon.ic_editor_outline) { pdf?.openNavDrawer(PdfNavDrawerUi.Tab.NOTES) }
        }
    }

    private fun SideGroups.Tools.shapes() {
        for ((name, icon, preset) in SHAPES) command(name, icon) { insertShape(preset) }
        tool(Name.editors_tool_shapes_more, Icon.ic_editor_shapes) { host.drawing.chooseShape { preset -> insertShape(preset) } }
    }

    private fun stamp(text: String, color: Int) = pdf?.let { it.place(stamps.stamp(text, color, it.pictures), widthMm = STAMP_MM) }

    private fun SideGroups.edit() {
        group(Name.editors_side_edit) {
            tool(Name.editors_pdf_edit_text, Icon.ic_editor_edit_text, isEnabled = pdf?.canEditText == true) { pdf?.editText() }
            tool(Name.editors_text_box, Icon.ic_editor_text_box) { pdf?.addTextBox() }
            tool(Name.editors_pdf_callout, Icon.ic_editor_reference) { pdf?.addCallout() }
            tool(Name.editors_insert_picture, Icon.ic_editor_image) { pdf?.insertPicture(PICTURE_MM) }
            tool(Name.editors_insert_photo, Icon.ic_editor_camera) { pdf?.takePhoto() }
            tool(Name.editors_pdf_link, Icon.ic_editor_link) {
                val total = pdf?.pageCount ?: 1
                PdfProDialogs.showPdfLink(context, total) { target -> pdf?.addLink(target) }
            }
            tool(Name.editors_tool_more_settings, Icon.ic_editor_format, isEnabled = host.state?.pdf?.let { it.drawing || it.textBox } == true) { host.showFormat() }
            command(Name.editors_tool_delete_object, Icon.ic_editor_delete, isEnabled = host.state?.pdf?.let { it.drawing || it.textBox || it.annotation != null } == true) {
                deleteSelection()
            }
        }
        group(Name.editors_insert_shape) { shapes() }
        group(Name.editors_group_again) { history() }
    }

    private fun SideGroups.forms() {
        val designing = pdf?.isFormDesignMode == true
        group(Name.editors_group_form_mode) {
            tool(Name.editors_pdf_form_design, Icon.ic_editor_field, isOn = designing) { pdf?.setFormDesignMode(true) }
            tool(Name.editors_pdf_form_fill, Icon.ic_editor_touch, isOn = !designing) { pdf?.setFormDesignMode(false) }
        }
        group(Name.editors_group_form_fields) {
            tool(Name.editors_tool_text_field, Icon.ic_editor_text_field) { pdf?.addFormField("text") }
            tool(Name.editors_tool_date_picker, Icon.ic_editor_date) { pdf?.addFormField("date") }
            tool(Name.editors_tool_check_box, Icon.ic_editor_checkbox) { pdf?.addFormField("checkbox") }
            tool(Name.editors_pdf_field_radio, Icon.ic_editor_dot) { pdf?.addFormField("radio") }
            tool(Name.editors_tool_drop_down, Icon.ic_editor_dropdown) {
                PdfProDialogs.showFormChoices(context, Name.editors_tool_drop_down) { choices ->
                    pdf?.addFormField("combobox", choices)
                }
            }
            tool(Name.editors_pdf_field_listbox, Icon.ic_editor_choice_list) {
                PdfProDialogs.showFormChoices(context, Name.editors_pdf_field_listbox) { choices ->
                    pdf?.addFormField("listbox", choices)
                }
            }
            tool(Name.editors_pdf_field_signature, Icon.ic_editor_sign) { pdf?.addFormField("signature") }
        }
        quickFormMarks()
    }

    private fun SideGroups.sign() {
        group(Name.editors_group_signature) {
            tool(Name.editors_tool_sign_draw, Icon.ic_editor_sign) { pdf?.drawSignature() }
            tool(Name.editors_tool_sign_picture, Icon.ic_editor_image) { pdf?.insertPicture(PICTURE_MM) }
            pdf?.open(EditorTools.PdfTool.CERTIFICATE)?.let { tool(Name.editors_tool_sign_certificate, Icon.ic_editor_certificate, run = it) }
            tool(Name.editors_pdf_field_signature, Icon.ic_editor_field) { pdf?.addFormField("signature") }
            tool(Name.editors_pdf_stamp_dynamic, Icon.ic_editor_stamp) {
                PdfProDialogs.showDynamicStamp(context, stamps, STAMPS) { head, sub, color ->
                    pdf?.let { it.place(stamps.dynamicStamp(head, sub, color, it.pictures), widthMm = DYNAMIC_STAMP_MM) }
                }
            }
        }
        quickFormMarks()
    }

    private fun SideGroups.quickFormMarks() {
        group(Name.editors_group_signs, isPart = true) {
            for ((name, icon, sign) in SIGNS) tool(name, icon) { pdf?.let { it.place(stamps.sign(sign, it.pictures), widthMm = SIGN_MM) } }
            tool(Name.editors_tool_mark_date, Icon.ic_editor_date) {
                val today = DateFormat.getDateInstance(DateFormat.SHORT).format(Date())
                write(today)
            }
            tool(Name.editors_tool_mark_name, Icon.ic_editor_edit) {
                dialogs.ask(Name.editors_tool_mark_name, Name.editors_tool_mark_name, stamps.lastName) { text ->
                    if (text.isNotBlank()) {
                        stamps.lastName = text.trim()
                        write(text.trim())
                    }
                }
            }
            tool(Name.editors_text_box, Icon.ic_editor_text_box) { pdf?.addTextBox() }
        }
    }

    // As high as writing on a form, however long it is
    private fun write(text: String) = pdf?.let {
        val (picture, aspect) = stamps.text(text, it.pictures)
        it.place(picture, widthMm = TEXT_MM * aspect)
    }

    private fun SideGroups.pages() {
        group(Name.editors_group_page_actions) {
            tool(Name.editors_tool_page_before, Icon.ic_editor_page_blank) { pdf?.changePages { page -> insertPage(page) } }
            tool(Name.editors_tool_page_after, Icon.ic_editor_page_blank) { pdf?.changePages { page -> insertPage(page + 1) } }
            tool(Name.editors_tool_turn_left, Icon.ic_editor_rotate_left, stays = true) { pdf?.changePages { page -> rotatePage(page, 270) } }
            tool(Name.editors_tool_turn_right, Icon.ic_editor_rotate, stays = true) { pdf?.changePages { page -> rotatePage(page, 90) } }
            tool(Name.editors_tool_page_delete, Icon.ic_editor_delete) { pdf?.let { dialogs.deletePage(it) } }
        }
        group(Name.editors_group_watermark_bates) {
            tool(Name.editors_pdf_watermark, Icon.ic_editor_watermark) {
                PdfProDialogs.showWatermark(context) { text, color, diagonal, allPages ->
                    pdf?.applyWatermark(text, color, diagonal, allPages)
                }
            }
            tool(Name.editors_pdf_page_numbers, Icon.ic_editor_page_number) {
                PdfProDialogs.showPageNumbers(context) { format, position, prefix, startAt ->
                    pdf?.applyPageNumbers(format, position, prefix, startAt)
                }
            }
        }
        group(Name.editors_group_moving, edits = false) {
            tool(Name.editors_pdf_nav_panel, Icon.ic_editor_pages) { pdf?.openNavDrawer(PdfNavDrawerUi.Tab.PAGES) }
            tool(Name.editors_pages_contents, Icon.ic_editor_outline) { pdf?.openNavDrawer(PdfNavDrawerUi.Tab.OUTLINE) }
            host.goToPage?.let { tool(Name.editors_tool_go_to_page, Icon.ic_editor_page_find, run = it) }
        }
        pdf?.open(EditorTools.PdfTool.ORGANIZE)?.let { open ->
            group(Name.editors_group_all_pages, edits = false) {
                tool(Name.editors_tool_organize, Icon.ic_editor_pages, run = open)
                tool(Name.editors_tool_merge_pdf, Icon.ic_editor_page_blank, run = open)
            }
        }
    }

    private fun SideGroups.protect() {
        group(Name.editors_group_private) {
            pdf?.redact?.let { tool(Name.editors_redact, Icon.ic_editor_redact, run = it) }
            host.file.cleanCopy?.let { tool(Name.editors_file_share_clean, Icon.ic_editor_clean, run = it) }
            host.file.unlockCopy?.let { tool(Name.editors_password_remove, Icon.ic_editor_lock_open, run = it) }
            pdf?.open(EditorTools.PdfTool.CERTIFICATE)?.let { tool(Name.editors_tool_sign_certificate, Icon.ic_editor_certificate, run = it) }
        }
    }

    private fun SideGroups.convert() {
        group(Name.editors_group_other_format, edits = false) {
            pdf?.open(EditorTools.PdfTool.CONVERT)?.let { tool(Name.editors_tool_to_word, Icon.ic_editor_convert, run = it) }
            host.ocr?.let { (name, run) -> tool(name, Icon.ic_editor_ocr, run = run) }
            pdf?.open(EditorTools.PdfTool.ORGANIZE)?.let { open ->
                tool(Name.editors_tool_compress, Icon.ic_editor_compress, run = open)
                tool(Name.editors_tool_merge_pdf, Icon.ic_editor_pages, run = open)
            }
        }
    }

    private companion object {
        const val STAMP_MM = 55.0
        const val DYNAMIC_STAMP_MM = 64.0
        const val PICTURE_MM = 60.0
        const val SIGN_MM = 6.0
        const val TEXT_MM = 6.0
        val GREEN = 0xFF2E7D32.toInt()
        val RED = 0xFFC62828.toInt()
        val BLUE = 0xFF1565C0.toInt()
        val OWN = BLUE
        val STAMPS = listOf(
            Name.editors_tool_stamp_approved to GREEN, Name.editors_tool_stamp_reviewed to BLUE, Name.editors_tool_stamp_paid to GREEN,
            Name.editors_tool_stamp_received to BLUE, Name.editors_tool_stamp_draft to RED, Name.editors_tool_stamp_confidential to RED,
            Name.editors_tool_stamp_copy to BLUE
        )
        val SHAPES = listOf(
            Triple(Name.editors_tool_shape_rect, Icon.ic_editor_square, "rect"), Triple(Name.editors_tool_shape_ellipse, Icon.ic_editor_circle, "ellipse"),
            Triple(Name.editors_tool_shape_line, Icon.ic_editor_line, "line"), Triple(Name.editors_tool_shape_arrow, Icon.ic_editor_arrow, "lineWithArrow")
        )
        val SIGNS = listOf(
            Triple(Name.editors_tool_mark_check, Icon.ic_editor_check, Stamps.Sign.CHECK), Triple(Name.editors_tool_mark_cross, Icon.ic_editor_close, Stamps.Sign.CROSS),
            Triple(Name.editors_tool_mark_dot, Icon.ic_editor_dot, Stamps.Sign.DOT)
        )
    }
}
