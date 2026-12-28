package lib.editors.gbase.show

/**
 * Taking a slide's picture elsewhere in the strip of slides. [centers]: where the middle of each
 * picture is along the strip; [from]: the one taken. Without Android's classes.
 */
class StripOrder(private val centers: List<Float>, private val from: Int) {

    /** The place it has among the slides when its middle is at [position]. */
    fun target(position: Float): Int = centers.indices.count { it != from && centers[it] < position }

    /** By how much each other picture makes room, in pictures (-1, 0 or 1), while the taken one would go to [target]. */
    fun shift(index: Int, target: Int): Int = when {
        index == from -> 0
        index in (from + 1)..target -> -1
        index in target until from -> 1
        else -> 0
    }
}
