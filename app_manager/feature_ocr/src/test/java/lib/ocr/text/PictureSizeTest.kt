package lib.ocr.text

import org.junit.Assert.assertEquals
import org.junit.Test

class PictureSizeTest {

    @Test
    fun `a page is drawn at 300 dpi`() {
        // A4 in points: 595 x 842
        assertEquals(PictureSize(2479, 3508), PictureSize.ofPage(595f, 842f))
    }

    @Test
    fun `a big page is drawn smaller`() {
        // A0: 2384 x 3370 points
        val size = PictureSize.ofPage(2384f, 3370f)
        assertEquals(PictureSize.MAX_SIDE, size.height)
        assertEquals(2829, size.width)
    }

    @Test
    fun `a broken page is drawn as a page of one point`() {
        assertEquals(PictureSize(4, 4), PictureSize.ofPage(0f, -3f))
    }

    @Test
    fun `big photos are read at a quarter, a half, or whole`() {
        assertEquals(1, PictureSize.sampling(3000, 4000))
        assertEquals(2, PictureSize.sampling(6000, 8000))
        assertEquals(4, PictureSize.sampling(9000, 12000))
        assertEquals(1, PictureSize.sampling(0, 0))
    }
}
