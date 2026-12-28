package lib.home

/** The colors a document or a folder can be labelled with, as 0xRRGGBB on a light and on a dark screen. */
enum class LabelColor(val light: Int, val dark: Int) {
    RED(0xD32F2F, 0xEF5350),
    ORANGE(0xE65100, 0xFF9800),
    YELLOW(0xF9A825, 0xFFD54F),
    GREEN(0x2E7D32, 0x66BB6A),
    BLUE(0x1565C0, 0x64B5F6),
    PURPLE(0x6A1B9A, 0xBA68C8)
}

/** Which documents have which color, by their keys (DocumentAddress.key). */
class Labels(private val colors: Map<String, LabelColor> = emptyMap()) {

    fun of(key: String): LabelColor? = colors[key]

    fun labelled(key: String, color: LabelColor?) = Labels(if (color == null) colors - key else colors + (key to color))

    /** What was [from] is now [to]. */
    fun moved(from: String, to: String) = labelled(to, of(from)).labelled(from, null)

    /** The colors that some of the [keys] have. */
    fun used(keys: List<String>): List<LabelColor> = keys.mapNotNull(::of).distinct().sorted()

    fun encode(): String = colors.entries.joinToString("\n") { (key, color) -> "${color.name}\t$key" }

    companion object {
        fun decode(text: String?) = Labels(
            text.orEmpty().lineSequence().mapNotNull { line ->
                val (name, key) = line.split('\t', limit = 2).takeIf { it.size == 2 && it[1].isNotEmpty() } ?: return@mapNotNull null
                LabelColor.entries.firstOrNull { it.name == name }?.let { key to it }
            }.toMap()
        )
    }
}
