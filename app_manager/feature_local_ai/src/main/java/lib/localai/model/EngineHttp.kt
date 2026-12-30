package lib.localai.model

import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/**
 * One HTTP request over a connection that is already open: the engine ([ServerModel]) listens on a
 * socket in the app's files, which no other app reaches, and Android's HTTP classes can't use it.
 */
internal object EngineHttp {

    class Failure(val status: Int, message: String) : IOException(message)

    /** Sends the request, and gives the body of the answer. */
    fun ask(input: InputStream, output: OutputStream, method: String, path: String, body: String? = null): String {
        send(output, method, path, body)
        return ByteArrayOutputStream().also { all -> read(input) { bytes, count -> all.write(bytes, 0, count) } }.toString("UTF-8")
    }

    /** As [ask], for answers that come in pieces: [onEvent] gets the data of each as it comes, and says whether to go on. */
    fun stream(input: InputStream, output: OutputStream, path: String, body: String, onEvent: (String) -> Unit) {
        send(output, "POST", path, body)
        val line = ByteArrayOutputStream()
        read(input) { bytes, count ->
            for (index in 0 until count) {
                if (bytes[index] != '\n'.code.toByte()) {
                    line.write(bytes[index].toInt())
                    continue
                }
                val text = line.toString("UTF-8").trim()
                line.reset()
                if (text.startsWith("data:")) onEvent(text.removePrefix("data:").trim())
            }
        }
    }

    private fun send(output: OutputStream, method: String, path: String, body: String?) {
        val data = body?.toByteArray() ?: ByteArray(0)
        val head = "$method $path HTTP/1.1\r\nHost: localhost\r\nConnection: close\r\nContent-Type: application/json\r\nContent-Length: ${data.size}\r\n\r\n"
        output.write(head.toByteArray(Charsets.US_ASCII))
        output.write(data)
        output.flush()
    }

    private fun read(input: InputStream, onBody: (ByteArray, Int) -> Unit) {
        val first = line(input)
        val status = first.split(' ').getOrNull(1)?.toIntOrNull()?.takeIf { first.startsWith("HTTP/") } ?: throw IOException("Not HTTP: $first")
        var length = -1L
        var inChunks = false
        while (true) {
            val header = line(input).lowercase()
            if (header.isEmpty()) break
            if (header.startsWith("content-length:")) length = header.substringAfter(':').trim().toLong()
            if (header.startsWith("transfer-encoding:") && "chunked" in header) inChunks = true
        }
        val error = ByteArrayOutputStream()
        val sink: (ByteArray, Int) -> Unit = if (status == 200) onBody else { bytes, count -> error.write(bytes, 0, count) }
        when {
            inChunks -> while (true) {
                val size = line(input).substringBefore(';').trim().toLong(16)
                if (size == 0L) break
                copy(input, size, sink)
                line(input)
            }
            length >= 0 -> copy(input, length, sink)
            else -> copy(input, null, sink)
        }
        if (status != 200) {
            val text = error.toString("UTF-8")
            throw Failure(status, runCatching { JSONObject(text).getJSONObject("error").getString("message") }.getOrDefault("$status $text"))
        }
    }

    // Null: until its end
    private fun copy(input: InputStream, size: Long?, sink: (ByteArray, Int) -> Unit) {
        val buffer = ByteArray(8192)
        var left = size ?: Long.MAX_VALUE
        while (left > 0) {
            val read = input.read(buffer, 0, minOf(left, buffer.size.toLong()).toInt())
            if (read < 0) if (size == null) return else throw EOFException("The engine closed the connection")
            sink(buffer, read)
            left -= read
        }
    }

    private fun line(input: InputStream): String {
        val line = ByteArrayOutputStream()
        while (true) {
            val byte = input.read()
            if (byte < 0) throw EOFException("The engine closed the connection")
            if (byte == '\n'.code) return line.toString("UTF-8").trimEnd('\r')
            line.write(byte)
        }
    }
}
