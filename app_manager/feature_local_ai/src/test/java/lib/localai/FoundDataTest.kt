package lib.localai

import lib.localai.text.DataKind
import lib.localai.text.FoundData
import lib.localai.text.FoundFact
import lib.localai.text.PagedText
import org.junit.Assert.assertEquals
import org.junit.Test

class FoundDataTest {

    private val names = listOf("Vendedor", "Número", "Fecha", "Subtotal", "Total", "Vence")

    @Test
    fun `tells invoices and contracts by their words`() {
        assertEquals(DataKind.INVOICE, DataKind.of("FACTURA de venta No. 12\nNIT 900.1\nSubtotal 100\nIVA 19\nTotal 119"))
        assertEquals(DataKind.CONTRACT, DataKind.of("Contrato de arrendamiento. CLÁUSULA primera: las partes..."))
        assertEquals(DataKind.OTHER, DataKind.of("Querida Ana: te escribo para contarte del viaje."))
        // "privativa" has "iva" in it
        assertEquals(DataKind.OTHER, DataKind.of("Una zona privativa y otra privativa"))
    }

    @Test
    fun `reads the lines of an answer`() {
        val answer = "Aquí están los datos:\n- **Vendedor**: Cables del Norte S.A.S.\n2. numero: FV-0012\nFecha: -\n| Subtotal | 1.000.000 |\nTotal: \"1.190.000\"\nVence: no se indica.\nOtro: x\nTotal: 5"
        assertEquals(mapOf("Vendedor" to "Cables del Norte S.A.S.", "Número" to "FV-0012", "Subtotal" to "1.000.000", "Total" to "1.190.000"), FoundData.values(answer, names))
    }

    @Test
    fun `each fact with the page that has it, or none if the document doesn't`() {
        val document = PagedText.of("Cables del  Norte S.A.S.\nFactura FV-0012\n\u000CFecha: 5 de marzo de 2026\nTotal $ 1,190,000.00\n\u000CEntrega en la calle 10, Medellín, a nombre de Rosa Díaz")
        val values = mapOf("Total" to "1.190.000", "Vendedor" to "cables del norte s.a.s.", "Número" to "FV-0013", "Fecha" to "5/03/2026", "Vence" to "Rosa Díaz, Medellin")
        assertEquals(
            listOf(FoundFact("Vendedor", "cables del norte s.a.s.", 1), FoundFact("Número", "FV-0013", null), FoundFact("Fecha", "5/03/2026", null), FoundFact("Total", "1.190.000", 2), FoundFact("Vence", "Rosa Díaz, Medellin", 3)),
            FoundData.located(values, names, document)
        )
    }
}
