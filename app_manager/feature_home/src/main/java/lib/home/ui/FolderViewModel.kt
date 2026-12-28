package lib.home.ui

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import lib.home.DocumentKind
import lib.home.FolderEntry
import lib.home.FolderLook
import lib.home.FolderOrder
import lib.home.LabelColor
import lib.home.NewName
import lib.home.R
import lib.home.engine.DocumentChanges
import lib.home.engine.DocumentLabels
import lib.home.engine.FolderReader
import lib.home.engine.PinnedFolderStore
import lib.home.shown

/** The pinned folder that is open and the ones in it, up to the one that is shown. */
class FolderViewModel(application: Application) : AndroidViewModel(application) {

    data class Place(val uri: Uri, val name: String)

    data class State(
        val places: List<Place> = emptyList(),
        val entries: List<FolderEntry> = emptyList(),
        val others: Int = 0,
        val look: FolderLook = FolderLook(),
        /** Of the entries, by their ids; the ones in use here, and the one whose entries are shown (null for any). */
        val labels: Map<String, LabelColor> = emptyMap(),
        val usedLabels: List<LabelColor> = emptyList(),
        val label: LabelColor? = null,
        val isLoading: Boolean = true,
        val isFailed: Boolean = false,
        val isPinned: Boolean = true,
        /** Changes when the covers may be others. */
        val coversAt: Int = 0
    )

    private val reader = FolderReader(application)
    private val pinned = PinnedFolderStore(application)
    private val labelStore = DocumentLabels(application)
    private val shownState = MutableStateFlow(State(look = pinned.look))
    private var all: List<FolderEntry> = emptyList()
    private var loading: Job? = null

    val state: StateFlow<State> = shownState.asStateFlow()

    fun start(uri: Uri, name: String) {
        if (shownState.value.places.isEmpty()) go(listOf(Place(uri, name)))
    }

    fun open(entry: FolderEntry) = go(shownState.value.places + Place(uriOf(entry), entry.name))

    /** The folder before; false if it's the pinned one. */
    fun back(): Boolean {
        val places = shownState.value.places
        if (places.size < 2) return false
        go(places.dropLast(1))
        return true
    }

    fun uriOf(entry: FolderEntry): Uri = reader.uriOf(shownState.value.places.last().uri, entry)

    fun sort(order: FolderOrder) = look { it.copy(order = order) }

    fun showAsList(isList: Boolean) = look { it.copy(isList = isList) }

    private fun look(change: (FolderLook) -> FolderLook) {
        pinned.look = change(shownState.value.look)
        shownState.update { it.copy(look = pinned.look).listed() }
    }

    /** Only the entries with the [label] from now on; with any for null. */
    fun showLabel(label: LabelColor?) = shownState.update { it.copy(label = label).listed() }

    fun label(entry: FolderEntry, label: LabelColor?) {
        labelStore.set(uriOf(entry).toString(), label)
        shownState.update { it.labelled().listed() }
    }

    private fun State.labelled(): State {
        if (places.isEmpty()) return this
        val known = labelStore.read()
        val found = all.mapNotNull { entry -> known.of(labelStore.key(reader.uriOf(places.last().uri, entry).toString()))?.let { entry.id to it } }.toMap()
        val used = found.values.distinct().sorted()
        return copy(labels = found, usedLabels = used, label = label.takeIf { it in used })
    }

    private fun State.listed() = copy(entries = all.shown(look.order).filter { label == null || labels[it.id] == label })

    fun pin() {
        val place = shownState.value.places.last()
        pinned.pinInside(place.uri, place.name)
        shownState.update { it.copy(isPinned = isPinned(place)) }
    }

    fun unpin() {
        val place = shownState.value.places.last()
        pinned.unpin(place.uri.toString())
        shownState.update { it.copy(isPinned = false) }
    }

    /** Reads the folder again: a document may be new or changed. */
    fun refresh() {
        if (shownState.value.places.isNotEmpty()) load(shownState.value.places.last())
        // The editor that was closed keeps the cover a little later
        viewModelScope.launch {
            for (wait in COVER_WAITS_MS) {
                delay(wait)
                shownState.update { it.copy(coversAt = it.coversAt + 1) }
            }
        }
    }

    fun create(kind: DocumentKind, onCreated: (Uri?, String) -> Unit) {
        val (name, extension, type) = when (kind) {
            DocumentKind.CELLS -> Triple(R.string.home_new_spreadsheet_name, "xlsx", OFFICE + "spreadsheetml.sheet")
            DocumentKind.SLIDES -> Triple(R.string.home_new_presentation_name, "pptx", OFFICE + "presentationml.presentation")
            else -> Triple(R.string.home_new_document_name, "docx", OFFICE + "wordprocessingml.document")
        }
        val folder = shownState.value.places.last().uri
        val title = getApplication<Application>().getString(name)
        viewModelScope.launch {
            val created = withContext(Dispatchers.IO) {
                runCatching { reader.create(folder, title, extension, type, all.map { it.name }) }
                    .onFailure { Log.w(TAG, "can't create the document", it) }.getOrNull()
            }
            onCreated(created, type)
        }
    }

    /** The new name of the entry for what was typed. */
    fun nameOf(entry: FolderEntry, typed: String): NewName = NewName.of(entry, typed, all)

    fun rename(entry: FolderEntry, name: String, onFailed: () -> Unit) = change(onFailed) { context ->
        val from = uriOf(entry)
        val to = reader.rename(from, name)
        if (entry.isFolder) {
            pinned.renamed(from.toString(), to, name)
            labelStore.follow(from.toString(), to.toString())
        } else DocumentChanges.onRenamed(context, from.toString(), to)
    }

    fun delete(entry: FolderEntry, onFailed: () -> Unit) = change(onFailed) { context ->
        val uri = uriOf(entry)
        reader.delete(uri)
        labelStore.set(uri.toString(), null)
        if (entry.isFolder) pinned.unpin(uri.toString()) else DocumentChanges.onDeleted(context, uri.toString())
    }

    /** False if there is something with that name. */
    fun createFolder(typed: String, onFailed: () -> Unit): Boolean {
        val name = (NewName.of(FolderEntry("", "", FolderEntry.FOLDER), typed, all) as? NewName.Renamed)?.name ?: return false
        val folder = shownState.value.places.last().uri
        change(onFailed) { reader.createFolder(folder, name) }
        return true
    }

    private fun change(onFailed: () -> Unit, work: suspend (Application) -> Unit) {
        viewModelScope.launch {
            val isDone = withContext(Dispatchers.IO) { runCatching { work(getApplication()) }.onFailure { Log.w(TAG, "can't change it", it) }.isSuccess }
            if (!isDone) onFailed()
            refresh()
        }
    }

    private fun go(places: List<Place>) {
        all = emptyList()
        shownState.update { it.copy(places = places, entries = emptyList(), labels = emptyMap(), usedLabels = emptyList(), label = null, others = 0, isPinned = isPinned(places.last())) }
        load(places.last())
    }

    private fun isPinned(place: Place) = pinned.read().isPinned(place.uri.toString())

    private fun load(place: Place) {
        loading?.cancel()
        shownState.update { it.copy(isLoading = true, isFailed = false) }
        loading = viewModelScope.launch {
            try {
                // A cloud app may give the folder in parts
                for (attempt in 1..CLOUD_ATTEMPTS) {
                    val listing = withContext(Dispatchers.IO) { reader.list(place.uri) }
                    all = listing.entries
                    shownState.update { state ->
                        state.labelled().listed().copy(
                            others = all.count { !it.isFolder && !it.opens },
                            isLoading = listing.isLoading && attempt < CLOUD_ATTEMPTS
                        )
                    }
                    if (!listing.isLoading) break
                    delay(CLOUD_WAIT_MS)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "can't read the folder", e)
                shownState.update { it.copy(isLoading = false, isFailed = true) }
            }
        }
    }

    private companion object {
        const val OFFICE = "application/vnd.openxmlformats-officedocument."
        const val CLOUD_ATTEMPTS = 30
        const val CLOUD_WAIT_MS = 700L
        val COVER_WAITS_MS = listOf(0L, 1_500L, 3_000L)
        val TAG: String = FolderViewModel::class.java.simpleName
    }
}
