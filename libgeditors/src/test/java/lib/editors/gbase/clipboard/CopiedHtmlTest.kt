package lib.editors.gbase.clipboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CopiedHtmlTest {

    private val picture = """<p>a<img width="4" src="eo-image:photo &amp; me.png"/>b</p>"""

    @Test
    fun `pictures go along as data`() {
        val asked = mutableListOf<Pair<String, Int>>()
        val html = embedPictures(picture, 1000) { name, bytes ->
            asked += name to bytes
            EmbeddedPicture("image/png", byteArrayOf(1, 2, 3))
        }
        assertEquals("""<p>a<img width="4" src="data:image/png;base64,AQID"/>b</p>""", html)
        assertEquals("photo & me.png", asked.single().first)
        // Base64 takes a third more, and what is there already counts
        assertTrue(asked.single().second in 600..700)
    }

    @Test
    fun `what doesn't fit is left out`() {
        assertEquals("<p>ab</p>", embedPictures(picture, 1000) { _, _ -> null })
        assertEquals("<p>ab</p>", embedPictures(picture, 100) { _, _ -> EmbeddedPicture("image/png", ByteArray(500)) })
        assertEquals("<p>a</p>", embedPictures("<p>a</p>", 1000) { _, _ -> error("no picture") })
    }

    @Test
    fun `pictures share the room`() {
        val html = """<img src="eo-image:1.png"><img src="eo-image:2.png">"""
        val rooms = mutableListOf<Int>()
        embedPictures(html, 3000) { _, bytes -> rooms += bytes; EmbeddedPicture("image/png", ByteArray(bytes)) }
        assertEquals(2, rooms.size)
        assertTrue(rooms[1] >= rooms[0])
        assertTrue(rooms.sum() * 4 / 3 <= 3000)
    }

    @Test
    fun `the same picture twice is read once`() {
        var reads = 0
        val html = embedPictures("""<img src="eo-image:1.png"><img src="eo-image:1.png">""", 3000) { _, _ -> reads++; EmbeddedPicture("image/png", byteArrayOf(1)) }
        assertEquals(1, reads)
        assertEquals(2, html.split("data:image/png").size - 1)
    }

    @Test
    fun `without its pictures`() {
        assertEquals("<p>ab</p><b>c</b>", withoutPictures("""<p>a<img alt="x" src="data:image/png;base64,AQID">b</p><IMG src='y.png'/><b>c</b>"""))
        assertEquals("<image>a</image>", withoutPictures("<image>a</image>"))
    }

    @Test
    fun `how it goes to the clipboard`() {
        assertEquals(listOf(ClipForm("ab", "<b>ab</b>"), ClipForm("ab", null)), clipForms("ab", "<b>ab</b>"))
        assertEquals(listOf(ClipForm("ab", null)), clipForms("ab", ""))
        // Too long with its format, or by itself
        val long = "x".repeat(CLIP_ROOM - 10)
        assertEquals(listOf(ClipForm(long, null)), clipForms(long, "<b>$long</b>"))
        val forms = clipForms("y".repeat(CLIP_ROOM * 2), "")
        assertEquals(CLIP_ROOM, forms.single().text.length)
        assertTrue(forms.single().cut)
        assertFalse(clipForms("ab", "").single().cut)
        // Not through a character of two halves
        assertEquals(CLIP_ROOM - 1, clipForms("y".repeat(CLIP_ROOM - 1) + "\uD83D\uDE00 more", "").single().text.length)
    }

    @Test
    fun `styled text of other apps`() {
        assertNull(usefulHtml(null))
        assertNull(usefulHtml("  "))
        assertEquals("<b>a</b>", usefulHtml("<b>a</b>"))
        // Text an app only wrapped: no format to paste
        assertNull(usefulHtml("<html><body>a &amp; b<br>c</body></html>"))
        assertNull(usefulHtml("""<p dir="ltr">a</p>"""))
        assertEquals("""<p style="color:red">a</p>""", usefulHtml("""<p style="color:red">a</p>"""))
        assertEquals("<ul><li>a</li></ul>", usefulHtml("<ul><li>a</li></ul>"))
    }
}
