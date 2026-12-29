package lib.editors.base.engine

import lib.toolkit.base.managers.utils.CrashLog
import lib.toolkit.base.managers.utils.KeptSteps

/**
 * The last things the engine did and the one it is at, to tell which one doesn't end: only what
 * it was asked for and the time it took, nothing of the document. Used from any thread. [kept]
 * outlives a crash in native code.
 */
class EngineSteps(private val kept: () -> KeptSteps? = { null }, private val now: () -> Long = { System.nanoTime() / 1_000_000 }) {

    private class Step(val name: String, val start: Long) {
        var took: Long? = null
    }

    private val steps = ArrayDeque<Step>()

    fun <T> at(name: String, action: () -> T): T {
        val step = Step(name, now())
        synchronized(steps) {
            steps.addLast(step)
            if (steps.size > MOST) steps.removeFirst()
        }
        val kept = kept()
        kept?.start(name)
        try {
            return action()
        } finally {
            synchronized(steps) { step.took = now() - step.start }
            kept?.end()
        }
    }

    /** One line for each, the last one last. */
    fun describe(): String = synchronized(steps) {
        steps.joinToString("\n") { step -> step.took?.let { "${step.name}: $it ms" } ?: "${step.name}: for ${now() - step.start} ms now" }
    }

    companion object {
        const val MOST = 40
        private val COMMAND = Regex("""eoEngine\.\w+""")

        /** The engine of this process. */
        val engine = EngineSteps(kept = { CrashLog.steps })

        /** What a script calls, without what it is given. */
        fun nameOf(script: String): String = COMMAND.find(script)?.value ?: "script"
    }
}
