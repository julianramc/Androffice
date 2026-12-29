package lib.toolkit.base.managers.utils

/**
 * What Android records when native code crashes, as a text for the crash report: the signal, why, and
 * where the thread was. It comes as protocol buffers (AOSP's debuggerd/proto/tombstone.proto), of which
 * only that is read: not the registers, the memory or the log, which may have something of the user's.
 */
internal object Tombstone {

    private const val MAX_FRAMES = 40
    private const val MAX_CHARS = 1000

    /** Null if there is nothing of a crash in it; of one that was cut, what there is. */
    fun describe(bytes: ByteArray): String? {
        var tid = -1L
        var signal: String? = null
        var why = emptyList<String>()
        val threads = mutableMapOf<Long, Pair<String, List<String>>>()
        Fields(bytes).forEach { field, number, content ->
            when (field) {
                TID -> tid = number
                SIGNAL -> content?.let { signal = signal(it) }
                ABORT_MESSAGE -> content?.let { why = why + it.text() }
                CAUSE -> content?.let { cause -> Fields(cause).forEach { part, _, text -> if (part == 1 && text != null) why = why + text.text() } }
                // An entry of a map: the id and the thread
                THREAD -> content?.let { entry ->
                    var id = 0L
                    Fields(entry).forEach { part, value, thread -> if (part == 1) id = value else if (part == 2 && thread != null) threads[id] = thread(thread) }
                }
            }
        }
        val (name, frames) = threads[tid] ?: ("" to emptyList())
        if (signal == null && frames.isEmpty()) return null
        return buildList {
            add((signal ?: "?") + if (name.isEmpty()) "" else " in thread $name")
            addAll(why)
            frames.take(MAX_FRAMES).forEachIndexed { index, frame -> add("#%02d %s".format(index, frame)) }
            if (frames.size > MAX_FRAMES) add("(${frames.size - MAX_FRAMES} more)")
        }.joinToString("\n")
    }

    private fun signal(bytes: ByteArray): String {
        var name = ""
        var code = ""
        var hasAddress = false
        var address = 0L
        Fields(bytes).forEach { field, number, content ->
            when (field) {
                2 -> name = content?.text().orEmpty()
                4 -> code = content?.text().orEmpty()
                8 -> hasAddress = number != 0L
                9 -> address = number
            }
        }
        return name + (if (code.isEmpty()) "" else " ($code)") + if (hasAddress) " at 0x${java.lang.Long.toHexString(address)}" else ""
    }

    private fun thread(bytes: ByteArray): Pair<String, List<String>> {
        var name = ""
        val frames = mutableListOf<String>()
        Fields(bytes).forEach { field, _, content ->
            if (field == 2) name = content?.text().orEmpty()
            if (field == 4 && content != null) frames += frame(content)
        }
        return name to frames
    }

    private fun frame(bytes: ByteArray): String {
        var pc = 0L
        var function = ""
        var offset = 0L
        var file = ""
        Fields(bytes).forEach { field, number, content ->
            when (field) {
                1 -> pc = number
                4 -> function = content?.text().orEmpty()
                5 -> offset = number
                6 -> file = content?.text().orEmpty()
            }
        }
        // Without the folder the app is in
        return listOf(file.substringAfterLast('/').substringAfterLast('!'), "0x${java.lang.Long.toHexString(pc)}", if (function.isEmpty()) "" else "$function+$offset")
            .filter { it.isNotEmpty() }.joinToString(" ")
    }

    private fun ByteArray.text() = toString(Charsets.UTF_8).replace('\n', ' ').trim().take(MAX_CHARS)

    /** The fields of a message, one after another, until its end or something that isn't one. */
    private class Fields(private val bytes: ByteArray) {
        private var at = 0

        /** [action] gets the field's number, its value if it is one, and its bytes if it has them. */
        fun forEach(action: (field: Int, number: Long, content: ByteArray?) -> Unit) {
            while (at < bytes.size) {
                val key = varint() ?: return
                val field = (key ushr 3).toInt()
                when ((key and 7).toInt()) {
                    0 -> action(field, varint() ?: return, null)
                    1 -> at += 8
                    2 -> {
                        val length = varint() ?: return
                        // One that was cut has the start of its last field
                        val end = if (length < 0 || length > bytes.size - at) bytes.size else at + length.toInt()
                        val content = bytes.copyOfRange(at, end)
                        at = end
                        action(field, 0, content)
                    }
                    5 -> at += 4
                    else -> return
                }
            }
        }

        private fun varint(): Long? {
            var result = 0L
            for (shift in 0 until 64 step 7) {
                if (at >= bytes.size) return null
                val byte = bytes[at++].toInt()
                result = result or ((byte and 0x7F).toLong() shl shift)
                if (byte and 0x80 == 0) return result
            }
            return null
        }
    }

    // The numbers of the fields of tombstone.proto
    private const val TID = 6
    private const val SIGNAL = 10
    private const val ABORT_MESSAGE = 14
    private const val CAUSE = 15
    private const val THREAD = 16
}
