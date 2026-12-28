package lib.toolkit.base.managers.colors

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Reads the table as Android does (ResourceTypes.h), chunk by chunk. */
class ColorTableTest {

    private class Chunk(val table: ByteBuffer, val at: Int) {
        val type = table.getShort(at).toInt()
        val headerSize = table.getShort(at + 2).toInt()
        val size = table.getInt(at + 4)
        fun inside(from: Int = headerSize) = generateSequence(at + from) { it + table.getInt(it + 4) }.takeWhile { it < at + size }.map { Chunk(table, it) }.toList()
        fun byte(offset: Int) = table.get(at + offset).toInt()
        fun short(offset: Int) = table.getShort(at + offset).toInt() and 0xFFFF
        fun int(offset: Int) = table.getInt(at + offset)
    }

    private fun read(bytes: ByteArray) = Chunk(ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN), 0)

    private val colors = mapOf(
        0x7F060003 to Tone(light = 0x11223344, dark = 0x55667788),
        0x7F060010 to Tone(light = null, dark = 0xFF000000.toInt()),
        0x7F060000 to Tone(light = -1, dark = null)
    )

    private fun strings(pool: Chunk): List<String> = (0 until pool.int(8)).map { index ->
        val start = pool.int(20) + pool.int(28 + index * 4)
        val length = pool.byte(start + 1)
        assertEquals("ends with a zero", 0, pool.byte(start + 2 + length))
        String(ByteArray(length) { pool.byte(start + 2 + it).toByte() })
    }

    /** The colour of the entry in the type chunk; null where it has none. */
    private fun Chunk.color(entry: Int): Int? {
        val offset = int(headerSize + entry * 4)
        if (offset == -1) return null
        val start = int(16) + offset
        assertEquals("size of the entry", 8, short(start))
        assertEquals("size of the value", 8, short(start + 8))
        assertEquals("an ARGB colour", 0x1C, byte(start + 11))
        return int(start + 12)
    }

    @Test
    fun `every chunk is where the one that holds it says`() {
        val bytes = ColorTable.write("app.test", colors)
        val table = read(bytes)
        assertEquals(0x0002, table.type)
        assertEquals(bytes.size, table.size)
        assertEquals(1, table.int(8))
        val (values, group) = table.inside().also { assertEquals(2, it.size) }
        assertEquals(0x0001, values.type)
        assertEquals(0, values.int(8))
        assertEquals(0x0200, group.type)
        assertEquals(288, group.headerSize)
        assertEquals(0x7F, group.int(8))
        assertEquals("app.test", String(CharArray(8) { group.short(12 + it * 2).toChar() }))
        assertEquals(0, group.short(12 + 16))
        val parts = group.inside()
        assertEquals(listOf(0x0001, 0x0001, 0x0202, 0x0201, 0x0201), parts.map { it.type })
        // The type is told by its place in the names of types
        assertEquals("color", strings(parts[0])[6 - 1])
        assertEquals(parts[0].at - group.at, group.int(268))
        assertEquals(parts[1].at - group.at, group.int(276))
        assertEquals(17, parts[2].int(12))
        parts.forEach { assertEquals("aligned", 0, it.at % 4) }
        assertEquals(table.size, group.at + group.size)
    }

    @Test
    fun `each entry has its colour for a light and for a dark screen, or none`() {
        val (light, dark) = read(ColorTable.write("app.test", colors)).inside()[1].inside().filter { it.type == 0x0201 }
        for ((id, tone) in colors) {
            assertEquals(tone.light, light.color(id and 0xFFFF))
            assertEquals(tone.dark, dark.color(id and 0xFFFF))
        }
        assertNull(light.color(5))
        for (type in listOf(light, dark)) {
            assertEquals(6, type.byte(8))
            assertEquals(84, type.headerSize)
            assertEquals("size of the configuration", 64, type.int(20))
            assertEquals("of a version later than what they replace", 30, type.short(20 + 24))
        }
        assertEquals(0, light.byte(20 + 29))
        assertEquals("night", 0x20, dark.byte(20 + 29))
    }
}
