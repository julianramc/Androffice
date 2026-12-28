package lib.localai

import lib.localai.model.PhoneMemory
import lib.localai.model.PhoneMemory.Fit
import org.junit.Assert.assertEquals
import org.junit.Test

class PhoneMemoryTest {

    private fun phone(total: Double, free: Double = total / 2) = PhoneMemory((total * (1L shl 30)).toLong(), (free * (1L shl 30)).toLong())

    private val light = 4 to 546_660_344L
    private val standard = 6 to 1_598_556_720L

    @Test
    fun `the memory it's sold with`() {
        assertEquals(listOf(4, 6, 8, 12, 16), listOf(3.6, 5.5, 7.4, 11.1, 14.9).map { phone(it).gigabytes })
        assertEquals(0.75f, phone(8.0, 2.0).used, 0.001f)
    }

    @Test
    fun `which models fit`() {
        fun fits(total: Double) = listOf(light, standard).map { (gb, size) -> phone(total).fit(gb, size) }
        assertEquals(listOf(Fit.GOOD, Fit.GOOD), fits(11.1))
        assertEquals(listOf(Fit.GOOD, Fit.TIGHT), fits(3.6))
        assertEquals(listOf(Fit.TIGHT, Fit.TIGHT), fits(2.8))
        assertEquals(listOf(Fit.TIGHT, Fit.TOO_LARGE), fits(1.8))
    }

    @Test
    fun `the one to begin with`() {
        val needs = listOf(light, standard)
        assertEquals(listOf(1, 0, 0), listOf(11.1, 3.6, 1.8).map { phone(it).best(needs) })
    }
}
