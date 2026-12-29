package lib.editors.base.engine

import android.graphics.Bitmap
import android.util.Log

internal class NativeEditorDocument(private var handle: Long) : EditorDocument {

    override var forgetDeleted: ((String) -> Boolean)? = null

    // A closed document has no pages, saves nothing (-1) and runs no scripts (IllegalStateException),
    // instead of the engine crashing on it
    override val pageCount: Int
        get() = if (handle == 0L) 0 else NativeEngine.nativeGetPageCount(handle)

    override fun pageSize(page: Int): PageSize {
        if (handle == 0L) return NO_PAGE
        val size = NativeEngine.nativeGetPageSize(handle, page)
        return PageSize(size[0], size[1])
    }

    override fun renderTile(page: Int, pageWidth: Int, pageHeight: Int, x: Int, y: Int, bitmap: Bitmap): Boolean =
        handle != 0L && EngineSteps.engine.at("draw") {
            orElse(false) { NativeEngine.nativeRenderTile(handle, page, pageWidth, pageHeight, x, y, bitmap) }
        }

    override fun save(path: String, extension: String): Int =
        if (handle == 0L) -1 else EngineSteps.engine.at("save") { orElse(-1) { NativeEngine.nativeSave(handle, path, extension) } }

    override fun setPassword(password: String) {
        if (handle != 0L) NativeEngine.nativeSetPassword(handle, password)
    }

    override fun prepareThemes(): Int = if (handle == 0L) 0 else NativeEngine.nativePrepareThemes(handle)

    override fun execute(script: String): String {
        check(handle != 0L) { "the document is closed" }
        return EngineSteps.engine.at(EngineSteps.nameOf(script)) { String(NativeEngine.nativeExecute(handle, script), Charsets.UTF_8) }
    }

    override fun close() {
        if (handle != 0L) {
            NativeEngine.nativeDestroyDocument(handle)
            handle = 0L
        }
    }
}

// Of a document that is closed: nothing is drawn of it
internal val NO_PAGE = PageSize(210.0, 297.0)

/** What the engine gives, or [other] where it fails (IllegalStateException): a page not drawn is better than no app. */
internal fun <T> orElse(other: T, action: () -> T): T = try {
    action()
} catch (e: IllegalStateException) {
    Log.e("NativeEngine", "failed", e)
    other
}
