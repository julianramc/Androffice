package lib.editors.gbase.ui.activities

import android.app.Activity
import android.content.ClipData
import android.content.ClipDescription
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Point
import android.graphics.RectF
import android.view.DragAndDropPermissions
import android.view.DragEvent
import android.view.View
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import lib.editors.base.engine.EditorDocument
import lib.editors.base.engine.EditorEngine
import lib.editors.base.engine.EditorState
import lib.editors.gbase.drag.Drop
import lib.editors.gbase.drag.Drops
import lib.editors.gbase.ui.clipboard.EditorClipboard
import lib.editors.gbase.ui.views.DocumentView
import lib.editors.gbase.ui.views.SheetView
import lib.editors.resources.R as Resources
import lib.toolkit.base.managers.utils.CrashLog

/**
 * Dragging what is selected to another window (the other document in a split screen, a mail...),
 * and what comes from there into the document. In a document, dragged text is moved.
 */
internal class DragUi(
    private val activity: Activity,
    private val scope: CoroutineScope,
    private val document: () -> EditorDocument?,
    private val isPrivate: Boolean,
    private val host: Host
) {

    interface Host {
        val canEdit: Boolean
        /** From reading, once something is let go on the document. */
        fun startEditing()
        fun edit(command: EditorDocument.() -> EditorState)
        /** Pastes where the cursor is. */
        fun paste(content: EditorClipboard.Content)
    }

    // Of the views: where something is held over, shown there until it is let go
    private interface Target {
        fun hover(x: Float, y: Float)
        fun leave()
        /** The cursor there. */
        fun place(x: Float, y: Float)
        fun moveTo(x: Float, y: Float)
    }

    fun listenTo(view: DocumentView) {
        view.onDragSelection = { start(view) }
        view.setOnDragListener(Listener(view, cells = false, target = object : Target {
            private var asked: Job? = null

            override fun hover(x: Float, y: Float) {
                view.scrollForDrag(y)
                // One question to the engine at a time: the next one is where the finger is then
                if (asked?.isActive == true) return
                val (page, xMm, yMm) = view.placeAt(x, y) ?: return
                asked = scope.launch { view.dropCursor = onEngine { dropPlace(page, xMm, yMm) } }
            }

            override fun leave() {
                asked?.cancel()
                view.dropCursor = null
            }

            override fun place(x: Float, y: Float) {
                val (page, xMm, yMm) = view.placeAt(x, y) ?: return
                host.edit { dropAt(page, xMm, yMm) }
            }

            override fun moveTo(x: Float, y: Float) {
                val (page, xMm, yMm) = view.placeAt(x, y) ?: return
                host.edit { moveSelectionTo(page, xMm, yMm) }
            }
        }))
    }

    fun listenTo(view: SheetView) {
        view.onDragSelection = { start(view) }
        view.setOnDragListener(Listener(view, cells = true, target = object : Target {
            override fun hover(x: Float, y: Float) {
                view.scrollForDrag(x, y)
                view.dropCell = view.placeAt(x, y)
            }

            override fun leave() {
                view.dropCell = null
            }

            override fun place(x: Float, y: Float) {
                val (col, row) = view.placeAt(x, y) ?: return
                view.listener?.onSelectCells(col, row, col, row)
            }

            override fun moveTo(x: Float, y: Float) = Unit
        }))
    }

    private suspend fun <T> onEngine(ask: EditorDocument.() -> T): T? = withContext(EditorEngine.dispatcher) {
        runCatching { document()?.ask() }.onFailure { CrashLog.note(it) }.getOrNull()
    }

    private fun start(view: View) {
        scope.launch {
            val clips = onEngine {
                val content = copy()
                if (content.text.isEmpty() && content.internal.isEmpty()) emptyList()
                else EditorClipboard.dragged(activity, this, content, isPrivate).map { it to content }
            }.orEmpty()
            // The finger is still down: Android takes it from here
            for ((clip, content) in clips) {
                val shadow = Shadow(view, Drops.label(content.text).ifEmpty { activity.getString(Resources.string.editors_dragged) }, clip)
                val flags = View.DRAG_FLAG_GLOBAL or View.DRAG_FLAG_GLOBAL_URI_READ
                if (runCatching { view.startDragAndDrop(clip, shadow, this@DragUi, flags) }.getOrDefault(false)) return@launch
            }
        }
    }

    private inner class Listener(private val view: View, private val cells: Boolean, private val target: Target) : View.OnDragListener {

        // Over the view, where the finger may stay still at an edge: the document goes on scrolling
        private var x = 0f
        private var y = 0f
        private var over = false
        private val again = object : Runnable {
            override fun run() {
                if (!over) return
                target.hover(x, y)
                view.postDelayed(this, HOVER_MS)
            }
        }

        override fun onDrag(unused: View, event: DragEvent): Boolean {
            when (event.action) {
                DragEvent.ACTION_DRAG_STARTED -> return host.canEdit && Drops.takes(event.clipDescription.types())
                DragEvent.ACTION_DRAG_ENTERED -> Unit
                DragEvent.ACTION_DRAG_LOCATION -> {
                    x = event.x
                    y = event.y
                    if (!over) {
                        over = true
                        again.run()
                    }
                }
                DragEvent.ACTION_DRAG_EXITED, DragEvent.ACTION_DRAG_ENDED -> leave()
                DragEvent.ACTION_DROP -> {
                    leave()
                    return drop(event)
                }
            }
            return true
        }

        private fun leave() {
            over = false
            view.removeCallbacks(again)
            target.leave()
        }

        private fun drop(event: DragEvent): Boolean {
            val clip = event.clipData ?: return false
            val own = event.localState === this@DragUi
            // Another app's picture is read only with its leave
            val leave: DragAndDropPermissions? = if (own) null else runCatching { activity.requestDragAndDropPermissions(event) }.getOrNull()
            val content = EditorClipboard.read(activity, clip) ?: return false
            host.startEditing()
            when (Drops.of(own, cells, picture = if (own) content.text.isBlank() else content.picture != null)) {
                Drop.MOVE -> target.moveTo(event.x, event.y)
                Drop.PICTURE, Drop.PASTE -> {
                    target.place(event.x, event.y)
                    host.paste(content)
                    view.requestFocus()
                }
                null -> {
                    leave?.release()
                    return false
                }
            }
            return true
        }
    }

    private fun ClipDescription?.types() = this?.let { description -> List(description.mimeTypeCount) { description.getMimeType(it) } }.orEmpty()

    // What the finger takes along: how the text starts, or the picture
    private inner class Shadow(view: View, private val label: String, clip: ClipData) : View.DragShadowBuilder(view) {

        private val density = activity.resources.displayMetrics.density
        private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ContextCompat.getColor(activity, Resources.color.editors_on_accent)
            textSize = 14 * activity.resources.displayMetrics.scaledDensity
        }
        private val back = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ContextCompat.getColor(activity, Resources.color.editors_accent) }
        private val picture = clip.getItemAt(0).uri?.let { uri ->
            runCatching {
                activity.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = 4 }) }
            }.getOrNull()
        }
        private val width: Int
        private val height: Int

        init {
            val shown = picture
            if (shown == null) {
                width = (text.measureText(label) + 24 * density).toInt()
                height = (36 * density).toInt()
            } else {
                val scale = PICTURE_DP * density / maxOf(shown.width, shown.height)
                width = (shown.width * scale).toInt().coerceAtLeast(1)
                height = (shown.height * scale).toInt().coerceAtLeast(1)
            }
        }

        // Above the finger, which would hide it
        override fun onProvideShadowMetrics(size: Point, touch: Point) {
            size.set(width, height)
            touch.set(width / 2, height + (12 * density).toInt().coerceAtMost(height))
        }

        override fun onDrawShadow(canvas: Canvas) {
            val area = RectF(0f, 0f, width.toFloat(), height.toFloat())
            if (picture != null) {
                canvas.drawBitmap(picture, null, area, null)
            } else {
                canvas.drawRoundRect(area, height / 2f, height / 2f, back)
                canvas.drawText(label, 12 * density, height / 2f - (text.ascent() + text.descent()) / 2, text)
            }
        }
    }

    private companion object {
        const val HOVER_MS = 60L
        const val PICTURE_DP = 120
    }
}
