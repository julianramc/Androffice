package lib.search

import org.junit.Assert.assertEquals
import org.junit.Test

class FoldingTest {

    @Test
    fun ignoresCaseAndAccents() {
        assertEquals("canon de arrendamiento numero 5", Folding.fold("Canon de ARRENDAMIENTO número 5"))
        assertEquals("pinata nino", Folding.fold("Piñata NIÑO"))
    }

    @Test
    fun keepsTheLengthSoPlacesMatchTheText() {
        val text = "Él dijo: «Ñandú» y 'Über'"
        assertEquals(text.length, Folding.fold(text).length)
        val decomposed = "cancio\u0301n"
        assertEquals(decomposed.length, Folding.fold(decomposed).length)
    }
}
