package lib.editors.gbase.sources

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class ApaTest {

    private val spanish = Apa(Locale("es", "CO"))
    private val english = Apa(Locale.US)

    private fun book(authors: String, year: String = "2020", title: String = "El café", tag: String = "a") =
        Source(tag, SourceKind.BOOK, authors, year, title, publisher = "Norma")

    private fun Apa.shown(source: Source) = reference(source).joinToString("") { if (it.isItalic) "*${it.text}*" else it.text }

    @Test
    fun `people by their surnames, others by their whole name`() {
        assertEquals(listOf(Author("Pérez", "Ana María"), Author("Gómez", "Luis")), authorsOf("Pérez, Ana María; Gómez, Luis"))
        assertEquals(listOf(Author("Organización Mundial de la Salud", "")), authorsOf(" Organización Mundial de la Salud "))
        assertEquals(emptyList<Author>(), authorsOf(" ; "))
    }

    @Test
    fun `cited in the text`() {
        assertEquals("(Pérez, 2020)", spanish.citation(book("Pérez, Ana")))
        assertEquals("(Pérez y Gómez, 2020)", spanish.citation(book("Pérez, Ana; Gómez, Luis")))
        assertEquals("(Pérez & Gómez, 2020)", english.citation(book("Pérez, Ana; Gómez, Luis")))
        assertEquals("(Pérez et al., 2020)", spanish.citation(book("Pérez, Ana; Gómez, Luis; Ruiz, Eva")))
        assertEquals("(OMS, s. f.)", spanish.citation(book("OMS", year = "")))
        assertEquals("(OMS, n.d.)", english.citation(book("OMS", year = "")))
        assertEquals("(“Historia del café en”, 2020)", spanish.citation(book("", title = "Historia del café en Colombia")))
    }

    @Test
    fun `with its pages`() {
        assertEquals("(Pérez, 2020, p. 12)", spanish.citation(book("Pérez, Ana"), "12"))
        assertEquals("(Pérez, 2020, pp. 12-15)", spanish.citation(book("Pérez, Ana"), "12-15"))
    }

    @Test
    fun `books, articles and pages of the web`() {
        assertEquals("Pérez, A. M., y Gómez, L. (2020). *El café*. Norma.", spanish.shown(book("Pérez, Ana María; Gómez, Luis")))
        assertEquals("Pérez, A. M., & Gómez, L. (2020). *El café*. Norma.", english.shown(book("Pérez, Ana María; Gómez, Luis")))
        assertEquals(
            "Sartre, J.-P. (1950). Un artículo. *Revista de Letras*, *12*(3), 45-60. https://doi.org/x",
            spanish.shown(Source("b", SourceKind.ARTICLE, "Sartre, Jean-Paul", "1950", "Un artículo.", "Revista de Letras", "12", "3", "45-60", "", "https://doi.org/x"))
        )
        assertEquals(
            "OMS. (s. f.). *Agua limpia*. Salud para todos. https://who.int",
            spanish.shown(Source("c", SourceKind.SITE, "OMS", "", "Agua limpia", "Salud para todos", url = "https://who.int"))
        )
        // A site isn't named again when it wrote the page
        assertEquals("OMS. (2021). *Agua limpia*.", spanish.shown(Source("c", SourceKind.SITE, "OMS", "2021", "Agua limpia", "OMS")))
        assertEquals("*Agua limpia*. (2021). OMS.", spanish.shown(Source("c", SourceKind.SITE, "", "2021", "Agua limpia", "OMS")))
    }

    @Test
    fun `an article without its number or its pages`() {
        assertEquals("Paz, E. (2001). Un artículo. *Letras*, *12*.", spanish.shown(Source("b", SourceKind.ARTICLE, "Paz, Eva", "2001", "Un artículo", "Letras", "12")))
        assertEquals("Paz, E. (2001). Un artículo. *Letras*, 7-9.", spanish.shown(Source("b", SourceKind.ARTICLE, "Paz, Eva", "2001", "Un artículo", "Letras", pages = "7-9")))
    }

    @Test
    fun `in their order, those of the same year apart`() {
        val sources = listOf(
            book("Zea, Luis", tag = "z"), book("Pérez, Ana", title = "Otro", tag = "p2"), book("Pérez, Ana", title = "El agua", tag = "p1"),
            book("Pérez, Ana", "2019", tag = "p0"), book("Ávila, Eva", tag = "e")
        )
        val named = spanish.apart(sources)
        assertEquals(listOf("e", "p0", "p1", "p2", "z"), named.map { it.tag })
        assertEquals(listOf("2020", "2019", "2020a", "2020b", "2020"), named.map { it.year })
    }

    @Test
    fun `tags as Word gives them`() {
        assertEquals("Pér20", newTag(book("Pérez, Ana"), emptySet()))
        assertEquals("Pér201", newTag(book("Pérez, Ana"), setOf("Pér20")))
        assertEquals("Elc20", newTag(book(""), emptySet()))
    }
}
