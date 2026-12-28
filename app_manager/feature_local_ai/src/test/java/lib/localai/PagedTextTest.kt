package lib.localai

import lib.localai.text.Citation
import lib.localai.text.Citations
import lib.localai.text.PagedText
import org.junit.Assert.assertEquals
import org.junit.Test

class PagedTextTest {

    private val lease = PagedText.of(
        "Contract of lease between Ana Pérez and Luis Gómez.\nThe flat is in Bello.\n\u000CThe rent is 1.200.000 pesos each month. It's paid the first five days.\n" +
            "\u000C\u000CThe tenant leaves a deposit of one month. Pets aren't allowed in the flat."
    )

    @Test
    fun `knows the page of each part`() {
        assertEquals(4, lease.pages)
        assertEquals(1, lease.pageAt(0))
        assertEquals(2, lease.pageAt(lease.text.indexOf("The rent")))
        assertEquals(4, lease.pageAt(lease.text.indexOf("deposit")))
        assertEquals("", lease.page(3))
        assertEquals("one\ntwo", PagedText.of("one\n\u000Ctwo").text)
    }

    @Test
    fun `an answer tells where it comes from`() {
        assertEquals(
            listOf(Citation(2, "The rent is 1.200.000 pesos each month."), Citation(4, "Pets aren't allowed in the flat.")),
            Citations.of("Pets are not allowed in this flat. The rent is 1.200.000 pesos a month.", lease)
        )
    }

    @Test
    fun `nothing is cited for what the document doesn't tell`() {
        assertEquals(emptyList<Citation>(), Citations.of("The document doesn't tell it.", lease))
        assertEquals(emptyList<Citation>(), Citations.of("The electricity company sends its bills on Tuesdays.", lease))
        assertEquals(emptyList<Citation>(), Citations.of("The rent is 1.200.000 pesos each month.", PagedText.of("The rent is 1.200.000 pesos each month.")))
    }
}
