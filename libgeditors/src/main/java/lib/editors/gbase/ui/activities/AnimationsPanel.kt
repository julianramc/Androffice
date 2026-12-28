package lib.editors.gbase.ui.activities

import android.content.Context
import android.text.TextUtils
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import lib.editors.base.engine.AnimationKind
import lib.editors.base.engine.AnimationStart
import lib.editors.base.engine.EditorDocument
import lib.editors.base.engine.EditorEngine
import lib.editors.base.engine.EditorState
import lib.editors.base.engine.SlideAnimation
import lib.editors.gbase.R
import lib.editors.gbase.show.clicksOf
import lib.editors.resources.R as Resources

/**
 * The animations of the current slide's objects, in a panel (see [PanelHost]): the ones it has in
 * the order they play, each with its settings (when it starts, from where, how long); new ones for
 * the selected objects; and the slide as a slideshow shows it ([preview]).
 */
internal class AnimationsPanel(
    context: Context,
    private val panels: PanelHost,
    private val scope: CoroutineScope,
    private val document: () -> EditorDocument?,
    private val edit: (EditorDocument.() -> EditorState) -> Unit,
    private val preview: () -> Unit
) : PanelBuilder<SlideAnimation>(context) {

    private var animations: List<SlideAnimation> = emptyList()

    fun show(onBack: (() -> Unit)? = null) = load { showList(onBack) }

    // After the commands so far
    private fun load(onLoaded: () -> Unit) {
        val document = document() ?: return
        scope.launch {
            animations = withContext(EditorEngine.dispatcher) { runCatching { document.animations() }.getOrNull() }.orEmpty()
            onLoaded()
        }
    }

    private fun showList(onBack: (() -> Unit)?) {
        updaters.clear()
        val again = { show(onBack) }
        val content = column {
            text(Resources.string.editors_animations_help)
            action(Resources.string.editors_animations_add, icon = Resources.drawable.ic_editor_animation) { chooseKind(again) }
            if (animations.isEmpty()) text(Resources.string.editors_animations_none)
            val clicks = clicksOf(animations.map { it.start == AnimationStart.CLICK })
            animations.forEachIndexed { index, animation ->
                row {
                    addView(TextView(context).apply {
                        // The tap it comes with, as PowerPoint numbers them
                        text = "%d".format(clicks[index])
                        gravity = Gravity.CENTER
                        textSize = 14f
                    }, LinearLayout.LayoutParams(dp(28), ViewGroup.LayoutParams.WRAP_CONTENT))
                    addView(TextView(context).apply {
                        text = context.getString(nameOf(animation)) + "\n" + animation.label
                        textSize = 14f
                        maxLines = 2
                        ellipsize = TextUtils.TruncateAt.END
                        gravity = Gravity.CENTER_VERTICAL
                        minHeight = dp(52)
                        setBackgroundResource(R.drawable.editor_tool_background)
                        setPaddingRelative(dp(8), 0, dp(8), 0)
                        isSelected = animation.isSelected
                        contentDescription = "%d, %s, %s".format(clicks[index], context.getString(nameOf(animation)), animation.label)
                        setOnClickListener { showSettings(index, again) }
                    }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                    icon(Resources.drawable.ic_editor_up, Resources.string.editors_animations_earlier) {
                        edit { moveAnimation(index, earlier = true) }
                        again()
                    }.isEnabled = index > 0
                    icon(Resources.drawable.ic_editor_down, Resources.string.editors_animations_later) {
                        edit { moveAnimation(index, earlier = false) }
                        again()
                    }.isEnabled = index < animations.lastIndex
                    icon(Resources.drawable.ic_editor_delete, Resources.string.editors_animations_remove) {
                        edit { removeAnimation(index) }
                        again()
                    }
                }
            }
            if (animations.isNotEmpty()) mainButton(Resources.string.editors_animations_preview, preview)
        }
        panels.show(context.getString(Resources.string.editors_animations), content, onBack, modal = false) {}
    }

    private fun chooseKind(back: () -> Unit) {
        updaters.clear()
        val content = column {
            for ((kind, title) in KINDS) {
                caption(title)
                val effects = EFFECTS.filter { it.kind == kind }
                for (line in effects.chunked(3)) {
                    scrollRow {
                        for (effect in line) choice(context.getString(effect.name), { false }) { add(effect, back) }
                    }
                }
            }
        }
        panels.show(context.getString(Resources.string.editors_animations_add), content, back, modal = false) {}
    }

    private fun add(effect: Effect, back: () -> Unit) {
        val before = animations.size
        edit { addAnimation(effect.kind, effect.preset, effect.directions.firstOrNull()?.second ?: 0) }
        load {
            if (animations.size > before) showSettings(animations.lastIndex, back)
            else Toast.makeText(context, Resources.string.editors_animations_select, Toast.LENGTH_LONG).show()
        }
    }

    private fun showSettings(index: Int, back: () -> Unit) {
        var current = animations.getOrNull(index) ?: return back()
        updaters.clear()
        fun change(animation: SlideAnimation, command: EditorDocument.() -> EditorState) {
            current = animation
            updaters.forEach { it(current) }
            edit(command)
        }
        val directions = effectOf(current)?.directions.orEmpty()
        val content = column {
            text(current.label)
            caption(Resources.string.editors_animations_start)
            for ((start, name) in STARTS) {
                row {
                    choice(context.getString(name), { it.start == start }) {
                        // It can change its place in the order
                        change(current.copy(start = start)) { changeAnimation(index, start = start) }
                    }
                }
            }
            if (directions.isNotEmpty()) {
                caption(Resources.string.editors_slides_direction)
                for (line in directions.chunked(2)) {
                    scrollRow {
                        for ((name, subtype) in line) {
                            choice(directionName(name, subtype), { it.subtype == subtype }) {
                                change(current.copy(subtype = subtype)) { changeAnimation(index, subtype = subtype) }
                            }
                        }
                    }
                }
            }
            // One that appears takes no time
            if (current.durationMs > 1) {
                caption(Resources.string.editors_slides_duration)
                stepper(Resources.string.editors_slides_duration, { seconds(it.durationMs) }, {
                    val duration = stepped(current.durationMs, false).coerceAtLeast(STEP_MS)
                    change(current.copy(durationMs = duration)) { changeAnimation(index, durationMs = duration) }
                }, {
                    val duration = stepped(current.durationMs, true).coerceAtMost(MOST_MS)
                    change(current.copy(durationMs = duration)) { changeAnimation(index, durationMs = duration) }
                })
            }
            caption(Resources.string.editors_animations_delay)
            stepper(Resources.string.editors_animations_delay, { seconds(it.delayMs) }, {
                val delay = stepped(current.delayMs, false).coerceAtLeast(0)
                change(current.copy(delayMs = delay)) { changeAnimation(index, delayMs = delay) }
            }, {
                val delay = stepped(current.delayMs, true).coerceAtMost(MOST_MS)
                change(current.copy(delayMs = delay)) { changeAnimation(index, delayMs = delay) }
            })
            mainButton(Resources.string.editors_animations_preview, preview)
        }
        panels.show(context.getString(nameOf(current)), content, back, modal = false) {}
        updaters.forEach { it(current) }
    }

    // ---------------------------------------------------------------------------------

    private fun column(build: LinearLayout.() -> Unit) = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPaddingRelative(dp(16), dp(8), dp(16), dp(24))
        build()
    }

    private fun LinearLayout.text(words: Int) = text(context.getString(words))

    private fun LinearLayout.text(words: String) = addView(TextView(context).apply {
        text = words
        setPaddingRelative(0, dp(4), 0, dp(8))
    })

    private fun seconds(ms: Int): String {
        val value = ms / 1000.0
        val number = if (value == Math.floor(value)) value.toInt().toString() else "%.2f".format(value).trimEnd('0').trimEnd('.', ',')
        return context.getString(Resources.string.editors_slides_seconds, number)
    }

    // The next quarter of a second
    private fun stepped(value: Int, up: Boolean) = if (up) (value / STEP_MS + 1) * STEP_MS else ((value + STEP_MS - 1) / STEP_MS - 1) * STEP_MS

    private fun effectOf(animation: SlideAnimation) = EFFECTS.firstOrNull { it.kind == animation.kind && it.preset == animation.preset }

    private fun nameOf(animation: SlideAnimation) = effectOf(animation)?.name ?: Resources.string.editors_animations_other

    private fun directionName(name: Int, subtype: Int) =
        if (name == Resources.string.editors_animations_spokes) context.getString(name, subtype) else context.getString(name)

    // The directions by their subtypes, the first one for a new animation
    private class Effect(val kind: AnimationKind, val preset: Int, val name: Int, val directions: List<Pair<Int, Int>> = emptyList())

    private companion object {
        const val STEP_MS = 250
        const val MOST_MS = 60_000

        val KINDS = listOf(
            AnimationKind.ENTRANCE to Resources.string.editors_animations_entrance, AnimationKind.EMPHASIS to Resources.string.editors_animations_emphasis,
            AnimationKind.EXIT to Resources.string.editors_animations_exit, AnimationKind.PATH to Resources.string.editors_animations_path
        )
        val STARTS = listOf(
            AnimationStart.CLICK to Resources.string.editors_animations_on_tap, AnimationStart.WITH to Resources.string.editors_animations_with,
            AnimationStart.AFTER to Resources.string.editors_animations_after
        )

        // AscFormat's numbers: ENTRANCE_FLY_IN_FROM_BOTTOM, ENTRANCE_WIPE_FROM_LEFT, ...
        private val SIDES = listOf(
            Resources.string.editors_slides_from_bottom to 4, Resources.string.editors_slides_from_left to 8,
            Resources.string.editors_slides_from_right to 2, Resources.string.editors_slides_from_top to 1
        )
        private val CORNERS = listOf(
            Resources.string.editors_slides_from_bottom_left to 12, Resources.string.editors_slides_from_bottom_right to 6,
            Resources.string.editors_slides_from_top_left to 9, Resources.string.editors_slides_from_top_right to 3
        )
        private val FROM_LEFT_FIRST = SIDES.sortedByDescending { it.second }
        private val HALVES = listOf(
            Resources.string.editors_slides_vertical_in to 21, Resources.string.editors_slides_vertical_out to 37,
            Resources.string.editors_slides_horizontal_in to 26, Resources.string.editors_slides_horizontal_out to 42
        )
        private val IN_OUT = listOf(Resources.string.editors_slides_zoom_in to 16, Resources.string.editors_slides_zoom_out to 32)
        private val LINES = listOf(Resources.string.editors_animations_horizontal to 10, Resources.string.editors_animations_vertical to 5)
        private val SPOKES = listOf(1, 2, 3, 4, 8).map { Resources.string.editors_animations_spokes to it }

        val EFFECTS = listOf(
            Effect(AnimationKind.ENTRANCE, 1, Resources.string.editors_animations_appear),
            Effect(AnimationKind.ENTRANCE, 10, Resources.string.editors_slides_effect_fade),
            Effect(AnimationKind.ENTRANCE, 2, Resources.string.editors_animations_fly_in, SIDES + CORNERS),
            Effect(AnimationKind.ENTRANCE, 42, Resources.string.editors_animations_float_up),
            Effect(AnimationKind.ENTRANCE, 47, Resources.string.editors_animations_float_down),
            Effect(AnimationKind.ENTRANCE, 22, Resources.string.editors_slides_effect_wipe, FROM_LEFT_FIRST),
            Effect(AnimationKind.ENTRANCE, 16, Resources.string.editors_slides_effect_split, HALVES),
            Effect(AnimationKind.ENTRANCE, 23, Resources.string.editors_slides_effect_zoom, IN_OUT),
            Effect(AnimationKind.ENTRANCE, 26, Resources.string.editors_animations_bounce),
            Effect(AnimationKind.ENTRANCE, 31, Resources.string.editors_animations_turn),
            Effect(AnimationKind.ENTRANCE, 21, Resources.string.editors_animations_wheel, SPOKES),
            Effect(AnimationKind.ENTRANCE, 14, Resources.string.editors_animations_bars, LINES),
            Effect(AnimationKind.EMPHASIS, 6, Resources.string.editors_animations_grow),
            Effect(AnimationKind.EMPHASIS, 8, Resources.string.editors_animations_spin),
            Effect(AnimationKind.EMPHASIS, 9, Resources.string.editors_animations_transparency),
            Effect(AnimationKind.EXIT, 1, Resources.string.editors_animations_disappear),
            Effect(AnimationKind.EXIT, 10, Resources.string.editors_slides_effect_fade),
            Effect(AnimationKind.EXIT, 2, Resources.string.editors_animations_fly_out, SIDES + CORNERS),
            Effect(AnimationKind.EXIT, 22, Resources.string.editors_slides_effect_wipe, FROM_LEFT_FIRST),
            Effect(AnimationKind.EXIT, 23, Resources.string.editors_slides_effect_zoom, IN_OUT.reversed()),
            Effect(AnimationKind.PATH, 35, Resources.string.editors_animations_to_left),
            Effect(AnimationKind.PATH, 63, Resources.string.editors_animations_to_right),
            Effect(AnimationKind.PATH, 64, Resources.string.editors_animations_to_top),
            Effect(AnimationKind.PATH, 42, Resources.string.editors_animations_to_bottom)
        )
    }
}
