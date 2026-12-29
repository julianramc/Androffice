package lib.toolkit.base.managers.utils

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.channels.FileChannel

/**
 * The last steps of the engine, in memory that is also a file: what is written there costs nothing and
 * outlives a crash in native code, where nothing else of the app runs. The next start reads them for the
 * report. Only the names of the steps, nothing of the document. Used by one thread.
 */
class KeptSteps private constructor(private val slots: ByteBuffer) {

    private var count = 0L
    private var last: String? = null

    /** One like the last takes its place: drawing the parts of a page would leave nothing else. */
    fun start(name: String) {
        if (name == last) {
            slots.put(place(count) + STATE, RUNNING)
            return
        }
        last = name
        val at = place(++count)
        val text = name.toByteArray().take(NAME_BYTES).toByteArray()
        slots.putLong(at, 0)
        slots.put(at + STATE, RUNNING)
        slots.put(at + LENGTH, text.size.toByte())
        text.forEachIndexed { index, byte -> slots.put(at + NAME + index, byte) }
        // The last, because it makes the slot count
        slots.putLong(at, count)
    }

    /** The one that started the last is over. */
    fun end() {
        if (count > 0) slots.put(place(count) + STATE, DONE)
    }

    companion object {
        const val MOST = 12

        // A slot: its number, whether it is over, the length of the name and the name
        private const val STATE = 8
        private const val LENGTH = 9
        private const val NAME = 10
        private const val SLOT_BYTES = 64
        private const val NAME_BYTES = SLOT_BYTES - NAME
        private const val BYTES = MOST * SLOT_BYTES

        private const val RUNNING: Byte = 1
        private const val DONE: Byte = 2

        private fun place(number: Long) = ((number - 1) % MOST).toInt() * SLOT_BYTES

        /** For the steps from now on, without those there were. */
        fun open(file: File): KeptSteps {
            file.parentFile?.mkdirs()
            val slots = RandomAccessFile(file, "rw").use { access ->
                access.setLength(BYTES.toLong())
                access.write(ByteArray(BYTES))
                access.channel.map(FileChannel.MapMode.READ_WRITE, 0, BYTES.toLong())
            }
            return KeptSteps(slots)
        }

        /** The names, the last one last. */
        fun read(file: File): List<String> {
            val bytes = runCatching { file.readBytes() }.getOrNull()?.takeIf { it.size == BYTES } ?: return emptyList()
            val slots = ByteBuffer.wrap(bytes)
            return (0 until MOST).map { it * SLOT_BYTES }.filter { slots.getLong(it) > 0 }.sortedBy { slots.getLong(it) }.map { at ->
                val length = slots.get(at + LENGTH).toInt().coerceIn(0, NAME_BYTES)
                val name = String(bytes, at + NAME, length)
                if (slots.get(at + STATE) == RUNNING) "$name (it didn't end)" else name
            }
        }
    }
}
