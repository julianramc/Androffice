package lib.editors.gbase.reader

import kotlin.math.roundToInt

/**
 * The [page] (from 1) a document was left at the last time, to go on from there: once, when the
 * page is laid out, unless something is done in the document before.
 */
class LeftPlace(page: Int) {

    private var index = page - 1

    /** The page to go to now that there are [pages], from 0. */
    fun take(pages: Int): Int? = index.takeIf { it in 1 until pages }?.also { forget() }

    fun forget() {
        index = -1
    }
}

/** The size of a document's cover in pixels, for the app's lists. */
data class CoverSize(val width: Int, val height: Int) {

    companion object {
        const val WIDTH = 480
        private const val A4 = 297.0 / 210.0

        /** Of a page of this size (mm). */
        fun of(pageWidth: Double, pageHeight: Double): CoverSize {
            val ratio = if (pageWidth > 0 && pageHeight > 0) pageHeight / pageWidth else A4
            return CoverSize(WIDTH, (WIDTH * ratio).roundToInt().coerceIn(WIDTH / 4, WIDTH * 2))
        }
    }
}
