package lib.localai.model

import java.io.RandomAccessFile

/**
 * The network within a model file, [size] bytes from [start]: a TensorFlow Lite model, which is a
 * FlatBuffer (tables that point to each other). Only what tells how long a text it takes is read.
 */
internal class NetworkFile(private val source: RandomAccessFile, private val start: Long, private val size: Long) {

    /**
     * How many tokens the network remembers: the longest side of `kv_cache_k_0`, one of the
     * tensors it's given. Null if it has none.
     */
    fun cacheLength(): Int? {
        val model = target(0)
        val subgraphs = vector(model, SUBGRAPHS) ?: return null
        return vector(model, SIGNATURES).orEmpty().firstNotNullOfOrNull { signature ->
            val cache = vector(signature, INPUTS).orEmpty().firstOrNull { text(it, NAME) == FIRST_CACHE } ?: return@firstNotNullOfOrNull null
            val subgraph = subgraphs.getOrNull(number(signature, SUBGRAPH)) ?: return@firstNotNullOfOrNull null
            val tensor = vector(subgraph, TENSORS)?.getOrNull(number(cache, TENSOR)) ?: return@firstNotNullOfOrNull null
            val shape = field(tensor, SHAPE)?.let(::target) ?: return@firstNotNullOfOrNull null
            (1..count(shape)).maxOfOrNull { int(shape + it * 4L).toInt() }
        }?.takeIf { it > 1 }
    }

    private fun bytes(at: Long, count: Int): ByteArray {
        require(at >= 0 && at + count <= size)
        val result = ByteArray(count)
        source.seek(start + at)
        source.readFully(result)
        return result
    }

    private fun int(at: Long): Long = bytes(at, 4).int(0)

    private fun target(at: Long): Long = at + int(at)

    // Where the table has the field, if it does
    private fun field(table: Long, index: Int): Long? {
        val fields = table - int(table).toInt()
        val entry = 4 + index * 2
        if (entry + 2 > bytes(fields, 2).short(0)) return null
        val offset = bytes(fields + entry, 2).short(0)
        return if (offset == 0) null else table + offset
    }

    private fun number(table: Long, index: Int): Int = field(table, index)?.let { int(it).toInt() } ?: 0

    private fun count(vector: Long): Int = int(vector).toInt().also { require(it in 0..MAX_COUNT) }

    // The tables in a list
    private fun vector(table: Long, index: Int): List<Long>? {
        val vector = target(field(table, index) ?: return null)
        val count = count(vector)
        val entries = bytes(vector + 4, count * 4)
        return List(count) { vector + 4 + it * 4L + entries.int(it * 4) }
    }

    private fun text(table: Long, index: Int): String? {
        val text = target(field(table, index) ?: return null)
        return String(bytes(text + 4, count(text).coerceAtMost(MAX_NAME)))
    }

    private companion object {
        // The places of the fields in the tables of TensorFlow Lite's schema
        const val SUBGRAPHS = 2
        const val SIGNATURES = 7
        const val INPUTS = 0
        const val SUBGRAPH = 4
        const val NAME = 0
        const val TENSOR = 1
        const val TENSORS = 0
        const val SHAPE = 0

        const val FIRST_CACHE = "kv_cache_k_0"
        const val MAX_COUNT = 1_000_000
        const val MAX_NAME = 200
    }
}
