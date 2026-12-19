package lib.search.ui

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import lib.ocr.OfflineText
import lib.search.IndexPlan
import lib.search.SearchQuery
import lib.search.Snippet
import lib.search.engine.DocumentFiles
import lib.search.engine.SearchIndex
import java.io.File

/** A document found, with the part of it around the words. */
internal data class Result(val path: String, val name: String, val folder: String, val modified: Long, val snippet: Snippet)

internal data class SearchState(
    val query: String = "",
    val results: List<Result>? = null,
    /** Files read for the index so far, and how many must be. */
    val indexing: Pair<Int, Int>? = null,
    val indexed: Int = 0,
    /** Photos and scanned pages are read too (slower). */
    val readScans: Boolean = false
)

internal class SearchViewModel(application: Application) : AndroidViewModel(application) {

    private val preferences = application.getSharedPreferences("document_search", Context.MODE_PRIVATE)
    private val index = SearchIndex(application)
    private val files = DocumentFiles(application)
    private val temporary = File(application.cacheDir, "search").apply { deleteRecursively(); mkdirs() }

    private val _state = MutableStateFlow(SearchState(readScans = preferences.getBoolean(READ_SCANS, false)))
    val state = _state.asStateFlow()

    private var indexJob: Job? = null
    private var searchJob: Job? = null

    init {
        update()
    }

    /** Brings the index up to date with the files on the device: only new and changed ones are read. */
    fun update() {
        indexJob?.cancel()
        indexJob = viewModelScope.launch {
            val readScans = _state.value.readScans
            withContext(Dispatchers.IO) {
                _state.update { it.copy(indexed = index.count()) }
                val plan = IndexPlan.of(index.stamps(readScans), files.list(files.roots(), readScans))
                index.forget(plan.toForget)
                if (plan.toRead.isEmpty()) return@withContext
                _state.update { it.copy(indexing = 0 to plan.toRead.size) }
                OfflineText(getApplication<Application>()).use { reader ->
                    plan.toRead.forEachIndexed { done, file ->
                        try {
                            val source = File(file.path)
                            val text = files.text(source, readScans, reader, temporary)
                            index.put(file.path, source.name, file.stamp, readScans, text)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            // Unreadable: it's tried again next time
                        } catch (_: OutOfMemoryError) {
                        }
                        _state.update { it.copy(indexing = done + 1 to plan.toRead.size) }
                        // What's indexed so far is found already
                        if ((done + 1) % REFRESH_EVERY == 0) search(_state.value.query, wait = false)
                    }
                }
            }
            _state.update { it.copy(indexing = null, indexed = withContext(Dispatchers.IO) { index.count() }) }
            search(_state.value.query, wait = false)
        }
    }

    fun setReadScans(read: Boolean) {
        preferences.edit().putBoolean(READ_SCANS, read).apply()
        _state.update { it.copy(readScans = read) }
        update()
    }

    fun search(text: String, wait: Boolean = true) {
        _state.update { it.copy(query = text) }
        searchJob?.cancel()
        val query = SearchQuery.of(text)
        if (query == null) {
            _state.update { it.copy(results = null) }
            return
        }
        searchJob = viewModelScope.launch {
            // While typing, once a word is written
            if (wait) delay(TYPING)
            val results = withContext(Dispatchers.IO) {
                runCatching { index.search(query) }.getOrDefault(emptyList()).map { found ->
                    Result(found.path, found.name, File(found.path).parentFile?.name.orEmpty(), found.modified, Snippet.of(found.text, query.words))
                }
            }
            _state.update { it.copy(results = results) }
        }
    }

    override fun onCleared() {
        index.close()
        temporary.deleteRecursively()
    }

    private companion object {
        const val READ_SCANS = "read_scans"
        const val REFRESH_EVERY = 25
        const val TYPING = 250L
    }
}
