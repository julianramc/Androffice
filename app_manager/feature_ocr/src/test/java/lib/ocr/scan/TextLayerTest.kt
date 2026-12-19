package lib.ocr.scan

import lib.ocr.text.Box
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TextLayerTest {

    @Test
    fun placesALineWherePdfsCountFromTheBottom() {
        // A 1000 x 2000 px picture on a 500 x 1000 pt page: half the size
        val place = TextLayer.place(Box(100, 200, 500, 240), pictureWidth = 1000, pictureHeight = 2000, pageWidth = 500f, pageHeight = 1000f)!!
        assertEquals(50f, place.x, 0.01f)
        assertEquals(200f, place.width, 0.01f)
        // 40 px high is 20 pt; letters stand on a line a little above the box's bottom
        assertEquals(20f * TextLayer.FONT_PER_HEIGHT, place.fontSize, 0.01f)
        assertEquals(1000f - 120f + 20f * TextLayer.DESCENT, place.baseline, 0.01f)
    }

    @Test
    fun linesOutsideThePictureAreLeftOut() {
        assertNull(TextLayer.place(Box(1200, 10, 1300, 30), 1000, 1000, 100f, 100f))
        assertNull(TextLayer.place(Box(10, 10, 10, 30), 1000, 1000, 100f, 100f))
    }

    @Test
    fun aLineCutAtTheEdgeIsKeptInside() {
        val place = TextLayer.place(Box(-10, 0, 1010, 50), 1000, 1000, 100f, 100f)!!
        assertEquals(0f, place.x, 0.01f)
        assertEquals(100f, place.width, 0.01f)
    }

    @Test
    fun stretchesTheTextToTheWidthOfTheLine() {
        // A text 50 pt wide at size 10 must cover 100 pt
        assertEquals(200f, TextLayer.stretch(textWidthAtSize = 50f, lineWidth = 100f), 0.01f)
        assertEquals(100f, TextLayer.stretch(textWidthAtSize = 0f, lineWidth = 100f), 0.01f)
    }

    @Test
    fun aPageIsTheSizeOfTheScanAtItsResolution() {
        // A sheet photographed 1654 x 2339 px is A4 at 200 dpi: 595 x 842 pt
        val page = TextLayer.pageSize(1654, 2339)
        assertEquals(595f, page.first, 1f)
        assertEquals(842f, page.second, 1f)
        // Wide pages too
        val wide = TextLayer.pageSize(2339, 1654)
        assertEquals(842f, wide.first, 1f)
    }
}
