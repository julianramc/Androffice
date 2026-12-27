package lib.localai.model

import java.io.File
import java.io.RandomAccessFile
import java.util.Properties

/** What the assistant was working with. */
data class Running(val id: String, val engine: Engine)

/**
 * The settings of the AI on the device. In a file that is read each time, as the app's settings and
 * the assistant are in processes of their own, and shared preferences don't reach another one.
 *
 * [device]: changes with the device's system. A new one can bring another driver for the GPU, so
 * that models are tried there again.
 */
class AiSettings(private val file: File, private val device: String) {

    var gpu: Boolean
        get() = read().getProperty(GPU) == "true"
        set(value) = change { put(GPU, value.toString()) }

    /** The id of the model to use, or null for the best one that is there. */
    var chosen: String?
        get() = read().getProperty(CHOSEN)
        set(value) = change { set(CHOSEN, value) }

    /** Stays there if the assistant's process dies: see [lib.localai.ui.Closing]. */
    var running: Running?
        get() = read().getProperty(RUNNING)?.let { text ->
            val engine = Engine.entries.firstOrNull { it.name == text.substringBefore(' ') } ?: return null
            Running(text.substringAfter(' '), engine)
        }
        set(value) = change { set(RUNNING, value?.let { "${it.engine} ${it.id}" }) }

    /** How the model did on this device's GPU, or null if it wasn't tried. */
    fun check(id: String): GpuCheck? {
        val text = read().getProperty(CHECK + id) ?: return null
        return if (text.substringAfter('|') == device) GpuCheck.of(text.substringBefore('|')) else null
    }

    fun save(id: String, check: GpuCheck) = change { put(CHECK + id, "$check|$device") }

    /** After the model was deleted, or another one took its place. */
    fun forget(id: String) = change {
        remove(CHECK + id)
        if (getProperty(CHOSEN) == id) remove(CHOSEN)
    }

    private fun Properties.set(key: String, value: String?) {
        if (value == null) remove(key) else put(key, value)
    }

    private fun read() = Properties().apply {
        if (runCatching { file.inputStream().use(::load) }.isFailure) clear()
    }

    private fun change(edit: Properties.() -> Unit) = synchronized(LOCK) {
        file.parentFile?.mkdirs()
        // Among the processes
        RandomAccessFile(File(file.path + ".lock"), "rw").use { lock ->
            lock.channel.lock()
            val changed = File(file.path + ".new")
            changed.outputStream().use { read().apply(edit).store(it, null) }
            // At once, so that nobody reads half of it
            changed.renameTo(file)
        }
        Unit
    }

    private companion object {
        const val GPU = "gpu"
        const val CHOSEN = "chosen"
        const val RUNNING = "running"
        const val CHECK = "gpu.check."
        val LOCK = Any()
    }
}
