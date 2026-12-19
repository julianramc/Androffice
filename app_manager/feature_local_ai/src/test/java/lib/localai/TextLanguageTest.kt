package lib.localai

import lib.localai.text.TextLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TextLanguageTest {

    @Test
    fun `common languages are recognized by their small words`() {
        assertEquals("Spanish", TextLanguage.of("Ayer nosotros fuimos a la reunion y habian muchas personas esperando aser el pago."))
        assertEquals("English", TextLanguage.of("Yesterday we went to the meeting and there were many people waiting for it."))
        assertEquals("French", TextLanguage.of("Hier nous sommes allés à la réunion et il y avait des gens dans le couloir."))
        assertEquals("Portuguese", TextLanguage.of("Ontem fomos à reunião e não havia uma sala para os clientes."))
        assertEquals("German", TextLanguage.of("Gestern waren wir in der Sitzung und es gab nicht genug Platz für die Kunden."))
        assertEquals("Italian", TextLanguage.of("Ieri siamo andati alla riunione e non c'era posto per gli ospiti della ditta."))
    }

    @Test
    fun `it's unknown without them`() {
        assertNull(TextLanguage.of("昨日は会議に行きました。"))
        assertNull(TextLanguage.of("850 x 20"))
    }
}
