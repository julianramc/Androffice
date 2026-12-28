package lib.toolkit.base.managers.colors

import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * A table of compiled resources (resources.arsc) with other values for some of the app's colours:
 * given to Android (AppColors), the whole app has them, wherever each colour is used. As in Android's
 * ResourceTypes.h.
 */
internal object ColorTable {

    private const val STRING_POOL = 0x0001
    private const val TABLE = 0x0002
    private const val PACKAGE = 0x0200
    private const val TYPE = 0x0201
    private const val TYPE_SPEC = 0x0202

    private const val PACKAGE_HEADER = 288
    private const val CONFIG_SIZE = 64
    private const val UTF8 = 0x100
    private const val PUBLIC_ENTRY = 0x0002
    private const val ARGB = 0x1C
    private const val NONE = -1
    private const val NIGHT = 0x20

    // Android takes the table's values before the app's own, whose configurations are of earlier versions
    private const val SINCE = 30

    /** [colors]: by the ids of the colours they replace, all of the same package and type. */
    fun write(packageName: String, colors: Map<Int, Tone>): ByteArray {
        val type = colors.keys.first() ushr 16 and 0xFF
        val count = colors.keys.maxOf { it and 0xFFFF } + 1
        val ids = colors.keys.sorted()
        val types = strings((1 until type).map { "?$it" } + "color")
        val keys = strings(ids.map { "c${it and 0xFFFF}" })
        val spec = chunk(TYPE_SPEC, header = 16, size = 16 + 4 * count) {
            putInt(type).putInt(count)
        }
        fun values(uiMode: Int, colorOf: (Tone) -> Int?): ByteArray {
            val given = ids.mapIndexedNotNull { index, id -> colorOf(colors.getValue(id))?.let { Triple(id and 0xFFFF, index, it) } }
            val start = 20 + CONFIG_SIZE + 4 * count
            return chunk(TYPE, header = 20 + CONFIG_SIZE, size = start + 16 * given.size) {
                putInt(type).putInt(count).putInt(start)
                val config = position()
                putInt(CONFIG_SIZE)
                putShort(config + 24, SINCE.toShort())
                put(config + 29, uiMode.toByte())
                position(config + CONFIG_SIZE)
                val offsets = IntArray(count) { NONE }
                given.forEachIndexed { place, (entry) -> offsets[entry] = 16 * place }
                offsets.forEach(::putInt)
                for ((_, key, color) in given) putShort(8).putShort(PUBLIC_ENTRY.toShort()).putInt(key).putShort(8).put(0).put(ARGB.toByte()).putInt(color)
            }
        }
        val parts = listOf(types, keys, spec, values(uiMode = 0) { it.light }, values(NIGHT) { it.dark })
        val group = chunk(PACKAGE, PACKAGE_HEADER, PACKAGE_HEADER + parts.sumOf { it.size }) {
            putInt(colors.keys.first() ushr 24)
            val name = position()
            packageName.take(127).forEach(::putChar)
            position(name + 256)
            putInt(PACKAGE_HEADER).putInt(type).putInt(PACKAGE_HEADER + types.size).putInt(ids.size).putInt(0)
            parts.forEach(::put)
        }
        val values = strings(emptyList())
        return chunk(TABLE, header = 12, size = 12 + values.size + group.size) { putInt(1).put(values).put(group) }
    }

    private fun strings(list: List<String>): ByteArray {
        val start = 28 + 4 * list.size
        // Two lengths, the letters and a zero each; all of it up to a multiple of 4
        val size = (start + list.sumOf { it.length + 3 } + 3) / 4 * 4
        return chunk(STRING_POOL, header = 28, size = size) {
            putInt(list.size).putInt(0).putInt(UTF8).putInt(if (list.isEmpty()) 0 else start).putInt(0)
            list.scan(0) { offset, text -> offset + text.length + 3 }.take(list.size).forEach(::putInt)
            list.forEach { put(it.length.toByte()).put(it.length.toByte()).put(it.toByteArray(Charsets.US_ASCII)).put(0) }
        }
    }

    private fun chunk(type: Int, header: Int, size: Int, fill: ByteBuffer.() -> Unit): ByteArray {
        val buffer = ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN)
        buffer.putShort(type.toShort()).putShort(header.toShort()).putInt(size)
        buffer.fill()
        return buffer.array()
    }
}
