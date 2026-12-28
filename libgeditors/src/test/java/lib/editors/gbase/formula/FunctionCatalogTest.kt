package lib.editors.gbase.formula

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import lib.editors.base.engine.FunctionGroup
import lib.editors.base.engine.FunctionGroup.Function
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FunctionCatalogTest {

    private val catalog = FunctionCatalog(
        listOf(
            FunctionGroup("Mathematic", listOf(Function("SUMA", "SUM"), Function("SUMAR.SI", "SUMIF"), Function("ABS", "ABS"))),
            FunctionGroup("Statistical", listOf(Function("PROMEDIO", "AVERAGE"), Function("SUMAR.SI", "SUMIF"))),
            FunctionGroup("Logical", listOf(Function("SI", "IF")))
        ),
        FunctionHelp.parse(listOf("SUM|número1; …|Suma números.", "AVERAGE|número1; …|El promedio de números.", "IF|prueba; valor|Uno u otro."))
    )

    @Test
    fun `functions by how they begin, in both languages`() {
        assertEquals(listOf("SUMA", "SUMAR.SI"), catalog.starting("sum").map { it.name })
        assertEquals("the exact one first", "SI", catalog.starting("SI").first().name)
        assertEquals("by its English name", listOf("PROMEDIO"), catalog.starting("AVER").map { it.name })
        assertEquals(emptyList<String>(), catalog.starting("").map { it.name })
    }

    @Test
    fun `found by what they do`() {
        assertEquals(listOf("PROMEDIO"), catalog.search("promedio").map { it.name })
        assertEquals("without accents", listOf("PROMEDIO", "SUMA"), catalog.search("numeros").map { it.name })
        assertEquals("all, by name", listOf("ABS", "PROMEDIO", "SI", "SUMA", "SUMAR.SI"), catalog.search(" ").map { it.name })
        assertEquals("the names first", "SI", catalog.search("si").first().name)
    }

    @Test
    fun `of a group, and one by its name`() {
        assertEquals(listOf("Mathematic", "Statistical", "Logical"), catalog.groups)
        assertEquals(listOf("PROMEDIO", "SUMAR.SI"), catalog.inGroup("Statistical").map { it.name })
        assertEquals("SUM", catalog.of("suma")?.english)
        assertEquals("SUMA", catalog.of("Sum")?.name)
        assertEquals("Suma números.", catalog.of("SUM")?.help?.text)
        assertEquals(null, catalog.of("SUMAR.SI")?.help)
    }

    // The help in English and Spanish has the same functions, and arguments that can be read
    @Test
    fun `the help of both languages`() {
        fun items(folder: String): List<String> {
            val file = File("../libresources/src/main/res/$folder/functions.xml")
            val nodes = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file).getElementsByTagName("item")
            return (0 until nodes.length).map { nodes.item(it).textContent.replace("\\'", "'") }
        }
        val english = FunctionHelp.parse(items("values"))
        val spanish = FunctionHelp.parse(items("values-es"))
        assertTrue(english.size > 100)
        assertEquals(english.keys, spanish.keys)
        for ((name, help) in english) {
            val other = spanish.getValue(name)
            assertEquals(name, help.arguments(";").count { it == ';' }, other.arguments(";").count { it == ';' })
            assertEquals(name, help.arguments(";").count { it == '[' }, other.arguments(";").count { it == '[' })
            if (help.arguments(";").isNotEmpty()) assertNotNull(name, other.argumentAt(0, ";"))
            assertTrue(name, help.text.endsWith(".") && other.text.endsWith("."))
        }
        // As people look for them
        val functions = listOf(FunctionGroup("Mathematic", english.keys.map { Function(it, it) }))
        assertEquals("MOD", FunctionCatalog(functions, english).search("remainder").firstOrNull()?.name)
        assertEquals("MOD", FunctionCatalog(functions, spanish).search("resto").firstOrNull()?.name)
    }
}
