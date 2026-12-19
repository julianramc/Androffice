package lib.ocr.scan

/**
 * Finds the sheet on a photo: the largest light part of it, on a darker table. Works on a small
 * copy of the photo (a few hundred pixels a side), given as brightness from 0 to 255.
 */
object EdgeFinder {

    /** Less than this part of the picture isn't a sheet. */
    private const val MIN_AREA = 0.15f
    /** Below this, the picture has no light and dark parts. */
    private const val MIN_CONTRAST = 20

    /** The sheet's corners, or null if none is clear: then the user marks them. */
    fun find(brightness: IntArray, width: Int, height: Int): Quad? {
        require(brightness.size == width * height)
        val threshold = threshold(brightness)
        val light = brightness.filter { it > threshold }
        val dark = brightness.filter { it <= threshold }
        if (light.isEmpty() || dark.isEmpty() || light.average() - dark.average() < MIN_CONTRAST) return null

        // The largest part of light pixels that touch each other
        val part = IntArray(brightness.size) { -1 }
        val queue = IntArray(brightness.size)
        var largest = -1
        var largestSize = 0
        var parts = 0
        for (start in brightness.indices) {
            if (brightness[start] <= threshold || part[start] >= 0) continue
            val id = parts++
            var head = 0
            var tail = 0
            queue[tail++] = start
            part[start] = id
            while (head < tail) {
                val pixel = queue[head++]
                val x = pixel % width
                val y = pixel / width
                fun visit(next: Int) {
                    if (brightness[next] > threshold && part[next] < 0) {
                        part[next] = id
                        queue[tail++] = next
                    }
                }
                if (x > 0) visit(pixel - 1)
                if (x < width - 1) visit(pixel + 1)
                if (y > 0) visit(pixel - width)
                if (y < height - 1) visit(pixel + width)
            }
            if (tail > largestSize) {
                largestSize = tail
                largest = id
            }
        }
        if (largestSize < MIN_AREA * brightness.size) return null

        // Its corners are its farthest pixels towards each corner of the picture
        var topLeft = 0
        var bottomRight = 0
        var topRight = 0
        var bottomLeft = 0
        var first = true
        for (pixel in part.indices) {
            if (part[pixel] != largest) continue
            if (first) {
                topLeft = pixel; bottomRight = pixel; topRight = pixel; bottomLeft = pixel
                first = false
                continue
            }
            val x = pixel % width
            val y = pixel / width
            if (x + y < sum(topLeft, width)) topLeft = pixel
            if (x + y > sum(bottomRight, width)) bottomRight = pixel
            if (x - y > difference(topRight, width)) topRight = pixel
            if (x - y < difference(bottomLeft, width)) bottomLeft = pixel
        }
        fun point(pixel: Int) = Point(pixel % width + 0.5f, pixel / width + 0.5f)
        return Quad(point(topLeft), point(topRight), point(bottomRight), point(bottomLeft))
    }

    private fun sum(pixel: Int, width: Int) = pixel % width + pixel / width
    private fun difference(pixel: Int, width: Int) = pixel % width - pixel / width

    /** Otsu's threshold: the brightness that best splits the picture in a light and a dark part. */
    fun threshold(brightness: IntArray): Int {
        val histogram = IntArray(256)
        brightness.forEach { histogram[it.coerceIn(0, 255)]++ }
        val total = brightness.size.toDouble()
        val sumAll = (0..255).sumOf { it.toDouble() * histogram[it] }
        var sumDark = 0.0
        var countDark = 0.0
        var best = 0
        var bestVariance = -1.0
        for (level in 0..255) {
            countDark += histogram[level]
            if (countDark == 0.0) continue
            val countLight = total - countDark
            if (countLight == 0.0) break
            sumDark += level.toDouble() * histogram[level]
            val meanDark = sumDark / countDark
            val meanLight = (sumAll - sumDark) / countLight
            val variance = countDark * countLight * (meanDark - meanLight) * (meanDark - meanLight)
            if (variance > bestVariance) {
                bestVariance = variance
                best = level
            }
        }
        return best
    }

    /** How light a color (ARGB) looks, from 0 to 255. */
    fun brightness(color: Int): Int {
        val red = color shr 16 and 0xFF
        val green = color shr 8 and 0xFF
        val blue = color and 0xFF
        return (red * 299 + green * 587 + blue * 114) / 1000
    }
}
