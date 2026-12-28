package lib.editors.gbase.dictation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DictatedTest {

    private fun es(said: String, before: String = "") = text(Dictated("es").of(said, before))
    private fun en(said: String, before: String = "") = text(Dictated("en-US").of(said, before))
    private fun text(said: Dictated.Said) = (said as Dictated.Said.Text).text

    @Test
    fun `sentences begin with a capital letter and go after a space`() {
        assertEquals("Buenos días a todos", es("buenos días a todos"))
        assertEquals(" y a todas", es("y a todas", "Buenos días a todos"))
        assertEquals(" Hoy empezamos", es("hoy empezamos", "Buenos días."))
        assertEquals("Hoy empezamos", es("hoy empezamos", "Buenos días. "))
        assertEquals("hoy", es("hoy", "(").lowercase())
        assertEquals("(hoy", "(" + es("hoy", "Nos vemos ("))
        assertEquals(" Ñandú", es("ñandú", "¿Qué es?"))
    }

    @Test
    fun `signs said by their name`() {
        assertEquals("Hola, ¿cómo estás? Yo, bien.", es("hola coma abrir interrogación cómo estás cerrar interrogación yo coma bien punto"))
        assertEquals("Primero; segundo: tercero…", es("primero punto y coma segundo dos puntos tercero puntos suspensivos"))
        assertEquals("Dijo \"ven\" (dos veces).", es("dijo abrir comillas ven cerrar comillas abrir paréntesis dos veces cerrar paréntesis punto"))
        assertEquals("Hi, John. How are you? Fine!", en("hi comma John period how are you question mark fine exclamation mark"))
        assertEquals("Hi,", en("hi comma"))
        assertEquals(",", es("coma", "Hola"))
        assertEquals(". Sigue", es("punto sigue", "Hola"))
    }

    @Test
    fun `new lines and paragraphs`() {
        assertEquals("Querida Ana:\nGracias por todo.\nUn abrazo", es("querida Ana dos puntos nueva línea gracias por todo punto y aparte un abrazo"))
        assertEquals("Dear Ann,\nthanks".lowercase(), en("dear Ann comma new line thanks").lowercase())
        assertEquals("Uno. Dos", es("uno punto y seguido dos"))
        assertEquals("Fin.", es("fin punto final"))
        assertEquals("\nOtra", es("nuevo párrafo otra", "Hola."))
        assertEquals("Sin espacio", es("sin espacio", "Hola\n"))
    }

    @Test
    fun `the same words where they aren't signs`() {
        assertEquals("El punto de partida", es("el punto de partida"))
        assertEquals("Está en coma", es("está en coma"))
        assertEquals("A ese punto llegamos", es("a ese punto llegamos"))
        assertEquals("Los dos puntos altos", es("los dos puntos altos"))
        assertEquals("That period of time", en("that period of time"))
        assertEquals("The colon", en("the colon"))
        assertEquals("Un signo de interrogación", es("un signo de interrogación"))
    }

    @Test
    fun `orders are the whole of what is said`() {
        assertEquals(Dictated.Said.Undo, Dictated("es").of("borra eso", "Hola"))
        assertEquals(Dictated.Said.Undo, Dictated("en").of("Undo that", "Hola"))
        assertEquals(Dictated.Said.Stop, Dictated("es").of("Terminar dictado.", "Hola"))
        assertEquals(Dictated.Said.Stop, Dictated("en").of("stop dictation", "Hola"))
        assertEquals("Le dije borra eso ya", es("le dije borra eso ya"))
    }

    @Test
    fun `what the phone already wrote with its signs stays`() {
        assertEquals("Hola, ¿cómo estás?", es("Hola, ¿cómo estás?"))
        assertEquals("", es("  "))
        // Another language has only spaces and capitals
        assertEquals("Olá vírgula", text(Dictated("pt-BR").of("olá vírgula", "")))
    }

    @Test
    fun `cells keep what is said as it is`() {
        assertEquals("250", Dictated("es", isCell = true).let { text(it.of("250", "")) })
        assertEquals("Medellín", Dictated("es", isCell = true).let { text(it.of("medellín", "")) })
        assertEquals("=", Dictated("es", isCell = true).let { text(it.of("=", "")) })
        assertEquals("Medellín\n250", Dictated("es", isCell = true).let { text(it.of("medellín siguiente 250", "")) })
        assertEquals("Next to it", Dictated("en", isCell = true).let { text(it.of("next to it", "")) })
    }

    @Test
    fun `the language that the phone has for one`() {
        val has = listOf("en-US", "es-ES", "es-US", "pt-BR", "de-DE")
        assertEquals("es-US", DictationLanguages.best("es-CO", has))
        assertEquals("es-ES", DictationLanguages.best("es-ES", has))
        assertEquals("es-ES", DictationLanguages.best("es", listOf("en-US", "es-ES")))
        assertEquals("pt-BR", DictationLanguages.best("pt-PT", has))
        assertEquals("en-US", DictationLanguages.best("en-GB", has))
        assertNull(DictationLanguages.best("fr-FR", has))
        assertEquals("es-MX", DictationLanguages.best("es-419", listOf("es-ES", "es-MX")))
    }
}
