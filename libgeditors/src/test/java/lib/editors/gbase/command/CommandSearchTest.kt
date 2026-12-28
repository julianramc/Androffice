package lib.editors.gbase.command

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CommandSearchTest {

    private val commands = listOf(
        Command("Insertar tabla", "Insertar", "cuadro grilla filas columnas"),
        Command("Configurar página", "Diseño", "margen márgenes tamaño carta a4 horizontal orientación"),
        Command("Color de las páginas", "Ver", "modo noche oscuro sepia"),
        Command("Inmovilizar paneles", "Datos", "congelar fijar"),
        Command("Traducir", "IA", ""),
        Command("Firmar", "PDF", "firma signature"),
        Command("Tabla dinámica", "Datos", "pivote resumen")
    )

    private fun found(query: String) = searchCommands(query, commands).map { it.label }

    @Test
    fun `what begins with the words comes first`() {
        assertEquals(listOf("Tabla dinámica", "Insertar tabla"), found("tabla"))
        assertEquals("Insertar tabla", found("inser").first())
        assertEquals("Insertar tabla", found("ins tab").first())
    }

    @Test
    fun `other names for the same thing find it too`() {
        assertEquals(listOf("Configurar página"), found("margen"))
        assertEquals(listOf("Inmovilizar paneles"), found("congelar"))
        assertEquals(listOf("Color de las páginas"), found("modo noche"))
        assertEquals(listOf("Firmar"), found("firma"))
    }

    @Test
    fun `accents, capitals and small mistakes don't matter`() {
        assertEquals("Configurar página", found("PAGINA").first())
        assertEquals("Traducir", found("tradusir").first())
        assertEquals("Inmovilizar paneles", found("inmobilizar").first())
    }

    @Test
    fun `short words have no mistakes to forgive`() {
        assertTrue(found("xyz").isEmpty())
        assertTrue(found("fir ma").isEmpty())
    }

    @Test
    fun `without words, the ones used last and then the others in their order`() {
        assertEquals(listOf("Firmar", "Traducir", "Insertar tabla"), searchCommands("", commands, recent = listOf("Firmar", "Traducir")).take(3).map { it.label })
        assertEquals(commands.size, searchCommands("  ", commands, recent = listOf("Firmar", "Gone")).size)
    }

    @Test
    fun `what was used last is before others that fit as well`() {
        assertEquals("Insertar tabla", searchCommands("tabla", commands, recent = listOf("Insertar tabla")).first().label)
    }

    @Test
    fun `the same command from two menus is there once`() {
        val twice = commands + Command("Traducir", "Archivo", "")
        assertEquals(1, searchCommands("traducir", twice).size)
    }
}
