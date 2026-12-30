package lib.editors.gbase.nav

import org.junit.Assert.assertEquals
import org.junit.Test

class ReadingTimeTest {

    @Test
    fun `whole minutes at 200 words each, and no less than one`() {
        assertEquals(0, readingMinutes(0))
        assertEquals(1, readingMinutes(1))
        assertEquals(1, readingMinutes(200))
        assertEquals(2, readingMinutes(201))
        assertEquals(50, readingMinutes(10_000))
    }

    @Test
    fun `words that weren't counted take no time`() = assertEquals(0, readingMinutes(-1))
}
