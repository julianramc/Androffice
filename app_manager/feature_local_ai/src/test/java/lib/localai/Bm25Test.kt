package lib.localai

import lib.localai.text.Bm25
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Bm25Test {

    private fun best(question: String, vararg texts: String): String =
        texts[Bm25.scores(question, texts.toList()).let { scores -> scores.indices.maxBy { scores[it] } }]

    @Test
    fun `nothing in common is nothing`() {
        assertEquals(listOf(0.0, 0.0), Bm25.scores("elefante", listOf("casa", "perro")))
        assertEquals(emptyList<Double>(), Bm25.scores("elefante", emptyList()))
        assertEquals(listOf(0.0), Bm25.scores("¿de qué?", listOf("casa")))
    }

    @Test
    fun `a rare word counts more than a common one`() {
        val common = "El contrato y las partes del contrato."
        val rare = "La penalidad es de 300."
        assertEquals(rare, best("¿Qué penalidad tiene el contrato?", common, "El contrato es anual.", "Este contrato se renueva.", rare))
    }

    @Test
    fun `a word that comes more often counts more, but not without an end`() {
        val scores = Bm25.scores("garantía", listOf("garantía " + "x ".repeat(20), "garantía garantía " + "x ".repeat(19), "garantía ".repeat(21)))
        assertTrue(scores[0] < scores[1] && scores[1] < scores[2])
        assertTrue(scores[2] < scores[0] * 4)
    }

    @Test
    fun `the same word in a shorter text counts more`() {
        val scores = Bm25.scores("garantía", listOf("La garantía dura dos años", "La garantía " + "relleno distinto aquí ".repeat(30)))
        assertTrue(scores[0] > scores[1])
    }

    @Test
    fun `another form of a word is found, the same form counts more`() {
        val scores = Bm25.scores("¿Cuándo vence?", listOf("El vencimiento es en marzo", "Vence en marzo", "Otra cosa en marzo"))
        assertTrue(scores[1] > scores[0] && scores[0] > 0 && scores[2] == 0.0)
    }

    // What the words counted alone got wrong
    @Test
    fun `questions about a contract find their clause`() {
        val clauses = listOf(
            "PRIMERA. Objeto. El arrendador entrega al arrendatario el apartamento 402 del edificio, y el arrendatario declara recibirlo en buen estado.",
            "SEGUNDA. Canon. El arrendatario pagará al arrendador un canon de 1.850.000 pesos cada mes, dentro de los cinco primeros días.",
            "TERCERA. Duración. El contrato dura doce meses desde el 1 de febrero de 2027 y se prorroga por periodos iguales.",
            "CUARTA. Mora. Si el arrendatario se atrasa, pagará intereses del 1,5 % por cada mes, sin que el arrendador tenga que requerirlo.",
            "QUINTA. Reparaciones. Las que necesite el apartamento por el uso las paga el arrendatario; las demás, el arrendador.",
            "SEXTA. Terminación. Cualquiera de las partes puede terminar el contrato con un aviso escrito tres meses antes.",
            "SÉPTIMA. Mascotas. No se permiten animales en el apartamento sin permiso escrito del arrendador."
        )
        mapOf(
            "¿Cuántos pesos debo pagar cada mes?" to 1,
            "¿Cuánto tiempo durará el contrato?" to 2,
            "¿Qué pasa si me atraso con el pago?" to 3,
            "¿Quién paga una reparación?" to 4,
            "¿Con cuánta anticipación aviso para terminarlo?" to 5,
            "¿Puedo tener una mascota?" to 6
        ).forEach { (question, clause) -> assertEquals(question, clauses[clause], best(question, *clauses.toTypedArray())) }
    }
}
