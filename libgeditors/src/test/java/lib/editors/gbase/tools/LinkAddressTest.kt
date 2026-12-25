package lib.editors.gbase.tools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LinkAddressTest {

    @Test
    fun completesWebAddresses() {
        assertEquals("https://example.com", LinkAddress.complete("example.com"))
        assertEquals("https://www.example.com/a?b=c#d", LinkAddress.complete("  www.example.com/a?b=c#d "))
        assertEquals("http://localhost:8080/a", LinkAddress.complete("localhost:8080/a"))
        assertEquals("http://example.com:8080", LinkAddress.complete("example.com:8080"))
        assertEquals("http://192.168.1.1", LinkAddress.complete("192.168.1.1"))
    }

    @Test
    fun keepsWholeAddresses() {
        assertEquals("http://example.com", LinkAddress.complete("http://example.com"))
        assertEquals("ftp://example.com/x", LinkAddress.complete("ftp://example.com/x"))
        assertEquals("mailto:a@example.com", LinkAddress.complete("mailto:a@example.com"))
    }

    @Test
    fun completesEmailsAndPhones() {
        assertEquals("mailto:a.b@example.com", LinkAddress.complete("a.b@example.com"))
        assertEquals("tel:+576041234567", LinkAddress.complete("+57 604 123 45 67"))
        assertEquals("a@example.com", LinkAddress.display("mailto:a@example.com"))
        assertEquals("+576041234567", LinkAddress.display("tel:+576041234567"))
        assertEquals("https://example.com", LinkAddress.display("https://example.com"))
    }

    @Test
    fun refusesOtherText() {
        for (text in listOf("", "   ", "hello", "two words.com x", "a@b", "12")) assertNull(text, LinkAddress.complete(text))
    }
}
