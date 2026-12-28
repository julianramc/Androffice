package lib.pdftools

import org.junit.Assert.assertEquals
import org.junit.Test

class PicturePlacementTest {

    // Where a corner of the picture ends up: its lower left is (0, 0), its upper right (1, 1)
    private fun PicturePlacement.at(x: Int, y: Int) = Pair(a * x + c * y + e, b * x + d * y + f)

    private fun assertAt(expected: Pair<Float, Float>, actual: Pair<Float, Float>) {
        assertEquals(expected.first, actual.first, 0.01f)
        assertEquals(expected.second, actual.second, 0.01f)
    }

    @Test
    fun `a wide picture lies on a wide page, in the middle`() {
        val place = PicturePlacement.of(2000, 1000, 0)
        assertEquals(842f, place.paperWidth, 0.5f)
        assertEquals(595f, place.paperHeight, 0.5f)
        assertAt(24f to 99.17f, place.at(0, 0))
        assertAt(place.paperWidth - 24f to place.paperHeight - 99.17f, place.at(1, 1))
    }

    @Test
    fun `turned to the right it stands`() {
        val place = PicturePlacement.of(2000, 1000, 90)
        assertEquals(595f, place.paperWidth, 0.5f)
        assertEquals(842f, place.paperHeight, 0.5f)
        // Its upper left corner is now the upper right one, and its lower left the upper left
        val (right, top) = place.at(0, 1)
        val (left, sameTop) = place.at(0, 0)
        assertEquals(top, sameTop, 0.01f)
        assertEquals(place.paperWidth, left + right, 0.01f)
        assertEquals(true, right > left && top > place.paperHeight / 2)
    }

    @Test
    fun `upside down and to the left`() {
        val down = PicturePlacement.of(1000, 2000, 180)
        assertAt(down.paperWidth - down.at(1, 1).first to down.paperHeight - down.at(1, 1).second, down.at(0, 0))
        assertEquals(true, down.at(0, 0).first > down.at(1, 1).first && down.at(0, 0).second > down.at(1, 1).second)
        val left = PicturePlacement.of(2000, 1000, 270)
        // Its upper right corner is now the upper left one
        assertEquals(true, left.at(1, 1).first < left.paperWidth / 2 && left.at(1, 1).second > left.paperHeight / 2)
    }

    @Test
    fun `turns add up`() {
        assertEquals(PicturePlacement.of(300, 200, 90), PicturePlacement.of(300, 200, 450))
        assertEquals(PicturePlacement.of(300, 200, 270), PicturePlacement.of(300, 200, -90))
    }
}
