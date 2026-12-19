package lib.ocr.scan

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class EdgeFinderTest {

    // A light quadrilateral (the sheet) on a dark table
    private fun picture(width: Int, height: Int, corners: List<Point>, sheet: Int = 230, table: Int = 40): IntArray {
        val pixels = IntArray(width * height) { table }
        for (y in 0 until height) for (x in 0 until width) {
            if (inside(corners, x + 0.5f, y + 0.5f)) pixels[y * width + x] = sheet
        }
        return pixels
    }

    private fun inside(polygon: List<Point>, x: Float, y: Float): Boolean {
        var result = false
        var j = polygon.size - 1
        for (i in polygon.indices) {
            val a = polygon[i]
            val b = polygon[j]
            if ((a.y > y) != (b.y > y) && x < (b.x - a.x) * (y - a.y) / (b.y - a.y) + a.x) result = !result
            j = i
        }
        return result
    }

    private fun assertNear(expected: Point, actual: Point, tolerance: Float = 3f) {
        assertTrue("$actual is not near $expected", abs(expected.x - actual.x) <= tolerance && abs(expected.y - actual.y) <= tolerance)
    }

    @Test
    fun findsAStraightSheet() {
        val corners = listOf(Point(20f, 30f), Point(180f, 30f), Point(180f, 270f), Point(20f, 270f))
        val quad = EdgeFinder.find(picture(200, 300, corners), 200, 300)!!
        corners.zip(quad.points).forEach { (expected, actual) -> assertNear(expected, actual) }
    }

    @Test
    fun findsATiltedSheet() {
        val corners = listOf(Point(50f, 20f), Point(190f, 60f), Point(150f, 280f), Point(10f, 240f))
        val quad = EdgeFinder.find(picture(200, 300, corners), 200, 300)!!
        corners.zip(quad.points).forEach { (expected, actual) -> assertNear(expected, actual) }
    }

    @Test
    fun noSheetWhenThePictureIsAllTheSame() {
        assertNull(EdgeFinder.find(IntArray(100 * 100) { 128 }, 100, 100))
    }

    @Test
    fun noSheetWhenTheLightPartIsTooSmall() {
        val corners = listOf(Point(10f, 10f), Point(20f, 10f), Point(20f, 20f), Point(10f, 20f))
        assertNull(EdgeFinder.find(picture(200, 200, corners), 200, 200))
    }

    @Test
    fun theThresholdSeparatesTheTwoTones() {
        val pixels = IntArray(100) { if (it < 60) 30 else 220 }
        val threshold = EdgeFinder.threshold(pixels)
        assertTrue(threshold in 30 until 220)
    }

    @Test
    fun brightnessOfAColor() {
        assertEquals(255, EdgeFinder.brightness(0xFFFFFFFF.toInt()))
        assertEquals(0, EdgeFinder.brightness(0xFF000000.toInt()))
        assertEquals(76, EdgeFinder.brightness(0xFFFF0000.toInt()))
    }
}
