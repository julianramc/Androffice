package lib.editors.gbase.reader

import kotlin.math.roundToInt

/**
 * Where a document was left the last time, to go on from there: once, when that is laid out, unless
 * something is done in the document before. At a [page], from 1, [of] so many; or in a view without
 * pages ([of] 0), at a [page] of a thousand (Cover.page).
 */
class LeftPlace(private val page: Int, private val of: Int) {

    private var isTaken = page <= 0

    /** The page to go to now that there are [pages], from 0; [isWhole]: all there will be. */
    fun take(pages: Int, isWhole: Boolean = true): Int? {
        val index = if (of > 0) page - 1 else (page * pages / SHARES).takeIf { isWhole } ?: return null
        return index.takeIf { !isTaken && it in 1 until pages }?.also { forget() }
    }

    /** How far down to go in a view without pages, from 0 to 1. */
    fun takeShare(): Float? = (if (of > 0) (page - 1f) / of else page / SHARES.toFloat()).takeIf { !isTaken && it > 0 }?.also { forget() }

    fun forget() {
        isTaken = true
    }

    private companion object {
        const val SHARES = 1000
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
