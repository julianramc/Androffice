package lib.toolkit.base.managers.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream

class TombstoneTest {

    // Protocol buffers' own way to write a message, as Android's crash_dump does
    private class Message {
        private val bytes = ByteArrayOutputStream()

        private fun varint(value: Long) {
            var left = value
            while (left and 0x7F.inv().toLong() != 0L) {
                bytes.write((left.toInt() and 0x7F) or 0x80)
                left = left ushr 7
            }
            bytes.write(left.toInt())
        }

        fun number(field: Int, value: Long) = apply { varint(field * 8L); varint(value) }
        fun fixed64(field: Int) = apply { varint(field * 8L + 1); repeat(8) { bytes.write(1) } }
        fun fixed32(field: Int) = apply { varint(field * 8L + 5); repeat(4) { bytes.write(1) } }
        fun bytes(field: Int, value: ByteArray) = apply { varint(field * 8L + 2); varint(value.size.toLong()); bytes.write(value) }
        fun text(field: Int, value: String) = bytes(field, value.toByteArray())
        fun message(field: Int, value: Message) = bytes(field, value.toBytes())
        fun toBytes(): ByteArray = bytes.toByteArray()
    }

    private fun frame(function: String, offset: Long, file: String, pc: Long = 0x1a2b) =
        Message().number(1, pc).number(2, 0x7000001a2b).text(4, function).number(5, offset).text(6, file)

    private fun thread(id: Int, name: String, vararg frames: Message) = Message().number(1, id.toLong()).message(
        2, Message().number(1, id.toLong()).text(2, name).also { thread -> frames.forEach { thread.message(4, it) } }
    )

    private fun signal(name: String, code: String) =
        Message().number(1, 11).text(2, name).number(3, 1).text(4, code).number(8, 1).number(9, 0x10)

    private val tombstone = Message()
        .number(1, 1).text(2, "samsung/fingerprint").number(5, 900).number(6, 902).number(7, 10_300)
        .text(9, "app.androffice.documents")
        .message(10, signal("SIGSEGV", "SEGV_MAPERR"))
        .message(15, Message().text(1, "null pointer dereference"))
        .message(16, thread(900, "main", frame("epoll_wait", 4, "/apex/com.android.runtime/lib64/bionic/libc.so")))
        .message(
            16, thread(
                902, "editor-engine",
                frame("CPdfReader::GetPage(int)", 120, "/data/app/~~a==/app.androffice.documents-b==/lib/arm64/libPdfFile.so"),
                frame("", 0, "/data/app/~~a==/app.androffice.documents-b==/base.apk!libeoengine.so", pc = 0xff)
            )
        )
        .fixed64(40).fixed32(41)

    @Test
    fun `it tells the signal and where the thread that crashed was`() {
        assertEquals(
            """
            SIGSEGV (SEGV_MAPERR) at 0x10 in thread editor-engine
            null pointer dereference
            #00 libPdfFile.so 0x1a2b CPdfReader::GetPage(int)+120
            #01 libeoengine.so 0xff
            """.trimIndent(),
            Tombstone.describe(tombstone.toBytes())
        )
    }

    @Test
    fun `it tells why the app ended itself`() {
        val text = Tombstone.describe(
            Message().number(6, 5).message(10, Message().text(2, "SIGABRT")).text(14, "terminating\nby itself" + "x".repeat(3000)).toBytes()
        )!!
        assertTrue(text, text.startsWith("SIGABRT\nterminating by itself"))
        assertTrue(text.length < 1200)
    }

    @Test
    fun `a stack that goes round is told once`() {
        val frames = Array(200) { frame("recursion", 8, "/lib/libpdf.so") }
        val text = Tombstone.describe(Message().number(6, 1).message(10, signal("SIGSEGV", "SEGV_ACCERR")).message(16, thread(1, "a", *frames)).toBytes())!!
        assertTrue(text, text.endsWith("(160 more)"))
    }

    @Test
    fun `what isn't one, or was cut, gives what there is`() {
        assertNull(Tombstone.describe(ByteArray(0)))
        assertNull(Tombstone.describe("----- pid 900 at 2026".toByteArray()))
        val whole = tombstone.toBytes()
        for (length in whole.indices) Tombstone.describe(whole.copyOf(length))
        assertFalse(Tombstone.describe(whole.copyOf(whole.size - 40)).isNullOrBlank())
    }
}
