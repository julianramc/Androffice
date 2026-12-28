package lib.home.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.InputStream

/** The pictures of the templates' first pages, those shown last kept in memory. */
internal object TemplatePictures {

    private const val MOST = 40
    private val drawn = LruCache<String, Bitmap>(MOST)

    fun kept(key: String): Bitmap? = drawn[key]

    suspend fun of(key: String, open: () -> InputStream): Bitmap? = drawn[key] ?: withContext(Dispatchers.IO) {
        runCatching { open().use(BitmapFactory::decodeStream) }.getOrNull()?.also { drawn.put(key, it) }
    }

    fun language(context: Context): String = context.resources.configuration.locales[0].language
}
