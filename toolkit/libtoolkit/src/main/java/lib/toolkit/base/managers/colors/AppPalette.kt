package lib.toolkit.base.managers.colors

import kotlin.math.pow

/** What a colour is for. */
enum class Role { PRIMARY, ON_PRIMARY, BACKGROUND, SURFACE, BACKDROP, BOTTOM_BAR, TINT, SHEET_HEADER }

/** A colour (ARGB) for a light screen and for a dark one; null: as it is at first. */
data class Tone(val light: Int?, val dark: Int?)

/** The colours the phone takes from its wallpaper, from Android 12 on. */
class SystemColors(
    val primaryLight: Int, val primaryDark: Int, val onPrimaryDark: Int, val barLight: Int, val tintLight: Int,
    val lightBackground: Int, val backdropLight: Int, val darkBackground: Int, val darkSurface: Int
)

/** The app's colours for what was chosen, only those that change. */
object AppPalette {

    private const val WHITE = -1
    private const val INK = 0xFF17171C.toInt()

    /** The accents, for a light and a dark screen: those of the editors, and a gray one. */
    private val ACCENTS = mapOf(
        Appearance.Accent.GREEN to Tone(0xFF0B7A4B.toInt(), 0xFF4FD39B.toInt()),
        Appearance.Accent.VIOLET to Tone(0xFF5548C8.toInt(), 0xFFB5ABFF.toInt()),
        Appearance.Accent.ORANGE to Tone(0xFFB4500B.toInt(), 0xFFFFB06A.toInt()),
        Appearance.Accent.ROSE to Tone(0xFFB3193B.toInt(), 0xFFFF8FA0.toInt()),
        Appearance.Accent.GRAPHITE to Tone(0xFF3C4250.toInt(), 0xFFC5CAD6.toInt())
    )

    /** The colour an accent is chosen by; [system]: null before Android 12. */
    fun shown(accent: Appearance.Accent, system: SystemColors?): Tone = when (accent) {
        Appearance.Accent.BLUE -> Tone(0xFF0082C9.toInt(), 0xFF00A2F5.toInt())
        Appearance.Accent.SYSTEM -> Tone(system?.primaryLight, system?.primaryDark)
        else -> ACCENTS.getValue(accent)
    }

    fun of(appearance: Appearance, system: SystemColors?): Map<Role, Tone> = buildMap {
        val isGraphite = appearance.dark == Appearance.Dark.GRAPHITE
        val ofPhone = system.takeIf { appearance.accent == Appearance.Accent.SYSTEM }
        if (ofPhone != null) {
            put(Role.PRIMARY, Tone(ofPhone.primaryLight, ofPhone.primaryDark))
            put(Role.ON_PRIMARY, Tone(WHITE, ofPhone.onPrimaryDark))
            put(Role.BOTTOM_BAR, Tone(ofPhone.barLight, null))
            put(Role.TINT, Tone(ofPhone.tintLight, null))
        } else ACCENTS[appearance.accent]?.let { accent ->
            val light = accent.light!!
            put(Role.PRIMARY, accent)
            put(Role.ON_PRIMARY, Tone(WHITE, INK))
            put(Role.BOTTOM_BAR, Tone(mix(light, INK, 0.2f), null))
            put(Role.TINT, Tone(mix(light, WHITE, 0.92f), null))
        }
        if (ofPhone != null || isGraphite) {
            put(Role.BACKGROUND, Tone(ofPhone?.lightBackground, if (isGraphite) ofPhone?.darkBackground ?: 0xFF1A1B1E.toInt() else null))
            put(Role.BACKDROP, Tone(ofPhone?.backdropLight, if (isGraphite) ofPhone?.darkBackground ?: 0xFF1A1B1E.toInt() else null))
        }
        if (isGraphite) {
            put(Role.SURFACE, Tone(null, ofPhone?.darkSurface ?: 0xFF27292D.toInt()))
            put(Role.SHEET_HEADER, Tone(null, ofPhone?.darkSurface ?: 0xFF27292D.toInt()))
        }
    }

    /** From [color] to [other], the [share] of the way. */
    private fun mix(color: Int, other: Int, share: Float): Int = listOf(16, 8, 0).fold(0xFF) { mixed, shift ->
        val from = color shr shift and 0xFF
        (mixed shl 8) or (from + ((other shr shift and 0xFF) - from) * share).toInt()
    }
}

/** How well one colour is told from the other, from 1 to 21 (WCAG): words need 4.5. */
fun contrast(a: Int, b: Int): Double {
    val (dark, light) = listOf(luminance(a), luminance(b)).sorted()
    return (light + 0.05) / (dark + 0.05)
}

internal fun luminance(color: Int): Double {
    fun part(shift: Int): Double {
        val value = (color shr shift and 0xFF) / 255.0
        return if (value <= 0.03928) value / 12.92 else ((value + 0.055) / 1.055).pow(2.4)
    }
    return 0.2126 * part(16) + 0.7152 * part(8) + 0.0722 * part(0)
}
