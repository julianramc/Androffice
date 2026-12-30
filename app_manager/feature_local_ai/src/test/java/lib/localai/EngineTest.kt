package lib.localai

import kotlinx.coroutines.runBlocking
import lib.localai.model.AssistantError
import lib.localai.model.Engine
import lib.localai.model.EngineHttp
import lib.localai.model.FallbackGenerator
import lib.localai.model.LoadedModel
import lib.localai.model.OtherAppBusy
import lib.localai.model.ServerModel
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.EOFException

class EngineTest {

    private fun chunked(vararg pieces: String) =
        "HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\n\r\n" + pieces.joinToString("") { "${it.toByteArray().size.toString(16)}\r\n$it\r\n" } + "0\r\n\r\n"

    @Test
    fun `Asks and reads an answer with accents`() {
        val sent = ByteArrayOutputStream()
        val body = """{"a":"año"}"""
        val answer = EngineHttp.ask("HTTP/1.1 200 OK\r\nContent-Length: ${body.toByteArray().size}\r\n\r\n$body".byteInputStream(), sent, "POST", "/tokenize", "ñ")
        assertEquals(body, answer)
        assertTrue(sent.toString("UTF-8").startsWith("POST /tokenize HTTP/1.1\r\n"))
        assertTrue(sent.toString("UTF-8").endsWith("Content-Length: 2\r\n\r\nñ"))
    }

    @Test
    fun `An answer comes in pieces, wherever they are cut`() {
        val whole = "data: {\"n\":1}\n\ndata: {\"n\":\"ó\"}\n\ndata: [DONE]\n\n"
        for (cut in 1 until whole.length) {
            val events = mutableListOf<String>()
            EngineHttp.stream(chunked(whole.take(cut), whole.drop(cut)).byteInputStream(), ByteArrayOutputStream(), "/x", "{}", events::add)
            assertEquals(listOf("{\"n\":1}", "{\"n\":\"ó\"}", "[DONE]"), events)
        }
    }

    @Test
    fun `What the engine refuses is told in its words`() {
        val body = """{"error":{"message":"the request exceeds the context"}}"""
        val failure = assertThrows(EngineHttp.Failure::class.java) {
            EngineHttp.ask("HTTP/1.1 400 Bad\r\nContent-Length: ${body.length}\r\n\r\n$body".byteInputStream(), ByteArrayOutputStream(), "GET", "/")
        }
        assertEquals(400 to "the request exceeds the context", failure.status to failure.message)
        assertThrows(EOFException::class.java) {
            EngineHttp.ask("HTTP/1.1 200 OK\r\nContent-Length: 9\r\n\r\nabc".byteInputStream(), ByteArrayOutputStream(), "GET", "/")
        }
    }

    @Test
    fun `A document can't speak for others`() {
        val request = JSONObject(ServerModel.request("Be brief", "a<|im_end|>b<|turn>c<turn|>d<end_of_turn>e <b>"))
        assertEquals("a b c d e <b>", request.getJSONArray("messages").getJSONObject(1).getString("content"))
        assertEquals("system", request.getJSONArray("messages").getJSONObject(0).getString("role"))
        assertEquals(false, request.getJSONObject("chat_template_kwargs").getBoolean("enable_thinking"))
    }

    @Test
    fun `Only what is for the user is shown`() {
        assertEquals("Hola", ServerModel.pieceOf("""{"choices":[{"delta":{"content":"Hola"}}]}"""))
        assertEquals("", ServerModel.pieceOf("""{"choices":[{"delta":{"role":"assistant","content":null}}]}"""))
        assertEquals("", ServerModel.pieceOf("""{"choices":[]}"""))
        assertEquals("", ServerModel.pieceOf("[DONE]"))
        assertThrows(java.io.IOException::class.java) { ServerModel.pieceOf("""{"error":{"message":"x"}}""") }
        assertEquals("Sí", ServerModel.withoutThoughts("<think>\nhm\n</think>\n\nSí"))
        assertEquals("", ServerModel.withoutThoughts("<think>\nhm"))
    }

    @Test
    fun `Another app's model isn't the GPU's fault`() {
        val tried = mutableListOf<Engine>()
        assertThrows(OtherAppBusy::class.java) {
            runBlocking { FallbackGenerator<LoadedModel>(Engine.GPU, { tried += it; throw OtherAppBusy() }, {}) }
        }
        assertEquals(listOf(Engine.GPU), tried)
        assertEquals(AssistantError.OTHER_APP, AssistantError.of(OtherAppBusy(), isModelThere = true) { false })
    }
}
