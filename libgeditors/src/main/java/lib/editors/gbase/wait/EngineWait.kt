package lib.editors.gbase.wait

import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Waiting for something the engine does: nothing is told about what is quick, [show] tells what
 * takes a moment, and what doesn't end has a way out. The engine's thread can't be stopped, so
 * every [patienceMs] [ask] offers to go on waiting (true) or to [reopen] the document.
 */
class EngineWait(
    private val show: () -> Unit,
    private val hide: () -> Unit,
    private val ask: suspend () -> Boolean,
    private val reopen: () -> Unit,
    private val shownAfterMs: Long = SHOWN_AFTER_MS,
    private val patienceMs: Long = PATIENCE_MS
) {

    /** Runs [work]; [ask] is cancelled if it ends meanwhile. */
    suspend fun <T> during(work: suspend () -> T): T = coroutineScope {
        val watch = launch {
            delay(shownAfterMs)
            show()
            delay(patienceMs - shownAfterMs)
            while (ask()) delay(patienceMs)
            reopen()
        }
        try {
            work()
        } finally {
            watch.cancel()
            hide()
        }
    }

    companion object {
        const val SHOWN_AFTER_MS = 400L
        const val PATIENCE_MS = 30_000L
    }
}
