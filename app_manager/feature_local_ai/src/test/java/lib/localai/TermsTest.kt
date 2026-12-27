package lib.localai

import lib.localai.text.Terms
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TermsTest {

    private fun assertSameRoot(vararg words: String) =
        assertEquals(words.joinToString { "$it: ${Terms.root(it)}" }, 1, words.map(Terms::root).toSet().size)

    @Test
    fun `Spanish words of a family have the same root`() {
        assertSameRoot("garantía", "garantías", "garantizar", "garantizado", "GARANTIA")
        assertSameRoot("pago", "pagos", "pagar", "pagado", "pagaron", "paga")
        assertSameRoot("contrato", "contratos", "contratar", "contratista")
        assertSameRoot("vence", "vencimiento", "vencer", "vencido")
        assertSameRoot("costo", "costos", "cuesta", "cuestan", "costar")
        assertSameRoot("reunión", "reuniones")
        assertSameRoot("duración", "dura", "duran", "durar")
        assertSameRoot("entrega", "entregar", "entregado", "entregas")
        assertSameRoot("vez", "veces")
        assertSameRoot("cierra", "cerrar", "cierre")
    }

    @Test
    fun `English words of a family have the same root`() {
        assertSameRoot("payment", "payments", "pay", "paying", "pays")
        assertSameRoot("delivery", "deliveries", "delivered", "deliver")
        assertSameRoot("warranty", "warranties")
        assertSameRoot("contract", "contracts", "contractor")
        assertSameRoot("agree", "agreed", "agreement")
        assertSameRoot("run", "runs", "running")
    }

    @Test
    fun `other words keep a root of their own`() {
        listOf("contrato" to "contraseña", "precio" to "prensa", "pago" to "página", "garantía" to "garaje", "mes" to "metro", "cost" to "coast").forEach { (one, other) ->
            assertNotEquals("$one and $other", Terms.root(one), Terms.root(other))
        }
    }

    @Test
    fun `the words of a text without the ones every text has`() {
        assertEquals(setOf("dura", "garantia"), Terms.words("¿Cuánto dura la garantía?").toSet())
        assertEquals(setOf("warranty", "last"), Terms.words("How long does the warranty last?").toSet())
        assertEquals(listOf("300", "ia", "10"), Terms.words("300, IA y 10%"))
        assertTrue(Terms.words("¿De qué es?").isEmpty())
    }
}
