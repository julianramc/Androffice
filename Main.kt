package lib.localai.text

import java.io.File
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import kotlin.coroutines.Continuation
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.startCoroutine

/** Corre los encargos con el mismo Assistant de la app. Quién habla con el motor es correr.py. */
class Puente(private val url: String) : TextGenerator {
    override val maxTokens = 4096
    private val http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build()
    private fun post(path: String, body: String): String {
        val r = http.send(HttpRequest.newBuilder(URI("$url$path")).timeout(Duration.ofMinutes(15)).POST(HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString())
        if (r.statusCode() != 200) error("motor: ${r.body()}")
        return r.body()
    }
    override fun countTokens(text: String) = if (text.isEmpty()) 0 else post("/contar", text).toInt()
    override suspend fun generate(system: String, prompt: String, onText: (String) -> Unit) = post("/escribir", "$system\u0001$prompt")
}

val FACTURA = "Vendedor|NIT del vendedor|Comprador|NIT del comprador|Número de factura|Fecha|Fecha de vencimiento|Subtotal|IVA|Total|Moneda|Forma de pago".split("|")
val CONTRATO = "Tipo de contrato|Primera parte|Segunda parte|Objeto|Fecha de inicio|Fecha de terminación|Valor|Forma de pago|Preaviso para terminarlo|Multas|Lugar y fecha de firma".split("|")

suspend fun hacer(a: Assistant, tipo: String, texto: String, arg: String): String {
    val nada: OnProgress = { _, _, _ -> }
    return when (tipo) {
        "corregir" -> a.correct(texto, nada)
        "traducir" -> a.translate(texto, arg, nada)
        "tono" -> a.tone(texto, Tone.of(arg), nada)
        "preguntar" -> a.answer(texto, arg, nada)
        "resumir" -> a.summarize(texto, nada)
        "explicar" -> a.explain(texto, nada)
        "hechos" -> a.facts(texto, nada)
        "cifras" -> a.insights(texto, nada)
        "publico" -> a.questions(texto, nada)
        "datos" -> (if (DataKind.of(texto) == DataKind.CONTRACT) CONTRATO else FACTURA).let { n -> FoundData.values(a.data(texto, n, nada), n).entries.joinToString("\n") { "${it.key}: ${it.value}" } }
        "diapositivas" -> a.outline(texto, arg, nada).let { crudo ->
            val o = SlideOutline.of(crudo) ?: return "SIN DIAPOSITIVAS\n$crudo"
            "# ${o.title}\n" + o.slides.joinToString("\n") { s -> "## ${s.title}\n" + s.points.joinToString("\n") { "- ${it.text}" } }
        }
        // arg: la celda y lo que se pide
        "formula" -> a.formula(texto, arg.substringAfter("|"), nada).let { crudo ->
            val f = FormulaAnswer.of(crudo, arg.substringBefore("|"))
            if (f == null) "SIN FORMULA\n$crudo" else if (!f.isUsable) "NO SIRVE ${f.formula}" else f.formula
        }
        "explicar_formula" -> a.explainFormula(texto, nada)
        else -> error(tipo)
    }
}

fun main(args: Array<String>) {
    val a = Assistant(Puente(args[0]), "Spanish")
    for (d in File(args[1]).listFiles()!!.sorted()) {
        val (tipo, texto, arg) = File(d, "tarea").readText().split("\u0001")
        val t = System.nanoTime()
        var r = ""
        suspend { hacer(a, tipo, texto, arg) }.startCoroutine(Continuation(EmptyCoroutineContext) { r = it.getOrElse { e -> "FALLO $e" } })
        File(d, "salida").writeText(r)
        File(d, "segundos").writeText(((System.nanoTime() - t) / 1e9).toString())
        println("${d.name} ${"%.1f".format((System.nanoTime() - t) / 1e9)}")
    }
}
