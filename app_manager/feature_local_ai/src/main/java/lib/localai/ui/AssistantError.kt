package lib.localai.ui

import lib.localai.model.Engine
import lib.localai.model.Running

/** Why the assistant couldn't do its work. */
enum class AssistantError {
    MEMORY, NO_ROOM, MODEL_MISSING, MODEL_DAMAGED, NO_TEXT, OTHER;

    companion object {
        // MediaPipe tells what went wrong in words only
        private val MEMORY_WORDS = Regex("memory|bad_alloc|allocat|RESOURCE_EXHAUSTED|ENOMEM", RegexOption.IGNORE_CASE)
        private val ROOM_WORDS = Regex("no space left|ENOSPC", RegexOption.IGNORE_CASE)

        /** [isIntact]: whether the model's file is as it should be. It's read whole, so it's asked last. */
        fun of(error: Throwable, isModelThere: Boolean, isIntact: () -> Boolean): AssistantError {
            val causes = generateSequence(error) { it.cause }.take(MAX_CAUSES).toList()
            fun tells(words: Regex) = causes.any { cause -> cause.message?.let(words::containsMatchIn) == true }
            return when {
                !isModelThere -> MODEL_MISSING
                tells(ROOM_WORDS) -> NO_ROOM
                causes.any { it is OutOfMemoryError } || tells(MEMORY_WORDS) -> MEMORY
                !isIntact() -> MODEL_DAMAGED
                else -> OTHER
            }
        }

        /** What is wrong with the text itself, before anything else is tried. */
        fun ofText(text: String): AssistantError? = NO_TEXT.takeIf { text.none { it.isLetterOrDigit() } }

        private const val MAX_CAUSES = 10
    }
}

/** Why the assistant's process ended by itself while it was working. */
enum class Closing {
    MEMORY, GPU, UNKNOWN;

    companion object {
        // android.app.ApplicationExitInfo.REASON_…
        const val EXIT_SELF = 1
        const val SIGNALED = 2
        const val LOW_MEMORY = 3
        const val CRASH = 4
        const val CRASH_NATIVE = 5
        const val EXCESSIVE_USE = 9
        const val USER_REQUESTED = 10
        const val USER_STOPPED = 11
        const val UPDATED = 16
        private const val PERMISSION_CHANGED = 8
        private const val SIGKILL = 9

        private val ON_PURPOSE = setOf(EXIT_SELF, PERMISSION_CHANGED, USER_REQUESTED, USER_STOPPED, UPDATED)

        /**
         * [running]: what it left behind. [reason] and [status] come from Android 11 or later. Some
         * devices only tell that the process was killed, which is what they do when memory is short.
         */
        fun of(running: Running?, reason: Int?, status: Int = 0): Closing? = when {
            running == null || reason in ON_PURPOSE -> null
            running.engine == Engine.GPU -> GPU
            reason == LOW_MEMORY || reason == EXCESSIVE_USE || reason == SIGNALED && status == SIGKILL -> MEMORY
            else -> UNKNOWN
        }
    }
}
