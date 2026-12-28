package lib.localai.model

import android.os.Bundle
import android.os.ParcelFileDescriptor
import lib.localai.text.AssistantTask
import java.io.File

// What the app and the processes with the models tell each other

/** What is asked of a model. [argument]: the question, or the language to translate into, and [language]: the user's, both in English. */
internal class Work(
    val model: InstalledModel,
    val engine: Engine,
    val task: AssistantTask,
    val argument: String,
    val language: String
) {
    /** [document]: where its text can be read, which is too long for a message. */
    fun toBundle(document: ParcelFileDescriptor) = model.toBundle().apply {
        putString(ENGINE, engine.name)
        putString(TASK, task.name)
        putString(ARGUMENT, argument)
        putString(LANGUAGE, language)
        putParcelable(DOCUMENT, document)
    }

    companion object {
        private const val ENGINE = "engine"
        private const val TASK = "task"
        private const val ARGUMENT = "argument"
        private const val LANGUAGE = "language"
        private const val DOCUMENT = "document"

        fun of(bundle: Bundle) = Work(
            model = modelOf(bundle),
            engine = Engine.valueOf(bundle.getString(ENGINE)!!),
            task = AssistantTask.valueOf(bundle.getString(TASK)!!),
            argument = bundle.getString(ARGUMENT).orEmpty(),
            language = bundle.getString(LANGUAGE).orEmpty()
        )

        @Suppress("DEPRECATION")
        fun document(bundle: Bundle): ParcelFileDescriptor = bundle.getParcelable(DOCUMENT)!!
    }
}

/** How the work goes: [text] is the whole of what there is, in the part [part] of [parts]. */
internal data class Progress(val text: String = "", val part: Int = 0, val parts: Int = 0)

/** On what the work was done, and how long it took. */
internal data class Done(val engine: Engine, val ms: Long)

internal fun InstalledModel.toBundle() = Bundle().apply {
    putString(FILE, file.path)
    putInt(MAX_TOKENS, maxTokens)
    putBoolean(IS_CHAT_ML, isChatMl)
    putString(OFFERED, offered?.name)
}

internal fun modelOf(bundle: Bundle): InstalledModel {
    val file = File(bundle.getString(FILE)!!)
    val offered = AiModel.entries.firstOrNull { it.name == bundle.getString(OFFERED) }
    return if (offered != null) InstalledModel(offered, file) else InstalledModel(file, bundle.getInt(MAX_TOKENS), bundle.getBoolean(IS_CHAT_ML))
}

private const val FILE = "file"
private const val MAX_TOKENS = "maxTokens"
private const val IS_CHAT_ML = "isChatMl"
private const val OFFERED = "offered"
