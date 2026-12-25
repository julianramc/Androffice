package lib.editors.gbase.speech

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VoicesTest {

    private val voices = listOf(
        Voices.Voice("es-cloud", "es", "CO", 500, needsNetwork = true),
        Voices.Voice("es-us-a", "es", "US", 400),
        Voices.Voice("es-us-b", "spa", "USA", 300),
        Voices.Voice("es-es", "es", "ES", 400),
        Voices.Voice("es-co-missing", "es", "CO", 500, installed = false),
        Voices.Voice("en-us", "en", "US", 400)
    )

    @Test
    fun `only voices on the phone, the better ones first`() =
        assertEquals(listOf("es-es", "es-us-a", "es-us-b"), Voices.of(voices, "es", "").map { it.name })

    @Test
    fun `the country's first`() {
        assertEquals("es-us-a", Voices.choose(voices, "es", "US", null)?.name)
        assertEquals("es-es", Voices.choose(voices, "es", "ES", null)?.name)
        // Latin America's before Spain's for its countries
        assertEquals("es-us-a", Voices.choose(voices, "es", "CO", null)?.name)
    }

    @Test
    fun `the one chosen before`() {
        assertEquals("es-us-b", Voices.choose(voices, "es", "CO", "es-us-b")?.name)
        assertEquals("es-us-a", Voices.choose(voices, "es", "CO", "gone")?.name)
        // Not one of another language
        assertEquals("en-us", Voices.choose(voices, "en", "CO", "es-us-b")?.name)
    }

    @Test
    fun `none for the language`() = assertNull(Voices.choose(voices, "fr", "CO", null))
}
