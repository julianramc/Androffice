package lib.editors.gbase.tools

import kotlin.math.ceil
import kotlin.math.floor

/** Values set step by step in the panels, and how they are written. */
internal object Steps {

    const val MM_PER_POINT = 25.4 / 72
    const val MAX_POINTS = 1584.0
    // EditorDocument.setLineSpacing's rule: a multiple of the line
    const val LINE_MULTIPLE = 1
    private const val TOLERANCE = 0.1

    /**
     * The next multiple of [size] above or below [value]. sdkjs keeps heights in its own units,
     * so a value comes back a little off (12 points as 11.95): up to a tenth of a step counts
     * as on it.
     */
    fun next(value: Double, size: Double, up: Boolean): Double =
        if (up) (floor(value / size + TOLERANCE) + 1) * size else (ceil(value / size - TOLERANCE) - 1) * size

    /** Space in points, to halves; automatic (-1) counts as none. */
    fun points(mm: Double): Double = Math.round(maxOf(0.0, mm) / MM_PER_POINT * 2) / 2.0

    /** Space (mm) a point more or less. */
    fun nextPoint(mm: Double, up: Boolean): Double = next(maxOf(0.0, mm) / MM_PER_POINT, 1.0, up).coerceIn(0.0, MAX_POINTS) * MM_PER_POINT

    fun text(value: Double): String =
        if (value == floor(value)) value.toInt().toString() else "%.2f".format(value).trimEnd('0').trimEnd('.', ',')
}
