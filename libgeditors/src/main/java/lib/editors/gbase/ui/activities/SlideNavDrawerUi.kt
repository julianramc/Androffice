package lib.editors.gbase.ui.activities

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Toast
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import lib.editors.base.engine.SlideInfo
import lib.editors.gbase.nav.NotesDraft
import lib.editors.gbase.nav.TypedOutline
import lib.editors.gbase.nav.slideAbove
import lib.editors.gbase.nav.slideBelow
import lib.editors.resources.R as Resources

/**
 * Presentations: the slides in large pictures, to put them in order; the notes of the one shown;
 * and new slides of an outline, or of a subject by the AI.
 */
internal class SlideNavDrawerUi(activity: Activity, private val scope: CoroutineScope, private val host: Host) : NavDrawer<SlideNavDrawerUi.Contents>(
    activity, scope, Resources.string.editors_slides,
    listOf(Resources.string.editors_slides, Resources.string.editors_pdf_nav_notes, Resources.string.editors_nav_slides_ai)
) {

    data class Contents(val slides: List<SlideInfo>, val current: Int, val isEditing: Boolean)

    interface Host {
        suspend fun contents(): Contents?
        /** Width by height. */
        val slideAspect: Float
        suspend fun picture(slide: Int, width: Int, height: Int): Bitmap?
        fun goTo(slide: Int)
        fun insertAfter(slide: Int)
        fun duplicate(slide: Int)
        fun move(slide: Int, to: Int)
        fun hide(slide: Int, hide: Boolean)
        fun delete(slide: Int)
        fun setNotes(slide: Int, notes: String)
        /** Slides of an outline (EditorDocument.addOutline). */
        fun addOutline(json: String)
        /** Slides about a subject or a text; null without an AI on the device. */
        val createSlides: ((about: String) -> Unit)?
        val askQuestions: (() -> Unit)?
    }

    private val pictures = mutableMapOf<Int, ImageView>()
    private val drawn = mutableSetOf<Int>()
    private var drawing: Job? = null
    private var notes: EditText? = null
    private var draft: NotesDraft? = null
    private val outline = field(Resources.string.editors_nav_outline_hint, OUTLINE_LINES)
    private var shown: Contents? = null

    override suspend fun load() = host.contents()

    override fun keepsList(new: Contents): Boolean = when (tab) {
        SLIDES -> false
        NOTES -> notes?.hasFocus() == true && new.current == draft?.slide && new.isEditing == shown?.isEditing
        else -> new.isEditing == shown?.isEditing
    }

    override fun build(data: Contents) {
        keepTyped()
        shown = data
        drawing?.cancel()
        pictures.clear()
        drawn.clear()
        notes = null
        when (tab) {
            SLIDES -> slides(data)
            NOTES -> notes(data)
            else -> newSlides(data)
        }
    }

    // ---------------------------------------------------------------------------------
    // The slides

    private fun slides(data: Contents) {
        val width = drawerWidth() - 2 * dp(10 + 8)
        val height = (width / host.slideAspect).toInt()
        data.slides.forEachIndexed { index, slide ->
            val card = card(index == data.current, {
                close()
                host.goTo(index)
            }) {
                contentDescription = activity.getString(Resources.string.editors_slides_slide, index + 1)
                addView(FrameLayout(activity).apply {
                    val picture = ImageView(activity).apply {
                        scaleType = ImageView.ScaleType.FIT_XY
                        setBackgroundColor(Color.WHITE)
                        if (slide.hidden) alpha = 0.4f
                    }
                    pictures[index] = picture
                    addView(picture, FrameLayout.LayoutParams(width, height))
                    addView(text((index + 1).toString(), 12f, bold = true, color = Color.WHITE, lines = 1).apply {
                        background = rounded(6, if (index == data.current) accent else 0xAA000000.toInt())
                        setPadding(dp(7), dp(2), dp(7), dp(2))
                    }, FrameLayout.LayoutParams(WRAP, WRAP, Gravity.BOTTOM or Gravity.START).apply { setMargins(dp(6), dp(6), dp(6), dp(6)) })
                })
                if (data.isEditing) addView(tools(index, slide, data.slides.size))
            }
            if (index == data.current) scroll.post { if (scroll.scrollY == 0 && card.bottom > scroll.height) scroll.scrollTo(0, card.top - dp(8)) }
        }
        if (data.isEditing && data.slides.isEmpty()) action(Resources.drawable.ic_editor_slide_add, Resources.string.editors_slides_new) { host.insertAfter(-1) }
        scroll.post(::draw)
    }

    private fun tools(index: Int, slide: SlideInfo, count: Int) = LinearLayout(activity).apply {
        fun tool(icon: Int, name: Int, isThere: Boolean = true, run: () -> Unit) = addView(iconButton(icon, name, run).apply {
            isEnabled = isThere
            if (!isThere) alpha = 0.3f
        }, rest().apply { height = dp(44) })
        tool(Resources.drawable.ic_editor_slide_add, Resources.string.editors_slides_new) {
            close()
            host.insertAfter(index)
        }
        tool(Resources.drawable.ic_editor_copy, Resources.string.editors_slides_duplicate) { host.duplicate(index) }
        val above = slideAbove(index)
        val below = slideBelow(index, count)
        tool(Resources.drawable.ic_editor_up, Resources.string.editors_nav_slide_up, above != null) { above?.let { host.move(index, it) } }
        tool(Resources.drawable.ic_editor_down, Resources.string.editors_nav_slide_down, below != null) { below?.let { host.move(index, it) } }
        if (slide.hidden) tool(Resources.drawable.ic_editor_view, Resources.string.editors_slides_show) { host.hide(index, false) }
        else tool(Resources.drawable.ic_editor_hidden, Resources.string.editors_slides_hide) { host.hide(index, true) }
        tool(Resources.drawable.ic_editor_delete, Resources.string.editors_slides_delete) { host.delete(index) }
    }

    override fun onScroll() {
        if (tab == SLIDES) draw()
    }

    /** These slides look otherwise now; null: all. */
    fun redraw(changed: Set<Int>?) {
        if (!isOpen || tab != SLIDES) return
        if (changed == null) drawn.clear() else drawn -= changed
        draw()
    }

    // The pictures that are seen, or nearly, one after the other
    private fun draw() {
        if (!isOpen || tab != SLIDES || drawing?.isActive == true) return
        drawing = scope.launch {
            while (isOpen && tab == SLIDES) {
                val from = scroll.scrollY - scroll.height / 2
                val to = scroll.scrollY + scroll.height * 3 / 2
                val (index, picture) = pictures.entries.firstOrNull { (index, picture) ->
                    val card = picture.parent.parent as View
                    index !in drawn && card.bottom >= from && card.top <= to
                } ?: break
                drawn += index
                val size = picture.layoutParams
                host.picture(index, size.width, size.height)?.let { picture.setImageBitmap(it) }
            }
        }
    }

    // ---------------------------------------------------------------------------------
    // The notes

    private fun notes(data: Contents) {
        val slide = data.slides.getOrNull(data.current) ?: return message(Resources.string.editors_slides_no_notes)
        list.addView(LinearLayout(activity).apply {
            gravity = Gravity.CENTER_VERTICAL
            fun step(icon: Int, name: Int, to: Int?) = addView(iconButton(icon, name) {
                keepTyped()
                to?.let(host::goTo)
            }.apply {
                isEnabled = to != null
                if (to == null) alpha = 0.3f
            })
            step(Resources.drawable.ic_editor_skip_previous, Resources.string.editors_slides_previous, slideAbove(data.current))
            addView(text(activity.getString(Resources.string.editors_slides_slide, data.current + 1), bold = true, lines = 1).apply { gravity = Gravity.CENTER }, rest())
            step(Resources.drawable.ic_editor_skip_next, Resources.string.editors_slides_next, slideBelow(data.current, data.slides.size))
        })
        if (!data.isEditing) {
            if (slide.notes.isBlank()) message(Resources.string.editors_slides_no_notes)
            else list.addView(text(slide.notes.trim(), 15f, lines = Int.MAX_VALUE).apply { setPadding(dp(8), dp(8), dp(8), 0) })
            return
        }
        draft = NotesDraft(data.current, slide.notes)
        notes = field(Resources.string.editors_nav_notes_hint, NOTES_LINES).apply { setText(slide.notes.trimEnd()) }.also { list.addView(it, LinearLayout.LayoutParams(MATCH, WRAP)) }
        mainButton(Resources.string.editors_nav_notes_save) { if (keepTyped()) toast(Resources.string.editors_nav_notes_saved) }
        host.askQuestions?.let { ask ->
            action(Resources.drawable.ic_editor_assistant, Resources.string.editors_ai_questions) {
                close()
                ask()
            }
        }
    }

    override fun keepTyped(): Boolean {
        val written = draft ?: return false
        val text = notes?.text?.toString() ?: return false
        val changed = written.changed(text) ?: return false
        draft = written.kept(text)
        host.setNotes(written.slide, changed)
        return true
    }

    override fun onLeave() {
        keepTyped()
        drawing?.cancel()
    }

    // ---------------------------------------------------------------------------------
    // New slides

    private fun newSlides(data: Contents) {
        if (data.isEditing) {
            list.addView(text(activity.getString(Resources.string.editors_nav_outline_about), 13f, lines = 8).apply { setPadding(dp(4), dp(4), dp(4), dp(8)) })
            (outline.parent as? ViewGroup)?.removeView(outline)
            list.addView(outline, LinearLayout.LayoutParams(MATCH, WRAP))
            host.createSlides?.let { create ->
                mainButton(Resources.string.editors_ai_new_slides) {
                    val about = outline.text.toString().trim()
                    if (about.isEmpty()) return@mainButton toast(Resources.string.editors_nav_outline_empty)
                    close()
                    create(about)
                }
            }
            action(Resources.drawable.ic_editor_list, Resources.string.editors_nav_outline_make) {
                val typed = TypedOutline.of(outline.text.toString()) ?: return@action toast(Resources.string.editors_nav_outline_empty)
                outline.setText("")
                close()
                host.addOutline(typed.toJson())
            }
        }
        host.askQuestions?.let { ask ->
            action(Resources.drawable.ic_editor_assistant, Resources.string.editors_ai_questions) {
                close()
                ask()
            }
        }
        if (list.childCount == 0) message(Resources.string.editors_slides_no_notes)
    }

    private fun toast(text: Int) = Toast.makeText(activity, text, Toast.LENGTH_SHORT).show()

    companion object {
        const val SLIDES = 0
        const val NOTES = 1
        const val NEW = 2
        private const val NOTES_LINES = 8
        private const val OUTLINE_LINES = 7
    }
}
