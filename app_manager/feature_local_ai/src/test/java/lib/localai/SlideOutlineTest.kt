package lib.localai

import lib.localai.text.SlideOutline
import lib.localai.text.SlideOutline.Point
import lib.localai.text.SlideOutline.Slide
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SlideOutlineTest {

    @Test
    fun `reads the title, the slides and their points`() {
        assertEquals(
            SlideOutline("Energía solar", listOf(Slide("Qué es", listOf(Point("Luz del sol"), Point("Paneles", 1))), Slide("Costos", listOf(Point("Baja la factura"))))),
            SlideOutline.of("# Energía solar\n\n## Diapositiva 1: Qué es\n- **Luz** del sol\n  - Paneles\n\n## Costos\n- Baja la factura")
        )
    }

    @Test
    fun `also as models write it their own way`() {
        val outline = SlideOutline.of("**Slide 1: Start**\n- one\n- two\n\n**Slide 2: End**\n- three")!!
        assertEquals(listOf("Start", "End"), outline.slides.map { it.title })
        assertEquals("Start", outline.title)
        assertEquals(listOf(2, 1), outline.slides.map { it.points.size })
        assertEquals(listOf("A", "B"), SlideOutline.of("## A\n- x\n## B\n- y")!!.slides.map { it.title })
        assertNull(SlideOutline.of("I can't do that."))
    }

    @Test
    fun `not too much on a slide`() {
        assertEquals(8, SlideOutline.of("# A\n## B\n" + "- point\n".repeat(30))!!.slides.single().points.size)
    }

    @Test
    fun `as the presentation editor takes it`() {
        val json = JSONObject(SlideOutline("T", listOf(Slide("S", listOf(Point("p", 1))))).toJson())
        assertEquals("p", json.getJSONArray("slides").getJSONObject(0).getJSONArray("points").getJSONObject(0).getString("text"))
    }
}
