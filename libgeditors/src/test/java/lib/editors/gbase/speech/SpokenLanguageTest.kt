package lib.editors.gbase.speech

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SpokenLanguageTest {

    @Test
    fun `the language of a text`() {
        assertEquals("es", SpokenLanguage.of("El informe de la subestación se entregó en la fecha que pidió el cliente."))
        assertEquals("en", SpokenLanguage.of("The report on the substation was delivered on the date that the client asked for."))
        assertEquals("pt", SpokenLanguage.of("O relatório da subestação não foi entregue na data que o cliente pediu, mas está em dia."))
        assertEquals("fr", SpokenLanguage.of("Le rapport sur la station est arrivé dans les délais que le client avait demandés pour le projet."))
        assertEquals("de", SpokenLanguage.of("Der Bericht über die Station ist nicht an dem Tag gekommen, den der Kunde mit uns vereinbart hat."))
        assertEquals("it", SpokenLanguage.of("Il rapporto della stazione non è arrivato nella data che il cliente ha chiesto per il progetto."))
    }

    @Test
    fun `by its letters`() {
        assertEquals("ru", SpokenLanguage.of("Привет, как дела"))
        assertEquals("zh", SpokenLanguage.of("你好世界"))
        assertEquals("ja", SpokenLanguage.of("こんにちは世界"))
        assertEquals("ko", SpokenLanguage.of("안녕하세요"))
        assertEquals("el", SpokenLanguage.of("Καλημέρα κόσμε"))
        assertEquals("ar", SpokenLanguage.of("مرحبا بالعالم"))
        assertEquals("he", SpokenLanguage.of("שלום עולם"))
    }

    @Test
    fun `too little to tell`() {
        assertNull(SpokenLanguage.of("Total 2026"))
        assertNull(SpokenLanguage.of(""))
        assertNull(SpokenLanguage.of("OK the"))
    }

    @Test
    fun `sure enough to change the voice in the middle`() {
        assertEquals("en", SpokenLanguage.of("The report on the substation was delivered on the date that the client asked for.", sure = true))
        assertEquals("es", SpokenLanguage.of("El informe de la subestación se entregó en la fecha que pidió el cliente.", sure = true))
        assertNull(SpokenLanguage.of("Se de que no va a", sure = true))
        assertNull(SpokenLanguage.of("the end is near", sure = true))
    }

    @Test
    fun `short Spanish text with its own signs`() = assertEquals("es", SpokenLanguage.of("¿Dónde está el año?"))
}
