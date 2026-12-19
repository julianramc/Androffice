package lib.ocr.scan

import org.junit.Assert.assertEquals
import org.junit.Test

class QuadTest {

    @Test
    fun ordersCornersClockwiseFromTopLeft() {
        val quad = Quad.ordered(listOf(Point(90f, 110f), Point(10f, 5f), Point(5f, 100f), Point(100f, 0f)))
        assertEquals(Point(10f, 5f), quad.topLeft)
        assertEquals(Point(100f, 0f), quad.topRight)
        assertEquals(Point(90f, 110f), quad.bottomRight)
        assertEquals(Point(5f, 100f), quad.bottomLeft)
    }

    @Test
    fun theStraightenedPageIsAsBigAsItsLongestSides() {
        val quad = Quad(Point(0f, 0f), Point(300f, 0f), Point(280f, 400f), Point(20f, 420f))
        val size = quad.straightSize(maxSide = 10_000)
        assertEquals(300, size.width)
        assertEquals(420, size.height)
    }

    @Test
    fun theStraightenedPageKeepsItsShapeWhenItIsTooBig() {
        val quad = Quad.whole(4000, 6000)
        val size = quad.straightSize(maxSide = 3000)
        assertEquals(2000, size.width)
        assertEquals(3000, size.height)
    }

    @Test
    fun theWholePictureIsItsCorners() {
        val quad = Quad.whole(200, 100)
        assertEquals(listOf(Point(0f, 0f), Point(200f, 0f), Point(200f, 100f), Point(0f, 100f)), quad.points)
    }

    @Test
    fun movesTheNearestCornerInsideThePicture() {
        val quad = Quad.whole(200, 100).moveNearest(Point(190f, 95f), Point(250f, 80f), 200, 100)
        assertEquals(Point(200f, 80f), quad.bottomRight)
        assertEquals(Point(0f, 0f), quad.topLeft)
    }

    @Test
    fun scalesToAnotherSizeOfThePicture() {
        val quad = Quad.whole(100, 50).scaled(4f)
        assertEquals(Point(400f, 200f), quad.bottomRight)
    }

    @Test
    fun turnsAQuarterWithThePicture() {
        // A 200 x 100 picture turned to the right is 100 x 200
        val quad = Quad(Point(10f, 20f), Point(190f, 20f), Point(190f, 90f), Point(10f, 90f)).turnedRight(100)
        assertEquals(Point(10f, 10f), quad.topLeft)
        assertEquals(Point(80f, 10f), quad.topRight)
        assertEquals(Point(80f, 190f), quad.bottomRight)
        assertEquals(Point(10f, 190f), quad.bottomLeft)
    }
}
