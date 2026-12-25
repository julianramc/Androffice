package lib.editors.gbase.tools

import kotlin.math.round

/** The size of a picture set step by step in centimeters; [keepsRatio] changes both sides. */
internal data class ProportionalSize(val widthMm: Double, val heightMm: Double, val keepsRatio: Boolean = true) {

    /** The width half a centimeter more or less, at round values. */
    fun stepWidth(up: Boolean): ProportionalSize = step(widthMm, up).let { width ->
        copy(widthMm = width, heightMm = if (keepsRatio && widthMm > 0) heightMm * width / widthMm else heightMm)
    }

    fun stepHeight(up: Boolean): ProportionalSize = step(heightMm, up).let { height ->
        copy(heightMm = height, widthMm = if (keepsRatio && heightMm > 0) widthMm * height / heightMm else widthMm)
    }

    private fun step(value: Double, up: Boolean): Double {
        val steps = value / STEP_MM
        val nearest = round(steps)
        // From between two round values to the next one, not past it
        val target = when {
            up && nearest > steps + 0.05 -> nearest
            !up && nearest < steps - 0.05 -> nearest
            else -> nearest + if (up) 1 else -1
        }
        return (target * STEP_MM).coerceIn(STEP_MM, MAX_MM)
    }

    companion object {
        const val STEP_MM = 5.0
        const val MAX_MM = 550.0
    }
}
