package lib.localai

import lib.localai.model.TaskFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class TaskFileTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val chatMl = "<|im_start|>user\n".toByteArray()
    private val gemma = "<start_of_turn>user\n".toByteArray()

    // As Google's converter writes them: four bytes, and a zip whose parts aren't compressed
    private fun task(vararg parts: Pair<String, ByteArray>, name: String = "model.task"): File {
        val bytes = ByteArrayOutputStream()
        bytes.write(ByteArray(4))
        ZipOutputStream(bytes).use { zip ->
            parts.forEach { (part, content) ->
                zip.putNextEntry(ZipEntry(part).apply {
                    method = ZipEntry.STORED
                    size = content.size.toLong()
                    crc = CRC32().apply { update(content) }.value
                })
                zip.write(content)
            }
        }
        return folder.newFile(name).apply { writeBytes(bytes.toByteArray()) }
    }

    private fun model(vararg shape: Int) = "TF_LITE_PREFILL_DECODE" to TinyModel.withCache(shape)

    @Test
    fun `How much fits into a model is the length of its memory`() {
        val file = TaskFile.read(task(model(1, 2048, 4, 256), "TOKENIZER_MODEL" to ByteArray(9), "METADATA" to gemma))!!
        assertEquals(2048, file.maxTokens)
        assertFalse(file.isChatMl)
    }

    @Test
    fun `The length may stand anywhere in the shape`() {
        assertEquals(1280, TaskFile.read(task(model(1, 8, 1280, 128), "METADATA" to chatMl))!!.maxTokens)
    }

    @Test
    fun `Models that mark who speaks as Qwen does are known by it`() {
        assertTrue(TaskFile.read(task(model(1, 1280, 2, 64), "METADATA" to chatMl))!!.isChatMl)
    }

    @Test
    fun `Without that, the name tells it as Google writes it`() {
        val odd = "TF_LITE_PREFILL_DECODE" to "something else inside".toByteArray()
        assertEquals(4096, TaskFile.read(task(odd, "METADATA" to gemma, name = "Any_q8_ekv4096.task"))!!.maxTokens)
        assertEquals(TaskFile.USUAL_TOKENS, TaskFile.read(task(odd, "METADATA" to gemma, name = "any.task"))!!.maxTokens)
    }

    @Test
    fun `Other files aren't models`() {
        assertNull(TaskFile.read(folder.newFile("empty.task")))
        assertNull(TaskFile.read(folder.newFile("text.task").apply { writeText("not a zip ".repeat(50)) }))
        assertNull(TaskFile.read(File(folder.root, "missing.task")))
        // A zip, but of something else, such as a model that recognizes images
        assertNull(TaskFile.read(task("detector.tflite" to ByteArray(20), name = "vision.task")))
        assertNull(TaskFile.read(task(model(1, 1280, 2, 64), name = "headless.task")))
    }

    @Test
    fun `The first bytes tell if it's worth copying`() {
        assertTrue(TaskFile.mayStartWith(task(model(1, 1280, 2, 64), "METADATA" to chatMl).readBytes()))
        assertTrue(TaskFile.mayStartWith("PK\u0003\u0004....".toByteArray()))
        assertFalse(TaskFile.mayStartWith("%PDF-1.7".toByteArray()))
        assertFalse(TaskFile.mayStartWith("GGUF....".toByteArray()))
        assertFalse(TaskFile.mayStartWith(ByteArray(2)))
    }

    @Test
    fun `A model cut short isn't one`() {
        val whole = task(model(1, 1280, 2, 64), "TOKENIZER_MODEL" to ByteArray(5000), "METADATA" to chatMl)
        val cut = folder.newFile("cut.task").apply { writeBytes(whole.readBytes().copyOf(whole.length().toInt() - 40)) }
        assertNull(TaskFile.read(cut))
        val holed = folder.newFile("holed.task").apply {
            val bytes = whole.readBytes()
            writeBytes(bytes.copyOf(200) + bytes.copyOfRange(2000, bytes.size))
        }
        assertNull(TaskFile.read(holed))
    }
}

/** The least of a TensorFlow Lite model: what one signature gets, a tensor called kv_cache_k_0. */
private object TinyModel {

    fun withCache(shape: IntArray): ByteArray {
        val out = ByteBuffer.allocate(1024).order(ByteOrder.LITTLE_ENDIAN)

        fun int(value: Int): Int = out.position().also { out.putInt(value) }
        fun point(from: Int) { out.putInt(from, out.position() - from) }
        // Fields of four bytes, or null; tells where the values are
        fun table(vararg fields: Int?): List<Int> {
            val vtable = out.position()
            out.putShort((4 + fields.size * 2).toShort())
            out.putShort((4 + fields.count { it != null } * 4).toShort())
            var offset = 4
            fields.forEach { field ->
                out.putShort(if (field == null) 0 else offset.toShort())
                if (field != null) offset += 4
            }
            while (out.position() % 4 != 0) out.put(0)
            val start = out.position()
            out.putInt(start - vtable)
            return fields.map { field -> field?.let(::int) ?: -1 }
        }
        fun startOf(fields: List<Int>) = fields.first { it >= 0 } - 4
        fun pointTo(from: Int, fields: List<Int>) { out.putInt(from, startOf(fields) - from) }
        fun string(text: String) { out.putInt(text.length); out.put(text.toByteArray()); do out.put(0) while (out.position() % 4 != 0) }

        val root = int(0)
        out.put("TFL3".toByteArray())
        // version, operator codes, subgraphs, description, buffers, metadata buffer, metadata, signatures
        val model = table(3, null, 0, null, null, null, null, 0)
        pointTo(root, model)
        point(model[2])
        int(1); val subgraphAt = int(0)
        val subgraph = table(0)
        pointTo(subgraphAt, subgraph)
        point(subgraph[0])
        int(2); val firstAt = int(0); val secondAt = int(0)
        val first = table(0)
        pointTo(firstAt, first)
        point(first[0]); int(1); int(1)
        val second = table(0)
        pointTo(secondAt, second)
        point(second[0]); int(shape.size); shape.forEach(::int)
        point(model[7])
        int(1); val signatureAt = int(0)
        // inputs, outputs, key, nothing, subgraph (0 is left out)
        val signature = table(0, null, null, null, null)
        pointTo(signatureAt, signature)
        point(signature[0])
        int(2); val tokensAt = int(0); val cacheAt = int(0)
        val tokens = table(0, null)
        pointTo(tokensAt, tokens)
        point(tokens[0]); string("tokens")
        val cache = table(0, 1)
        pointTo(cacheAt, cache)
        point(cache[0]); string("kv_cache_k_0")
        return out.array().copyOf(out.position())
    }
}
