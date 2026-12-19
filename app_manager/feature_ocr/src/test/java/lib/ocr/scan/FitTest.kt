package lib.ocr.scan

import org.junit.Assert.assertEquals
import org.junit.Test

class FitTest {

    @Test
    fun aWidePictureFillsTheWidthAndIsCentered() {
        val fit = Fit.of(pictureWidth = 400, pictureHeight = 200, viewWidth = 200f, viewHeight = 200f)
        assertEquals(0.5f, fit.scale, 0.0001f)
        assertEquals(0f, fit.left, 0.0001f)
        assertEquals(50f, fit.top, 0.0001f)
    }

    @Test
    fun goesFromTheViewToThePictureAndBack() {
        val fit = Fit.of(pictureWidth = 1000, pictureHeight = 2000, viewWidth = 300f, viewHeight = 300f)
        val onPicture = fit.toPicture(Point(150f, 150f))
        assertEquals(500f, onPicture.x, 0.01f)
        assertEquals(1000f, onPicture.y, 0.01f)
        val back = fit.toView(onPicture)
        assertEquals(150f, back.x, 0.01f)
        assertEquals(150f, back.y, 0.01f)
    }
}
