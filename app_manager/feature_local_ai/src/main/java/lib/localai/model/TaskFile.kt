package lib.localai.model

import java.io.File
import java.io.RandomAccessFile

/**
 * What a model file (`.task`) tells about itself. It's a zip of the network, the vocabulary and
 * what the model needs around a text. Android's own classes don't open it: it starts with four
 * bytes more.
 *
 * [maxTokens]: how much fits into the model. [isChatMl]: whether it's told who speaks with
 * `<|im_start|>` and `<|im_end|>`, as Qwen is.
 */
class TaskFile private constructor(val maxTokens: Int, val isChatMl: Boolean) {

    private class Part(val start: Long, val size: Long)

    companion object {
        const val EXTENSION = "task"
        /** For models that don't tell. */
        const val USUAL_TOKENS = 1280

        private const val NETWORK = "TF_LITE_PREFILL_DECODE"
        private const val METADATA = "METADATA"
        private const val MAX_METADATA = 1L shl 20
        private val TOKENS_IN_NAME = Regex("ekv(\\d{3,6})", RegexOption.IGNORE_CASE)

        /** Whether a file that starts with [bytes] can be a model. */
        fun mayStartWith(bytes: ByteArray): Boolean = listOf(0, 4).any { bytes.size >= it + 4 && bytes.int(it) == 0x04034b50L }

        /** Null if [file] isn't a whole model. */
        fun read(file: File): TaskFile? = runCatching {
            RandomAccessFile(file, "r").use { source ->
                val parts = parts(source) ?: return null
                val network = parts[NETWORK] ?: return null
                val metadata = parts[METADATA] ?: return null
                val about = ByteArray(minOf(metadata.size, MAX_METADATA).toInt())
                source.seek(metadata.start)
                source.readFully(about)
                TaskFile(
                    maxTokens = runCatching { NetworkFile(source, network.start, network.size).cacheLength() }.getOrNull()
                        ?: TOKENS_IN_NAME.find(file.name)?.groupValues?.get(1)?.toInt()
                        ?: USUAL_TOKENS,
                    isChatMl = String(about, Charsets.ISO_8859_1).contains("<|im_start|>")
                )
            }
        }.getOrNull()

        // The list of a zip's parts is at its end. Null if it's not there, or a part isn't
        private fun parts(source: RandomAccessFile): Map<String, Part>? {
            val length = source.length()
            val tail = ByteArray(minOf(length, 65_557L).toInt())
            source.seek(length - tail.size)
            source.readFully(tail)
            val end = (tail.size - 22 downTo 0).firstOrNull { tail.int(it) == 0x06054b50L } ?: return null
            var count = tail.short(end + 10).toLong()
            var size = tail.int(end + 12)
            // The list ends where its end is told, or before the larger one of files over 4 GB
            var listEnd = length - tail.size + end
            if (size == LARGE || count == 0xFFFFL || tail.int(end + 16) == LARGE) {
                val locator = end - 20
                if (locator < 0 || tail.int(locator) != 0x07064b50L) return null
                val record = locator - 56
                if (record < 0 || tail.int(record) != 0x06064b50L) return null
                count = tail.long(record + 32)
                size = tail.long(record + 40)
                listEnd = length - tail.size + record
            }
            if (size !in 0..MAX_LIST || listEnd < size) return null
            val list = ByteArray(size.toInt())
            source.seek(listEnd - size)
            source.readFully(list)

            val parts = HashMap<String, Part>()
            val header = ByteArray(30)
            var at = 0
            repeat(count.toInt()) {
                if (list.int(at) != 0x02014b50L || list.short(at + 10) != 0) return null
                val nameLength = list.short(at + 28)
                val extraLength = list.short(at + 30)
                val name = String(list, at + 46, nameLength)
                var partSize = list.int(at + 24)
                var start = list.int(at + 42)
                // What is over 4 GB is told apart
                var extra = at + 46 + nameLength
                val extraEnd = extra + extraLength
                while (extra + 4 <= extraEnd) {
                    if (list.short(extra) == 1) {
                        var value = extra + 4
                        if (partSize == LARGE) { partSize = list.long(value); value += 8 }
                        if (list.int(at + 20) == LARGE) value += 8
                        if (start == LARGE) start = list.long(value)
                    }
                    extra += 4 + list.short(extra + 2)
                }
                // Told from the start of the file, or of the zip after those four bytes
                val local = listOf(start, start + 4).firstOrNull { position ->
                    position + header.size <= length && runCatching {
                        source.seek(position)
                        source.readFully(header)
                    }.isSuccess && header.int(0) == 0x04034b50L
                } ?: return null
                val content = local + header.size + header.short(26) + header.short(28)
                if (header.short(26) != nameLength || content + partSize > listEnd - size) return null
                parts[name] = Part(content, partSize)
                at = extraEnd + list.short(at + 32)
            }
            return parts
        }

        private const val LARGE = 0xFFFFFFFFL
        private const val MAX_LIST = 1L shl 20
    }
}

internal fun ByteArray.short(at: Int): Int = (this[at].toInt() and 0xFF) or ((this[at + 1].toInt() and 0xFF) shl 8)
internal fun ByteArray.int(at: Int): Long = short(at).toLong() or (short(at + 2).toLong() shl 16)
internal fun ByteArray.long(at: Int): Long = int(at) or (int(at + 4) shl 32)
