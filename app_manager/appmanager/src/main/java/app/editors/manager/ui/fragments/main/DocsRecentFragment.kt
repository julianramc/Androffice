package app.editors.manager.ui.fragments.main

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.FileObserver
import android.provider.Settings
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.View
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.graphics.toArgb
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.ConcatAdapter
import app.documents.core.model.cloud.Recent
import app.documents.core.network.common.contracts.ApiContract
import app.documents.core.network.manager.models.explorer.CloudFile
import app.editors.manager.R
import app.editors.manager.managers.tools.HomeDocuments
import app.editors.manager.mvp.presenters.main.DocsRecentPresenter
import app.editors.manager.mvp.presenters.main.RecentState
import app.editors.manager.mvp.views.main.DocsRecentView
import app.editors.manager.ui.activities.main.IMainActivity
import app.editors.manager.ui.activities.main.IncomingFileActivity
import app.editors.manager.ui.activities.main.MainActivity
import app.editors.manager.ui.adapters.HomeHeaderAdapter
import app.editors.manager.ui.adapters.RecentAdapter
import app.editors.manager.ui.adapters.holders.factory.RecentHolderFactory
import app.editors.manager.ui.dialogs.explorer.ExplorerContextItem
import app.editors.manager.ui.dialogs.explorer.ExplorerContextState
import app.editors.manager.ui.views.custom.PlaceholderViews
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import app.editors.manager.ui.widgets.HomeWidget
import lib.compose.ui.theme.Accent
import lib.home.DocumentKind
import lib.home.LabelColor
import lib.home.PinnedFolders
import lib.home.Template
import lib.home.engine.CoverPictures
import lib.home.engine.DocumentLabels
import lib.home.engine.PinnedDocuments
import lib.home.engine.PinnedFolderStore
import lib.home.ui.FolderActivity
import lib.home.ui.HomeAction
import lib.home.ui.HomeListener
import lib.home.ui.LabelViews
import lib.home.ui.TemplatesActivity
import lib.home.ui.WorkItem
import lib.home.ui.accent
import lib.home.vault.VaultActivity
import lib.localai.ui.AssistantActivity
import lib.ocr.scan.ui.ScanActivity
import lib.pdftools.ui.PdfToolsActivity
import lib.search.ui.SearchActivity
import lib.toolkit.base.managers.covers.DocumentCovers
import lib.toolkit.base.managers.tools.DocumentShortcuts
import lib.toolkit.base.managers.tools.LocalContentTools
import lib.toolkit.base.managers.utils.EditType
import lib.toolkit.base.managers.utils.FileUtils.toByteArray
import lib.toolkit.base.managers.utils.RequestPermissions
import lib.toolkit.base.managers.utils.TimeUtils
import lib.toolkit.base.managers.utils.UiUtils
import lib.toolkit.base.ui.dialogs.common.CommonDialog
import moxy.presenter.InjectPresenter
import java.io.File
import java.util.Date

/**
 * The first screen: what to go on with, new documents and tools and the pinned folders (HomeHeader),
 * and below them the documents opened last.
 */
class DocsRecentFragment : DocsBaseFragment(), DocsRecentView, HomeListener {

    @InjectPresenter
    override lateinit var presenter: DocsRecentPresenter

    private var activity: IMainActivity? = null
    private var adapter: RecentAdapter? = null
    private var clearItem: MenuItem? = null

    private val header = HomeHeaderAdapter(this)
    private var loadingHome: Job? = null
    private var shownLabel: LabelColor? = null
    private var clicked: Recent? = null
    private val cloudFiles = CloudFilePicker(this) { message -> showSnackBar(message) }

    private val folderPicker = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { tree ->
        tree?.let(::pinFolder)
    }

    // The editor keeps a document's cover some time after it's left
    @Suppress("DEPRECATION")
    private val covers by lazy {
        val directory = DocumentCovers.directory(requireContext()).apply { mkdirs() }
        object : FileObserver(directory.path, MOVED_TO) {
            override fun onEvent(event: Int, path: String?) {
                recyclerView?.post { showHome(hasNewCovers = true) }
            }
        }
    }

    private val recentListener: (recent: Recent) -> Unit = { recent ->
        Debounce.perform(1000L) { presenter.openRecent(recent, EditType.Edit()) }
    }

    private val contextListener: (recent: Recent, position: Int, thumbnail: Bitmap) -> Unit = { recent, position, thumbnail ->
        val state = ExplorerContextState(
            item = CloudFile().apply {
                title = recent.name
                if (recent.isLocal) id = recent.path
                fileExst = recent.name.split(".").let { if (it.size > 1) it[it.size - 1] else "" }
            },
            sectionType = ApiContract.Section.Recent.type,
            headerInfo = (recent.source ?: getString(R.string.this_device)) +
                    getString(R.string.placeholder_point) +
                    TimeUtils.formatDate(Date(recent.date)),
            headerIcon = thumbnail.toByteArray()
        )
        clicked = recent
        presenter.onContextClick(recent, position)
        showExplorerContextBottomDialog(state)
    }

    private val readStorage = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        presenter.recreateStack()
        presenter.getRecentFiles()
    }

    override fun onAttach(context: Context) {
        super.onAttach(context)
        activity = if (context is IMainActivity) {
            context
        } else {
            throw RuntimeException(
                DocsRecentFragment::class.java.simpleName + " - must implement - " +
                        MainActivity::class.java.simpleName
            )
        }
    }

    override fun onCreateOptionsMenu(menu: Menu, inflater: MenuInflater) {
        super.onCreateOptionsMenu(menu, inflater)
        if (isResumed) {
            clearItem = menu.findItem(R.id.toolbar_item_empty_trash)
            clearItem?.isVisible = true
            clearItem?.let { item ->
                UiUtils.setMenuItemTint(requireContext(), item, lib.toolkit.base.R.color.colorPrimary)
            }
        }
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        when (item.itemId) {
            R.id.toolbar_item_empty_trash -> {
                showClearDialog()
            }
        }
        return super.onOptionsItemSelected(item)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        presenter.setSectionType(ApiContract.SectionType.LOCAL_RECENT)
        init()
    }

    override fun onPrepareOptionsMenu(menu: Menu) {
        super.onPrepareOptionsMenu(menu)
        setMenuSearchEnabled(true)
        mainItem?.isVisible = true
        clearItem?.let { item ->
            UiUtils.setMenuItemTint(requireContext(), item, lib.toolkit.base.R.color.colorPrimary)
        }
    }

    override fun onStateEmptyBackStack() {
        // stub
    }

    private fun init() {
        activity?.let { activity ->
            activity.setAppBarStates(false)
            activity.showNavigationButton(false)
            activity.showActionButton(false)
            activity.showAccount(false)
        }
        adapter = RecentAdapter(
            presenter.preferenceTool.isGridView,
            RecentHolderFactory(recentListener, contextListener)
        )
        recyclerView?.let {
            it.adapter = ConcatAdapter(ConcatAdapter.Config.Builder().setIsolateViewTypes(false).build(), header, adapter)
            it.setPadding(
                resources.getDimensionPixelSize(lib.toolkit.base.R.dimen.screen_left_right_padding),
                resources.getDimensionPixelSize(lib.toolkit.base.R.dimen.screen_top_bottom_padding),
                resources.getDimensionPixelSize(lib.toolkit.base.R.dimen.screen_left_right_padding),
                resources.getDimensionPixelSize(lib.toolkit.base.R.dimen.screen_bottom_padding)
            )
        }
        swipeRefreshLayout?.isEnabled = false
        checkStorage()
        setActionBarTitle(getString(R.string.fragment_home_title))
    }

    override fun onResume() {
        super.onResume()
        covers.startWatching()
        // Opened or changed elsewhere in the app meanwhile; what was searched for stays
        if (header.isShown) presenter.getRecentFiles()
    }

    override fun onDocumentRenamed() = presenter.getRecentFiles()

    override fun onPause() {
        covers.stopWatching()
        super.onPause()
    }

    // ---------------------------------------------------------------------------------
    // The header

    private fun showHome(hasNewCovers: Boolean = false) {
        if (view == null) return
        loadingHome?.cancel()
        loadingHome = viewLifecycleOwner.lifecycleScope.launch {
            val home = HomeDocuments(requireContext(), presenter.recentDataSource).read(shownLabel)
            shownLabel = home.label
            header.show(home.copy(hasRecent = adapter?.isEmpty() == false))
            HomeWidget.update(requireContext())
            if (hasNewCovers) adapter?.run { notifyItemRangeChanged(0, itemCount) }
        }
    }

    override fun onDocument(document: WorkItem) {
        Debounce.perform(1000L) {
            viewLifecycleOwner.lifecycleScope.launch {
                val recent = presenter.recentDataSource.getRecentList().firstOrNull { it.isLocal && it.path == document.address }
                if (recent != null) presenter.openRecent(recent, EditType.Edit())
                else IncomingFileActivity.show(requireContext(), Uri.parse(document.address))
            }
        }
    }

    override fun onPin(document: WorkItem, pinned: Boolean) {
        PinnedDocuments(requireContext()).set(document.address, pinned)
        showHome()
    }

    override fun onIcon(document: WorkItem) {
        val context = requireContext().applicationContext
        viewLifecycleOwner.lifecycleScope.launch {
            val picture = CoverPictures.get(context).of(document.address, document.name)
            DocumentShortcuts(context).pin(document.address, document.name, picture, (DocumentKind.of(document.name).accent ?: Accent.DOCS).color(isLight = true).toArgb())
        }
    }

    override fun onVault() = VaultActivity.show(requireContext())

    override fun onPutInVault(document: WorkItem) {
        val file = DocumentCovers.addresses(requireContext()).path(document.address)?.let(::File)
        VaultActivity.show(requireContext(), if (file != null) Uri.fromFile(file) else Uri.parse(document.address))
    }

    override fun onLabel(document: WorkItem, label: LabelColor?) {
        DocumentLabels(requireContext()).set(document.address, label)
        showLabels()
    }

    override fun onShowLabel(label: LabelColor?) {
        shownLabel = label
        showHome()
    }

    private fun showLabels() {
        adapter?.run { notifyItemRangeChanged(0, itemCount) }
        showHome()
    }

    override fun onAction(action: HomeAction) {
        when (action) {
            HomeAction.DOCUMENT -> activity?.createDocument(LocalContentTools.DOCX_EXTENSION)
            HomeAction.SPREADSHEET -> activity?.createDocument(LocalContentTools.XLSX_EXTENSION)
            HomeAction.PRESENTATION -> activity?.createDocument(LocalContentTools.PPTX_EXTENSION)
            HomeAction.AI_ASSISTANT -> AssistantActivity.showStandalone(requireContext())
            HomeAction.SCAN -> ScanActivity.show(requireContext())
            HomeAction.PDF_TOOLS -> PdfToolsActivity.show(requireContext())
            HomeAction.SEARCH_ALL -> SearchActivity.show(requireContext())
            HomeAction.VOICE_NOTE -> activity?.createVoiceNote()
            HomeAction.OPEN -> cloudFiles.open()
        }
    }

    override fun onTemplate(template: Template) = TemplatesActivity.begin(requireContext(), template)

    override fun onTemplates() = TemplatesActivity.show(requireContext())

    override fun onFolder(folder: PinnedFolders.Folder) = FolderActivity.show(requireContext(), folder)

    override fun onPinFolder() {
        if (PinnedFolderStore(requireContext()).read().isFull) {
            showSnackBar(getString(lib.home.R.string.home_pin_full, PinnedFolders.MAX))
            return
        }
        try {
            folderPicker.launch(null)
            Toast.makeText(requireContext(), lib.home.R.string.home_pin_choose, Toast.LENGTH_LONG).show()
        } catch (_: ActivityNotFoundException) {
            showSnackBar(R.string.errors_unknown_error)
        }
    }

    override fun onUnpin(folder: PinnedFolders.Folder) {
        PinnedFolderStore(requireContext()).unpin(folder.uri)
        showSnackBar(lib.home.R.string.home_unpinned)
        showHome()
    }

    private fun pinFolder(tree: Uri) {
        val context = requireContext().applicationContext
        lifecycleScope.launch {
            // A cloud app is asked for the folder's name
            val result = withContext(Dispatchers.IO) { PinnedFolderStore(context).pin(tree) }
            showSnackBar(
                when (result) {
                    PinnedFolderStore.Result.PINNED -> getString(lib.home.R.string.home_pinned)
                    PinnedFolderStore.Result.FULL -> getString(lib.home.R.string.home_pin_full, PinnedFolders.MAX)
                    PinnedFolderStore.Result.NOT_ALLOWED -> getString(lib.home.R.string.home_pin_failed)
                }
            )
            showHome()
        }
    }

    // ---------------------------------------------------------------------------------

    override fun onAcceptClick(dialogs: CommonDialog.Dialogs?, value: String?, tag: String?) {
        requestManage()
    }

    private fun checkStorage() {
        when {
            Build.VERSION.SDK_INT < Build.VERSION_CODES.R -> {
                requestReadWritePermission()
            }
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> {
                presenter.getRecentFiles()
            }
        }
    }

    private fun requestReadWritePermission() {
        RequestPermissions(requireActivity().activityResultRegistry, { permissions ->
            if (permissions[Manifest.permission.WRITE_EXTERNAL_STORAGE] == true && permissions[Manifest.permission.READ_EXTERNAL_STORAGE] == true) {
                presenter.recreateStack()
                presenter.getRecentFiles()
            } else {
                swipeRefreshLayout?.isEnabled = false
                placeholderViews?.setTemplatePlaceholder(PlaceholderViews.Type.ACCESS)
            }
        }, arrayOf(Manifest.permission.WRITE_EXTERNAL_STORAGE, Manifest.permission.READ_EXTERNAL_STORAGE)).request()
    }

    override fun updateFiles(files: List<Recent>, sortByUpdated: Boolean) {
        if (files.isNotEmpty()) {
            adapter?.setRecent(files)
            recyclerView?.scrollToPosition(0)
            placeholderViews?.setVisibility(false)
            updateMenu(true)
        } else {
            placeholderViews?.setTemplatePlaceholder(PlaceholderViews.Type.SEARCH)
            updateMenu(false)
        }
        showHome()
    }

    override fun onSetGridView(isGrid: Boolean) {
        adapter?.isGrid = isGrid
        super.onSetGridView(isGrid)
    }

    private fun updateMenu(isEnable: Boolean) {
        if (menu != null && searchItem != null && deleteItem != null) {
            searchItem?.isEnabled = isEnable
            deleteItem?.isVisible = isEnable
        }
    }

    override fun onDeleteItem(position: Int) {
        adapter?.let { recentAdapter ->
            recentAdapter.removeItem(position)
            if (recentAdapter.isEmpty()) setEmpty()
        }
    }

    override fun onContextButtonClick(contextItem: ExplorerContextItem) {
        when (contextItem) {
            is ExplorerContextItem.Edit -> presenter.openRecent(editType = EditType.Edit())
            is ExplorerContextItem.View -> presenter.openRecent(editType = EditType.View())
            is ExplorerContextItem.Delete -> presenter.deleteRecent()
            ExplorerContextItem.Label -> clicked?.takeIf { it.isLocal }?.let { recent -> LabelViews.choose(requireContext(), recent.path, ::showLabels) }
            else -> super.onContextButtonClick(contextItem)
        }
    }

    override fun onRender(state: RecentState) {
        when (state) {
            is RecentState.RenderList -> {
                if (state.recents.isEmpty()) {
                    setEmpty()
                } else {
                    setRecent(state.recents)
                }
            }
        }
    }

    private fun setRecent(recent: List<Recent>) {
        setMenuVisibility(true)
        presenter.updateFiles(recent)
    }

    // The header tells what to begin with
    private fun setEmpty() {
        setMenuVisibility(false)
        adapter?.setRecent(emptyList())
        placeholderViews?.setVisibility(false)
        showHome()
    }

    override fun onStateUpdateFilter(isFilter: Boolean, value: String?) {
        super.onStateUpdateFilter(isFilter, value)
        activity?.showNavigationButton(isFilter)
        header.isShown = !isFilter
    }

    object Debounce {
        private var isClickable = true

        fun perform(timeMillis: Long, func: () -> Unit) {
            if (isClickable) {
                CoroutineScope(Dispatchers.Main).launch {
                    func.invoke()
                    isClickable = false
                    delay(timeMillis)
                    isClickable = true
                }
            }
        }
    }

    private fun showClearDialog() {
        UiUtils.showQuestionDialog(requireContext(), getString(R.string.clear_recents), acceptListener = {
            presenter.clearRecents()
        }, cancelListener = {
            // stub
        })
    }

    private fun requestManage() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                readStorage.launch(
                    Intent(
                        Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                        Uri.parse("package:" + requireContext().packageName)
                    )
                )
            }
        } catch (e: ActivityNotFoundException) {
            openItem?.isVisible = false
            swipeRefreshLayout?.isEnabled = false
            activity?.showActionButton(false)
            placeholderViews?.setTemplatePlaceholder(PlaceholderViews.Type.ACCESS)
        }
    }

    companion object {
        var TAG: String = DocsRecentFragment::class.java.simpleName

        fun newInstance(): DocsRecentFragment {
            return DocsRecentFragment()
        }

    }

}