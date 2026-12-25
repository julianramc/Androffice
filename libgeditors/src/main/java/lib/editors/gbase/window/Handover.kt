package lib.editors.gbase.window

/**
 * Something open that goes from an activity to the one that takes its place, when Android starts
 * it again for another screen: [keep] by the first, [take] by the second. What nobody takes is
 * closed ([clear]).
 */
internal class Handover<T : Any>(private val close: (T) -> Unit) {

    private var kept: T? = null

    fun keep(value: T) {
        clear()
        kept = value
    }

    fun take(): T? = kept.also { kept = null }

    fun clear() {
        take()?.let(close)
    }
}
