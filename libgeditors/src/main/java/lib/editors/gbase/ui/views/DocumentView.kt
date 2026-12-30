package lib.editors.gbase.ui.views

import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrixColorFilter
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.graphics.Rect
import android.graphics.RectF
import android.os.SystemClock
import android.text.InputType
import android.util.AttributeSet
import android.util.LruCache
import android.view.ActionMode
import android.view.GestureDetector
import android.view.HapticFeedbackConstants
import android.view.InputDevice
import android.view.KeyCharacterMap
import android.view.KeyEvent
import android.view.Menu
import android.view.MenuItem
import android.view.MotionEvent
import android.view.PointerIcon
import android.view.ScaleGestureDetector
import android.view.View
import android.view.ViewTreeObserver
import android.view.inputmethod.BaseInputConnection
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputMethodManager
import android.widget.OverScroller
import android.view.accessibility.AccessibilityManager
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.customview.widget.ExploreByTouchHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import lib.editors.base.engine.Cursor
import lib.editors.base.engine.EditorState
import lib.editors.base.engine.ForeignCursor
import lib.editors.base.engine.PageSize
import lib.editors.base.engine.TableBorders
import lib.editors.base.engine.SelectionArea
import lib.editors.base.engine.TextBlock
import lib.editors.base.engine.TouchAction
import lib.editors.gbase.ink.InkInput
import lib.editors.gbase.keyboard.CLIPBOARD_KEYS
import lib.editors.gbase.keyboard.DeadKeys
import lib.editors.gbase.keyboard.KEY_BACKSPACE
import lib.editors.gbase.keyboard.KEY_DELETE
import lib.editors.gbase.keyboard.KEY_ENTER
import lib.editors.gbase.keyboard.engineKeyOf
import lib.editors.gbase.keyboard.press
import lib.editors.gbase.page.TableGrips
import lib.editors.gbase.reader.PageColors
import lib.editors.resources.R as Resources
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Shows document pages below each other, with scrolling and zoom, and the cursor and
 * selection when editing.
 *
 * Each page is rendered once at the width of the view (zoom 1) and cached. When zoomed in,
 * the visible part of each page is rendered again at full resolution once the gesture ends.
 * Pages changed by an edit keep their old picture until the new one is ready.
 *
 * Text is selected by a long press (then drag), a double tap or the selection handles; a
 * floating menu offers cut, copy, paste and select all.
 *
 * Screen readers read the text of the visible pages by blocks (paragraphs, see [textBlocks]).
 *
 * A mouse or touchpad works as on a desktop: pressing and dragging selects text and moves
 * pictures and shapes, the right button opens the menu, the wheel scrolls (and zooms with Ctrl).
 */
class DocumentView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    /** Renders the area (x, y, width, height) of a page drawn at pageWidth x pageHeight pixels. */
    fun interface Renderer {
        suspend fun render(page: Int, pageWidth: Int, pageHeight: Int, x: Int, y: Int, width: Int, height: Int): Bitmap?
    }

    /** Input for the document, in page coordinates (millimeters) and web key codes. */
    interface EditListener {
        /**
         * [addToSelection]: adds a picture or shape to the selected ones; [extend]: extends the
         * selection to the point (see EditorDocument.touch).
         */
        fun onTouch(action: TouchAction, page: Int, xMm: Double, yMm: Double, clickCount: Int, addToSelection: Boolean = false, extend: Boolean = false)
        fun onKey(keyCode: Int, shift: Boolean, ctrl: Boolean, alt: Boolean = false)
        fun onCommitText(text: String)
        fun onComposingText(text: String)
        fun onFinishComposingText()
        /** Selects from the start to the end point: dragging a selection handle. */
        fun onSelect(startPage: Int, startXMm: Double, startYMm: Double, endPage: Int, endXMm: Double, endYMm: Double)
        fun onCut()
        fun onCopy()
        fun onPaste()
        fun onSelectAll()
    }

    // contentRect: in pixels of the zoomed content (screen position plus scroll position)
    private class Detail(val page: Int, val version: Int, val zoom: Float, val contentRect: Rect, val bitmap: Bitmap)

    // End of the selection at the start or end of a line, in page millimeters
    private class Handle(val page: Int, val xMm: Double, val topMm: Double, val bottomMm: Double) {
        val middleMm get() = (topMm + bottomMm) / 2
    }

    private val density = resources.displayMetrics.density
    // Around and between pages; none in continuous pages
    private val pageMargin get() = if (continuous) 0f else 12 * density

    /** Pages edge to edge, without margins and gaps (mobile view: the text as one). */
    var continuous = false
        set(value) {
            if (field == value) return
            field = value
            // Pages are rendered for their width on the view
            pageBitmaps.evictAll()
            details = emptyList()
            layoutPages()
            invalidate()
        }
    private val maxZoom = 5f

    private var pageSizes: List<PageSize> = emptyList()
    private var renderer: Renderer? = null
    private var scope: CoroutineScope? = null

    /** Editing: taps place the cursor and the keyboard sends text. Otherwise read-only. */
    var editListener: EditListener? = null

    /**
     * Viewing only: text can be selected and copied through [editListener], but nothing is
     * typed, pasted or moved.
     */
    var readOnly = false

    /**
     * The keyboard comes up only while there is a cursor (PDFs: in text boxes and form fields),
     * not for each tap.
     */
    var keyboardWithCursor = false

    /** Writing on the pages with a pen; while it is active, fingers only scroll and zoom. */
    val ink = InkInput(this, object : InkInput.Surface {
        override fun pageAt(x: Float, y: Float) = toPage(x, y)?.page ?: -1
        override fun toMmX(page: Int, x: Float) = (x - pageLeft()) / scale(page)
        override fun toMmY(page: Int, y: Float) = (y - pageTop(page)) / scale(page)
        override fun toViewX(page: Int, xMm: Double) = screenX(page, xMm)
        override fun toViewY(page: Int, yMm: Double) = screenY(page, yMm)
        override fun scale(page: Int) = this@DocumentView.scale(page)
        override fun version(page: Int) = pageVersions[page] ?: 0
        override fun isDrawn(page: Int, version: Int) = page !in pageSizes.indices || (renderedVersions[page] ?: -1) >= version &&
            details.all { it.page != page || it.zoom != zoom || it.version >= version }
        override fun onPause() {
            if (detailsHeldBack) requestDetails()
            invalidate()
        }
    })
    // Pages aren't drawn again while the pen writes: its strokes show on their own
    private var detailsHeldBack = false

    /** More actions in the menu of a selection (label and action), such as marking text up. */
    var selectionActions: List<Pair<String, () -> Unit>> = emptyList()

    /** More actions in the menu of selected pictures and shapes, such as formatting them. */
    var drawingActions: List<Pair<String, () -> Unit>> = emptyList()

    /** More actions in the menu while the cursor is in a table, such as adding a row. */
    var tableActions: List<Pair<String, () -> Unit>> = emptyList()

    /** Something was selected by hand (not by typing or a command). */
    var onSelected: (() -> Unit)? = null

    /** Pastes the clipboard's text without its format; offered while it has one ([pastesFormat]). */
    var onPasteText: (() -> Unit)? = null
    var pastesFormat: () -> Boolean = { false }

    /** Shows the menu of a right click or of the menu key at a point of the view. */
    var onContextMenu: ((x: Float, y: Float) -> Unit)? = null

    // The table's borders at the cursor, moved by hand: which one, from where and how far (mm)
    private var tableGrip: TableGrips.Grip? = null
    private var tableGripMoved = 0.0

    /** Moves a border of the table at the cursor by millimeters; the grips for it show while set. */
    var onMoveTableBorder: ((isColumn: Boolean, index: Int, mm: Double) -> Unit)? = null

    // The mouse let go: what it selected comes with the next state
    private var mouseSelected = false

    // Where to, after the cursor went there
    private var contextMenuAfterUpdate: PointF? = null

    /** A comment's marker at its place on a page (presentations' comments), in mm. */
    data class CommentMarker(val id: String, val page: Int, val xMm: Double, val yMm: Double)

    /** Markers of comments; a tap on one calls [onCommentMarker] with its comment. */
    var commentMarkers: List<CommentMarker> = emptyList()
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }
    var onCommentMarker: ((String) -> Unit)? = null

    /** PDFs: the text boxes of pages made editable, outlined while none is edited, to tell what can be tapped. */
    var textBoxes: List<SelectionArea> = emptyList()
        set(value) {
            field = value
            invalidate()
        }
    private val markerSize = 28 * density
    private val markerIcon by lazy { ContextCompat.getDrawable(context, Resources.drawable.ic_editor_comment)?.mutate() }
    private val markerPaint by lazy {
        Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ContextCompat.getColor(context, Resources.color.editors_accent) }
    }

    /**
     * Actions for the misspelled word at the cursor (suggestions, ignore, ...), first in the menu.
     * Set before [setEditorState]: a tap on such a word opens the menu.
     */
    var spellingActions: List<Pair<String, () -> Unit>> = emptyList()
        set(value) {
            if (value.map { it.first } == field.map { it.first }) {
                field = value
                return
            }
            field = value
            actionMode?.invalidate()
        }

    /** Screen readers: the text of a page in blocks (see PagedDocument.textBlocks). */
    var textBlocks: (suspend (page: Int) -> List<TextBlock>)? = null
        set(value) {
            field = value
            ViewCompat.setAccessibilityDelegate(this, if (value != null) accessibility else null)
        }
    private val accessibility = DocumentAccessibility()
    private val blocks = mutableMapOf<Int, List<TextBlock>>()
    private val blockJobs = mutableMapOf<Int, Job>()

    /** Called when another page comes into the middle of the view (scrolling, zooming). */
    var onVisiblePageChanged: ((Int) -> Unit)? = null

    /**
     * Scrolled by hand (dragging, flinging, a wheel, keys): by how much, also where there is no
     * room for it, to where and the last place there is, in pixels.
     */
    var onScrolledByHand: ((dy: Float, position: Float, end: Float) -> Unit)? = null

    /** Reading: a tap on the pages. */
    var onTapped: (() -> Unit)? = null

    /** The actions for selected text; without it, the floating menu has them all. */
    interface Pill {
        val isShown: Boolean

        /** Next to the selection ([selected] in pixels of this view). */
        fun show(selected: Rect)
        fun hide()
    }

    var pill: Pill? = null

    /**
     * Presentations: pictures and shapes dropped on another slide go there. Gets that slide and
     * how far its top is below the top of the slide they were on, in that slide's millimeters.
     */
    var onDrawingsDroppedOnPage: ((page: Int, offsetMm: Double) -> Unit)? = null
    private var lastVisiblePage = -1

    // Layout at zoom 1, in view pixels
    private var pageWidth = 0f
    private val pageTops = mutableListOf<Float>()
    private val pageHeights = mutableListOf<Float>()
    private var contentHeight = 0f

    private var zoom = 1f
    private var scrollPosX = 0f
    private var scrollPosY = 0f

    private val pageBitmaps = object : LruCache<Int, Bitmap>(pageCacheBytes()) {
        override fun sizeOf(key: Int, value: Bitmap) = value.byteCount
    }
    private val pageJobs = mutableMapOf<Int, Job>()
    // Incremented when a page changes; a render of an older version doesn't replace the picture
    private val pageVersions = mutableMapOf<Int, Int>()
    // The version each page's picture has
    private val renderedVersions = mutableMapOf<Int, Int>()
    private val stalePages = mutableSetOf<Int>()
    private var details: List<Detail> = emptyList()
    private var detailJob: Job? = null

    private var editorState: EditorState? = null
    private var cursorShown = true
    private var selecting = false

    // Pictures and shapes: what a touch grabbed, and whether it is being dragged
    private val drawingHandles = DrawingHandles(context)
    private var drawingGrab: DrawingHandles.Grab? = null
    private var drawingDragging = false
    private var grabX = 0f
    private var grabY = 0f
    private val touchSlop = android.view.ViewConfiguration.get(context).scaledTouchSlop
    private val toScreen = DrawingHandles.ToScreen { page, xMm, yMm -> android.graphics.PointF(screenX(page, xMm), screenY(page, yMm)) }
    private var lastMoveTime = 0L

    // Mouse: a button is down; where and when the last click was, and how many in a row
    private var mouseDown = false
    private var mouseDragging = false
    private var mouseDownX = 0f
    private var mouseDownY = 0f
    private var mouseDownPoint: PagePoint? = null
    private var lastClickTime = 0L
    private var clickCount = 0
    // The last press came from a mouse: no selection handles, which are for fingers
    private var usingMouse = false
    private var penSelects = false
    private val detailsAfterWheel = Runnable { requestDetails() }

    // Dragging a selection handle: the other end stays, the dragged end follows the finger
    private var fixedHandle: Handle? = null
    private var handleOffsetX = 0f
    private var handleOffsetY = 0f

    private var actionMode: ActionMode? = null
    // The menu at the cursor (paste, select all) rather than for a selection
    private var insertionMenu = false
    // Select all from the menu: show the menu again for the new selection
    private var menuAfterUpdate = false

    private val background = ContextCompat.getColor(context, Resources.color.editors_document_background)
    private val handleRadius = 11 * density
    private val handleTouchRadius = 28 * density
    private val paperPaint = Paint().apply { color = Color.WHITE }
    private val blackPageOutline = Paint().apply {
        color = Color.DKGRAY
        style = Paint.Style.STROKE
        strokeWidth = density
    }

    /** The colours pages are shown in (see [PageColors]). */
    var pageColors = PageColors.ORIGINAL
        set(value) {
            field = value
            bitmapPaint.colorFilter = value.matrix?.let { ColorMatrixColorFilter(it) }
            paperPaint.color = value.apply(Color.WHITE)
            cursorPaint.color = value.apply(Color.BLACK)
            invalidate()
        }
    private val textFramePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, Resources.color.editors_selection_handle)
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * resources.displayMetrics.density
        pathEffect = DashPathEffect(floatArrayOf(6 * resources.displayMetrics.density, 4 * resources.displayMetrics.density), 0f)
    }
    private val textBoxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, Resources.color.editors_selection_handle)
        alpha = 120
        style = Paint.Style.STROKE
        strokeWidth = density
    }
    private val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val dropPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, Resources.color.editors_accent)
        strokeWidth = 3 * density
    }
    private val guideLinePaint = Paint().apply {
        color = ContextCompat.getColor(context, Resources.color.editors_guide)
        strokeWidth = 1.5f * density
    }
    private val cursorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK
        strokeWidth = 2 * density
    }
    private val selectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, Resources.color.editors_selection)
    }
    private val spokenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ContextCompat.getColor(context, Resources.color.editors_spoken) }
    private val spokenWordPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ContextCompat.getColor(context, Resources.color.editors_spoken_word) }
    private val handlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, Resources.color.editors_selection_handle)
        strokeWidth = 2 * density
    }
    private val gripEdgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    // Others' cursors while co-editing: a line in their color with their name above it
    private val foreignCursorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = 2 * density }
    private val foreignNamePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 11 * resources.displayMetrics.scaledDensity
    }
    private val scroller = OverScroller(context)

    private val blink = object : Runnable {
        override fun run() {
            cursorShown = !cursorShown
            invalidate()
            postDelayed(this, BLINK_MS)
        }
    }

    /** Continuous pages (mobile view): the text's size, which a pinch changes ([onTextScale]) instead of zooming. */
    var textScale = 1.0
    var onTextScale: ((Double) -> Unit)? = null

    // While pinching the text's size: how much (the view zooms meanwhile, to show it)
    private var pinchFactor: Float? = null

    private val scaleDetector = ScaleGestureDetector(context, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScaleBegin(detector: ScaleGestureDetector): Boolean {
            if (continuous && onTextScale != null) pinchFactor = 1f
            return true
        }

        override fun onScale(detector: ScaleGestureDetector): Boolean {
            pinchFactor?.let { pinchFactor = it * detector.scaleFactor }
            zoomTo(zoom * detector.scaleFactor, detector.focusX, detector.focusY)
            return true
        }

        override fun onScaleEnd(detector: ScaleGestureDetector) {
            val factor = pinchFactor ?: return
            pinchFactor = null
            val scale = pinchedTextScale(factor)
            zoomTo(1f, detector.focusX, detector.focusY)
            if (scale != textScale) onTextScale?.invoke(scale)
            invalidate()
        }
    })

    // In steps of 10 %
    private fun pinchedTextScale(factor: Float) = (Math.round(textScale * factor * 10) / 10.0).coerceIn(MIN_TEXT_SCALE, MAX_TEXT_SCALE)

    /** Continuous pages: the place at the top of the view (page, x and y in mm), to keep there when the text is laid out again. */
    fun topPlace(): Triple<Int, Double, Double>? =
        toPage(width * 0.1f, TOP_PLACE_DP * density)?.let { Triple(it.page, it.xMm, it.yMm) }

    private val gestureDetector = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent): Boolean {
            scroller.forceFinished(true)
            return true
        }

        override fun onScroll(e1: MotionEvent?, e2: MotionEvent, distanceX: Float, distanceY: Float): Boolean {
            actionMode?.hide(ActionMode.DEFAULT_HIDE_DURATION.toLong())
            scrollByHand(scrollPosX + distanceX, scrollPosY + distanceY)
            return true
        }

        override fun onFling(e1: MotionEvent?, e2: MotionEvent, velocityX: Float, velocityY: Float): Boolean {
            scroller.fling(
                scrollPosX.roundToInt(), scrollPosY.roundToInt(), -velocityX.roundToInt(), -velocityY.roundToInt(),
                0, maxScrollX().roundToInt(), 0, (maxScrollY() + revealRoom).roundToInt()
            )
            postInvalidateOnAnimation()
            return true
        }

        override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
            if (ink.active) return true
            markerAt(e.x, e.y)?.let { marker ->
                onCommentMarker?.invoke(marker.id)
                return true
            }
            if (editListener == null || readOnly) onTapped?.invoke()
            if (editListener == null) return false
            hideActionMenu()
            if (readOnly) {
                click(e.x, e.y, 1)
                return true
            }
            // A tap on the cursor opens the menu (paste, select all)
            val onCursor = isNearCursor(e.x, e.y)
            click(e.x, e.y, 1)
            if (!keyboardWithCursor) showKeyboard()
            if (onCursor) showActionMenu(insertion = true) else menuAfterUpdate = true
            return true
        }

        override fun onDoubleTap(e: MotionEvent): Boolean {
            if (ink.active) {
                zoomTo(if (zoom > 1.5f) 1f else 2.5f, e.x, e.y)
                requestDetails()
            } else if (editListener != null && !readOnly) {
                click(e.x, e.y, 2)
                menuAfterUpdate = true
            } else {
                zoomTo(if (zoom > 1.5f) 1f else 2.5f, e.x, e.y)
                requestDetails()
            }
            return true
        }

        // Long press selects a word, dragging extends the selection by words. With pictures or
        // shapes selected, it adds the one pressed to them.
        override fun onLongPress(e: MotionEvent) {
            if (ink.active) return
            ink.forgetPending()
            val listener = editListener ?: return
            val point = toPage(e.x, e.y) ?: return
            // On what is selected: its menu, and dragging takes it elsewhere
            if (onDragSelection != null && isSelected(point, e.x, e.y)) {
                performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                drawingGrab = null
                dragFrom = PointF(e.x, e.y)
                showActionMenu(insertion = false)
                return
            }
            if (visibleDrawings().isNotEmpty()) {
                performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                listener.onTouch(TouchAction.DOWN, point.page, point.xMm, point.yMm, 1, addToSelection = true)
                listener.onTouch(TouchAction.UP, point.page, point.xMm, point.yMm, 1, addToSelection = true)
                return
            }
            selecting = true
            hideActionMenu()
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            listener.onTouch(TouchAction.DOWN, point.page, point.xMm, point.yMm, 2)
        }
    })

    init {
        isFocusable = true
        isFocusableInTouchMode = true
        // With a keyboard, Android darkens the whole view that has the focus: here the cursor tells
        defaultFocusHighlightEnabled = false
    }

    fun setPages(sizes: List<PageSize>, renderer: Renderer, scope: CoroutineScope) {
        this.renderer = renderer
        this.scope = scope
        ink.clear()
        updatePages(sizes)
    }

    /** New page count or sizes after an edit. */
    fun updatePages(sizes: List<PageSize>) {
        if (sizes != pageSizes) {
            // Bitmaps of pages whose size changed no longer fit
            for (page in sizes.indices) {
                if (pageSizes.getOrNull(page) != sizes[page]) pageBitmaps.remove(page)
            }
            pageSizes = sizes
            layoutPages()
        }
        invalidate()
    }

    /** Shows the cursor and selection and draws changed pages again. */
    fun setEditorState(state: EditorState) {
        val previousCursor = editorState?.cursor
        val previousSearch = editorState?.search
        val previousPage = editorState?.currentPage
        // A shape being moved snaps into line with another
        if (state.guides.any { it !in editorState?.guides.orEmpty() }) performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        editorState = state
        if (keyboardWithCursor && !readOnly && !ink.active && editListener != null && (state.cursor != null) != (previousCursor != null)) {
            if (state.cursor != null) showKeyboard()
            else context.getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(windowToken, 0)
        }
        for (page in state.dirtyPages) {
            if (page !in pageSizes.indices) continue
            pageVersions[page] = (pageVersions[page] ?: 0) + 1
            stalePages.add(page)
            blocks.remove(page)
        }
        if (state.dirtyPages.isNotEmpty()) invalidateAccessibility()
        // Sharp renders of the zoomed view are replaced once the new ones are ready
        if (state.dirtyPages.isNotEmpty()) requestDetails()
        restartBlink()
        // Only when it moved: states also come from layout in the background, while scrolling
        if (editListener != null && !ink.active && state.cursor != null && state.cursor != previousCursor) scrollToCursor()
        // Find selects the match
        if (state.search != null && state.search != previousSearch) scrollToSelection()
        // Presentations: a new slide, for example, becomes the current one
        if (!ink.active && previousPage != null && state.currentPage != previousPage && state.currentPage in pageSizes.indices) {
            showPage(state.currentPage)
        }
        val hasDrawings = visibleDrawings().any { !it.tracking }
        // A selected picture or shape takes no typing
        if (hasDrawings && state.cursor == null) {
            context.getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(windowToken, 0)
        }
        if ((menuAfterUpdate || mouseSelected) && (state.selection.isNotEmpty() || hasDrawings)) onSelected?.invoke()
        mouseSelected = false
        if (menuAfterUpdate && (state.selection.isNotEmpty() || hasDrawings)) {
            showActionMenu(insertion = false)
        } else if (menuAfterUpdate && spellingActions.isNotEmpty() && !readOnly) {
            showActionMenu(insertion = true)
        } else if (!insertionMenu && state.selection.isEmpty() && !hasDrawings) {
            hideActionMenu()
        }
        menuAfterUpdate = false
        contextMenuAfterUpdate?.let { openContextMenu(it.x, it.y, insertion = state.selection.isEmpty() && !hasDrawings) }
        contextMenuAfterUpdate = null
        actionMode?.invalidateContentRect()
        invalidate()
    }

    // It follows the selection, and goes with it
    private fun placePill() {
        val pill = pill?.takeIf { it.isShown } ?: return
        if (selectedText().isEmpty()) pill.hide() else pill.show(selectionBounds())
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w != oldw) {
            // Pages are rendered for the view width
            pageBitmaps.evictAll()
            details = emptyList()
        }
        layoutPages()
        ink.excludeGestures()
        // Keep the cursor visible when the keyboard opens
        if (h < oldh && !readOnly && editorState?.cursor != null) scrollToCursor()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        removeCallbacks(blink)
        hideActionMenu()
    }

    private fun layoutPages() {
        pageTops.clear()
        pageHeights.clear()
        pageWidth = width - 2 * pageMargin
        var top = pageMargin
        for (size in pageSizes) {
            val height = (pageWidth * size.heightMm / size.widthMm).toFloat()
            pageTops.add(top)
            pageHeights.add(height)
            top += height + pageMargin
        }
        contentHeight = top
        scrollTo(scrollPosX, scrollPosY)
    }

    // ---------------------------------------------------------------------------------
    // Page coordinates

    private class PagePoint(val page: Int, val xMm: Double, val yMm: Double)

    /** Pixels per millimeter of a page on screen. */
    private fun scale(page: Int): Double = pageWidth * zoom / pageSizes[page].widthMm

    private fun pageLeft(): Float = pageMargin * zoom - scrollPosX

    private fun pageTop(page: Int): Float = pageTops[page] * zoom - scrollPosY

    /** The page at (or nearest to) a screen point, and the point in its millimeters. */
    private fun toPage(x: Float, y: Float): PagePoint? {
        if (pageSizes.isEmpty()) return null
        val contentY = (y + scrollPosY) / zoom
        var page = pageTops.indexOfLast { it <= contentY }.coerceAtLeast(0)
        if (page > 0 && contentY > pageTops[page] + pageHeights[page] + pageMargin / 2) page = min(page + 1, pageSizes.lastIndex)
        val scale = scale(page)
        return PagePoint(page, (x - pageLeft()) / scale, (y - pageTop(page)) / scale)
    }

    /** For the rulers: places on a page on this view, and how many pixels a millimeter has there. */
    fun viewX(page: Int, xMm: Double): Float = if (page in pageSizes.indices) screenX(page, xMm) else 0f

    fun viewY(page: Int, yMm: Double): Float = if (page in pageSizes.indices) screenY(page, yMm) else 0f

    fun pixelsPerMm(page: Int): Double = if (page in pageSizes.indices) scale(page) else 1.0

    /** The pages are drawn anew: they were scrolled, zoomed or changed. */
    var onMoved: (() -> Unit)? = null

    /** A line over the whole page, down ([vertical]) or across it at [mm], with a [text]: where a ruler's handle goes. */
    data class Guide(val page: Int, val mm: Double, val vertical: Boolean, val text: String)

    var guide: Guide? = null
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }

    private fun drawGuide(canvas: Canvas, guide: Guide) {
        if (guide.page !in pageSizes.indices) return
        if (guide.vertical) screenX(guide.page, guide.mm).let { canvas.drawLine(it, 0f, it, height.toFloat(), handlePaint) }
        else screenY(guide.page, guide.mm).let { canvas.drawLine(0f, it, width.toFloat(), it, handlePaint) }
        drawHint(canvas, guide.text)
    }

    private fun screenX(page: Int, xMm: Double): Float = (pageLeft() + xMm * scale(page)).toFloat()

    private fun screenY(page: Int, yMm: Double): Float = (pageTop(page) + yMm * scale(page)).toFloat()

    private fun click(x: Float, y: Float, clickCount: Int) {
        val listener = editListener ?: return
        val point = toPage(x, y) ?: return
        listener.onTouch(TouchAction.DOWN, point.page, point.xMm, point.yMm, clickCount)
        listener.onTouch(TouchAction.UP, point.page, point.xMm, point.yMm, clickCount)
        // The cursor moved: the keyboard starts composing anew
        context.getSystemService(InputMethodManager::class.java)?.restartInput(this)
    }

    private fun isNearCursor(x: Float, y: Float): Boolean {
        val cursor = editorState?.cursor ?: return false
        if (cursor.page !in pageSizes.indices || editorState?.selection?.isNotEmpty() == true) return false
        val cursorX = screenX(cursor.page, (cursor.x1 + cursor.x2) / 2)
        val cursorY = screenY(cursor.page, (cursor.y1 + cursor.y2) / 2)
        return hypot(x - cursorX, y - cursorY) < handleTouchRadius
    }

    /** Draws all pages again: the file changed (same page sizes). */
    fun reloadPages() {
        pageBitmaps.evictAll()
        details = emptyList()
        for (page in pageSizes.indices) {
            pageVersions[page] = (pageVersions[page] ?: 0) + 1
        }
        requestDetails()
        invalidate()
    }

    /** The page in the middle of the view. */
    fun visiblePage(): Int {
        if (pageTops.isEmpty()) return 0
        val contentY = (scrollPosY + height / 2) / zoom
        return pageTops.indexOfLast { it <= contentY }.coerceAtLeast(0)
    }

    /** The middle of the view: its page and the point there in millimeters. */
    fun visibleCenter(): Triple<Int, Double, Double>? = toPage(width / 2f, height / 2f)?.let { Triple(it.page, it.xMm, it.yMm) }

    /** The first page seen and how much of it is above the view (mm). */
    fun visibleTop(): Pair<Int, Double> {
        val page = pageSizes.indices.firstOrNull { pageTop(it) + pageHeights[it] * zoom > 0 } ?: return 0 to 0.0
        return page to maxOf(0.0, -pageTop(page) / scale(page))
    }

    /** The first page with at least half of it on the screen, or the one in the middle. */
    fun firstSeenPage(): Int = pageSizes.indices.firstOrNull { page ->
        val top = pageTop(page)
        val pageHeight = pageHeights[page] * zoom
        minOf(top + pageHeight, height.toFloat()) - maxOf(top, 0f) >= pageHeight / 2
    } ?: visibleCenter()?.first ?: 0

    /** Where the selection starts: its first line. */
    val selectionStart: SelectionArea? get() = editorState?.selection?.firstOrNull()

    /** The text cursor is on the screen. */
    val isCursorSeen: Boolean
        get() = editorState?.cursor?.takeIf { it.page in pageSizes.indices }?.let { screenY(it.page, it.y2) > 0 && screenY(it.page, it.y1) < seenHeight } == true

    // Read aloud: the sentence and the word in it
    private var spoken: List<SelectionArea> = emptyList()
    private var spokenWord: List<SelectionArea> = emptyList()

    /**
     * Marks what is read aloud. The view follows the reading, but not when the person scrolled
     * away from it, unless they went there ([jumped]).
     */
    fun showSpoken(sentence: List<SelectionArea>, word: List<SelectionArea>, jumped: Boolean) {
        val follows = jumped || spoken.isEmpty() || spoken.any(::isSeen)
        spoken = sentence
        spokenWord = word
        val target = (word.ifEmpty { sentence }).firstOrNull { it.page in pageSizes.indices }
        if (follows && target != null && height > 0 && !isSeen(target, 48 * density)) {
            val top = (0 until 4).minOf { screenY(target.page, target.points[2 * it + 1]) }
            val left = (0 until 4).minOf { screenX(target.page, target.points[2 * it]) }
            val right = (0 until 4).maxOf { screenX(target.page, target.points[2 * it]) }
            val margin = 24 * density
            val dx = if (right > width - margin) min(right - (width - margin), left - margin) else if (left < margin) left - margin else 0f
            // Some of what follows is seen too
            scrollTo(scrollPosX + dx, scrollPosY + top - height / 4f)
            requestDetails()
        }
        invalidate()
    }

    private fun isSeen(area: SelectionArea) = isSeen(area, 0f)

    private fun isSeen(area: SelectionArea, margin: Float): Boolean {
        if (area.page !in pageSizes.indices) return false
        val ys = (0 until 4).map { screenY(area.page, area.points[2 * it + 1]) }
        val xs = (0 until 4).map { screenX(area.page, area.points[2 * it]) }
        return ys.min() >= margin && ys.max() <= seenHeight - margin && xs.max() > 0 && xs.min() < width
    }

    /** Scrolls to the top of [page], or to [yMm] from it. */
    fun goToPage(page: Int, yMm: Float = 0f) {
        if (page !in pageSizes.indices) return
        val offset = if (yMm > 0f) (yMm * scale(page)).toFloat() - 48 * density else -pageMargin
        scrollTo(scrollPosX, pageTops[page] * zoom + offset)
        requestDetails()
    }

    /** Scrolls so that [page] is visible, if it isn't. */
    private fun showPage(page: Int) {
        val top = pageTop(page)
        val bottom = top + pageHeights[page] * zoom
        if (top >= 0 && bottom <= seenHeight) return
        scrollTo(scrollPosX, pageTops[page] * zoom - pageMargin)
        requestDetails()
    }

    /**
     * Shows the position ([page], [yMm] from its top) in the upper half of the view (going to a
     * comment), so that a panel over the lower half (the comment's) doesn't hide it; near the
     * document's end with room below it.
     */
    fun reveal(page: Int, yMm: Double) {
        if (page !in pageSizes.indices || height == 0) return
        val y = screenY(page, yMm)
        if (y >= 48 * density && y <= height / 2f) return
        revealRoom = height.toFloat()
        scrollTo(scrollPosX, scrollPosY + y - height / 4f)
        requestDetails()
    }

    /**
     * Shows what formatting applies to (the selected drawings, the selection or the cursor) in
     * the upper half of the view, so that a panel over the lower half doesn't hide it.
     */
    fun revealSelection() {
        val state = editorState ?: return
        val drawing = state.drawings.firstOrNull { it.page in pageSizes.indices }
        val area = state.selection.firstOrNull { it.page in pageSizes.indices }
        val cursor = state.cursor?.takeIf { it.page in pageSizes.indices }
        when {
            drawing != null -> reveal(drawing.page, (0 until 4).minOf { drawing.points[2 * it + 1] })
            area != null -> reveal(area.page, (0 until 4).minOf { area.points[2 * it + 1] })
            cursor != null -> reveal(cursor.page, min(cursor.y1, cursor.y2))
        }
    }

    /** Scrolls so that the start of the selection is visible, with some room around it. */
    fun scrollToSelection() {
        val area = editorState?.selection?.firstOrNull { it.page in pageSizes.indices } ?: return
        if (height == 0) return
        val xs = (0 until 4).map { screenX(area.page, area.points[2 * it]) }
        val ys = (0 until 4).map { screenY(area.page, area.points[2 * it + 1]) }
        val margin = 96 * density
        var dx = 0f
        var dy = 0f
        if (ys.max() > seenHeight - margin) dy = ys.max() - (seenHeight - margin) else if (ys.min() < margin) dy = ys.min() - margin
        if (xs.max() > width - margin / 2) dx = xs.max() - (width - margin / 2) else if (xs.min() < margin / 2) dx = xs.min() - margin / 2
        if (dx != 0f || dy != 0f) {
            scrollTo(scrollPosX + dx, scrollPosY + dy)
            requestDetails()
        }
    }

    private fun scrollToCursor() {
        val cursor = editorState?.cursor ?: return
        if (cursor.page !in pageSizes.indices || height == 0) return
        val top = min(screenY(cursor.page, cursor.y1), screenY(cursor.page, cursor.y2))
        val bottom = max(screenY(cursor.page, cursor.y1), screenY(cursor.page, cursor.y2))
        val x = screenX(cursor.page, cursor.x1)
        val margin = 48 * density
        var dx = 0f
        var dy = 0f
        if (bottom > seenHeight - margin) dy = bottom - (seenHeight - margin) else if (top < margin) dy = top - margin
        if (x > width - margin) dx = x - (width - margin) else if (x < margin) dx = x - margin
        if (dx != 0f || dy != 0f) {
            scrollTo(scrollPosX + dx, scrollPosY + dy)
            requestDetails()
        }
    }

    // ---------------------------------------------------------------------------------
    // Touch

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN && usingMouse != isMouse(event)) {
            usingMouse = isMouse(event)
            invalidate()
        }
        if (dragFrom != null) return handleDragOut(event)
        if (onAreaPicked != null) return handleAreaPicking(event)
        if (usingMouse) return handleMouse(event)
        if (ink.active) {
            if (!ink.onTouch(event)) handleScrolling(event)
            return true
        }
        // With its button held a pen selects, as a mouse does
        if (event.actionMasked == MotionEvent.ACTION_DOWN) penSelects = editListener != null && ink.isButtonHeld(event)
        if (penSelects) {
            handleMouse(event)
            if (event.actionMasked == MotionEvent.ACTION_UP) menuAfterUpdate = true
            return true
        }
        if (handleTableTouch(event) { grips -> grips.at(event.x, event.y) }) return true
        // A pen that starts writing: what it was for the view so far ends
        if (!selecting && fixedHandle == null && drawingGrab == null && ink.onTouch(event)) {
            cancelGestures(event)
            return true
        }
        if (handleDrawingTouch(event)) return true
        if (event.actionMasked == MotionEvent.ACTION_DOWN && startHandleDrag(event)) return true
        if (fixedHandle != null) {
            handleHandleDrag(event)
            return true
        }
        if (selecting) {
            handleSelectionDrag(event)
            return true
        }
        handleScrolling(event)
        return true
    }

    // ---------------------------------------------------------------------------------
    // Areas of a page (to redact them): one finger, a pen or the mouse draws them, two fingers scroll and zoom

    /** While it's set, dragging marks an area of a page: from a corner to the other one, in millimeters. */
    var onAreaPicked: ((page: Int, x1: Double, y1: Double, x2: Double, y2: Double) -> Unit)? = null
        set(value) {
            field = value
            pickedFrom = null
            pickedTo = null
            invalidate()
        }
    private var pickedFrom: PagePoint? = null
    private var pickedTo: PagePoint? = null
    private val pickedFill = Paint().apply { color = 0x66000000 }
    private val pickedLine = Paint().apply {
        color = 0xFFD92626.toInt()
        style = Paint.Style.STROKE
        strokeWidth = 2 * density
    }

    private fun handleAreaPicking(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                pickedFrom = toPage(event.x, event.y)
                pickedTo = pickedFrom
                // For the second finger, which may come
                handleScrolling(event)
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                pickedFrom = null
                handleScrolling(event)
            }
            MotionEvent.ACTION_MOVE -> pickedFrom.let { from -> if (from == null) handleScrolling(event) else pickedTo = onPage(from.page, event.x, event.y) }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val from = pickedFrom
                if (from == null) handleScrolling(event) else {
                    cancelGestures(event)
                    val to = onPage(from.page, event.x, event.y)
                    // Not a tap
                    if (event.actionMasked == MotionEvent.ACTION_UP && min(abs(to.xMm - from.xMm), abs(to.yMm - from.yMm)) >= SMALLEST_AREA_MM) {
                        onAreaPicked?.invoke(from.page, from.xMm, from.yMm, to.xMm, to.yMm)
                    }
                }
                pickedFrom = null
            }
            else -> if (pickedFrom == null) handleScrolling(event)
        }
        invalidate()
        return true
    }

    // The nearest place of a page
    private fun onPage(page: Int, x: Float, y: Float): PagePoint {
        val scale = scale(page)
        val size = pageSizes[page]
        return PagePoint(page, ((x - pageLeft()) / scale).coerceIn(0.0, size.widthMm), ((y - pageTop(page)) / scale).coerceIn(0.0, size.heightMm))
    }

    private fun drawPickedArea(canvas: Canvas) {
        val from = pickedFrom ?: return
        val to = pickedTo ?: return
        val left = screenX(from.page, min(from.xMm, to.xMm))
        val top = screenY(from.page, min(from.yMm, to.yMm))
        val right = screenX(from.page, max(from.xMm, to.xMm))
        val bottom = screenY(from.page, max(from.yMm, to.yMm))
        canvas.drawRect(left, top, right, bottom, pickedFill)
        canvas.drawRect(left, top, right, bottom, pickedLine)
    }

    private fun handleScrolling(event: MotionEvent) {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) touchShift = 0f
        event.offsetLocation(0f, touchShift)
        scaleDetector.onTouchEvent(event)
        if (!scaleDetector.isInProgress) gestureDetector.onTouchEvent(event)
        event.offsetLocation(0f, -touchShift)
        if (event.actionMasked == MotionEvent.ACTION_UP && scroller.isFinished) requestDetails()
    }

    private fun cancelGestures(event: MotionEvent) {
        val cancel = MotionEvent.obtain(event).apply { action = MotionEvent.ACTION_CANCEL }
        scaleDetector.onTouchEvent(cancel)
        gestureDetector.onTouchEvent(cancel)
        cancel.recycle()
        drawingGrab = null
        hideActionMenu()
    }

    // ---------------------------------------------------------------------------------
    // Dragging what is selected elsewhere, and what comes from there

    /** What is selected was pressed and moves: it is dragged from here on, in this window or another. */
    var onDragSelection: (() -> Unit)? = null

    // Where what is selected was pressed, until the finger or the mouse moves
    private var dragFrom: PointF? = null

    /** Where something dragged over the document would go. */
    var dropCursor: Cursor? = null
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }

    private fun isSelected(point: PagePoint, x: Float, y: Float) =
        inSelection(point) || drawingHandles.hitTest(visibleDrawings(), x, y, toScreen)?.immediate == false

    private fun inSelection(point: PagePoint) = editorState?.selection.orEmpty().any { area ->
        val xs = area.points.filterIndexed { i, _ -> i % 2 == 0 }
        val ys = area.points.filterIndexed { i, _ -> i % 2 == 1 }
        area.page == point.page && point.xMm in xs.min()..xs.max() && point.yMm in ys.min()..ys.max()
    }

    private fun handleDragOut(event: MotionEvent): Boolean {
        val from = dragFrom ?: return false
        when (event.actionMasked) {
            MotionEvent.ACTION_MOVE -> if (hypot(event.x - from.x, event.y - from.y) > touchSlop) {
                dragFrom = null
                hideActionMenu()
                onDragSelection?.invoke()
            }
            MotionEvent.ACTION_UP -> {
                dragFrom = null
                // A click of the mouse on what is selected
                if (usingMouse) click(from.x, from.y, 1)
            }
            MotionEvent.ACTION_CANCEL -> dragFrom = null
        }
        return true
    }

    /** The page and the millimeters there of a point of this view. */
    fun placeAt(x: Float, y: Float): Triple<Int, Double, Double>? = toPage(x, y)?.let { Triple(it.page, it.xMm, it.yMm) }

    /** Something dragged near the top or the bottom scrolls the document. */
    fun scrollForDrag(y: Float) = scrollNear(y)

    private fun handleSelectionDrag(event: MotionEvent) {
        val listener = editListener ?: return
        val point = toPage(event.x, event.y) ?: return
        when (event.actionMasked) {
            MotionEvent.ACTION_MOVE -> {
                // The engine needs a few milliseconds per move; don't queue up more than it can do
                val now = SystemClock.uptimeMillis()
                if (now - lastMoveTime < MOVE_INTERVAL_MS) return
                lastMoveTime = now
                listener.onTouch(TouchAction.MOVE, point.page, point.xMm, point.yMm, 2)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                selecting = false
                listener.onTouch(TouchAction.UP, point.page, point.xMm, point.yMm, 2)
                menuAfterUpdate = true
            }
        }
    }

    // ---------------------------------------------------------------------------------
    // Mouse and touchpad

    // Editing: the presses go to the document as they are. Viewing: dragging selects from the
    // pressed point, a double click a word, a click clears the selection or follows a link.
    private fun handleMouse(event: MotionEvent): Boolean {
        val listener = editListener ?: return gestureDetector.onTouchEvent(event)
        if (!penSelects && handleTableTouch(event) { grips -> grips.borderAt(event.x, event.y).takeIf { event.isButtonPressed(MotionEvent.BUTTON_PRIMARY) } }) return true
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                scroller.forceFinished(true)
                val point = toPage(event.x, event.y) ?: return true
                if (!penSelects && event.isButtonPressed(MotionEvent.BUTTON_SECONDARY)) {
                    showContextMenu(listener, point, event.x, event.y)
                    return true
                }
                if (!penSelects && event.buttonState != 0 && !event.isButtonPressed(MotionEvent.BUTTON_PRIMARY)) return true
                hideActionMenu()
                if (!penSelects && !event.isShiftDown && !event.isCtrlDown && onDragSelection != null && inSelection(point)
                    && event.eventTime - lastClickTime > DOUBLE_CLICK_MS
                ) {
                    dragFrom = PointF(event.x, event.y)
                    return true
                }
                val near = hypot(event.x - mouseDownX, event.y - mouseDownY) < touchSlop
                clickCount = if (near && event.eventTime - lastClickTime < DOUBLE_CLICK_MS) clickCount % 3 + 1 else 1
                lastClickTime = event.eventTime
                mouseDownX = event.x
                mouseDownY = event.y
                mouseDownPoint = point
                mouseDown = true
                mouseDragging = false
                if (readOnly) {
                    requestFocus()
                    if (clickCount > 1) listener.onTouch(TouchAction.DOWN, point.page, point.xMm, point.yMm, 2)
                } else {
                    listener.onTouch(TouchAction.DOWN, point.page, point.xMm, point.yMm, clickCount, event.isCtrlDown, event.isShiftDown)
                    if (!penSelects) showKeyboard()
                }
            }
            MotionEvent.ACTION_MOVE -> {
                if (!mouseDown) return true
                if (!mouseDragging && hypot(event.x - mouseDownX, event.y - mouseDownY) < touchSlop) return true
                mouseDragging = true
                scrollAtEdges(event)
                val now = SystemClock.uptimeMillis()
                if (now - lastMoveTime < MOVE_INTERVAL_MS) return true
                lastMoveTime = now
                val point = toPage(event.x, event.y) ?: return true
                val start = mouseDownPoint
                if (!readOnly) {
                    listener.onTouch(TouchAction.MOVE, point.page, point.xMm, point.yMm, clickCount, event.isCtrlDown, event.isShiftDown)
                } else if (clickCount > 1) {
                    listener.onTouch(TouchAction.MOVE, point.page, point.xMm, point.yMm, 2)
                } else if (start != null) {
                    listener.onSelect(start.page, start.xMm, start.yMm, point.page, point.xMm, point.yMm)
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (!mouseDown) return true
                mouseDown = false
                val point = toPage(event.x, event.y) ?: return true
                if (!readOnly) {
                    listener.onTouch(TouchAction.UP, point.page, point.xMm, point.yMm, clickCount, event.isCtrlDown, event.isShiftDown)
                    mouseSelected = true
                    context.getSystemService(InputMethodManager::class.java)?.restartInput(this)
                } else if (clickCount > 1) {
                    listener.onTouch(TouchAction.UP, point.page, point.xMm, point.yMm, 2)
                } else if (!mouseDragging) {
                    listener.onTouch(TouchAction.DOWN, point.page, point.xMm, point.yMm, 1)
                    listener.onTouch(TouchAction.UP, point.page, point.xMm, point.yMm, 1)
                }
                requestDetails()
            }
        }
        return true
    }

    // The right button: the menu for the selection, or at the point clicked outside of it
    private fun showContextMenu(listener: EditListener, point: PagePoint, x: Float, y: Float) {
        val onDrawing = drawingHandles.hitTest(visibleDrawings(), x, y, toScreen) != null
        if (inSelection(point) || onDrawing) {
            openContextMenu(x, y, insertion = false)
        } else if (!readOnly) {
            hideActionMenu()
            requestFocus()
            listener.onTouch(TouchAction.DOWN, point.page, point.xMm, point.yMm, 1)
            listener.onTouch(TouchAction.UP, point.page, point.xMm, point.yMm, 1)
            contextMenuAfterUpdate = PointF(x, y)
        }
    }

    private fun openContextMenu(x: Float, y: Float, insertion: Boolean) {
        val open = onContextMenu
        if (open == null) {
            showActionMenu(insertion)
        } else {
            hideActionMenu()
            open(x, y)
        }
    }

    /** The menu key: at the cursor or the selection. */
    fun showMenuAtSelection() {
        val cursor = editorState?.cursor
        val area = editorState?.selection?.firstOrNull()
        val frame = visibleDrawings().firstOrNull()
        when {
            frame != null -> openContextMenu(screenX(frame.page, frame.points[4]), screenY(frame.page, frame.points[5]), insertion = false)
            area != null -> openContextMenu(screenX(area.page, area.points[4]), screenY(area.page, area.points[5]), insertion = false)
            cursor != null -> openContextMenu(screenX(cursor.page, cursor.x2), screenY(cursor.page, cursor.y2), insertion = true)
        }
    }

    // Dragging a selection past the top or bottom scrolls on
    private fun scrollAtEdges(event: MotionEvent) = scrollNear(event.y)

    private fun scrollNear(y: Float) {
        val edge = 32 * density
        val dy = when {
            y > seenHeight - edge -> 16 * density
            y < edge -> -16 * density
            else -> 0f
        }
        if (dy != 0f) scrollTo(scrollPosX, scrollPosY + dy)
    }

    override fun onGenericMotionEvent(event: MotionEvent): Boolean {
        if (event.actionMasked != MotionEvent.ACTION_SCROLL || !event.isFromSource(InputDevice.SOURCE_CLASS_POINTER)) {
            return super.onGenericMotionEvent(event)
        }
        val vertical = event.getAxisValue(MotionEvent.AXIS_VSCROLL)
        val horizontal = event.getAxisValue(MotionEvent.AXIS_HSCROLL)
        if (event.isCtrlDown) {
            zoomTo(zoom * (1f + WHEEL_ZOOM_STEP * vertical), event.x, event.y)
        } else {
            val step = android.view.ViewConfiguration.get(context).scaledVerticalScrollFactor
            if (event.isShiftDown) {
                scrollTo(scrollPosX - vertical * step, scrollPosY)
            } else {
                scrollByHand(scrollPosX + horizontal * step, scrollPosY - vertical * step)
            }
        }
        actionMode?.hide(ActionMode.DEFAULT_HIDE_DURATION.toLong())
        removeCallbacks(detailsAfterWheel)
        postDelayed(detailsAfterWheel, WHEEL_DETAILS_DELAY_MS)
        return true
    }

    // Text cursor over pages, crosshair over the handles of pictures and shapes, move over their frame
    override fun onResolvePointerIcon(event: MotionEvent, pointerIndex: Int): PointerIcon? {
        val point = toPage(event.getX(pointerIndex), event.getY(pointerIndex))
        if (editListener == null || point == null || point.xMm < 0 || point.yMm < 0 ||
            point.xMm > pageSizes[point.page].widthMm || point.yMm > pageSizes[point.page].heightMm
        ) {
            return super.onResolvePointerIcon(event, pointerIndex)
        }
        val grab = visibleDrawings().takeIf { !readOnly && it.isNotEmpty() }
            ?.let { drawingHandles.hitTest(it, event.getX(pointerIndex), event.getY(pointerIndex), toScreen) }
        val border = if (grab == null) tableGrips()?.borderAt(event.getX(pointerIndex), event.getY(pointerIndex)) else null
        val type = when {
            border != null -> if (border.isColumn) PointerIcon.TYPE_HORIZONTAL_DOUBLE_ARROW else PointerIcon.TYPE_VERTICAL_DOUBLE_ARROW
            grab == null -> PointerIcon.TYPE_TEXT
            grab.immediate -> PointerIcon.TYPE_CROSSHAIR
            else -> PointerIcon.TYPE_ALL_SCROLL
        }
        return PointerIcon.getSystemIcon(context, type)
    }

    // ---------------------------------------------------------------------------------
    // Tables: dragging their borders, by grips beside the table or with a mouse on them. Not in
    // mobile view, whose tables are as wide as the screen lets them.

    private fun tableBorders(): TableBorders? = editorState?.structure?.table
        ?.takeIf { onMoveTableBorder != null && editListener != null && !readOnly && !continuous && it.page in pageSizes.indices && visibleDrawings().isEmpty() }

    private fun tableGrips(): TableGrips? = tableBorders()?.let { table ->
        TableGrips(table.columns.map { screenX(table.page, it) }, table.rows.map { screenY(table.page, it) }, density, width.toFloat(), height.toFloat())
    }

    // True if the event belongs to a drag of a border
    private fun handleTableTouch(event: MotionEvent, find: (TableGrips) -> TableGrips.Grip?): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            tableGrip = tableGrips()?.let(find) ?: return false
            tableGripMoved = 0.0
            grabX = event.x
            grabY = event.y
            hideActionMenu()
            parent?.requestDisallowInterceptTouchEvent(true)
            performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
            invalidate()
            return true
        }
        val grip = tableGrip ?: return false
        val table = tableBorders()
        if (table != null && grip.index < (if (grip.isColumn) table.columns else table.rows).size) {
            val pixels = if (grip.isColumn) event.x - grabX else event.y - grabY
            tableGripMoved = if (kotlin.math.abs(pixels) < touchSlop && tableGripMoved == 0.0) 0.0
            else TableGrips.moved(if (grip.isColumn) table.columns else table.rows, grip.index, (pixels / scale(table.page)).toDouble(), takesFromNext = grip.isColumn)
        }
        when (event.actionMasked) {
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                tableGrip = null
                if (event.actionMasked == MotionEvent.ACTION_UP && table != null && tableGripMoved != 0.0) onMoveTableBorder?.invoke(grip.isColumn, grip.index, tableGripMoved)
            }
        }
        invalidate()
        return true
    }

    private fun drawTableGrips(canvas: Canvas) {
        val table = tableBorders() ?: return
        val grips = tableGrips() ?: return
        val dragged = tableGrip
        if (!usingMouse || dragged != null) {
            for (grip in if (dragged != null) listOf(dragged) else grips.all) {
                val (x, y) = grips.place(grip)
                val dx = if (grip.isColumn) (tableGripMoved * scale(table.page)).toFloat().takeIf { grip == dragged } ?: 0f else 0f
                val dy = if (grip.isColumn) 0f else (tableGripMoved * scale(table.page)).toFloat().takeIf { grip == dragged } ?: 0f
                val halfWidth = (if (grip.isColumn) 4 else 10) * density
                val halfHeight = (if (grip.isColumn) 10 else 4) * density
                for ((edge, paint) in listOf(1.5f * density to gripEdgePaint, 0f to handlePaint)) {
                    canvas.drawRoundRect(
                        x + dx - halfWidth - edge, y + dy - halfHeight - edge, x + dx + halfWidth + edge, y + dy + halfHeight + edge,
                        5 * density, 5 * density, paint
                    )
                }
            }
        }
        if (dragged == null) return
        // Where the border goes, and what it makes of the cells before it
        val borders = if (dragged.isColumn) table.columns else table.rows
        val place = borders[dragged.index] + tableGripMoved
        if (dragged.isColumn) {
            val x = screenX(table.page, place)
            canvas.drawLine(x, screenY(table.page, table.rows.first()), x, screenY(table.page, table.rows.last()), handlePaint)
        } else {
            val y = screenY(table.page, place)
            canvas.drawLine(screenX(table.page, table.columns.first()), y, screenX(table.page, table.columns.last()), y, handlePaint)
        }
        val centimeters = Math.round(TableGrips.size(borders, dragged.index, tableGripMoved)) / 10.0
        drawHint(canvas, context.getString(Resources.string.editors_format_cm_value, java.text.NumberFormat.getInstance().format(centimeters)))
    }

    // ---------------------------------------------------------------------------------
    // Pictures and shapes: dragging their handles or frame

    private fun visibleDrawings() = editorState?.drawings.orEmpty().filter { it.page in pageSizes.indices }

    // True if the event belongs to a drag of a picture or shape
    private fun handleDrawingTouch(event: MotionEvent): Boolean {
        val listener = editListener?.takeIf { !readOnly } ?: return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                drawingDragging = false
                drawingGrab = visibleDrawings().takeIf { it.isNotEmpty() }?.let { drawingHandles.hitTest(it, event.x, event.y, toScreen) }
                val grab = drawingGrab ?: return false
                grabX = event.x
                grabY = event.y
                if (grab.immediate) {
                    startDrawingDrag(listener, grab)
                    return true
                }
                return false
            }
            MotionEvent.ACTION_MOVE -> {
                val grab = drawingGrab ?: return false
                if (!drawingDragging) {
                    if (hypot(event.x - grabX, event.y - grabY) < touchSlop) return false
                    // A drag, not a tap: the gestures don't get the rest
                    val cancel = MotionEvent.obtain(event).apply { action = MotionEvent.ACTION_CANCEL }
                    gestureDetector.onTouchEvent(cancel)
                    cancel.recycle()
                    startDrawingDrag(listener, grab)
                }
                val now = SystemClock.uptimeMillis()
                if (now - lastMoveTime < MOVE_INTERVAL_MS) return true
                lastMoveTime = now
                val (x, y) = dragTarget(grab, event)
                listener.onTouch(TouchAction.MOVE, grab.page, x, y, 1)
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val grab = drawingGrab
                drawingGrab = null
                if (grab == null || !drawingDragging) return false
                drawingDragging = false
                val (x, y) = dragTarget(grab, event)
                listener.onTouch(TouchAction.UP, grab.page, x, y, 1)
                // Moved (not resized or rotated) onto another page
                val target = toPage(event.x, event.y)?.page
                val onDropped = onDrawingsDroppedOnPage
                if (onDropped != null && !grab.immediate && target != null && target != grab.page &&
                    event.actionMasked == MotionEvent.ACTION_UP) {
                    onDropped(target, (pageTops[target] - pageTops[grab.page]) * pageSizes[grab.page].widthMm / pageWidth)
                }
                menuAfterUpdate = true
                return true
            }
        }
        return drawingDragging
    }

    private fun startDrawingDrag(listener: EditListener, grab: DrawingHandles.Grab) {
        drawingDragging = true
        hideActionMenu()
        parent?.requestDisallowInterceptTouchEvent(true)
        listener.onTouch(TouchAction.DOWN, grab.page, grab.xMm, grab.yMm, 1)
    }

    // The grabbed point moved by the finger's offset, in page millimeters
    private fun dragTarget(grab: DrawingHandles.Grab, event: MotionEvent): Pair<Double, Double> {
        val scale = scale(grab.page)
        return (grab.xMm + (event.x - grabX) / scale) to (grab.yMm + (event.y - grabY) / scale)
    }

    // ---------------------------------------------------------------------------------
    // Selection handles

    /** Handles at the start and end of the selection, or null without a selection. */
    private fun selectionHandles(): Pair<Handle, Handle>? {
        val areas = editorState?.selection?.filter { it.page in pageSizes.indices }
        if (editListener == null || usingMouse || areas.isNullOrEmpty()) return null
        // Areas are in document order; corners clockwise from the top left
        val first = areas.first().points
        val last = areas.last().points
        return Handle(areas.first().page, first[6], first[1], first[7]) to
            Handle(areas.last().page, last[4], last[3], last[5])
    }

    // Teardrops as on Android: the start handle hangs to the left of its line, the end handle to the right
    private fun handleCenterX(handle: Handle, isStart: Boolean) =
        screenX(handle.page, handle.xMm) + if (isStart) -handleRadius else handleRadius

    private fun handleCenterY(handle: Handle) = screenY(handle.page, handle.bottomMm) + handleRadius

    private fun startHandleDrag(event: MotionEvent): Boolean {
        val (start, end) = selectionHandles() ?: return false
        fun distance(handle: Handle) = hypot(event.x - handleCenterX(handle, handle === start), event.y - handleCenterY(handle))
        val dragged = if (distance(start) <= distance(end)) start else end
        if (distance(dragged) > handleTouchRadius) return false
        fixedHandle = if (dragged === start) end else start
        // The finger is below the text: keep the distance to the line the handle points at
        handleOffsetX = screenX(dragged.page, dragged.xMm) - event.x
        handleOffsetY = screenY(dragged.page, dragged.middleMm) - event.y
        hideActionMenu()
        parent?.requestDisallowInterceptTouchEvent(true)
        return true
    }

    private fun handleHandleDrag(event: MotionEvent) {
        val fixed = fixedHandle ?: return
        val listener = editListener ?: return
        val isUp = event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL
        if (event.actionMasked != MotionEvent.ACTION_MOVE && !isUp) return
        val now = SystemClock.uptimeMillis()
        if (!isUp && now - lastMoveTime < MOVE_INTERVAL_MS) return
        lastMoveTime = now
        val point = toPage(event.x + handleOffsetX, event.y + handleOffsetY) ?: return
        listener.onSelect(fixed.page, fixed.xMm, fixed.middleMm, point.page, point.xMm, point.yMm)
        if (isUp) {
            fixedHandle = null
            menuAfterUpdate = true
        }
    }

    // ---------------------------------------------------------------------------------
    // Menu: cut, copy, paste, select all

    private fun showActionMenu(insertion: Boolean) {
        val pill = pill
        // A misspelled word's suggestions come first, which are only in the menu
        val spelling = spellingActions.isNotEmpty() && !readOnly
        if (!insertion && pill != null && !spelling && selectedText().isNotEmpty() && visibleDrawings().isEmpty()) {
            insertionMenu = false
            actionMode?.finish()
            pill.show(selectionBounds())
        } else {
            showFloatingMenu(insertion)
        }
    }

    /** Everything the menu of the selection has, from its [pill]. */
    fun showWholeMenu() = showFloatingMenu(insertion = false)

    private fun showFloatingMenu(insertion: Boolean) {
        pill?.hide()
        insertionMenu = insertion
        val mode = actionMode
        if (mode != null) {
            mode.invalidate()
            mode.invalidateContentRect()
        } else {
            actionMode = startActionMode(actionModeCallback, ActionMode.TYPE_FLOATING)
        }
    }

    private fun hideActionMenu() {
        actionMode?.finish()
        pill?.hide()
    }

    private fun selectedText() = editorState?.selection?.filter { it.page in pageSizes.indices }.orEmpty()

    // Of the selected text on this view, with room for the handles below
    private fun selectionBounds(): Rect {
        val areas = selectedText()
        val xs = areas.flatMap { area -> (0 until 4).map { screenX(area.page, area.points[2 * it]) } }
        val ys = areas.flatMap { area -> (0 until 4).map { screenY(area.page, area.points[2 * it + 1]) } }
        return Rect(xs.min().toInt(), ys.min().toInt(), xs.max().toInt(), (ys.max() + 2 * handleRadius).toInt())
    }

    private val actionModeCallback = object : ActionMode.Callback2() {
        override fun onCreateActionMode(mode: ActionMode, menu: Menu): Boolean {
            // After the spelling actions
            val first = MAX_SPELLING_ACTIONS
            menu.add(Menu.NONE, android.R.id.cut, first, android.R.string.cut)
            menu.add(Menu.NONE, android.R.id.copy, first + 1, android.R.string.copy)
            menu.add(Menu.NONE, android.R.id.paste, first + 2, android.R.string.paste)
            menu.add(Menu.NONE, MENU_PASTE_TEXT, first + 2, Resources.string.editors_paste_text)
            menu.add(Menu.NONE, android.R.id.selectAll, first + 3, android.R.string.selectAll)
            menu.add(Menu.NONE, MENU_DELETE, first + 4, Resources.string.editors_delete)
            selectionActions.forEachIndexed { index, (label, _) -> menu.add(Menu.NONE, MENU_EXTRA + index, first + 5 + index, label) }
            // Formatting first: what one selects a picture for
            drawingActions.forEachIndexed { index, (label, _) -> menu.add(Menu.NONE, MENU_DRAWING + index, index, label) }
            tableActions.forEachIndexed { index, (label, _) -> menu.add(Menu.NONE, MENU_TABLE + index, first + 10 + index, label) }
            return true
        }

        override fun onPrepareActionMode(mode: ActionMode, menu: Menu): Boolean {
            for (index in 0 until MAX_SPELLING_ACTIONS) menu.removeItem(MENU_SPELLING + index)
            if (!readOnly && visibleDrawings().isEmpty()) {
                spellingActions.take(MAX_SPELLING_ACTIONS).forEachIndexed { index, (label, _) ->
                    menu.add(Menu.NONE, MENU_SPELLING + index, index, label)
                }
            }
            val hasDrawings = !insertionMenu && visibleDrawings().isNotEmpty()
            val hasSelection = !insertionMenu && (editorState?.selection?.isNotEmpty() == true || hasDrawings)
            val canPaste = context.getSystemService(ClipboardManager::class.java)?.hasPrimaryClip() == true
            menu.findItem(android.R.id.cut).isVisible = hasSelection && !readOnly
            menu.findItem(android.R.id.copy).isVisible = hasSelection
            menu.findItem(android.R.id.paste).isVisible = canPaste && !readOnly
            menu.findItem(MENU_PASTE_TEXT).isVisible = canPaste && !readOnly && onPasteText != null && pastesFormat()
            menu.findItem(android.R.id.selectAll).isVisible = !hasDrawings && !readOnly
            menu.findItem(MENU_DELETE).isVisible = hasDrawings && !readOnly
            for (index in selectionActions.indices) menu.findItem(MENU_EXTRA + index)?.isVisible = hasSelection && !hasDrawings
            for (index in drawingActions.indices) menu.findItem(MENU_DRAWING + index)?.isVisible = hasDrawings && !readOnly
            val inTable = editorState?.structure?.inTable == true
            for (index in tableActions.indices) menu.findItem(MENU_TABLE + index)?.isVisible = inTable && !hasDrawings && !readOnly
            return true
        }

        override fun onActionItemClicked(mode: ActionMode, item: MenuItem): Boolean {
            val listener = editListener ?: return false
            when (item.itemId) {
                android.R.id.cut -> listener.onCut()
                android.R.id.copy -> listener.onCopy()
                android.R.id.paste -> listener.onPaste()
                MENU_PASTE_TEXT -> onPasteText?.invoke()
                android.R.id.selectAll -> {
                    listener.onSelectAll()
                    menuAfterUpdate = true
                }
                MENU_DELETE -> listener.onKey(KEY_DELETE, false, false)
                in MENU_EXTRA until MENU_EXTRA + selectionActions.size -> selectionActions[item.itemId - MENU_EXTRA].second()
                in MENU_DRAWING until MENU_DRAWING + drawingActions.size -> drawingActions[item.itemId - MENU_DRAWING].second()
                in MENU_TABLE until MENU_TABLE + tableActions.size -> tableActions[item.itemId - MENU_TABLE].second()
                in MENU_SPELLING until MENU_SPELLING + spellingActions.size -> spellingActions[item.itemId - MENU_SPELLING].second()
                else -> return false
            }
            mode.finish()
            return true
        }

        override fun onDestroyActionMode(mode: ActionMode) {
            actionMode = null
            insertionMenu = false
        }

        // Above the selection or the cursor
        override fun onGetContentRect(mode: ActionMode, view: View, outRect: Rect) {
            val state = editorState
            val bounds = RectF()
            val areas = selectedText()
            val frames = visibleDrawings()
            if (!insertionMenu && areas.isEmpty() && frames.isNotEmpty()) {
                val xs = frames.flatMap { frame -> (0 until 4).map { screenX(frame.page, frame.points[2 * it]) } }
                val ys = frames.flatMap { frame -> (0 until 4).map { screenY(frame.page, frame.points[2 * it + 1]) } }
                bounds.set(xs.min(), ys.min(), xs.max(), ys.max())
            } else if (!insertionMenu && areas.isNotEmpty()) {
                bounds.set(selectionBounds())
            } else {
                val cursor = state?.cursor
                if (cursor != null && cursor.page in pageSizes.indices) {
                    bounds.set(screenX(cursor.page, cursor.x1), screenY(cursor.page, cursor.y1), screenX(cursor.page, cursor.x2), screenY(cursor.page, cursor.y2))
                    bounds.sort()
                }
            }
            bounds.intersect(0f, 0f, width.toFloat(), height.toFloat())
            bounds.roundOut(outRect)
        }
    }

    override fun computeScroll() {
        if (scroller.computeScrollOffset()) {
            scrollByHand(scroller.currX.toFloat(), scroller.currY.toFloat())
            if (scroller.isFinished) requestDetails() else postInvalidateOnAnimation()
        }
    }

    private fun maxScrollX() = max(0f, width * zoom - width)

    private fun maxScrollY() = max(0f, contentHeight * zoom - seenHeight)

    /** What something floats over at the view's end: the document's end scrolls above it. */
    var covered = 0
        set(value) {
            if (field == value) return
            field = value
            scrollTo(scrollPosX, scrollPosY)
            invalidate()
        }

    /** The height with nothing over it. */
    val seenHeight: Int get() = height - covered

    // Room below the document's end, so that a comment near it can be shown in the upper half
    // (see reveal); it goes as the view scrolls back up
    private var revealRoom = 0f

    private fun scrollTo(x: Float, y: Float) {
        scrollPosX = x.coerceIn(0f, maxScrollX())
        scrollPosY = y.coerceIn(0f, maxScrollY() + revealRoom)
        revealRoom = min(revealRoom, max(0f, scrollPosY - maxScrollY()))
        invalidateAccessibility()
        val page = visiblePage()
        if (page != lastVisiblePage) {
            lastVisiblePage = page
            onVisiblePageChanged?.invoke(page)
        }
        invalidate()
    }

    private fun scrollByHand(x: Float, y: Float) {
        val dy = y - scrollPosY
        scrollTo(x, y)
        if (dy != 0f) onScrolledByHand?.invoke(dy, scrollPosY, maxScrollY())
    }

    val pageCount: Int get() = pageSizes.size

    /** How far down the document the view is, from 0 to 1. */
    var scrollFraction: Float
        get() = if (maxScrollY() > 0) min(1f, scrollPosY / maxScrollY()) else 0f
        set(value) {
            scroller.forceFinished(true)
            scrollTo(scrollPosX, value * maxScrollY())
            // Sharp pages once it rests
            removeCallbacks(detailsAfterWheel)
            postDelayed(detailsAfterWheel, WHEEL_DETAILS_DELAY_MS)
        }

    /** The view's top moved by [dy] pixels on the screen: what is read stays where it is. */
    fun keepPlace(dy: Float) {
        // A finger on the view is somewhere else in it, too
        touchShift += dy
        if (scrollPosY > 0f && scroller.isFinished) scrollTo(scrollPosX, scrollPosY + dy)
    }

    // How far the view moved since a finger touched it
    private var touchShift = 0f

    /** Closer (more than 1) or farther, from the middle of the view. */
    fun zoomBy(factor: Float) {
        zoomTo(zoom * factor, width / 2f, height / 2f)
        requestDetails()
    }

    /** As it is opened: the page as wide as the view. */
    fun resetZoom() {
        zoomTo(1f, width / 2f, height / 2f)
        requestDetails()
    }

    private fun zoomTo(newZoom: Float, focusX: Float, focusY: Float) {
        val target = newZoom.coerceIn(1f, maxZoom)
        val factor = target / zoom
        zoom = target
        details = emptyList()
        scrollTo((scrollPosX + focusX) * factor - focusX, (scrollPosY + focusY) * factor - focusY)
    }

    // ---------------------------------------------------------------------------------
    // Keyboard

    override fun onCheckIsTextEditor(): Boolean = editListener != null && !readOnly

    override fun onCreateInputConnection(outAttrs: EditorInfo): InputConnection? {
        if (editListener == null || readOnly) return null
        outAttrs.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
        outAttrs.imeOptions = EditorInfo.IME_FLAG_NO_EXTRACT_UI or EditorInfo.IME_FLAG_NO_FULLSCREEN
        return DocumentInputConnection()
    }

    /**
     * Takes the focus and shows the keyboard, for typing at the cursor. While another window has
     * the focus (a menu closing), once the editor's window has it again: the keyboard would show
     * for that window, without typing reaching the document.
     */
    fun showKeyboard() {
        if (!hasWindowFocus()) {
            viewTreeObserver.addOnWindowFocusChangeListener(object : ViewTreeObserver.OnWindowFocusChangeListener {
                override fun onWindowFocusChanged(hasFocus: Boolean) {
                    if (!hasFocus) return
                    viewTreeObserver.removeOnWindowFocusChangeListener(this)
                    showKeyboard()
                }
            })
            return
        }
        requestFocus()
        context.getSystemService(InputMethodManager::class.java)?.showSoftInput(this, 0)
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (readOnly || editListener == null) return viewingKey(event) || super.onKeyDown(keyCode, event)
        return sendKey(editListener!!, event) || super.onKeyDown(keyCode, event)
    }

    // Viewing: copying the selection, and keys that scroll
    private fun viewingKey(event: KeyEvent): Boolean {
        val listener = editListener
        if (event.isCtrlPressed && listener != null) {
            when (event.keyCode) {
                KeyEvent.KEYCODE_C -> listener.onCopy()
                KeyEvent.KEYCODE_A -> listener.onSelectAll()
                else -> return false
            }
            return true
        }
        val line = 48 * density
        val page = seenHeight - 2 * line
        when (event.keyCode) {
            KeyEvent.KEYCODE_DPAD_UP -> scrollByHand(scrollPosX, scrollPosY - line)
            KeyEvent.KEYCODE_DPAD_DOWN -> scrollByHand(scrollPosX, scrollPosY + line)
            KeyEvent.KEYCODE_DPAD_LEFT -> scrollTo(scrollPosX - line, scrollPosY)
            KeyEvent.KEYCODE_DPAD_RIGHT -> scrollTo(scrollPosX + line, scrollPosY)
            KeyEvent.KEYCODE_PAGE_UP -> scrollByHand(scrollPosX, scrollPosY - page)
            KeyEvent.KEYCODE_PAGE_DOWN, KeyEvent.KEYCODE_SPACE -> scrollByHand(scrollPosX, scrollPosY + if (event.isShiftPressed) -page else page)
            KeyEvent.KEYCODE_MOVE_HOME -> scrollByHand(scrollPosX, 0f)
            KeyEvent.KEYCODE_MOVE_END -> scrollTo(scrollPosX, maxScrollY())
            else -> return false
        }
        removeCallbacks(detailsAfterWheel)
        postDelayed(detailsAfterWheel, WHEEL_DETAILS_DELAY_MS)
        return true
    }

    private val deadKeys = DeadKeys(KeyCharacterMap::getDeadChar)

    private fun sendKey(listener: EditListener, event: KeyEvent): Boolean {
        hideActionMenu()
        // Clipboard shortcuts: sdkjs leaves the clipboard to the app
        if (event.isCtrlPressed && !event.isAltPressed && !event.isShiftPressed) {
            when (event.keyCode) {
                KeyEvent.KEYCODE_X -> listener.onCut()
                KeyEvent.KEYCODE_C -> listener.onCopy()
                KeyEvent.KEYCODE_V -> listener.onPaste()
                KeyEvent.KEYCODE_A -> listener.onSelectAll()
            }
            if (event.keyCode in CLIPBOARD_KEYS) return true
        }
        val key = engineKeyOf(event.press())
        if (key != null) {
            deadKeys.forget()
            listener.onKey(key.code, key.shift, key.ctrl, key.alt)
            return true
        }
        // Other shortcuts write nothing
        val char = event.unicodeChar
        if (char == 0 || event.isCtrlPressed) return false
        deadKeys.type(char).takeIf { it.isNotEmpty() }?.let { listener.onCommitText(it) }
        return true
    }

    // The keyboard is composing a word (its suggestions)
    private var composing = false

    /**
     * The keyboard forgets the word it composes: the engine ended it (a key, a new text box), and
     * the keyboard would send it again, extended, where the cursor is now.
     */
    fun restartKeyboardInput() {
        if (!composing) return
        composing = false
        post { context.getSystemService(InputMethodManager::class.java)?.restartInput(this) }
    }

    /** Talks to the soft keyboard; text goes to the document, not to an Android text buffer. */
    private inner class DocumentInputConnection : BaseInputConnection(this@DocumentView, false) {

        override fun commitText(text: CharSequence, newCursorPosition: Int): Boolean {
            hideActionMenu()
            composing = false
            editListener?.onCommitText(text.toString())
            return true
        }

        override fun setComposingText(text: CharSequence, newCursorPosition: Int): Boolean {
            composing = text.isNotEmpty()
            editListener?.onComposingText(text.toString())
            return true
        }

        override fun finishComposingText(): Boolean {
            composing = false
            editListener?.onFinishComposingText()
            return true
        }

        override fun deleteSurroundingText(beforeLength: Int, afterLength: Int): Boolean {
            val listener = editListener ?: return true
            repeat(beforeLength) { listener.onKey(KEY_BACKSPACE, false, false) }
            repeat(afterLength) { listener.onKey(KEY_DELETE, false, false) }
            return true
        }

        override fun sendKeyEvent(event: KeyEvent): Boolean {
            val listener = editListener ?: return true
            if (event.action == KeyEvent.ACTION_DOWN) {
                // Keys (Enter) end the word being composed
                if (event.unicodeChar == 0 || event.keyCode == KeyEvent.KEYCODE_ENTER) restartKeyboardInput()
                sendKey(listener, event)
            }
            return true
        }

        override fun performEditorAction(actionCode: Int): Boolean {
            restartKeyboardInput()
            editListener?.onKey(KEY_ENTER, false, false)
            return true
        }
    }

    // ---------------------------------------------------------------------------------
    // Screen readers: the blocks of text on the visible pages are virtual views; a double tap on
    // one places the cursor there, scrolling goes by screens and tells the page

    private val accessibilityManager = context.getSystemService(AccessibilityManager::class.java)

    private fun invalidateAccessibility() {
        if (textBlocks != null && accessibilityManager?.isEnabled == true) {
            removeCallbacks(invalidateAccessibilityRoot)
            postDelayed(invalidateAccessibilityRoot, ACCESSIBILITY_DELAY_MS)
        }
    }

    private val invalidateAccessibilityRoot = Runnable { accessibility.invalidateRoot() }

    override fun dispatchHoverEvent(event: MotionEvent): Boolean =
        (textBlocks != null && accessibility.dispatchHoverEvent(event)) || super.dispatchHoverEvent(event)

    // The blocks of a page, or null while they are loaded
    private fun blocksOf(page: Int): List<TextBlock>? {
        blocks[page]?.let { return it }
        val load = textBlocks ?: return null
        if (blockJobs[page]?.isActive != true) {
            blockJobs[page] = scope?.launch {
                blocks[page] = runCatching { load(page) }.getOrDefault(emptyList())
                accessibility.invalidateRoot()
            } ?: return null
        }
        return null
    }

    private fun blockRect(page: Int, block: TextBlock) = RectF(
        screenX(page, block.left), screenY(page, block.top), screenX(page, block.right), screenY(page, block.bottom)
    )

    private fun visiblePages(): List<Int> = pageSizes.indices.filter { page ->
        page < pageTops.size && pageTop(page) < height && pageTop(page) + pageHeights[page] * zoom > 0
    }

    override fun onInitializeAccessibilityNodeInfo(info: android.view.accessibility.AccessibilityNodeInfo) {
        super.onInitializeAccessibilityNodeInfo(info)
        if (pageSizes.isEmpty()) return
        info.contentDescription = context.getString(Resources.string.editors_pages_page_of, visiblePage() + 1, pageSizes.size)
        info.isScrollable = true
        info.addAction(android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD)
        info.addAction(android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD)
    }

    override fun performAccessibilityAction(action: Int, arguments: android.os.Bundle?): Boolean {
        val step = seenHeight - 96 * density
        val dy = when (action) {
            android.view.accessibility.AccessibilityNodeInfo.ACTION_SCROLL_FORWARD -> step
            android.view.accessibility.AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD -> -step
            else -> return super.performAccessibilityAction(action, arguments)
        }
        val before = scrollPosY
        scrollTo(scrollPosX, scrollPosY + dy)
        requestDetails()
        if (scrollPosY == before) return false
        announceForAccessibility(context.getString(Resources.string.editors_pages_page_of, visiblePage() + 1, pageSizes.size))
        return true
    }

    private inner class DocumentAccessibility : ExploreByTouchHelper(this@DocumentView) {

        override fun getVirtualViewAt(x: Float, y: Float): Int {
            for (page in visiblePages()) {
                val index = blocksOf(page)?.indexOfFirst { blockRect(page, it).contains(x, y) } ?: -1
                if (index >= 0) return page * MAX_BLOCKS + index
            }
            return INVALID_ID
        }

        override fun getVisibleVirtualViews(ids: MutableList<Int>) {
            val screen = RectF(0f, 0f, width.toFloat(), height.toFloat())
            for (page in visiblePages()) {
                blocksOf(page)?.forEachIndexed { index, block ->
                    if (index < MAX_BLOCKS && RectF.intersects(blockRect(page, block), screen)) ids += page * MAX_BLOCKS + index
                }
            }
        }

        override fun onPopulateNodeForVirtualView(id: Int, node: AccessibilityNodeInfoCompat) {
            val page = id / MAX_BLOCKS
            val block = blocks[page]?.getOrNull(id % MAX_BLOCKS)
            if (block == null) {
                // Gone since: an empty node
                node.text = ""
                node.setBoundsInParent(Rect(0, 0, 1, 1))
                return
            }
            node.text = block.text
            val bounds = Rect()
            blockRect(page, block).apply { intersect(0f, 0f, width.toFloat(), height.toFloat()) }.roundOut(bounds)
            if (bounds.isEmpty) bounds.set(0, 0, 1, 1)
            node.setBoundsInParent(bounds)
            if (editListener != null && !readOnly) node.addAction(AccessibilityNodeInfoCompat.ACTION_CLICK)
        }

        override fun onPerformActionForVirtualView(id: Int, action: Int, arguments: android.os.Bundle?): Boolean {
            if (action != AccessibilityNodeInfoCompat.ACTION_CLICK || editListener == null || readOnly) return false
            val page = id / MAX_BLOCKS
            val block = blocks[page]?.getOrNull(id % MAX_BLOCKS) ?: return false
            // The cursor at the start of the block
            val listener = editListener ?: return false
            listener.onTouch(TouchAction.DOWN, page, block.left + 0.5, (block.top + block.bottom) / 2, 1)
            listener.onTouch(TouchAction.UP, page, block.left + 0.5, (block.top + block.bottom) / 2, 1)
            showKeyboard()
            return true
        }
    }

    // ---------------------------------------------------------------------------------
    // Drawing

    private val hintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xCC323232.toInt() }
    private val hintTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 16 * resources.displayMetrics.scaledDensity
        textAlign = Paint.Align.CENTER
    }

    // "Text size 120 %" while pinching
    private fun drawTextScaleHint(canvas: Canvas, scale: Double) =
        drawHint(canvas, context.getString(Resources.string.editors_text_size, Math.round(scale * 100).toInt()))

    private fun drawHint(canvas: Canvas, text: String) {
        val halfWidth = hintTextPaint.measureText(text) / 2 + 16 * density
        val top = 24 * density
        canvas.drawRoundRect(width / 2f - halfWidth, top, width / 2f + halfWidth, top + 40 * density, 20 * density, 20 * density, hintPaint)
        canvas.drawText(text, width / 2f, top + 20 * density - (hintTextPaint.ascent() + hintTextPaint.descent()) / 2, hintTextPaint)
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(pageColors.surroundings(background))
        if (pageSizes.isEmpty()) return

        canvas.save()
        canvas.translate(-scrollPosX, -scrollPosY)
        canvas.scale(zoom, zoom)
        val visibleTop = scrollPosY / zoom
        val visibleBottom = (scrollPosY + height) / zoom
        for (page in pageSizes.indices) {
            val top = pageTops[page]
            val bottom = top + pageHeights[page]
            if (bottom < visibleTop || top > visibleBottom) continue

            val rect = RectF(pageMargin, top, pageMargin + pageWidth, bottom)
            val bitmap = pageBitmaps.get(page)
            if (bitmap != null) {
                canvas.drawBitmap(bitmap, null, rect, bitmapPaint)
            } else {
                canvas.drawRect(rect, paperPaint)
            }
            if (bitmap == null || page in stalePages && !ink.isWriting) requestPage(page)
        }
        canvas.restore()

        // Sharp renders of the visible areas
        canvas.save()
        canvas.translate(-scrollPosX, -scrollPosY)
        for (detail in details) {
            if (detail.zoom == zoom) canvas.drawBitmap(detail.bitmap, null, detail.contentRect, bitmapPaint)
        }
        canvas.restore()
        // Pages as black as what is around them: a line tells where each ends
        if (pageColors == PageColors.AMOLED) {
            for (page in pageSizes.indices) {
                val top = pageTop(page)
                val bottom = top + pageHeights[page] * zoom
                if (bottom >= 0 && top <= height) canvas.drawRect(pageLeft(), top, pageLeft() + pageWidth * zoom, bottom, blackPageOutline)
            }
        }

        ink.draw(canvas, pageColors::apply)
        drawEditorState(canvas)
        pinchFactor?.let { drawTextScaleHint(canvas, pinchedTextScale(it)) }
        guide?.let { drawGuide(canvas, it) }
        drawPickedArea(canvas)
        onMoved?.invoke()
        placePill()
    }

    // All at once: sdkjs may give the same line more than once, and it would show darker
    private fun drawAreas(canvas: Canvas, areas: List<SelectionArea>, paint: Paint) {
        val path = Path()
        for (area in areas) {
            if (area.page !in pageSizes.indices) continue
            for (i in 0 until 4) {
                val x = screenX(area.page, area.points[2 * i])
                val y = screenY(area.page, area.points[2 * i + 1])
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
        }
        if (!path.isEmpty) canvas.drawPath(path, paint)
    }

    private fun drawEditorState(canvas: Canvas) {
        drawAreas(canvas, spoken, spokenPaint)
        drawAreas(canvas, spokenWord, spokenWordPaint)
        val state = editorState ?: return
        drawAreas(canvas, state.selection, selectionPaint)
        if (textBoxes.isNotEmpty() && editListener != null && !readOnly && state.textFrame == null && state.drawings.isEmpty()) {
            val seen = visiblePages()
            drawAreas(canvas, textBoxes.filter { it.page in seen }, textBoxPaint)
        }
        // Selected pictures and shapes: their frame with handles
        if (editListener != null && !readOnly) drawingHandles.draw(canvas, visibleDrawings(), toScreen)
        for (line in state.guides) {
            val page = state.currentPage.takeIf { it in pageSizes.indices } ?: break
            if (line.isVertical) screenX(page, line.position).let { x -> canvas.drawLine(x, pageTop(page), x, pageTop(page) + pageHeights[page] * zoom, guideLinePaint) }
            else screenY(page, line.position).let { y -> canvas.drawLine(pageLeft(), y, pageLeft() + pageWidth * zoom, y, guideLinePaint) }
        }
        drawTableGrips(canvas)
        // The text box whose text is edited
        state.textFrame?.takeIf { it.page in pageSizes.indices && editListener != null }?.let { frame ->
            val path = Path()
            for (i in 0 until 4) {
                val x = screenX(frame.page, frame.points[2 * i])
                val y = screenY(frame.page, frame.points[2 * i + 1])
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
            canvas.drawPath(path, textFramePaint)
        }
        selectionHandles()?.let { (start, end) ->
            for (handle in listOf(start, end)) {
                val isStart = handle === start
                val x = screenX(handle.page, handle.xMm)
                val bottom = screenY(handle.page, handle.bottomMm)
                val centerX = handleCenterX(handle, isStart)
                canvas.drawLine(x, screenY(handle.page, handle.topMm), x, bottom, handlePaint)
                canvas.drawCircle(centerX, handleCenterY(handle), handleRadius, handlePaint)
                // The corner pointing at the line
                canvas.drawRect(min(x, centerX), bottom, max(x, centerX), bottom + handleRadius, handlePaint)
            }
        }
        dropCursor?.takeIf { it.page in pageSizes.indices }?.let { place ->
            canvas.drawLine(screenX(place.page, place.x1), screenY(place.page, place.y1), screenX(place.page, place.x2), screenY(place.page, place.y2), dropPaint)
        }
        state.coEditing?.cursors?.forEach { drawForeignCursor(canvas, it) }
        drawCommentMarkers(canvas)
        val cursor = state.cursor ?: return
        if (cursorShown && cursor.page in pageSizes.indices && editListener != null) {
            canvas.drawLine(
                screenX(cursor.page, cursor.x1), screenY(cursor.page, cursor.y1),
                screenX(cursor.page, cursor.x2), screenY(cursor.page, cursor.y2),
                cursorPaint
            )
        }
    }

    // A speech bubble in the accent at each comment's place (its top left corner there)
    private fun drawCommentMarkers(canvas: Canvas) {
        val icon = markerIcon ?: return
        icon.setTint(ContextCompat.getColor(context, Resources.color.editors_on_accent))
        for (marker in commentMarkers) {
            if (marker.page !in pageSizes.indices) continue
            val left = screenX(marker.page, marker.xMm)
            val top = screenY(marker.page, marker.yMm)
            if (left > width || top > height || left + markerSize < 0 || top + markerSize < 0) continue
            canvas.drawRoundRect(left, top, left + markerSize, top + markerSize, markerSize / 4, markerSize / 4, markerPaint)
            val inset = (markerSize / 5).toInt()
            icon.setBounds(left.toInt() + inset, top.toInt() + inset, (left + markerSize).toInt() - inset, (top + markerSize).toInt() - inset)
            icon.draw(canvas)
        }
    }

    // The marker under a tap, with some room around it for the finger
    private fun markerAt(x: Float, y: Float): CommentMarker? {
        val slop = 8 * density
        return commentMarkers.lastOrNull { marker ->
            marker.page in pageSizes.indices &&
                x >= screenX(marker.page, marker.xMm) - slop && x <= screenX(marker.page, marker.xMm) + markerSize + slop &&
                y >= screenY(marker.page, marker.yMm) - slop && y <= screenY(marker.page, marker.yMm) + markerSize + slop
        }
    }

    private fun drawForeignCursor(canvas: Canvas, cursor: ForeignCursor) {
        if (cursor.page !in pageSizes.indices) return
        foreignCursorPaint.color = runCatching { Color.parseColor(cursor.color) }.getOrDefault(Color.GRAY)
        val x1 = screenX(cursor.page, cursor.x1)
        val y1 = screenY(cursor.page, cursor.y1)
        canvas.drawLine(x1, y1, screenX(cursor.page, cursor.x2), screenY(cursor.page, cursor.y2), foreignCursorPaint)
        if (cursor.name.isEmpty()) return
        val padding = 3 * density
        val textWidth = foreignNamePaint.measureText(cursor.name)
        val textHeight = foreignNamePaint.fontMetrics.let { it.descent - it.ascent }
        val tag = RectF(x1 - foreignCursorPaint.strokeWidth / 2, y1 - textHeight - 2 * padding, x1 + textWidth + 2 * padding, y1)
        canvas.drawRect(tag, foreignCursorPaint)
        canvas.drawText(cursor.name, tag.left + padding, tag.bottom - padding - foreignNamePaint.fontMetrics.descent, foreignNamePaint)
    }

    private fun restartBlink() {
        removeCallbacks(blink)
        cursorShown = true
        if (editorState?.cursor != null && editListener != null) postDelayed(blink, BLINK_MS)
    }

    // ---------------------------------------------------------------------------------
    // Rendering

    private fun requestPage(page: Int) {
        val renderer = renderer ?: return
        if (pageJobs[page]?.isActive == true) return
        val width = pageWidth.roundToInt()
        val height = pageHeights[page].roundToInt()
        val version = pageVersions[page] ?: 0
        pageJobs[page] = scope?.launch {
            val bitmap = renderer.render(page, width, height, 0, 0, width, height)
            if (bitmap != null && width == pageWidth.roundToInt() && page in pageSizes.indices) {
                pageBitmaps.put(page, bitmap)
                renderedVersions[page] = version
                if (version == (pageVersions[page] ?: 0)) stalePages.remove(page)
                invalidate()
            }
        } ?: return
    }

    // Renders the visible part of each visible page at the current zoom
    private fun requestDetails() {
        val renderer = renderer ?: return
        detailsHeldBack = ink.isWriting
        if (detailsHeldBack) return
        detailJob?.cancel()
        if (zoom <= 1.05f) {
            details = emptyList()
            invalidate()
            return
        }

        val requestZoom = zoom
        val scrollX = scrollPosX.roundToInt()
        val scrollY = scrollPosY.roundToInt()
        val viewport = Rect(0, 0, width, height)
        val requests = pageSizes.indices.mapNotNull { page ->
            // Page rectangle in screen pixels
            val left = (pageMargin * zoom).roundToInt() - scrollX
            val top = (pageTops[page] * zoom).roundToInt() - scrollY
            val pageRect = Rect(left, top, left + (pageWidth * zoom).roundToInt(), top + (pageHeights[page] * zoom).roundToInt())
            val visible = Rect(pageRect)
            if (!visible.intersect(viewport)) null else Triple(page, pageRect, visible)
        }

        detailJob = scope?.launch {
            val rendered = mutableListOf<Detail>()
            for ((page, pageRect, visible) in requests) {
                val version = pageVersions[page] ?: 0
                val bitmap = renderer.render(
                    page, pageRect.width(), pageRect.height(),
                    visible.left - pageRect.left, visible.top - pageRect.top, visible.width(), visible.height()
                ) ?: continue
                visible.offset(scrollX, scrollY)
                rendered.add(Detail(page, version, requestZoom, visible, bitmap))
            }
            if (requestZoom == zoom) {
                details = rendered
                invalidate()
            }
        }
    }

    private fun pageCacheBytes(): Int = min(64L * 1024 * 1024, Runtime.getRuntime().maxMemory() / 6).toInt()

    private companion object {
        // Smaller ones were a tap
        const val SMALLEST_AREA_MM = 1.0
        const val MIN_TEXT_SCALE = 0.5
        const val MAX_TEXT_SCALE = 3.0
        // Where goToPage puts a place
        const val TOP_PLACE_DP = 48
        const val BLINK_MS = 500L
        const val MOVE_INTERVAL_MS = 40L
        const val ACCESSIBILITY_DELAY_MS = 200L
        // Virtual view ids of text blocks: page * MAX_BLOCKS + index
        const val MAX_BLOCKS = 10_000
        const val DOUBLE_CLICK_MS = 400L
        const val WHEEL_ZOOM_STEP = 0.1f
        const val WHEEL_DETAILS_DELAY_MS = 150L
        const val MENU_DELETE = 1
        const val MENU_PASTE_TEXT = 2
        // The first of selectionActions
        const val MENU_EXTRA = 100
        // The first of spellingActions
        const val MENU_SPELLING = 200
        // The first of drawingActions
        const val MENU_DRAWING = 300
        // The first of tableActions
        const val MENU_TABLE = 400
        const val MAX_SPELLING_ACTIONS = 8
    }
}
