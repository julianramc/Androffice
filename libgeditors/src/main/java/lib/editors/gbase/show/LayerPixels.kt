package lib.editors.gbase.show

/**
 * The engine's pictures over nothing, for Android: there the colors are already times their opacity,
 * and the engine gives them whole. What it leaves empty is white without any opacity, which would
 * be added to all that is under it and turn it white.
 */
internal object LayerPixels {

    /** [pixels] as Android keeps them in memory, with the opacity in the highest byte; changed in place. */
    fun timesOpacity(pixels: IntArray) {
        for (index in pixels.indices) {
            val pixel = pixels[index]
            val opacity = pixel ushr 24
            if (opacity == 255) continue
            fun part(shift: Int) = ((pixel ushr shift and 0xFF) * opacity + 127) / 255 shl shift
            pixels[index] = if (opacity == 0) 0 else (opacity shl 24) or part(16) or part(8) or part(0)
        }
    }
}
