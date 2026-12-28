package lib.toolkit.base.managers.colors

/** How the app looks, chosen in its settings. */
data class Appearance(val mode: Mode = Mode.SYSTEM, val accent: Accent = Accent.BLUE, val dark: Dark = Dark.BLACK) {

    enum class Mode { SYSTEM, LIGHT, DARK }

    /** [BLUE] is the app's own, and [SYSTEM] the one of the phone's wallpaper (Material You). */
    enum class Accent { BLUE, SYSTEM, GREEN, VIOLET, ORANGE, ROSE, GRAPHITE }

    /** What is behind on a dark screen: pure black, whose pixels are off, or a dark gray. */
    enum class Dark { BLACK, GRAPHITE }

    fun encode() = "mode=$mode\naccent=$accent\ndark=$dark\n"

    companion object {
        fun decode(text: String): Appearance {
            val values = text.lines().associate { it.substringBefore('=') to it.substringAfter('=', "").trim() }
            return Appearance(
                mode = Mode.entries.firstOrNull { it.name == values["mode"] } ?: Mode.SYSTEM,
                accent = Accent.entries.firstOrNull { it.name == values["accent"] } ?: Accent.BLUE,
                dark = Dark.entries.firstOrNull { it.name == values["dark"] } ?: Dark.BLACK
            )
        }
    }
}
