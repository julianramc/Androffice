package lib.editors.gbase.page

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.round

/**
 * What the borders of a table are moved by: with a finger, grips in a line above it (its columns')
 * and at its left (its rows'), which stay in sight while the table goes on; with a mouse, the
 * borders themselves. [columns] and [rows] are the borders' places on a view of [width] by
 * [height], in pixels. The table's left and top sides don't move.
 */
internal class TableGrips(private val columns: List<Float>, private val rows: List<Float>, private val density: Float, width: Float, height: Float) {

    data class Grip(val isColumn: Boolean, val index: Int)

    private val gap = GAP * density
    private val columnsY = maxOf(rows.first() - gap, gap)
    private val rowsX = maxOf(columns.first() - gap, gap)

    /** The grips in sight. */
    val all: List<Grip> =
        (if (columnsY < rows.last()) (1 until columns.size).filter { columns[it] in 0f..width }.map { Grip(true, it) } else emptyList()) +
            (if (rowsX < columns.last()) (1 until rows.size).filter { rows[it] in 0f..height }.map { Grip(false, it) } else emptyList())

    /** Where the grip is (its middle): x and y. */
    fun place(grip: Grip): Pair<Float, Float> = if (grip.isColumn) columns[grip.index] to columnsY else rowsX to rows[grip.index]

    /** The grip a finger at this point takes: the nearest one, if near enough. */
    fun at(x: Float, y: Float): Grip? {
        fun distance(grip: Grip) = place(grip).let { hypot(it.first - x, it.second - y) }
        return all.minByOrNull(::distance)?.takeIf { distance(it) <= TOUCH * density }
    }

    /** The border under a mouse's pointer. */
    fun borderAt(x: Float, y: Float): Grip? {
        if (x < columns.first() || y < rows.first() || x > columns.last() + POINT * density || y > rows.last() + POINT * density) return null
        fun near(borders: List<Float>, at: Float) = (1 until borders.size).minBy { abs(borders[it] - at) }.takeIf { abs(borders[it] - at) <= POINT * density }
        return near(columns, x)?.let { Grip(true, it) } ?: near(rows, y)?.let { Grip(false, it) }
    }

    companion object {
        private const val GAP = 16f
        private const val TOUCH = 24f
        private const val POINT = 4f
        private const val LEAST_MM = 2.0

        /**
         * How far (mm) the border [index] of [borders] goes when it is moved by [mm]: the cells
         * before it are a whole number of millimeters, and none is left without room
         * ([takesFromNext]: those after it give what those get).
         */
        fun moved(borders: List<Double>, index: Int, mm: Double, takesFromNext: Boolean = true): Double {
            val size = borders[index] - borders[index - 1]
            val most = if (takesFromNext && index < borders.size - 1) size + borders[index + 1] - borders[index] - LEAST_MM else Double.MAX_VALUE
            val whole = round(size + mm).let { if (it > most) floor(most) else it }
            return maxOf(whole, LEAST_MM) - size
        }

        /** The width of the cells before the border (their height) after it moves by [mm]. */
        fun size(borders: List<Double>, index: Int, mm: Double): Double = borders[index] - borders[index - 1] + mm
    }
}
