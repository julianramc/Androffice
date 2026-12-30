package lib.editors.gbase.nav

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TypedOutlineTest {

    @Test
    fun `lines are slides, those with a dash or further in are their points`() {
        val outline = TypedOutline.of("Water\n- It evaporates\n  - With the sun\n* It rains\n\nIce\n\tIt is cold\n1. It melts")!!
        assertEquals(listOf("Water", "Ice"), outline.slides.map { it.title })
        assertEquals(listOf("It evaporates" to 0, "With the sun" to 1, "It rains" to 0), outline.slides[0].points)
        assertEquals(listOf("It is cold" to 0, "It melts" to 0), outline.slides[1].points)
    }

    @Test
    fun `titles can have the marks of Markdown`() {
        assertEquals(listOf("Water", "Ice"), TypedOutline.of("# Water\n- wet\n## Ice\n- cold")!!.slides.map { it.title })
    }

    @Test
    fun `without points it is a subject or a text, not an outline`() {
        assertNull(TypedOutline.of("The water cycle"))
        assertNull(TypedOutline.of("One line.\nAnother line."))
        assertNull(TypedOutline.of(""))
    }

    @Test
    fun `points before any title have a slide of their own`() {
        val outline = TypedOutline.of("- alone\nThen\n- more")!!
        assertEquals(listOf("", "Then"), outline.slides.map { it.title })
    }

    @Test
    fun `as the presentation editor takes it`() {
        val json = JSONObject(TypedOutline.of("Water\n- wet")!!.toJson())
        assertEquals("Water", json.getString("title"))
        val slide = json.getJSONArray("slides").getJSONObject(0)
        assertEquals("Water", slide.getString("title"))
        assertEquals("wet", slide.getJSONArray("points").getJSONObject(0).getString("text"))
        assertEquals(0, slide.getJSONArray("points").getJSONObject(0).getInt("level"))
    }
}
