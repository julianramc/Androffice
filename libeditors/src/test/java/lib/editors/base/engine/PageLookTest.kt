package lib.editors.base.engine

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PageLookTest {

    @Test
    fun `what the pages have`() {
        assertEquals(PageLook(), PageLook.parse("""{"color":"","border":null,"watermark":null}"""))
        val look = PageLook.parse(
            """{"color":"FFF2CC","border":{"color":"4472C4","size":1.5},"watermark":{"text":"DRAFT","color":"808080","opacity":0.5,"diagonal":true,"image":false}}"""
        )
        assertEquals("FFF2CC", look.color)
        assertEquals(PageBorder("4472C4", 1.5), look.border)
        assertEquals(Watermark("DRAFT"), look.watermark)
        assertEquals("a picture whose file isn't known", "", PageLook.parse("""{"color":"","border":null,"watermark":{"image":true,"opacity":1}}""").watermark!!.image)
    }

    @Test
    fun `a watermark for the engine`() {
        assertEquals(mapOf("text" to "A \"b\"", "color" to "808080", "diagonal" to "false", "opacity" to "0.5"), read(Watermark("A \"b\"", isDiagonal = false).toJson()))
        assertEquals(
            mapOf("image" to "logo.png", "width" to "20", "height" to "10", "opacity" to "0.25"),
            read(Watermark(image = "logo.png", width = 20, height = 10, opacity = 0.25).toJson())
        )
    }

    @Test
    fun `places and pictures`() {
        assertEquals("{}", LinkPlace().toJson())
        assertEquals("""{"heading":3}""", LinkPlace(heading = 3).toJson())
        assertEquals("""{"bookmark":"Here"}""", LinkPlace(bookmark = "Here").toJson())
        assertNull(PictureCrop.parse("null"))
        assertEquals(
            PictureCrop("a.png", 0.25, 0.0, 1.0, 0.5, 40.0, 30.0),
            PictureCrop.parse("""{"image":"a.png","width":40,"height":30,"left":0.25,"top":0,"right":1,"bottom":0.5}""")
        )
    }

    // The fields have no order of their own
    private fun read(json: String) = JSONObject(json).let { fields -> fields.keys().asSequence().associateWith { fields.get(it).toString() } }
}
