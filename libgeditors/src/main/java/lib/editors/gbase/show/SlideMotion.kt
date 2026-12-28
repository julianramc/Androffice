package lib.editors.gbase.show

import org.json.JSONArray
import org.json.JSONObject

/**
 * How a slide is shown: the pictures it is made of (layers), from the back, and how they move with
 * each step, as eoEngine.slideShow gives it. Without Android's classes.
 */
class SlideMotion(
    /** Where a layer that moves is on the slide (mm); null for one that stays. */
    val layers: List<Area?>,
    /** The first plays when the slide comes, the others with a tap each. */
    val steps: List<Step>
) {

    data class Area(val x: Double, val y: Double, val width: Double, val height: Double)

    /**
     * A layer at a moment. [place]: a point (x, y) of it, from its corner in mm, is on the slide at
     * (a x + c y + e, b x + d y + f); null where it always is. [mask]: the part of it to be seen.
     */
    data class Look(
        val isVisible: Boolean = true, val place: List<Double>? = null, val opacity: Double = 1.0, val mask: Mask? = null
    )

    /** [time]: from 0 to 1 of the effect; [isOut]: the layer goes away with it. */
    data class Mask(val name: String, val time: Double, val isOut: Boolean)

    /** From [time] (ms) on, these layers look otherwise. */
    data class Moment(val time: Int, val looks: Map<Int, Look>)

    class Step(val moments: List<Moment>) {
        /** Until nothing changes any more (ms). */
        val duration = moments.lastOrNull()?.time ?: 0
    }

    val moves get() = layers.any { it != null }

    /** All layers as they are [time] ms after the step at [index] began. */
    fun looksAt(index: Int, time: Int): List<Look> {
        val looks = MutableList(layers.size) { Look() }
        for ((number, step) in steps.withIndex()) {
            if (number > index) break
            for (moment in step.moments) {
                if (number == index && moment.time > time) break
                moment.looks.forEach { (layer, look) -> if (layer in looks.indices) looks[layer] = look }
            }
        }
        return looks
    }

    /** As the slide is once all has played. */
    fun looksAtEnd(): List<Look> = looksAt(steps.lastIndex, Int.MAX_VALUE)

    companion object {

        /** A slide that is one picture. */
        val STILL = SlideMotion(listOf(null), listOf(Step(emptyList())))

        fun of(json: String): SlideMotion? = runCatching {
            val root = JSONObject(json)
            fun JSONArray.numbers() = List(length()) { getDouble(it) }
            val layers = root.getJSONArray("layers").run {
                List(length()) { index -> optJSONArray(index)?.numbers()?.let { (x, y, width, height) -> Area(x, y, width, height) } }
            }
            val steps = root.getJSONArray("steps").run {
                List(length()) { step ->
                    val moments = getJSONArray(step)
                    Step(List(moments.length()) { index ->
                        val moment = moments.getJSONArray(index)
                        val changes = moment.getJSONArray(1)
                        Moment(moment.getInt(0), (0 until changes.length()).associate { number ->
                            val change = changes.getJSONArray(number)
                            change.getInt(0) to Look(
                                change.getBoolean(1), change.optJSONArray(2)?.numbers(), change.getDouble(3),
                                change.optJSONArray(4)?.let { Mask(it.getString(0), it.getDouble(1), it.getBoolean(2)) }
                            )
                        })
                    })
                }
            }
            SlideMotion(layers, steps).takeIf { layers.isNotEmpty() && steps.isNotEmpty() }
        }.getOrNull()
    }
}
