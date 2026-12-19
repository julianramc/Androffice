package lib.pdftools.sign

import org.junit.Assert.assertEquals
import org.junit.Test

class SignatureBoxTest {

    private fun assertMatrix(expected: List<Float>, actual: Placement) =
        expected.zip(actual.values).forEach { (e, a) -> assertEquals("$actual", e, a, 0.01f) }

    @Test
    fun onAStraightPageTheBoxIsCountedFromTheBottom() {
        val box = SignatureBox(left = 0.5f, top = 0.25f, width = 0.25f, height = 0.1f)
        // The picture fills the box: 150 x 80 points, its bottom left at (300, 520)
        assertMatrix(listOf(150f, 0f, 0f, 80f, 300f, 520f), box.placement(PageFrame(0f, 0f, 600f, 800f, rotation = 0)))
    }

    @Test
    fun theCropBoxMovesIt() {
        val box = SignatureBox(0f, 0f, 1f, 1f)
        assertMatrix(listOf(100f, 0f, 0f, 200f, 10f, 20f), box.placement(PageFrame(10f, 20f, 100f, 200f, rotation = 0)))
    }

    @Test
    fun onATurnedPageItIsTurnedToo() {
        // A 600 x 800 page shown turned to the right is 800 wide and 600 high
        val box = SignatureBox(left = 0f, top = 0f, width = 0.5f, height = 0.5f)
        val placement = box.placement(PageFrame(0f, 0f, 600f, 800f, rotation = 90))
        // The picture's bottom left is shown at the box's bottom left: (u 0, v 0.5) is x = 300, y = 0
        // Its width goes up the page (400 points), its height to the left (300 points)
        assertMatrix(listOf(0f, 400f, -300f, 0f, 300f, 0f), placement)
    }

    @Test
    fun upsideDownAndTurnedLeft() {
        val box = SignatureBox(0f, 0f, 1f, 1f)
        assertMatrix(listOf(-100f, 0f, 0f, -200f, 100f, 200f), box.placement(PageFrame(0f, 0f, 100f, 200f, rotation = 180)))
        assertMatrix(listOf(0f, -200f, 100f, 0f, 0f, 200f), box.placement(PageFrame(0f, 0f, 100f, 200f, rotation = 270)))
    }

    @Test
    fun theShownSizeOfATurnedPageIsTurned() {
        assertEquals(800f to 600f, PageFrame(0f, 0f, 600f, 800f, rotation = 90).shownSize)
        assertEquals(600f to 800f, PageFrame(0f, 0f, 600f, 800f, rotation = -360).shownSize)
    }

    @Test
    fun aNewBoxIsAtTheBottomRightWithTheSignaturesShape() {
        // A signature 3 times as wide as high, on a page shown 600 x 800
        val box = SignatureBox.initial(signatureAspect = 3f, pageWidth = 600f, pageHeight = 800f)
        assertEquals(0.35f, box.width, 0.001f)
        assertEquals(0.35f * 600f / 3f / 800f, box.height, 0.001f)
        assertEquals(1f - 0.05f, box.left + box.width, 0.001f)
    }

    @Test
    fun movingStaysOnThePage() {
        val box = SignatureBox(0.8f, 0.9f, 0.3f, 0.2f).moved(0.5f, 0.5f)
        assertEquals(0.7f, box.left, 0.001f)
        assertEquals(0.8f, box.top, 0.001f)
    }

    @Test
    fun resizingKeepsTheShape() {
        val box = SignatureBox(0.1f, 0.1f, 0.2f, 0.1f).resized(0.2f)
        assertEquals(0.4f, box.width, 0.001f)
        assertEquals(0.2f, box.height, 0.001f)
        // Never smaller than a little, nor bigger than the page
        val small = SignatureBox(0.1f, 0.1f, 0.2f, 0.1f).resized(-1f)
        assertEquals(SignatureBox.MIN_WIDTH, small.width, 0.001f)
        val big = SignatureBox(0.5f, 0.1f, 0.2f, 0.1f).resized(5f)
        assertEquals(0.5f, big.width, 0.001f)
    }

    @Test
    fun theInkIsCutToWhatWasDrawn() {
        val bounds = Ink.bounds(listOf(listOf(10f to 20f, 30f to 25f), listOf(5f to 40f)), padding = 2f, width = 100, height = 50)!!
        assertEquals(Bounds(3f, 18f, 32f, 42f), bounds)
        assertEquals(null, Ink.bounds(emptyList(), 2f, 100, 50))
        // Not outside the pad
        assertEquals(Bounds(0f, 0f, 100f, 50f), Ink.bounds(listOf(listOf(0f to 0f, 100f to 50f)), 5f, 100, 50))
    }
}
