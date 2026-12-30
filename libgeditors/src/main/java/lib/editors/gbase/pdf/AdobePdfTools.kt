package lib.editors.gbase.pdf

import lib.editors.base.engine.PageSize
import lib.editors.base.engine.PdfMarkupKind
import kotlin.math.min

/** Tools that stay active in Adobe-style continuous mode when tapped without an existing selection. */
enum class PdfContinuousTool(val markupKind: PdfMarkupKind?, val defaultColor: String) {
    HIGHLIGHT(PdfMarkupKind.HIGHLIGHT, "FFEB3B"),
    UNDERLINE(PdfMarkupKind.UNDERLINE, "3366D9"),
    STRIKEOUT(PdfMarkupKind.STRIKEOUT, "D92626"),
    STICKY_NOTE(null, "FFF59D")
}

/** Outcome of interacting with [PdfMarkupController]. */
sealed class PdfToolAction {
    data class ApplyMarkupNow(val kind: PdfMarkupKind, val color: String) : PdfToolAction()
    data class ModeChanged(val activeTool: PdfContinuousTool?) : PdfToolAction()
    data class PlaceNoteAt(val page: Int, val xMm: Double, val yMm: Double) : PdfToolAction()
    data object None : PdfToolAction()
}

/**
 * Coordinates Adobe Acrobat-style PDF markup:
 * - If text is already selected when a markup button is tapped, applies markup immediately without locking mode.
 * - If no text is selected, toggles continuous marker/sticky-note mode so dragging over paragraphs
 *   or tapping pages applies annotations repeatedly until dismissed.
 */
class PdfMarkupController {

    var activeTool: PdfContinuousTool? = null
        private set

    val isActive: Boolean
        get() = activeTool != null

    private val colors = PdfContinuousTool.entries.associateWith { it.defaultColor }.toMutableMap()

    val activeColor: String
        get() = colorOf(activeTool ?: PdfContinuousTool.HIGHLIGHT)

    fun colorOf(tool: PdfContinuousTool): String = colors[tool] ?: tool.defaultColor

    fun setColor(hex: String, tool: PdfContinuousTool? = activeTool) {
        val clean = hex.trim().removePrefix("#").uppercase()
        if (clean.length == 6 && clean.all { it in '0'..'9' || it in 'A'..'F' }) {
            colors[tool ?: PdfContinuousTool.HIGHLIGHT] = clean
        }
    }

    fun onToolTapped(tool: PdfContinuousTool, hasSelection: Boolean): PdfToolAction {
        val kind = tool.markupKind
        if (hasSelection && kind != null) {
            return PdfToolAction.ApplyMarkupNow(kind, colorOf(tool))
        }
        activeTool = if (activeTool == tool) null else tool
        return PdfToolAction.ModeChanged(activeTool)
    }

    fun onSelectionFinished(hasSelection: Boolean): PdfToolAction {
        if (!hasSelection) return PdfToolAction.None
        val kind = activeTool?.markupKind ?: return PdfToolAction.None
        return PdfToolAction.ApplyMarkupNow(kind, activeColor)
    }

    fun onPageTapped(page: Int, xMm: Double, yMm: Double): PdfToolAction {
        return if (activeTool == PdfContinuousTool.STICKY_NOTE) {
            PdfToolAction.PlaceNoteAt(page, xMm, yMm)
        } else {
            PdfToolAction.None
        }
    }

    fun clear(): Boolean {
        val wasActive = activeTool != null
        activeTool = null
        return wasActive
    }
}

enum class PageNumberFormat { SIMPLE, PAGE_OF_TOTAL, BATES }

enum class StampPosition { BOTTOM_RIGHT, BOTTOM_CENTER, BOTTOM_LEFT, TOP_RIGHT, TOP_CENTER }

data class PlannedStamp(
    val page: Int,
    val text: String,
    val xMm: Double,
    val yMm: Double,
    val widthMm: Double,
    val heightMm: Double
)

data class PlannedBox(
    val page: Int,
    val xMm: Double,
    val yMm: Double,
    val widthMm: Double,
    val heightMm: Double
)

/** Computes exact millimeter boxes across mixed portrait/landscape PDF pages for watermarks and Bates/page numbers. */
object PdfStampPlanner {

    private const val MARGIN_MM = 12.0
    private const val NUMBER_HEIGHT_MM = 4.8

    fun planPageNumbers(
        pages: List<PageSize>,
        format: PageNumberFormat = PageNumberFormat.SIMPLE,
        position: StampPosition = StampPosition.BOTTOM_RIGHT,
        prefix: String = "DOC-",
        startAt: Int = 1,
        isSpanish: Boolean = false
    ): List<PlannedStamp> {
        val total = pages.size
        val start = startAt.coerceAtLeast(1)
        return pages.mapIndexed { index, size ->
            val number = start + index
            val text = when (format) {
                PageNumberFormat.SIMPLE -> number.toString()
                PageNumberFormat.PAGE_OF_TOTAL ->
                    if (isSpanish) "Página ${index + 1} de $total" else "Page ${index + 1} of $total"
                PageNumberFormat.BATES -> "${prefix}${number.toString().padStart(4, '0')}"
            }
            val widthMm = (text.length * 2.3).coerceIn(6.0, (size.widthMm - 2 * MARGIN_MM).coerceAtLeast(8.0))
            val heightMm = NUMBER_HEIGHT_MM
            val xMm = when (position) {
                StampPosition.BOTTOM_LEFT -> MARGIN_MM
                StampPosition.BOTTOM_CENTER, StampPosition.TOP_CENTER -> (size.widthMm - widthMm) / 2.0
                StampPosition.BOTTOM_RIGHT, StampPosition.TOP_RIGHT -> size.widthMm - MARGIN_MM - widthMm
            }.coerceAtLeast(2.0)
            val yMm = when (position) {
                StampPosition.TOP_RIGHT, StampPosition.TOP_CENTER -> MARGIN_MM
                StampPosition.BOTTOM_RIGHT, StampPosition.BOTTOM_CENTER, StampPosition.BOTTOM_LEFT ->
                    size.heightMm - MARGIN_MM - heightMm
            }.coerceAtLeast(2.0)
            PlannedStamp(index, text, xMm, yMm, widthMm, heightMm)
        }
    }

    fun planWatermark(
        pages: List<PageSize>,
        aspect: Double,
        currentPage: Int,
        allPages: Boolean
    ): List<PlannedBox> {
        if (pages.isEmpty()) return emptyList()
        val safeAspect = aspect.coerceAtLeast(0.2)
        val targets = if (allPages) pages.indices.toList() else listOfNotNull(currentPage.takeIf { it in pages.indices })
        return targets.map { index ->
            val page = pages[index]
            var widthMm = min(page.widthMm, page.heightMm) * 0.72
            var heightMm = widthMm / safeAspect
            val maxHeight = page.heightMm * 0.75
            if (heightMm > maxHeight) {
                heightMm = maxHeight
                widthMm = heightMm * safeAspect
            }
            val maxWidth = page.widthMm * 0.82
            if (widthMm > maxWidth) {
                widthMm = maxWidth
                heightMm = widthMm / safeAspect
            }
            PlannedBox(
                page = index,
                xMm = (page.widthMm - widthMm) / 2.0,
                yMm = (page.heightMm - heightMm) / 2.0,
                widthMm = widthMm,
                heightMm = heightMm
            )
        }
    }
}

/** Formats official two-line PDF stamps with optional author and date. */
object DynamicStampFormatter {
    fun lines(title: String, author: String, date: String, isSpanish: Boolean): Pair<String, String> {
        val heading = title.trim().uppercase()
        val cleanAuthor = author.trim()
        val cleanDate = date.trim()
        val byAuthor = when {
            cleanAuthor.isEmpty() -> ""
            isSpanish -> "Por $cleanAuthor"
            else -> "By $cleanAuthor"
        }
        val subtitle = listOf(byAuthor, cleanDate).filter { it.isNotEmpty() }.joinToString(" · ")
        return heading to subtitle
    }
}

/** Normalizes user-entered URLs or 1-based page numbers into sdkjs PDF hyperlink destinations. */
object PdfLinkTarget {
    fun normalize(raw: String, pageCount: Int, isPageJump: Boolean): String {
        val trimmed = raw.trim()
        if (isPageJump) {
            val maxPage = pageCount.coerceAtLeast(1)
            val oneBased = (trimmed.toIntOrNull() ?: 1).coerceIn(1, maxPage)
            return "ppaction://hlinksldjumpslide${oneBased - 1}"
        }
        if (trimmed.isEmpty()) return ""
        val hasScheme = trimmed.contains("://") ||
            trimmed.startsWith("mailto:", ignoreCase = true) ||
            trimmed.startsWith("tel:", ignoreCase = true)
        return if (hasScheme) trimmed else "https://$trimmed"
    }
}
