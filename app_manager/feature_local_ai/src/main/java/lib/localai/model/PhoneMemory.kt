package lib.localai.model

/**
 * Whether a model fits into the phone's memory. Phones tell a bit less than they are sold with:
 * one of 12 GB has 11 and something.
 */
class PhoneMemory(val totalBytes: Long, val freeBytes: Long) {

    enum class Fit {
        /** It works, with other apps open too. */
        GOOD,

        /** It may be slow, or close for lack of memory. */
        TIGHT,

        /** It would hardly begin. */
        TOO_LARGE
    }

    /** The memory it's sold with, in GB. */
    val gigabytes = SIZES.firstOrNull { totalBytes <= it * GIGABYTE } ?: ((totalBytes + GIGABYTE - 1) / GIGABYTE).toInt()

    /** How much of it is in use, from 0 to 1. */
    val used = if (totalBytes > 0) (1 - freeBytes.toFloat() / totalBytes).coerceIn(0f, 1f) else 0f

    /** For one that needs phones of [memoryGb], with a file of [size] bytes. */
    fun fit(memoryGb: Int, size: Long): Fit = when {
        gigabytes >= memoryGb && totalBytes - size > SYSTEM -> Fit.GOOD
        // The whole of it has to be in the memory while it works
        size + SYSTEM / 2 > totalBytes -> Fit.TOO_LARGE
        else -> Fit.TIGHT
    }

    /** The largest that works well, else the smallest one; [needs]: the GB and bytes of each. */
    fun best(needs: List<Pair<Int, Long>>): Int {
        val good = needs.indices.filter { fit(needs[it].first, needs[it].second) == Fit.GOOD }
        return good.maxByOrNull { needs[it].second } ?: needs.indices.minBy { needs[it].second }
    }

    private companion object {
        const val GIGABYTE = 1L shl 30
        const val SYSTEM = 3 * GIGABYTE / 2
        val SIZES = listOf(1, 2, 3, 4, 6, 8, 12, 16, 18, 24, 32)
    }
}
