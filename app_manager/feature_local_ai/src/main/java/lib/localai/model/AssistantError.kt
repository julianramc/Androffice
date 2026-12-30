package lib.localai.model

/** Why the assistant couldn't do its work. */
enum class AssistantError {
    MEMORY, NO_ROOM, MODEL_MISSING, MODEL_DAMAGED, OTHER_APP, NO_TEXT, CLOSED, OTHER;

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
                causes.any { it is OtherAppBusy } -> OTHER_APP
                tells(ROOM_WORDS) -> NO_ROOM
                causes.any { it is OutOfMemoryError } || tells(MEMORY_WORDS) -> MEMORY
                !isIntact() -> MODEL_DAMAGED
                else -> OTHER
            }
        }

        /** What is wrong with the text itself, before anything else is tried. */
        fun ofText(text: String): AssistantError? = NO_TEXT.takeIf { text.none { it.isLetterOrDigit() } }

        /**
         * After the process with the model died: the [reason] and the [status] that Android 11 or later
         * knows. Some devices only tell that it was killed, which is what they do when memory is short.
         */
        fun ofDeath(reason: Int?, status: Int = 0): AssistantError = when (reason) {
            LOW_MEMORY, EXCESSIVE_USE -> MEMORY
            SIGNALED -> if (status == SIGKILL) MEMORY else CLOSED
            else -> CLOSED
        }

        // android.app.ApplicationExitInfo.REASON_…
        internal const val SIGNALED = 2
        internal const val LOW_MEMORY = 3
        internal const val EXCESSIVE_USE = 9
        private const val SIGKILL = 9
        private const val MAX_CAUSES = 10
    }
}
