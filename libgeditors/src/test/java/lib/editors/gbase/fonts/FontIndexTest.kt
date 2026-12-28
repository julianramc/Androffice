package lib.editors.gbase.fonts

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FontIndexTest {

    private val index = FontIndex.parse(
        """
        window["__fonts_files"] = [
        "/system/fonts/Roboto-Regular.ttf",
        "/data/fonts/Liberation \"Sans\".ttf",
        "C:\\fonts\\NotoSerifCJK.ttc"
        ];

        window["__fonts_infos"] = [
        ["Roboto",0,0,-1,-1,-1,-1,-1,-1],
        ["Liberation Sans",1,0,2,0,-1,-1,-1,-1],
        ["Noto Serif CJK JP",2,3,-1,-1,-1,-1,-1,-1],
        ["Only Bold",-1,-1,-1,-1,1,0,-1,-1],
        ["Nothing",-1,-1,-1,-1,-1,-1,-1,-1]
        ];

        window["g_fonts_selection_bin"] = "";
        """
    )

    @Test
    fun `each font has the file with its letters`() {
        assertEquals(FontFile("/system/fonts/Roboto-Regular.ttf", 0), index["Roboto"])
        assertEquals(FontFile("/data/fonts/Liberation \"Sans\".ttf", 0), index["Liberation Sans"])
    }

    @Test
    fun `in a collection, which of its fonts it is`() {
        assertEquals(FontFile("C:\\fonts\\NotoSerifCJK.ttc", 3), index["Noto Serif CJK JP"])
    }

    @Test
    fun `without a regular one, the first style there is`() {
        assertEquals(FontFile("/data/fonts/Liberation \"Sans\".ttf", 0), index["Only Bold"])
    }

    @Test
    fun `fonts without a file, or that aren't there, have none`() {
        assertNull(index["Nothing"])
        assertNull(index["Arial"])
        assertTrue(FontIndex.parse("").isEmpty())
        assertTrue(FontIndex.parse("window[\"__fonts_infos\"] = [[\"A\",7,0]];").isEmpty())
    }
}
