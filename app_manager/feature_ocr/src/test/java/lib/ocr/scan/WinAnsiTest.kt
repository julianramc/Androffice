package lib.ocr.scan

import org.junit.Assert.assertEquals
import org.junit.Test

class WinAnsiTest {

    @Test
    fun keepsSpanishAndCommonSigns() {
        assertEquals("Año número 5 — señor €20 «sí»", WinAnsi.clean("Año número 5 — señor €20 «sí»"))
    }

    @Test
    fun replacesWhatTheFontCantWrite() {
        assertEquals("a ? b", WinAnsi.clean("a ✓ b"))
        assertEquals("x?y", WinAnsi.clean("x\u4E2Dy"))
        // Tabs and controls become spaces
        assertEquals("a b", WinAnsi.clean("a\tb"))
    }

    @Test
    fun decomposedAccentsAreJoined() {
        assertEquals("canción", WinAnsi.clean("cancio\u0301n"))
    }
}
