package lib.pdftools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QualityTest {

    private val a4 = 842f

    @Test
    fun `pictures get as many pixels as their paper needs`() {
        assertEquals(2338, Quality.BALANCED.maxPixels(a4))
        assertEquals(1637, Quality.LIGHT.maxPixels(a4))
        // A poster needs more, and a stamp isn't made worse than A4
        assertEquals(4677, Quality.BALANCED.maxPixels(2 * a4))
        assertEquals(2338, Quality.BALANCED.maxPixels(100f))
    }

    @Test
    fun `the original isn't touched`() {
        assertEquals(Int.MAX_VALUE, Quality.ORIGINAL.maxPixels(a4))
        assertFalse(Quality.ORIGINAL.isTooMuch(20_000, 20_000, 500_000_000, a4))
    }

    @Test
    fun `balanced only makes smaller what no paper shows`() {
        // A scan at 300 dpi stays as it is, a photo of 12 megapixels doesn't
        assertFalse(Quality.BALANCED.isTooMuch(2480, 3508, 3_000_000, a4))
        assertTrue(Quality.BALANCED.isTooMuch(4000, 3000, 5_000_000, a4))
    }

    @Test
    fun `light also makes smaller what takes many bytes`() {
        assertTrue(Quality.LIGHT.isTooMuch(2480, 3508, 3_000_000, a4))
        assertTrue(Quality.LIGHT.isTooMuch(1000, 1000, 400_000, a4))
        assertFalse(Quality.LIGHT.isTooMuch(1000, 1000, 100_000, a4))
    }

    @Test
    fun `a new picture has to be worth it`() {
        assertTrue(Quality.isWorthIt(before = 100_000, after = 50_000))
        assertFalse(Quality.isWorthIt(before = 100_000, after = 95_000))
    }

    @Test
    fun `a picture is read at a fraction of its size, never below what is needed`() {
        assertEquals(1, Quality.sample(3000, 2338))
        assertEquals(1, Quality.sample(4675, 2338))
        assertEquals(2, Quality.sample(4676, 2338))
        assertEquals(4, Quality.sample(12000, 2338))
        assertEquals(1, Quality.sample(100, Int.MAX_VALUE))
    }

    @Test
    fun `it tells how much less a file takes, when it's worth telling`() {
        assertEquals(60, Quality.saving(1000, 400))
        assertEquals(99, Quality.saving(1_000_000, 1))
        assertNull(Quality.saving(1000, 980))
        assertNull(Quality.saving(1000, 1200))
        assertNull(Quality.saving(0, 10))
    }
}
