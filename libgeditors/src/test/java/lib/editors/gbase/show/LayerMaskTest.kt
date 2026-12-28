package lib.editors.gbase.show

import lib.editors.gbase.show.LayerMask.Box
import lib.editors.gbase.show.SlideMotion.Mask
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LayerMaskTest {

    private fun mask(name: String, time: Double, isOut: Boolean = false) = LayerMask.of(Mask(name, time, isOut))

    // How much of the layer shows, by looking at points of it
    private fun shown(mask: LayerMask): Double {
        val points = 60
        var count = 0
        for (row in 0 until points) for (column in 0 until points) {
            val x = (column + 0.5) / points
            val y = (row + 0.5) / points
            val isIn = mask.shapes.any { shape ->
                when (shape) {
                    is Box -> x >= shape.left && x < shape.right && y >= shape.top && y < shape.bottom
                    is LayerMask.Oval -> shape.x > 0 && ((x - 0.5) / shape.x).let { it * it } + ((y - 0.5) / shape.y).let { it * it } <= 1
                    is LayerMask.Diamond -> shape.x > 0 && Math.abs(x - 0.5) / shape.x + Math.abs(y - 0.5) / shape.y <= 1
                    is LayerMask.Slice -> {
                        val angle = Math.toDegrees(Math.atan2(x - 0.5, 0.5 - y))
                        ((angle - shape.from) % 360 + 360) % 360 < shape.sweep
                    }
                }
            }
            if (isIn != mask.isHidden) count++
        }
        return count * mask.opacity * (1 - Math.abs(mask.shiftX)) * (1 - Math.abs(mask.shiftY)) / (points * points)
    }

    private val names = listOf(
        "blindsRows", "blindsColumns", "boxIn", "boxOut", "checkerRows", "checkerColumns", "circleIn", "circleOut", "diamondIn", "diamondOut", "dissolve", "fade",
        "slideTop", "slideBottom", "slideLeft", "slideRight", "plusIn", "plusOut", "bandColumnIn", "bandRowIn", "bandColumnOut", "bandRowOut", "barsRows", "barsColumns",
        "stripsDownLeft", "stripsUpLeft", "stripsDownRight", "stripsUpRight", "wedge", "wheel1", "wheel2", "wheel3", "wheel4", "wheel8", "wipeRight", "wipeLeft", "wipeBottom", "wipeTop"
    )

    @Test
    fun `an effect that brings a layer shows nothing at first, more and more, and all at the end`() {
        for (name in names) {
            assertEquals(name, 0.0, shown(mask(name, 0.0)), 0.02)
            assertEquals(name, 1.0, shown(mask(name, 1.0)), 0.02)
            val course = listOf(0.2, 0.4, 0.6, 0.8).map { shown(mask(name, it)) }
            assertEquals(name, course.sorted(), course)
            assertTrue("$name $course", course.first() > 0 && course.last() < 1.0)
        }
    }

    @Test
    fun `one that takes it away does the opposite`() {
        // Sliding goes by the time it is given
        for (name in names.filter { !it.startsWith("slide") }) {
            assertEquals(name, 1.0, shown(mask(name, 0.0, isOut = true)), 0.02)
            assertEquals(name, 0.0, shown(mask(name, 1.0, isOut = true)), 0.02)
        }
    }

    @Test
    fun `where they come from`() {
        assertEquals(listOf(Box(0.0, 0.0, 0.25, 1.0)), mask("wipeLeft", 0.25).shapes)
        assertEquals(listOf(Box(0.0, 0.75, 1.0, 1.0)), mask("wipeBottom", 0.25).shapes)
        assertEquals(-0.75, mask("slideLeft", 0.25).shiftX, 1e-9)
        assertEquals(0.75, mask("slideBottom", 0.25).shiftY, 1e-9)
    }

    @Test
    fun `one it doesn't know fades`() {
        assertEquals(0.3, mask("another", 0.3).opacity, 1e-9)
        assertEquals(0.7, mask("another", 0.3, isOut = true).opacity, 1e-9)
    }
}
