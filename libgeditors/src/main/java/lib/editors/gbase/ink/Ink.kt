package lib.editors.gbase.ink

/** What the pen does. */
enum class InkTool { PEN, MARKER, ERASER }

/** The line a pen draws: its color (RRGGBB), width in millimeters and opacity (0 to 1). */
data class InkPen(val color: String, val widthMm: Double, val opacity: Double = 1.0)

/** A stroke on a page: [curves] as [StrokeFitter]'s, in its millimeters. */
class InkStroke(val page: Int, val curves: DoubleArray, val pen: InkPen)
