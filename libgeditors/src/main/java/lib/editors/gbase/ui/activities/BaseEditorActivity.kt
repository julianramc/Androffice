package lib.editors.gbase.ui.activities

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.os.SystemClock
import android.provider.OpenableColumns
import android.util.Log
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.view.MotionEvent
import android.view.Gravity
import android.view.KeyEvent
import android.view.KeyboardShortcutGroup
import android.view.KeyboardShortcutInfo
import android.view.Menu
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityManager
import android.text.InputType
import android.text.format.DateUtils
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.TextView
import android.content.ClipData
import android.content.ClipboardManager
import android.view.ViewGroup
import androidx.activity.OnBackPressedCallback
import android.widget.Toast
import androidx.activity.addCallback
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.doOnLayout
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import lib.editors.base.convert.DocumentConverter
import lib.editors.base.engine.Alignment
import lib.editors.base.engine.CoEditingConnection
import lib.editors.base.engine.DrawingFileResult
import lib.editors.base.engine.Comment
import lib.editors.base.engine.EditorDocument
import lib.editors.base.engine.EditorEngine
import lib.editors.base.engine.EditorSpelling
import lib.editors.base.engine.EditorState
import lib.editors.base.engine.EngineSteps
import lib.editors.base.engine.FillTarget
import lib.editors.base.engine.ListKind
import lib.editors.base.engine.Preview
import lib.editors.base.engine.Misspelling
import lib.editors.base.engine.SheetRegion
import lib.editors.base.engine.SheetState
import lib.editors.base.engine.SpellService
import lib.editors.base.engine.DocumentResult
import lib.editors.base.engine.FormField
import lib.editors.base.engine.NOT_FORGOTTEN
import lib.editors.base.engine.OutlineItem
import lib.editors.base.engine.PageEditProblem
import lib.editors.base.engine.PageSize
import lib.editors.base.engine.PdfImage
import lib.editors.base.engine.PdfMarkup
import lib.editors.base.engine.PdfMarkupKind
import lib.editors.base.engine.PlacedPdfImage
import lib.editors.base.engine.PagedDocument
import lib.editors.base.engine.TextBlock
import lib.editors.base.engine.TextFormat
import lib.editors.base.engine.TextOptions
import lib.editors.base.engine.ToolStates
import lib.editors.base.engine.TouchAction
import lib.editors.base.engine.WRITABLE_FORMATS
import lib.editors.gbase.R
import lib.editors.gbase.clipboard.CopyStore
import lib.editors.gbase.clipboard.withoutPictures
import lib.editors.gbase.command.Command
import lib.editors.gbase.draft.DraftStore
import lib.editors.gbase.draft.VersionStore
import lib.editors.gbase.formula.FunctionCatalog
import lib.editors.gbase.formula.FunctionHelp
import lib.editors.gbase.formula.functionNames
import lib.editors.gbase.ink.PenFilter
import lib.editors.gbase.keyboard.Shortcut
import lib.editors.gbase.keyboard.press
import lib.editors.gbase.keyboard.shortcutOf
import lib.editors.gbase.keyboard.writes
import lib.editors.gbase.menu.MenuPlace
import lib.editors.gbase.menu.cellMenu
import lib.editors.gbase.menu.textMenu
import lib.editors.gbase.nav.isTopic
import lib.editors.gbase.nav.sheetRows
import lib.editors.gbase.page.PageEditReport
import lib.editors.gbase.page.PageEditStep
import lib.editors.gbase.page.PageLook
import lib.editors.gbase.pdf.PageNumberFormat
import lib.editors.gbase.pdf.PdfContinuousTool
import lib.editors.gbase.pdf.PdfMarkupController
import lib.editors.gbase.pdf.PdfStampPlanner
import lib.editors.gbase.pdf.PdfToolAction
import lib.editors.gbase.pdf.StampPosition
import lib.editors.gbase.reader.AssistantAction
import lib.editors.gbase.reader.AssistantText
import lib.editors.gbase.reader.SheetContext
import lib.editors.gbase.reader.OcrSource
import lib.editors.gbase.reader.Chapter
import lib.editors.gbase.reader.LeftPlace
import lib.editors.gbase.reader.PageColors
import lib.editors.gbase.sidebar.SideKind
import lib.editors.gbase.sidebar.SideTab
import lib.editors.gbase.sidebar.sideTabs
import lib.editors.gbase.sidebar.usable
import lib.editors.gbase.theme.EditorAccent
import lib.editors.gbase.toolbar.QuickTools
import lib.editors.gbase.ui.clipboard.EditorClipboard
import lib.editors.gbase.ui.speech.DocumentSpeech
import lib.editors.gbase.ui.speech.PagesSpeech
import lib.editors.gbase.ui.speech.Dictation
import lib.editors.gbase.ui.speech.ReadAloud
import lib.editors.gbase.ui.speech.ReadAloudSecondService
import lib.editors.gbase.ui.speech.ReadAloudService
import lib.editors.gbase.ui.speech.SheetSpeech
import lib.editors.gbase.ui.speech.SpeechSource
import lib.editors.gbase.ui.views.BadgeButton
import lib.editors.gbase.ui.views.DocumentView
import lib.editors.gbase.ui.views.EditorColumn
import lib.editors.gbase.ui.views.SheetView
import lib.editors.gbase.ui.views.TopButtons
import lib.editors.gbase.ui.views.cellReference
import lib.editors.gbase.toolbar.toolContext
import lib.editors.gbase.ribbon.Ribbon
import lib.editors.gbase.ribbon.RibbonFormat
import lib.editors.gbase.ribbon.RibbonKind
import lib.editors.gbase.ribbon.RibbonPlace
import lib.editors.gbase.ribbon.RibbonTab
import lib.editors.gbase.ribbon.RibbonTool
import lib.editors.gbase.wait.EngineWait
import lib.editors.gbase.window.EditorHandover
import lib.editors.gbase.window.OpenEditor
import lib.toolkit.base.managers.colors.AppColors
import lib.toolkit.base.managers.colors.Role
import lib.toolkit.base.managers.covers.Cover
import lib.toolkit.base.managers.tools.DocumentShortcuts
import lib.toolkit.base.managers.tools.renamed
import lib.toolkit.base.managers.utils.CrashLog
import lib.toolkit.base.managers.utils.EditType
import lib.toolkit.base.managers.utils.EditorDictionaries
import lib.toolkit.base.managers.utils.EditorWindow
import lib.toolkit.base.managers.utils.EditorWindowLocks
import lib.toolkit.base.managers.utils.EditorWindows
import lib.toolkit.base.managers.utils.EditorsContract
import lib.toolkit.base.managers.utils.EditorsType
import lib.toolkit.base.managers.utils.FileUtils
import lib.toolkit.base.managers.utils.IncomingFile
import lib.editors.resources.R as Resources
import java.io.File
import kotlin.coroutines.resume

/**
 * Base for the editor activities the app launches by class name (see [EditorsContract]).
 *
 * Documents and presentations on the device are opened by the editor engine, for editing unless
 * the app asks for viewing only. Slides are shown below each other, like pages. PDF, XPS and DjVu
 * files are shown read-only. Spreadsheets show one sheet at a time, with cells edited in a
 * formula bar (see [SpreadsheetUi]).
 *
 * Edits are saved into the document the app passed (the save button, leaving the editor and
 * going to the background save). The result then reports the document as modified, and the
 * app uploads it if it comes from a server.
 */
abstract class BaseEditorActivity : AppCompatActivity() {

    protected abstract val editorsType: EditorsType

    @Volatile
    private var document: EditorDocument? = null

    // PDF, XPS and DjVu files (PdfActivity), read-only
    @Volatile
    private var drawingDocument: PagedDocument? = null

    // Opened on the engine's thread, until the activity has it: closed if it is gone by then
    private var openedDocument: PagedDocument? = null

    // Android starts the activity again for some changes of the screen: the open document goes
    // to the next one as it is, with changes that aren't saved yet
    private val handover by lazy { ViewModelProvider(this)[EditorHandover::class.java].open }
    private var sideLayout = false
    private var hasStrip = false

    private lateinit var documentView: DocumentView
    private val sheetView by lazy { findViewById<SheetView>(R.id.sheetView) }
    // Spreadsheets: the sheet instead of the document view
    private var spreadsheetUi: SpreadsheetUi? = null
    private var searchBar: SearchBar? = null
    // The document's name without extension, the copies saved next to it for the app to
    // upload (EditorsContract.EXTRA_SAVED_FILES) and whether the document itself was saved
    private var baseName = "document"
    private val savedCopies = mutableListOf<Uri>()
    private var documentSaved = false
    // Plain text (txt, csv): the copy opened and how it was read, to read it differently
    private var textFile: File? = null
    private var inputFolder: File? = null
    private var textOptions: TextOptions? = null
    private var editing = false

    // PDF files: the current copy (changes are saved into new copies) and whether it changed
    private var pdfFile: File? = null
    private var pdfPassword = ""
    private var pdfEdited = false
    private var pdfText: PdfText? = null
    // The engine opened a PDF in sdkjs' PDF editor (DocsActivity and PdfActivity): PDF tools instead of the document editor's
    private var isPdfEditor = false
    private val hiddenTools = mutableListOf<View>()
    private var documentUi: DocumentUi? = null
    private var commentsUi: CommentsUi? = null
    private var formsUi: FormsUi? = null
    private val pdfMarkupController = PdfMarkupController()
    private var pdfFormDesign = false
    private var pdfActiveModeBar: PdfActiveModeBar? = null
    private var pdfNavDrawer: PdfNavDrawerUi? = null
    // The other documents' (setUpNavigation)
    private var navDrawer: NavDrawer<*>? = null
    private var pdfPages: List<PageSize> = emptyList()
    private val sourcesUi by lazy {
        SourcesUi(this, lifecycleScope, { document }) { command -> edit(command = command) }
    }
    // A picture field waiting for a picture from the gallery
    private var pictureField: FormField? = null
    // A picture chosen for a fill (FillPanel), not to insert
    private var pictureFill: ((name: String, width: Int, height: Int) -> Unit)? = null
    private var slidesUi: SlidesUi? = null
    private var slidesExport: SlidesExport? = null
    private lateinit var linkBar: View
    private val isSpreadsheet get() = editorsType == EditorsType.CELLS

    // The document the app passed, and the format edits are saved in (its extension)
    private var documentUri: Uri? = null
    private var extension = ""
    // The password the document is saved with ("" for none): the one it was opened with, or a new one
    private var documentPassword = ""
    private var modified = false
    // PDFs: which file is open (DraftStore.key), whether it has a draft's changes, which it doesn't
    // have until they are saved, and whether it is left without them
    private var draftKey: String? = null
    private var recovered = false
    private var discarded = false
    // Android ended the app with this document open, and starts it again on it
    private var wasEnded = false
    // A document of the vault: nothing of it stays behind
    private val isPrivate by lazy { intent.getBooleanExtra(EditorsContract.KEY_PRIVATE, false) }
    private val workDir: File get() = if (isPrivate) File(cacheDir, EditorsContract.PRIVATE_FOLDER) else cacheDir
    private val versionsUi by lazy {
        VersionsUi(
            this, panels, VersionStore(File(filesDir, "editor-versions")), { File(workDir, "editor-output") }, { documentUri }, { baseName }, ::deliverCopy,
            saveFirst = { then -> withTypedText { if (modified) save { error -> if (error == 0) then() else toast(saveErrorMessage(error)) } else then() } },
            reopen = {
                // The app sends it to where it's from
                documentSaved = true
                reopenWith(null)
            }
        )
    }
    private val drafts by lazy { DraftStore(File(if (isPrivate) workDir else filesDir, "editor-drafts")) }
    private val covers by lazy { CoverKeeper(this) }
    private var leftPlace: LeftPlace? = null
    // Taken over from the activity before, with its place
    private var isKept = false
    private var saving = false
    // A slice of the layout of later pages is queued (see EditorDocument.tick)
    private var layingOut = false

    // Spell checking while editing documents and presentations: the checker (set on the
    // engine's thread), whether a slice of checking is queued, dictionaries asked for (each
    // once, unless its language is chosen), the ones downloading (true: shown) and how much of
    // them came
    @Volatile
    private var spellService: SpellService? = null
    private var spellChecking = false
    private val dictionaryDownloads = mutableSetOf<String>()
    private val downloadingDictionaries = mutableMapOf<String, Boolean>()
    private val dictionaryProgress = mutableMapOf<String, Float>()
    private val downloadIndicator by lazy { DownloadIndicator(documentView.parent as FrameLayout) }

    /** Which of the two windows with a document this is; the second one runs in a process of its own. */
    protected open val editorWindow get() = EditorWindow.FIRST

    // Each window's process has its own temporary files: opening a document clears the engine's
    override fun getCacheDir(): File =
        if (editorWindow == EditorWindow.FIRST) super.getCacheDir() else File(super.getCacheDir(), editorWindow.key).apply { mkdirs() }

    // Another document in a window beside this one: the app asks which (its IncomingFileActivity)
    private val besideIntent by lazy {
        Intent(EditorsContract.ACTION_OPEN_BESIDE).setClassName(packageName, EditorsContract.INCOMING_CLASSNAME).takeIf { it.resolveActivity(packageManager) != null }
    }

    private fun openBeside() {
        val intent = besideIntent ?: return
        startActivity(Intent(intent).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK or Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT))
    }

    override fun onPause() {
        super.onPause()
        // Closing: the window is free for the next document
        if (isFinishing) EditorWindows.locks(this).release(editorWindow, this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // The gray chosen for dark screens in the app's settings, in place of black
        AppColors.apply(this, DARK_COLORS, onlyDark = true)
        theme.applyStyle(EditorAccent.of(editorsType, intent.data?.lastPathSegment).style, true)
        super.onCreate(savedInstanceState)
        wasEnded = savedInstanceState != null
        if (isPrivate) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        if (intent.getBooleanExtra(EditorsContract.KEY_KEEP_SCREEN_ON, false) || viewPreferences.getBoolean(KEEP_SCREEN_ON, false)) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        setResult(EditorsContract.RESULT_FAILED_OPEN)

        // The first key after touching the screen: with nothing in focus it would go to the first
        // button, the one that leaves
        window.decorView.viewTreeObserver.addOnTouchModeChangeListener { isTouched -> if (!isTouched && currentFocus == null) focusDocument() }

        watchEngine()
        sideLayout = sideStrips
        EditorWindows.locks(this).hold(editorWindow, this, intent.data?.toString().orEmpty())
        handover.take()?.let { kept ->
            showKept(kept)
            return
        }
        // The text of another document, if both the editor and the assistant were ended while it was open
        if (savedInstanceState == null) assistantFile.delete()
        val uri = intent.data
        // Opened again with other text options (reopenWith): what was saved before still counts
        documentSaved = intent.getBooleanExtra(EXTRA_REOPEN_SAVED, false)
        @Suppress("DEPRECATION")
        intent.getParcelableArrayListExtra<Uri>(EXTRA_REOPEN_COPIES)?.let { savedCopies += it }
        if (uri != null && (documentSaved || savedCopies.isNotEmpty())) updateResult(uri)
        // PDFs in sdkjs' PDF editor (core's reader if the engine can't open one); XPS and DjVu in core's readers
        if (uri != null && (editorsType in ENGINE_EDITORS || editorsType == EditorsType.PDF) && EditorEngine.isAvailable) {
            showViewer(uri)
        } else {
            showPlaceholder(uri)
        }
    }

    override fun onDestroy() {
        if (readAloudCreated) readAloud.close()
        val kept = if (isChangingConfigurations) openEditor() else null
        super.onDestroy()
        EditorWindows.locks(this).release(editorWindow, this)
        stopCoEditing()
        val documents = listOfNotNull(document, drawingDocument)
        document = null
        drawingDocument = null
        if (kept != null) {
            handover.keep(kept)
            return
        }
        val input = inputFolder.takeIf { isFinishing }
        // After the saves that still run on the engine's thread
        CoroutineScope(EditorEngine.dispatcher).launch {
            (documents + listOfNotNull(openedDocument)).distinct().forEach { it.close() }
            openedDocument = null
            input?.deleteRecursively()
        }
    }

    // ---------------------------------------------------------------------------------
    // Another screen: density, dark mode, a window that became as wide as a tablet or a phone.
    // Other sizes are only laid out again (configChanges in the manifest)

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        adaptLayout()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        adaptLayout()
    }

    // Strips and panels are elsewhere on a wide window. Once nothing is open over the editor: a
    // dialog would close with what was typed into it, and so would a slideshow
    private fun adaptLayout() {
        adaptToolbar()
        if (sideStrips == sideLayout || !hasWindowFocus()) return
        sideLayout = sideStrips
        if (hasStrip) recreate() else if (document != null || drawingDocument != null) panels.dismiss()
    }

    // What the next activity goes on with. Co-editing, it joins the session again: the server
    // has the changes
    private fun openEditor(): OpenEditor? {
        val uri = documentUri ?: return null
        if (document == null && drawingDocument == null || coEditingUi != null || convertTo != null) return null
        // The activity's own work has ended by now
        document?.let { document ->
            spreadsheetUi?.handOver()?.let { text -> CoroutineScope(EditorEngine.dispatcher).launch { runCatching { document.setCellText(text) } } }
        }
        return OpenEditor(
            document, drawingDocument, uri, extension, baseName, findViewById<TextView>(R.id.editorTitle).text.toString(),
            documentPassword, isPdfEditor, inputFolder, textFile, textOptions, pdfFile, pdfPassword, pdfEdited,
            savedCopies.toList(), documentSaved, editing, pagesForInk && inkUi?.hasDrawn == true,
            if (isSpreadsheet) null else documentView.topPlace()?.let { OpenEditor.Place(it.first, it.third) }, draftKey, recovered, renamedFrom
        )
    }

    private fun showKept(kept: OpenEditor) {
        isKept = true
        setUpViewer()
        findViewById<TextView>(R.id.editorTitle).text = kept.title
        // At once: another activity's result (a picture chosen) may be next
        document = kept.document
        drawingDocument = kept.drawing
        documentUri = kept.uri
        extension = kept.extension
        baseName = kept.baseName
        documentPassword = kept.password
        isPdfEditor = kept.isPdfEditor
        inputFolder = kept.inputFolder
        textFile = kept.textFile
        textOptions = kept.textOptions
        pdfFile = kept.pdfFile
        pdfPassword = kept.pdfPassword
        pdfEdited = kept.pdfEdited
        savedCopies += kept.savedCopies
        documentSaved = kept.documentSaved
        pagesForInk = kept.pagesForInk
        draftKey = kept.draftKey
        recovered = kept.recovered
        renamedFrom = kept.renamedFrom
        updateResult()
        lifecycleScope.launch {
            val (pages, state) = withContext(EditorEngine.dispatcher) {
                val state = kept.document?.showAgain()
                val document = kept.document ?: kept.drawing!!
                (0 until document.pageCount).map { document.pageSize(it) } to state
            }
            if (kept.document != null && state != null) showOpened(kept.document, pages, state, kept.editing)
            else if (kept.drawing != null) showDrawingFile(kept.drawing, pages)
            if (!isSpreadsheet) documentView.doOnLayout {
                kept.place?.let { place -> documentView.goToPage(place.page, place.yMm.toFloat()) }
                // Laid out for another width or density
                if (canUseMobileView() && mobileViewWanted) applyMobileView()
            }
        }
    }

    private fun setUpViewer() {
        onBackPressedDispatcher.addCallback(this) { onBack() }
        if (isSpreadsheet) {
            setContentView(R.layout.activity_editor_cells)
        } else {
            setContentView(R.layout.activity_editor_viewer)
            documentView = findViewById(R.id.documentView)
            documentView.addOnLayoutChangeListener(mobileViewResize)
            documentView.pageColors = PageColors.from(viewPreferences.getString(PAGE_COLORS, null))
            documentView.pill = SelectionPill(documentView, ::highlightColors, ::highlight, ::pillActions, ::pillAssists)
            reading = ReadingUi(this, lifecycleScope, documentView, ::isReading, ::chapters) { part -> sideTools?.onBars(part) }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            BackPreview.install(
                this,
                closes = {
                    searchBar?.isShown != true && inkUi?.isShown != true && sideTools?.isOpen != true &&
                        pdfNavDrawer?.isOpen != true && navDrawer?.isOpen != true && !pdfMarkupController.isActive
                },
                onBack = ::onBack
            )
        }

        findViewById<View>(R.id.toolClose).setOnClickListener { onBack() }
        linkBar = createLinkBar()
        Accessibility.pane(linkBar, getString(Resources.string.editors_link))
        // Read as switches: on while selected
        TEXT_TOOLS.forEach { Accessibility.toggle(findViewById(it)) }
        val root = findViewById<ViewGroup>(R.id.editorRoot)
        val toolbarIndex = root.indexOfChild(findViewById(R.id.editorToolbar))
        root.addView(linkBar, toolbarIndex)
        pdfActiveModeBar = PdfActiveModeBar(
            this,
            pdfMarkupController,
            onColorSelected = { hex ->
                pdfMarkupController.setColor(hex)
                updatePdfTools()
                updateSideTools()
            },
            onDismissMode = {
                pdfMarkupController.clear()
                updatePdfTools()
                updateSideTools()
            },
            onExitFormDesign = { edit { setFormDesignMode(false) } }
        ).also { bar ->
            root.addView(bar.view, root.indexOfChild(findViewById(R.id.editorToolbar)))
        }

        // The document goes on under the toolbar, and its end above it
        if (!isSpreadsheet) findViewById<EditorColumn>(R.id.editorRoot).onCovered = { documentView.covered = it }

        // Room for the system bars and the keyboard (the toolbar stays above it). The window
        // is laid out edge to edge, so the keyboard's size arrives as insets.
        WindowCompat.setDecorFitsSystemWindows(window, false)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.editorRoot)) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime())
            view.updatePadding(left = bars.left, top = bars.top, right = bars.right, bottom = bars.bottom)
            WindowInsetsCompat.CONSUMED
        }
        setUpSideTools()
    }

    // ---------------------------------------------------------------------------------
    // Reading: the whole screen for the document, going through it, what one does with its text

    private var reading: ReadingUi? = null

    // A document opened again goes on from the page it was left at, once that page is laid out
    private fun goOn(wasOpen: Boolean) {
        val uri = documentUri ?: return
        if (wasOpen || isKept || convertTo != null || intent.hasExtra(EditorsContract.KEY_DOC_SERVER)) return
        lifecycleScope.launch {
            leftPlace = withContext(Dispatchers.IO) { covers.leftAt(uri) }
            documentView.doOnLayout { goToLeftPlace(isWhole = appliedState?.layoutPending != true) }
        }
    }

    private fun goToLeftPlace(isWhole: Boolean) {
        val place = leftPlace ?: return
        // It opens with pages, and is laid out again without them: a place in the first would be lost
        if (canUseMobileView() && documentView.continuous != mobileViewWanted) return
        // Who has begun to read or edit stays where they are
        if (documentView.scrollFraction > 0f || modified) place.forget()
        if (documentView.continuous) documentView.scrollFraction = (if (isWhole) place.takeShare() else null) ?: return
        else documentView.goToPage(place.take(documentView.pageCount, isWhole) ?: return)
        reading?.showPlace()
    }

    /** The first page as it is now and the page seen, for the app's lists (CoverKeeper). */
    private fun keepCover() {
        val uri = documentUri ?: return
        if (document == null && drawingDocument == null || discarded || isPrivate || convertTo != null || coEditingUi != null) return
        val (page, pages) = when {
            isSpreadsheet -> 0 to 0
            // Without pages, how far down
            documentView.continuous -> Cover.shareOf(documentView.scrollFraction) to 0
            else -> documentView.visiblePage() + 1 to documentView.pageCount
        }
        val cover = cover()
        // On the engine's thread before onDestroy's close, like save
        CoroutineScope(Dispatchers.Main).launch(start = CoroutineStart.UNDISPATCHED) {
            withContext(EditorEngine.dispatcher) {
                if (cover == null) covers.forget(uri) else covers.keep(uri, page, pages, cover)
            }
        }
    }

    // The document's first page, or what is seen of its sheet, drawn on the engine's thread; null
    // for one with a password
    private fun cover(): (() -> Bitmap?)? {
        val document = document ?: drawingDocument
        if (document == null || documentPassword.isNotEmpty() || pdfPassword.isNotEmpty()) return null
        val sheet = if (isSpreadsheet) CoverKeeper.ofView(sheetView) else null
        return { sheet ?: CoverKeeper.firstPage(document) }
    }

    private var pageStrip: View? = null
    private var thumbnails: PageStrip? = null

    // The bars stay while they are needed, and for screen readers
    private fun isReading() = !editing && (document != null || drawingDocument != null) && searchBar?.isShown != true &&
        pageStrip?.isVisible != true && !linkBar.isVisible && sideTools?.isOpen != true && pdfNavDrawer?.isOpen != true && navDrawer?.isOpen != true && !readsScreen()

    private fun readsScreen() = getSystemService(AccessibilityManager::class.java)?.isTouchExplorationEnabled == true

    private suspend fun chapters(): List<Chapter> = withContext(EditorEngine.dispatcher) {
        val document = document
        when {
            document != null && !isPdfEditor ->
                if (editorsType == EditorsType.DOCS) document.outline().map { Chapter(it.text, it.page, it.yMm) } else emptyList()
            else -> (document ?: drawingDocument)?.fileOutline().orEmpty().map { Chapter(it.title, it.page, it.yMm) }
        }
    }

    // PDFs that are only viewed: marking their selected text up (enablePdfChanges)
    private var markUpPdf: ((type: Int, color: String) -> Unit)? = null

    private fun highlightColors(): List<String> = when {
        isPdfEditor -> if (editing && !pdfTextBox) SelectionPill.PDF_COLORS else emptyList()
        document != null -> if (editing && !fillsForms()) SelectionPill.DOCUMENT_COLORS else emptyList()
        else -> if (markUpPdf != null) SelectionPill.PDF_COLORS else emptyList()
    }

    private fun highlight(color: String) {
        when {
            isPdfEditor -> edit { markup(PdfMarkupKind.HIGHLIGHT, color) }
            // The same colour again takes it away
            document != null -> {
                val same = appliedState?.format?.highlight.equals(color, ignoreCase = true)
                edit { setHighlight(if (same) null else color) }
            }
            else -> markUpPdf?.invoke(PDF_HIGHLIGHT, color)
        }
    }

    private fun pillActions(): List<SelectionPill.Action> = listOfNotNull(
        SelectionPill.Action(Resources.drawable.ic_editor_copy, android.R.string.copy) { documentView.editListener?.onCopy() },
        SelectionPill.Action(Resources.drawable.ic_editor_assistant, Resources.string.editors_assistant) { showAssistant() }
            .takeIf { assistantIntent != null },
        commentAction()?.let { (_, add) -> SelectionPill.Action(Resources.drawable.ic_editor_comment, Resources.string.editors_comment, add) },
        SelectionPill.Action(Resources.drawable.ic_editor_link, Resources.string.editors_pdf_link) {
            PdfProDialogs.showPdfLink(this, documentView.pageCount) { target -> pdfTools.addLink(target) }
        }.takeIf { editing && isPdfEditor && !pdfTextBox },
        SelectionPill.Action(Resources.drawable.ic_editor_link, Resources.string.editors_link_insert) { editingTools.showLink() }
            .takeIf { editing && !isPdfEditor && !fillsForms() }
    )

    private fun pillAssists(): List<SelectionPill.Action> =
        if (assistantIntent == null || document == null || isPdfEditor || extension == "pdf") emptyList()
        else AssistantAction.ofSelection(editing && !fillsForms()).map { action -> SelectionPill.Action(action.icon, action.label) { showAssistant(action) } }

    private fun showViewer(uri: Uri) {
        setUpViewer()
        lifecycleScope.launch {
            val file = withContext(Dispatchers.IO) { runCatching { copyToCache(uri) }.getOrNull() }
            if (file == null) {
                Log.e(TAG, "Can't read $uri")
                finish()
                return@launch
            }
            findViewById<TextView>(R.id.editorTitle).text = file.name
            if (editorsType == EditorsType.PDF && !file.extension.equals("pdf", ignoreCase = true)) {
                openDrawingFile(uri, file, password = "")
                return@launch
            }
            recoverDraft(file)
            val text = TextOptions(intent.getIntExtra(EXTRA_TEXT_ENCODING, -1), intent.getIntExtra(EXTRA_TEXT_DELIMITER, -1))
            openDocument(uri, file, password = "", text)
        }
    }

    // Encrypted files ask for their password and are opened again with it. Plain text is read
    // with text (guessed by the engine where it's -1).
    private fun openDocument(uri: Uri, file: File, password: String, text: TextOptions = TextOptions()) {
        lifecycleScope.launch {
            var needsPassword = false
            var openedText: TextOptions? = null
            val opened = withContext(EditorEngine.dispatcher) {
                var start = SystemClock.elapsedRealtime()
                if (!EditorEngine.initialize(this@BaseEditorActivity)) return@withContext null
                Log.i(TAG, "engine ready: ${SystemClock.elapsedRealtime() - start} ms")

                start = SystemClock.elapsedRealtime()
                val document = when (val result = EditorEngine.openDocument(this@BaseEditorActivity, file, password, text)) {
                    is DocumentResult.Opened -> result.document
                    DocumentResult.NeedsPassword -> {
                        needsPassword = true
                        return@withContext null
                    }
                    DocumentResult.Failed -> return@withContext null
                }
                openedDocument = document
                document.setTexts()
                isPdfEditor = document.isPdf
                document.forgetDeleted = forgetting()
                openedText = document.textOptions
                val pages = (0 until document.pageCount).map { document.pageSize(it) }
                Log.i(TAG, "open + layout: ${SystemClock.elapsedRealtime() - start} ms, ${pages.size} pages")
                Triple(document, pages, document.state())
            }
            if (needsPassword) {
                askPassword(wrong = password.isNotEmpty()) { openDocument(uri, file, it, text) }
                return@launch
            }
            if (opened == null) {
                // PDFs come here to be edited (EditorsContract), but the engine only opens PDF
                // forms: others are edited as PDFs (pages, markup, signatures)
                if (file.extension.equals("pdf", ignoreCase = true)) {
                    openDrawingFile(uri, file, password)
                    return@launch
                }
                finish()
                return@launch
            }

            document = opened.first
            documentUri = uri
            textFile = file
            textOptions = openedText
            updateResult()
            extension = file.extension.lowercase()
            baseName = file.nameWithoutExtension
            documentPassword = password
            // The app only wants the document in another format (EditorsContract.KEY_CONVERT_TO)
            if (convertTo != null) {
                convertAndClose(opened.first)
                return@launch
            }
            showOpened(opened.first, opened.second, opened.third, wasEditing = intent.getBooleanExtra(EXTRA_REOPEN_EDITING, false))
        }
    }

    // The document that was opened, or taken over from the activity before (wasEditing it)
    private fun showOpened(opened: EditorDocument, pages: List<PageSize>, state: EditorState, wasEditing: Boolean) {
        val isEditable = isEditable()
        findViewById<View>(R.id.documentProgress).isVisible = false
        if (isSpreadsheet) {
            sheetView.setRenderer(::renderTile, lifecycleScope)
            sheetView.onContextMenu = { x, y -> showContextMenu(sheetView, x, y) }
            spreadsheetUi = SpreadsheetUi(this@BaseEditorActivity, sheetView, { onDone, command -> edit(onDone = onDone, command = command) }, object : SpreadsheetUi.Clipboard {
                override fun cut() = this@BaseEditorActivity.copy(cut = true)
                override fun copy() = this@BaseEditorActivity.copy(cut = false)
                override fun paste() = editListener.onPaste()
            }, showFormat = ::showFormat, showFilter = { dataUi.showFilter() }, data = sheetData, panels = panels, stats = CellStatsUi(this, lifecycleScope, { document }, canEdit = { editing }, analyze = { analyzing }) { command -> edit(command = command) })
            sheetView.requestFocus()
        } else {
            documentView.setPages(pages, ::renderTile, lifecycleScope)
            goOn(wasEditing)
            documentView.textBlocks = ::textBlocks
            // PDFs have other actions on what is selected, in the floating toolbar
            if (!isPdfEditor) documentView.onContextMenu = { x, y -> showContextMenu(documentView, x, y) }
            // A hardware keyboard works right away
            documentView.requestFocus()
        }
        // Viewing: text can still be selected, copied and found
        if (!isSpreadsheet) {
            documentView.editListener = editListener
            documentView.readOnly = true
        }
        // PDFs have their own ways with what is selected
        if (!isPdfEditor) drag.run { if (isSpreadsheet) listenTo(sheetView) else listenTo(documentView) }
        showToolbar(editable = false)
        showFileTools()
        offerRenaming()
        // Comments: written when editing or with comment access (KEY_EDIT_ACCESS), read otherwise
        val comments = CommentsUi(
            this@BaseEditorActivity, lifecycleScope, { document }, { command -> edit(command = command) },
            canComment = isEditable || editAccess() == EditorsContract.INTERNAL_EDIT_ACCESS_COMMENT,
            fileId = intent.getStringExtra(EditorsContract.EXTRA_ITEM_ID),
            panels = panels,
            reveal = { comment ->
                if (isSpreadsheet) sheetView.revealNextCell() else documentView.reveal(comment.page, comment.y)
            },
            onComments = ::showComments
        )
        commentsUi = comments
        comments.onState()
        // Tapping a comment's mark shows it
        if (isSpreadsheet) sheetView.onCellComment = comments::showThread
        else documentView.onCommentMarker = comments::showThread
        findViewById<View>(R.id.toolComments).isVisible = true
        findViewById<View>(R.id.toolComments).setOnClickListener { comments.show() }
        // Commenting the selected text or cells from their menu
        val actions = listOfNotNull(commentAction(), readAloudAction())
        if (isSpreadsheet) sheetView.cellActions = actions else documentView.selectionActions = actions
        if (editorsType == EditorsType.PRESENTATION) {
            val firstSlide = pages.firstOrNull()
            val ui = SlidesUi(
                this@BaseEditorActivity, lifecycleScope, { document }, { command -> edit(command = command) },
                render = { page, width, height -> renderTile(page, width, height, 0, 0, width, height) },
                slideAspect = { firstSlide?.let { (it.widthMm / it.heightMm).toFloat() } ?: (16f / 9f) },
                slideWidthMm = { firstSlide?.widthMm ?: 338.67 },
                editable = false,
                vertical = sideStrips,
                previews = previewPicker,
                panels = panels
            )
            addStrip(ui.strip)
            slidesUi = ui
            slidesExport = SlidesExport(
                this@BaseEditorActivity, lifecycleScope, { document }, { page, width, height -> renderTile(page, width, height, 0, 0, width, height) },
                { firstSlide?.let { (it.widthMm / it.heightMm).toFloat() } ?: (16f / 9f) }, { ui.current }, { baseName }, ::withTypedText,
                ::deliverCopy, { files, type -> fileUi.hand(files, type = type) }, workDir
            )
            documentView.onDrawingsDroppedOnPage = { slide, offsetMm -> edit { moveToSlide(slide, offsetMm) } }
            findViewById<View>(R.id.toolSlideshow).isVisible = true
            findViewById<View>(R.id.toolSlideshow).setOnClickListener { ui.startSlideshow() }
        }
        addSearchBar(object : SearchBar.Target {
            override val canReplace get() = editing
            override fun find(text: String, matchCase: Boolean, wholeWords: Boolean, forward: Boolean) =
                edit { find(text, matchCase, wholeWords, forward) }
            override fun replace(text: String, replacement: String, matchCase: Boolean, wholeWords: Boolean, all: Boolean) =
                edit { replace(text, replacement, matchCase, wholeWords, all) }
            override fun close() = edit { endFind() }
        })
        applyState(state)
        setUpNavigation()
        if (isPdfEditor) showPdfTools(opened, pages)
        // PDF forms (in the document editor): their pages as other PDFs'
        else if (extension == "pdf") showPageTools(opened, pages)
        if (editorsType == EditorsType.DOCS && isEditable && !isPdfEditor) {
            val forms = FormsUi(this@BaseEditorActivity, { command -> edit(command = command) },
                pickPicture = { field ->
                    pictureField = field
                    pickPicture.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                onStartFilling = if (startsFilling()) ({ startFilling() }) else null)
            val root = findViewById<ViewGroup>(R.id.editorRoot)
            root.addView(forms.bar, root.indexOfChild(findViewById(R.id.editorToolbar)))
            formsUi = forms
        }
        // Co-editing through the integration's Document Server (Nextcloud): the copy just
        // opened is replaced by the session's version, and editing starts right away (the
        // others are editing already). Viewing, one joins as a viewer and sees the others'
        // changes as they come.
        // PDFs only in the PDF editor: the session is the web PDF editor's (forms open in the document editor here)
        val editorConfig = intent.getStringExtra(EditorsContract.KEY_DOC_SERVER)?.takeIf {
            editorsType in CO_EDITORS && (isPdfEditor || runCatching { org.json.JSONObject(it).optString("documentType") }.getOrNull() != "pdf")
        }
        // The app may ask to show the document first (EditType.Edit.initialView): editing then starts with a button
        // PDFs: their tools right away (annotations don't change the PDF's content)
        if (isEditable && (editorConfig != null || !startsInView() || fillsForms() || startsFilling() || isPdfEditor || wasEditing)) {
            enableEditing()
        } else if (isEditable) {
            findViewById<View>(R.id.toolEdit).isVisible = true
            findViewById<View>(R.id.toolEdit).setOnClickListener { enableEditing() }
        }
        if (editorConfig != null) startCoEditing(if (isEditable) editorConfig else viewerConfig(editorConfig))
        showSideTools()
    }

    // ---------------------------------------------------------------------------------
    // Co-editing: sdkjs' co-authoring client in the engine talks through the connection
    // (socket.io); the server's events go to the engine in their order, sdkjs' timers run every
    // CO_TICK_MS and what sdkjs sends is carried after each command. The Document Server saves
    // the document into the integration: the editor saves and uploads nothing.

    private var coConnection: CoEditingConnection? = null
    private var coEditingUi: CoEditingUi? = null

    private fun startCoEditing(json: String) {
        val config = runCatching { org.json.JSONObject(json) }.getOrNull() ?: return
        val key = config.optJSONObject("document")?.optString("key").orEmpty()
        val server = config.optString("documentServerUrl")
        val document = document
        if (key.isEmpty() || server.isEmpty() || document == null) return
        val events = Channel<CoEditingConnection.Event>(Channel.UNLIMITED)
        val root = findViewById<ViewGroup>(R.id.editorRoot)
        val bar = layoutInflater.inflate(R.layout.editor_coediting_bar, root, false) as TextView
        root.addView(bar, root.indexOfChild(findViewById(R.id.editorToolbar)))
        coEditingUi = CoEditingUi(this, bar, findViewById(R.id.toolCoEditors)) { stopEditing() }
        lifecycleScope.launch {
            val imagesDir = File(withContext(EditorEngine.dispatcher) { document.imagesDirectory() })
            coConnection = CoEditingConnection(server, key, File(workDir, "coediting"), imagesDir) { events.trySend(it) }
            launch {
                for (event in events) coEdit {
                    val image = event.image
                    if (image != null) {
                        coImageLoaded(image)
                    } else {
                        event.file?.let { (url, path) -> coSetFile(url, path) }
                        coReceive(event.name, event.args)
                    }
                }
            }
            coEdit { coOpen(json) }
            while (coConnection != null) {
                delay(CO_TICK_MS)
                coEdit(isTick = true) { coTick(CO_TICK_BUDGET_MS) }
            }
        }
    }

    // A command, then what sdkjs sends goes out; after the session's document was loaded the
    // pages and settings are read again
    private fun coEdit(isTick: Boolean = false, command: EditorDocument.() -> EditorState) = edit(isTick = isTick) {
        val state = command()
        coConnection?.handle(coTakeOutbox())
        if (coTakeReloaded()) {
            setTexts()
            val pages = (0 until pageCount).map { pageSize(it) }
            val languages = spellService?.let { EditorSpelling.dictionaries(this@BaseEditorActivity).installedLanguages() }
            // Spreadsheets: the state has the sheet's new geometry
            if (!isSpreadsheet) runOnUiThread {
                documentView.updatePages(pages)
                documentView.reloadPages()
            }
            languages?.let { setSpellLanguages(it) } ?: state()
        } else {
            state
        }
    }

    private var leaving = false

    // Sends the changes not sent yet and waits for the server's answer, at most CO_FLUSH_MS; the
    // session's timer carries them (coEdit)
    private suspend fun flushCoEditing() {
        val document = document ?: return
        val end = SystemClock.elapsedRealtime() + CO_FLUSH_MS
        while (coConnection != null && SystemClock.elapsedRealtime() < end) {
            val pending = withContext(EditorEngine.dispatcher) { runCatching { document.coFlush() }.getOrDefault(false) }
            if (!pending) return
            delay(CO_TICK_MS)
        }
    }

    private fun stopCoEditing() {
        coConnection?.close()
        coConnection = null
    }

    /** Back to viewing: co-editing ended (sdkjs only lets one view the document then). */
    private fun stopEditing() {
        if (!editing) return
        editing = false
        showToolbar(editable = false)
        if (isSpreadsheet) spreadsheetUi?.disableEditing() else documentView.readOnly = true
        slidesUi?.editable = false
        documentUi?.bar?.isVisible = false
        inkUi?.close()
        ink.startsWithPen = false
        adaptToolbar()
    }

    /** From viewing to editing the document. */
    private fun enableEditing() {
        if (editing || document == null) return
        if (isPdfEditor) {
            enablePdfEditing()
            return
        }
        editing = true
        reading?.update()
        findViewById<View>(R.id.toolEdit).isVisible = false
        showToolbar(editable = true)
        if (isSpreadsheet) spreadsheetUi?.enableEditing() else documentView.readOnly = false
        if (isSpreadsheet && assistantIntent != null) findViewById<View>(R.id.cellAssistant).run {
            isVisible = true
            setOnClickListener { startFormula() }
        }
        slidesUi?.editable = true
        if (editorsType == EditorsType.DOCS && !fillsForms()) {
            val ui = DocumentUi(
                this, lifecycleScope, documentView, { document }, panels, pageSettingsUi, colorPicker, ::pickPictureFile, { command -> edit(command = command) }
            )
            val root = findViewById<ViewGroup>(R.id.editorRoot)
            root.addView(ui.bar, root.indexOfChild(findViewById(R.id.editorToolbar)))
            documentUi = ui
            // Reviewers' changes are always tracked
            if (editAccess() == EditorsContract.INTERNAL_EDIT_ACCESS_TRACKED_CHANGES) {
                ui.trackChangesForced = true
                edit { setTrackChanges(true) }
            }
        }
        bindToolbar()
        if (!fillsForms()) setUpInk()
        if (fillsForms()) {
            edit { setFillMode(true) }
            // Only the form's fields take input: inserting and formatting don't apply
            FILLING_HIDDEN_TOOLS.forEach { findViewById<View>(it).isVisible = false }
        }
        adaptToolbar()
        if (editorsType == EditorsType.DOCS || editorsType == EditorsType.PRESENTATION) startSpelling()
        // A dictated note, from the app's shortcuts: only the first time
        if (canDictate && intent.getBooleanExtra(EditorsContract.KEY_DICTATE, false)) {
            intent.removeExtra(EditorsContract.KEY_DICTATE)
            documentView.post { dictate() }
        }
    }

    // ---------------------------------------------------------------------------------
    // Spell checking: sdkjs asks for words to check (state.spelling.pending), Hunspell answers
    // in slices; dictionaries of languages it needs, and of the device's language, are downloaded

    private val spellCheckOn get() = getSharedPreferences(SPELLING_PREFERENCES, MODE_PRIVATE).getBoolean(KEY_SPELL_CHECK, true)

    private fun startSpelling() {
        if (!spellCheckOn) {
            edit { setSpellCheck(false) }
            return
        }
        val dictionaries = EditorSpelling.dictionaries(this)
        // Not one the user removed
        dictionaries.forLocale()?.takeIf { it !in EditorDictionaries.removed(this) }?.let { downloadDictionary(it) }
        edit {
            spellService = EditorSpelling.service(this@BaseEditorActivity)
            setSpellLanguages(dictionaries.installedLanguages())
        }
    }

    private fun setSpellCheck(on: Boolean) {
        getSharedPreferences(SPELLING_PREFERENCES, MODE_PRIVATE).edit().putBoolean(KEY_SPELL_CHECK, on).apply()
        edit { setSpellCheck(on) }
        if (on) startSpelling() else spellService = null
    }

    // A dictionary the device doesn't have, in the background; [announce]: its progress shows
    // and a message if it fails (the text's languages, not the device's); [again]: also after it
    // failed (a language the user chose)
    private fun downloadDictionary(name: String, announce: Boolean = false, again: Boolean = false) {
        val dictionaries = EditorSpelling.dictionaries(this)
        if (dictionaries.files(name) != null) return
        val language = EditorDictionaries.languageName(name)
        fun show() = downloadIndicator.start(name, language, getString(Resources.string.editors_spell_downloading, language), dictionaryProgress[name])
        val announced = downloadingDictionaries[name]
        if (announced != null) {
            // On its way already: shown now if it wasn't
            if (announce && !announced) {
                downloadingDictionaries[name] = true
                show()
            }
            return
        }
        if (!dictionaryDownloads.add(name) && !again) return
        downloadingDictionaries[name] = announce
        if (announce) show()
        lifecycleScope.launch {
            val downloaded = withContext(Dispatchers.IO) {
                dictionaries.download(name) { fraction ->
                    lifecycleScope.launch {
                        dictionaryProgress[name] = fraction
                        downloadIndicator.progress(name, fraction)
                    }
                }
            }
            dictionaryProgress.remove(name)
            downloadIndicator.end(name)
            if (downloadingDictionaries.remove(name) == true && !downloaded) {
                toast(getString(Resources.string.editors_spell_download_failed, language), long = true)
            }
            if (downloaded) EditorDictionaries.setRemoved(this@BaseEditorActivity, name, false)
            if (!downloaded || spellService == null) return@launch
            edit {
                EditorSpelling.service(this@BaseEditorActivity).reload()
                setSpellLanguages(dictionaries.installedLanguages())
            }
        }
    }

    private fun checkSpelling(state: EditorState) {
        val spelling = state.spelling ?: return
        val service = spellService ?: return
        if (spelling.pending && !spellChecking) {
            spellChecking = true
            edit(isSpellSlice = true) { checkSpelling(service, SPELL_SLICE_MS) }
        }
        val dictionaries = EditorSpelling.dictionaries(this)
        spelling.missing.forEach { lcid -> dictionaries.nameFor(lcid)?.let { downloadDictionary(it, announce = true) } }
    }

    // The misspelled word at the cursor: its suggestions, ignoring it and adding it to the user's words
    private fun spellingActions(word: Misspelling?): List<Pair<String, () -> Unit>> {
        if (word == null || spellService == null || !editing) return emptyList()
        val variants = word.variants.orEmpty().take(MAX_SUGGESTIONS).map { variant -> variant to { edit { replaceMisspelled(variant) } } }
        return variants + listOf(
            getString(Resources.string.editors_spell_ignore) to { edit { ignoreMisspelled(all = true) } },
            getString(Resources.string.editors_spell_add) to {
                edit {
                    EditorSpelling.service(this@BaseEditorActivity).addWord(word.word)
                    ignoreMisspelled(all = true)
                }
            }
        )
    }

    // Sends the form to its roles: the app's StartFillingActivity assigns people to them
    private fun startFilling() {
        val document = document ?: return
        lifecycleScope.launch {
            val roles = withContext(EditorEngine.dispatcher) { runCatching { document.formRoles() }.getOrDefault(emptyList()) }
            val json = org.json.JSONObject().put("formRoles", org.json.JSONArray(roles.map { role ->
                org.json.JSONObject().put("name", role.name)
                    .put("color", (role.color.toIntOrNull(16) ?: 0) or 0xFF000000.toInt())
                    .put("fieldCount", role.fieldCount)
            })).toString()
            val request = Intent().setClassName(this@BaseEditorActivity, EditorsContract.START_FILLING_CLASSNAME)
                .putExtra(EditorsContract.EXTRA_FORM_ROLES, json)
                .putExtra(EditorsContract.EXTRA_ROOM_ID, intent.getStringExtra(EditorsContract.EXTRA_ROOM_ID))
                .putExtra(EditorsContract.EXTRA_ITEM_ID, intent.getStringExtra(EditorsContract.EXTRA_ITEM_ID))
            runCatching { startFillingResult.launch(request) }.onFailure { toast(getString(Resources.string.editors_forms_start_failed)) }
        }
    }

    private val startFillingResult = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == RESULT_OK) {
            setResult(EditorsContract.RESULT_START_FILLING_COMPLETE, Intent().setData(documentUri))
            finish()
        }
    }

    private val convertTo get() = intent.getStringExtra(EditorsContract.KEY_CONVERT_TO)

    /**
     * Saves the document just opened in the format the app asked for, into the file it gave
     * (EditorsContract.KEY_CONVERT_RESULT_FILE), as "Save as" does, and closes: RESULT_OK if it was
     * saved, RESULT_CANCELED if not.
     */
    private fun convertAndClose(opened: EditorDocument) {
        val format = convertTo ?: return
        val target = intent.getStringExtra(EditorsContract.KEY_CONVERT_RESULT_FILE)?.let(::File)
        lifecycleScope.launch {
            val error = if (target == null) -1 else withContext(EditorEngine.dispatcher) {
                target.delete()
                runCatching {
                    // A presentation of what the AI wrote (createPresentation)
                    intent.getStringExtra(EditorsContract.KEY_OUTLINE)?.let { opened.addOutline(it) }
                    opened.save(target.path, format)
                }.getOrDefault(-1)
            }
            setResult(if (error == 0 && target?.exists() == true) RESULT_OK else RESULT_CANCELED)
            finish()
        }
    }

    private fun editAccess() = intent.getIntExtra(EditorsContract.KEY_EDIT_ACCESS, EditorsContract.INTERNAL_EDIT_ACCESS_EDIT)

    private fun startsInView(): Boolean {
        @Suppress("DEPRECATION")
        return (intent.getSerializableExtra(EditorsContract.KEY_EDIT_TYPE) as? EditType.Edit)?.initialView == true
    }

    // ---------------------------------------------------------------------------------
    // Hardware keyboard: the editor's shortcuts. The document's own (Ctrl+B, Ctrl+Z, ...) are
    // handled by the document and sheet views.

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN) {
            if (shortcut(event)) return true
            if (editing && currentFocus !is EditText && event.press().writes()) focusDocument()
        }
        return super.dispatchKeyEvent(event)
    }

    private fun focusDocument() {
        if (document != null) (if (isSpreadsheet) sheetView else documentView).requestFocus()
    }

    private fun shortcut(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_ESCAPE && searchBar?.isShown == true) {
            searchBar?.hide()
            return true
        }
        val shortcut = shortcutOf(event.press()) ?: return false
        // Keys for the text of the search or of a cell are that field's
        val inField = currentFocus is EditText
        when (shortcut) {
            Shortcut.SEARCH, Shortcut.REPLACE -> showSearch() ?: return false
            Shortcut.COMMANDS -> showCommands()
            Shortcut.SAVE -> if (canSave()) saveNow() else return false
            Shortcut.SAVE_COPY -> if (document != null) fileUi.saveAs() else return false
            Shortcut.PRINT -> if (document != null) fileUi.print() else return false
            Shortcut.PASTE_TEXT, Shortcut.COPY_FORMAT, Shortcut.PASTE_FORMAT, Shortcut.LINK, Shortcut.EQUATION, Shortcut.CASE ->
                return editing && !inField && !isPdfEditor && !fillsForms() && writingShortcut(shortcut)
            Shortcut.ZOOM_IN -> zoomBy(ZOOM_STEP)
            Shortcut.ZOOM_OUT -> zoomBy(1 / ZOOM_STEP)
            Shortcut.ZOOM_RESET -> if (isSpreadsheet) sheetView.resetZoom() else documentView.resetZoom()
            Shortcut.READ_ALOUD -> if (!canReadAloud) return false else if (readAloud.isShown) readAloud.stop() else readAloud.start()
            Shortcut.CONTEXT_MENU -> when {
                inField || document == null -> return false
                isSpreadsheet -> sheetView.showMenuAtSelection()
                else -> documentView.showMenuAtSelection()
            }
        }
        return true
    }

    private fun writingShortcut(shortcut: Shortcut): Boolean {
        when (shortcut) {
            Shortcut.PASTE_TEXT -> paste(textOnly = true)
            Shortcut.COPY_FORMAT -> editingTools.copyFormat()
            Shortcut.PASTE_FORMAT -> editingTools.pasteFormat()
            Shortcut.LINK -> editingTools.showLink()
            Shortcut.CASE -> editingTools.toggleCase()
            // On cells the same keys are the sum's
            Shortcut.EQUATION -> if (isSpreadsheet) return false else editingTools.showEquation()
            else -> return false
        }
        return true
    }

    private fun zoomBy(factor: Float) = if (isSpreadsheet) sheetView.zoomBy(factor) else documentView.zoomBy(factor)

    // ---------------------------------------------------------------------------------
    // Reading aloud

    private var readAloudCreated = false
    private val readAloud by lazy {
        val service = if (editorWindow == EditorWindow.SECOND) ReadAloudSecondService::class.java else ReadAloudService::class.java
        ReadAloud(this, lifecycleScope, viewPreferences, service, object : ReadAloud.Host {
            override val name get() = findViewById<TextView>(R.id.editorTitle).text.toString()
            override suspend fun source() = speechSource()
            override fun onNoText() = showNothingToRead()
        }).also {
            readAloudCreated = true
            val root = findViewById<ViewGroup>(R.id.editorRoot)
            root.addView(it.bar.view, root.indexOfChild(findViewById(R.id.editorToolbar)))
        }
    }

    // Dictating, on phones that understand speech without the Internet
    private var dictation: Dictation? = null

    private val canDictate get() = editing && document != null && !isPdfEditor

    private val microphonePermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) dictate() else toast(getString(Resources.string.editors_dictate_denied), long = true)
    }

    private fun dictate() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || !Dictation.isAvailable(this)) {
            EditorDialog(this)
                .setTitle(Resources.string.editors_dictate)
                .setMessage(Resources.string.editors_dictate_unavailable)
                .setPositiveButton(android.R.string.ok, null)
                .show()
            return
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            microphonePermission.launch(Manifest.permission.RECORD_AUDIO)
            return
        }
        if (readAloudCreated && readAloud.isShown) readAloud.stop()
        val dictation = dictation ?: Dictation(this, viewPreferences, isSpreadsheet, object : Dictation.Host {
            override fun write(said: (String) -> String) {
                if (!canDictate) return
                val spreadsheet = spreadsheetUi.takeIf { appliedState?.cursor == null }
                if (spreadsheet != null) spreadsheet.insertLines(said(spreadsheet.textBeforeCursor))
                else edit { said(textBeforeCursor()).let { if (isSpreadsheet) commitText(it) else dictate(it) } }
            }

            override fun undo() = edit { if (isSpreadsheet) undo() else undoDictated() }
            override fun tell(message: String) = toast(message, long = true)
        }).also {
            dictation = it
            val root = findViewById<ViewGroup>(R.id.editorRoot)
            root.addView(it.bar.view, root.indexOfChild(findViewById(R.id.editorToolbar)))
        }
        dictation.start()
    }

    private val canReadAloud get() = document != null || drawingDocument != null

    private fun readAloudAction() = getString(Resources.string.editors_read_aloud) to { readAloud.start() }

    private suspend fun speechSource(): SpeechSource? = when {
        isSpreadsheet -> document?.let { SheetSpeech({ document }, sheetView) }
        // The PDF editor has no text of its pages: it's read from the file, as it was opened
        isPdfEditor -> openForItsText()?.let { opened -> PagesSpeech({ opened }, opened, documentView) { documentView.selectionStart } }
        drawingDocument != null -> PagesSpeech({ drawingDocument }, null, documentView) { documentView.selectionStart }
        document != null -> DocumentSpeech({ document }, documentView, editorsType == EditorsType.PRESENTATION) {
            documentView.selectionStart != null || editing && documentView.isCursorSeen
        }
        else -> null
    }

    private fun showNothingToRead() {
        if (scannedPdf == null || ocrIntent == null) {
            toast(getString(Resources.string.editors_read_aloud_no_text), long = true)
            return
        }
        EditorDialog(this)
            .setTitle(Resources.string.editors_assistant_scanned_title)
            .setMessage(Resources.string.editors_read_aloud_scanned)
            .setPositiveButton(Resources.string.editors_ocr_start) { _, _ -> showOcr() }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    // What is read changed under it: another sheet ends it, other text goes on
    private fun followChanges(state: EditorState, previousSheet: SheetState?) {
        if (!readAloudCreated || !readAloud.isShown) return
        if (state.sheet?.active != previousSheet?.active) readAloud.stop()
        else if (state.dirtyPages.isNotEmpty() || state.layoutChanged) readAloud.onChanged()
    }

    // ---------------------------------------------------------------------------------
    // The menu of a right click

    private val contextMenu by lazy {
        ContextMenuUi(this, { command -> edit(command = command) }, object : ContextMenuUi.Actions {
            override fun cut() = this@BaseEditorActivity.copy(cut = true)
            override fun copy() = this@BaseEditorActivity.copy(cut = false)
            override fun paste(textOnly: Boolean) = this@BaseEditorActivity.paste(textOnly)
            override fun comment() {
                commentAction()?.second?.invoke()
            }
            override fun link() = editingTools.showLink()
            override fun equation() = editingTools.showEquation()
            override fun copyFormat() = editingTools.copyFormat()
            override fun pasteFormat() = editingTools.pasteFormat()
            override fun sort(descending: Boolean) = dataUi.sort(descending)
            override fun filter() = dataUi.filterHere()
            override fun showFormat() = this@BaseEditorActivity.showFormat()
            override fun readAloud() = this@BaseEditorActivity.readAloud.start()
        })
    }

    private fun showContextMenu(view: View, x: Float, y: Float) {
        val state = appliedState
        val sheet = currentSheet
        val spelling = if (isSpreadsheet) emptyList() else documentView.spellingActions
        val place = MenuPlace(
            editable = editing,
            selection = if (sheet != null) !sheet.isSingleCell else state?.selection?.isNotEmpty() == true,
            drawing = state?.drawings?.any { !it.tracking } == true && state.structure?.inTable != true,
            table = state?.structure?.inTable == true,
            canMerge = state?.structure?.canMergeCells == true,
            misspelled = spelling.isNotEmpty(),
            canPaste = contextMenu.canPaste,
            pastesFormat = contextMenu.pastesFormat,
            canComment = commentAction() != null,
            equation = state?.structure?.inEquation == true,
            formatCopied = editing && editingTools.formatCopied
        )
        contextMenu.show(view, x, y, if (isSpreadsheet) cellMenu(place) else textMenu(place), spelling)
    }

    // The list of shortcuts the system shows (Meta + /)
    override fun onProvideKeyboardShortcuts(data: MutableList<KeyboardShortcutGroup>, menu: Menu?, deviceId: Int) {
        super.onProvideKeyboardShortcuts(data, menu, deviceId)
        fun shortcut(label: String, keyCode: Int, shift: Boolean = false, alt: Boolean = false) = KeyboardShortcutInfo(
            label, keyCode, KeyEvent.META_CTRL_ON or (if (shift) KeyEvent.META_SHIFT_ON else 0) or if (alt) KeyEvent.META_ALT_ON else 0
        )
        val shortcuts = mutableListOf(
            shortcut(getString(Resources.string.editors_search), KeyEvent.KEYCODE_F),
            shortcut(getString(android.R.string.copy), KeyEvent.KEYCODE_C),
            shortcut(getString(android.R.string.selectAll), KeyEvent.KEYCODE_A)
        )
        if (document != null) shortcuts += listOf(
            shortcut(getString(Resources.string.editors_file_save_as), KeyEvent.KEYCODE_S, shift = true),
            shortcut(getString(Resources.string.editors_file_print), KeyEvent.KEYCODE_P)
        )
        if (canReadAloud) shortcuts += shortcut(getString(Resources.string.editors_read_aloud), KeyEvent.KEYCODE_SPACE, alt = true)
        if (editing) {
            shortcuts += listOf(
                shortcut(getString(Resources.string.editors_save), KeyEvent.KEYCODE_S),
                shortcut(getString(android.R.string.cut), KeyEvent.KEYCODE_X),
                shortcut(getString(android.R.string.paste), KeyEvent.KEYCODE_V),
                shortcut(getString(Resources.string.editors_paste_text), KeyEvent.KEYCODE_V, shift = true),
                shortcut(getString(Resources.string.editors_painter), KeyEvent.KEYCODE_C, shift = true),
                shortcut(getString(Resources.string.editors_painter_paste), KeyEvent.KEYCODE_V, alt = true),
                shortcut(getString(Resources.string.editors_link_insert), KeyEvent.KEYCODE_K),
                shortcut(getString(Resources.string.editors_search_replace), KeyEvent.KEYCODE_H),
                shortcut(getString(Resources.string.editors_undo), KeyEvent.KEYCODE_Z),
                shortcut(getString(Resources.string.editors_redo), KeyEvent.KEYCODE_Y),
                shortcut(getString(Resources.string.editors_bold), KeyEvent.KEYCODE_B),
                shortcut(getString(Resources.string.editors_italic), KeyEvent.KEYCODE_I),
                shortcut(getString(Resources.string.editors_underline), KeyEvent.KEYCODE_U)
            )
            shortcuts += if (isSpreadsheet) listOf(
                shortcut(getString(Resources.string.editors_shortcut_fill_down), KeyEvent.KEYCODE_D),
                shortcut(getString(Resources.string.editors_shortcut_fill_right), KeyEvent.KEYCODE_R),
                shortcut(getString(Resources.string.editors_shortcut_today), KeyEvent.KEYCODE_SEMICOLON),
                shortcut(getString(Resources.string.editors_filter_add), KeyEvent.KEYCODE_L, shift = true),
                shortcut(getString(Resources.string.editors_shortcut_data_edge), KeyEvent.KEYCODE_DPAD_DOWN),
                shortcut(getString(Resources.string.editors_shortcut_last_cell), KeyEvent.KEYCODE_MOVE_END),
                shortcut(getString(Resources.string.editors_shortcut_select_columns), KeyEvent.KEYCODE_SPACE),
                shortcut(getString(Resources.string.editors_shortcut_next_sheet), KeyEvent.KEYCODE_PAGE_DOWN),
                shortcut(getString(Resources.string.editors_cell_format), KeyEvent.KEYCODE_1)
            ) else listOfNotNull(
                shortcut(getString(Resources.string.editors_shortcut_page_break), KeyEvent.KEYCODE_ENTER).takeIf { documentUi != null },
                shortcut(getString(Resources.string.editors_shortcut_headings), KeyEvent.KEYCODE_1, alt = true).takeIf { documentUi != null },
                shortcut(getString(Resources.string.editors_shortcut_new_slide), KeyEvent.KEYCODE_M).takeIf { slidesUi != null },
                shortcut(getString(Resources.string.editors_shortcut_bullets), KeyEvent.KEYCODE_L, shift = true),
                shortcut(getString(Resources.string.editors_shortcut_larger), KeyEvent.KEYCODE_RIGHT_BRACKET),
                shortcut(getString(Resources.string.editors_shortcut_smaller), KeyEvent.KEYCODE_LEFT_BRACKET),
                shortcut(getString(Resources.string.editors_shortcut_center), KeyEvent.KEYCODE_E),
                shortcut(getString(Resources.string.editors_shortcut_justify), KeyEvent.KEYCODE_J)
            )
        }
        data += KeyboardShortcutGroup(getString(getTitleRes()), shortcuts)
    }

    // Back closes the search first; changes (edits, or comments when only commenting) are saved before leaving
    private fun onBack() {
        when {
            sideTools?.back() == true -> Unit
            pdfNavDrawer?.back() == true -> Unit
            navDrawer?.back() == true -> Unit
            pdfMarkupController.clear() -> {
                updatePdfTools()
                updateSideTools()
            }
            searchBar?.isShown == true -> searchBar?.hide()
            inkUi?.isShown == true -> inkUi?.close()
            redactUi?.isShown == true -> redactUi?.close {}
            else -> withTypedText(::leave)
        }
    }

    // ---------------------------------------------------------------------------------
    // XPS and DjVu (and PDFs the engine can't open): drawn by core's readers, without sdkjs

    private fun openDrawingFile(uri: Uri, file: File, password: String) {
        lifecycleScope.launch {
            val opened = withContext(EditorEngine.dispatcher) {
                val start = SystemClock.elapsedRealtime()
                val result = EditorEngine.openDrawingFile(this@BaseEditorActivity, file, password)
                val pages = (result as? DrawingFileResult.Opened)?.document?.let { document ->
                    openedDocument = document
                    (0 until document.pageCount).map { document.pageSize(it) }
                }
                Log.i(TAG, "open ${file.extension}: ${SystemClock.elapsedRealtime() - start} ms, ${pages?.size} pages")
                result to pages
            }
            when (val result = opened.first) {
                is DrawingFileResult.Opened -> {
                    drawingDocument = result.document
                    documentUri = uri
                    extension = file.extension.lowercase()
                    baseName = file.nameWithoutExtension
                    pdfFile = file
                    pdfPassword = password
                    setResult(RESULT_OK, Intent().setData(uri).putExtra(EditorsContract.EXTRA_IS_MODIFIED, false))
                    showDrawingFile(result.document, opened.second.orEmpty())
                }
                DrawingFileResult.NeedsPassword -> askPassword(wrong = password.isNotEmpty()) { openDrawingFile(uri, file, it) }
                DrawingFileResult.Failed -> finish()
            }
        }
    }

    private fun showDrawingFile(opened: PagedDocument, pages: List<PageSize>) {
        findViewById<View>(R.id.documentProgress).isVisible = false
        documentView.setPages(pages, ::renderTile, lifecycleScope)
        goOn(wasOpen = false)
        documentView.textBlocks = ::textBlocks
        val pdfText = PdfText(lifecycleScope, opened, pages.size,
            onState = { state ->
                documentView.setEditorState(state)
                searchBar?.update(state.search)
            },
            // Places in the file are shown at once; web addresses in the link bar
            onLink = { link ->
                if (link != null && link.destPage >= 0) {
                    showLink(null, null)
                    documentView.goToPage(link.destPage, link.destY)
                } else {
                    showLink(link?.url, link?.url?.let { url -> { openUrl(url) } })
                }
            },
            onCopy = { text ->
                getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText(null, text))
            })
        documentView.editListener = pdfText
        documentView.selectionActions = listOf(readAloudAction())
        documentView.readOnly = true
        documentView.requestFocus()
        addSearchBar(pdfText)
        showToolbar(editable = false)
        showPageTools(opened, pages)
        showFileTools()
        this@BaseEditorActivity.pdfText = pdfText
        if (extension == "pdf" && isEditable()) enablePdfChanges(pdfText)
        showSideTools()
    }

    // A new password, typed twice: the document is saved with it from now on
    private fun askNewPassword() {
        fun field(hint: Int) = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            isSingleLine = true
            setHint(hint)
        }
        val password = field(Resources.string.editors_password_new)
        val repeated = field(Resources.string.editors_password_repeat)
        val mismatch = TextView(this).apply {
            setText(Resources.string.editors_password_mismatch)
            setTextColor(ContextCompat.getColor(context, Resources.color.editors_error))
            isVisible = false
        }
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val padding = (20 * resources.displayMetrics.density).toInt()
            setPaddingRelative(padding, 0, padding, 0)
            addView(password)
            addView(repeated)
            addView(mismatch)
        }
        val dialog = EditorDialog(this)
            .setTitle(if (documentPassword.isEmpty()) Resources.string.editors_password_protect else Resources.string.editors_password_change)
            .setMessage(Resources.string.editors_password_new_message)
            .setView(container)
            .setPositiveButton(android.R.string.ok) { _, _ -> changePassword(password.text.toString()) }
            .setNegativeButton(android.R.string.cancel, null)
            .create()
        // OK once both are the same
        fun check() {
            val typed = password.text.toString()
            val matches = typed == repeated.text.toString()
            mismatch.isVisible = !matches && repeated.text.isNotEmpty()
            dialog.getButton(AlertDialog.BUTTON_POSITIVE)?.isEnabled = typed.isNotEmpty() && matches
        }
        password.doAfterTextChanged { check() }
        repeated.doAfterTextChanged { check() }
        dialog.setOnShowListener { check() }
        dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE)
        dialog.show()
        password.requestFocus()
    }

    // The password to save with ("" for none); the document is modified until it is saved
    private fun changePassword(password: String) {
        documentPassword = password
        edit {
            setPassword(password)
            state()
        }
        if (password.isEmpty()) toast(getString(Resources.string.editors_password_removed))
    }

    private fun askPassword(wrong: Boolean, onPassword: (String) -> Unit) {
        val input = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            isSingleLine = true
        }
        val container = FrameLayout(this).apply {
            val padding = (20 * resources.displayMetrics.density).toInt()
            setPaddingRelative(padding, 0, padding, 0)
            addView(input)
        }
        val dialog = EditorDialog(this)
            .setTitle(Resources.string.editors_password_title)
            .setMessage(if (wrong) Resources.string.editors_password_wrong else Resources.string.editors_password_message)
            .setView(container)
            .setPositiveButton(Resources.string.editors_open) { _, _ -> onPassword(input.text.toString()) }
            .setNegativeButton(android.R.string.cancel) { _, _ -> finish() }
            .setOnCancelListener { finish() }
            .create()
        dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE)
        dialog.show()
        input.requestFocus()
    }

    private fun isEditable(): Boolean {
        @Suppress("DEPRECATION")
        val editType = intent.getSerializableExtra(EditorsContract.KEY_EDIT_TYPE) as? EditType
        // Reading and commenting only (KEY_EDIT_ACCESS) keep the document as it is
        val access = editAccess()
        val accessEdits = access == EditorsContract.INTERNAL_EDIT_ACCESS_EDIT ||
            access == EditorsContract.INTERNAL_EDIT_ACCESS_TRACKED_CHANGES ||
            access == EditorsContract.INTERNAL_EDIT_ACCESS_CUSTOM_FILTER ||
            access == EditorsContract.INTERNAL_EDIT_ACCESS_FILLING_FORMS
        return (editType == null || editType is EditType.Edit || editType is EditType.Fill || editType is EditType.StartFilling) && accessEdits &&
            coEditingAllowsEditing()
    }

    // The integration's editor configuration (KEY_DOC_SERVER) may only allow viewing: a file shared read-only
    private fun coEditingAllowsEditing(): Boolean {
        val config = intent.getStringExtra(EditorsContract.KEY_DOC_SERVER)?.let { runCatching { org.json.JSONObject(it) }.getOrNull() } ?: return true
        return config.optJSONObject("editorConfig")?.optString("mode") != "view" &&
            config.optJSONObject("document")?.optJSONObject("permissions")?.optBoolean("edit", true) != false
    }

    // Joining a session to view (sdkjs edits nothing then)
    private fun viewerConfig(json: String): String = runCatching {
        org.json.JSONObject(json).apply { optJSONObject("editorConfig")?.put("mode", "view") }.toString()
    }.getOrDefault(json)

    // Only form fields take input: filling (EditType.Fill, form filling access) and finished forms (oform, PDF forms)
    private fun fillsForms(): Boolean {
        @Suppress("DEPRECATION")
        val editType = intent.getSerializableExtra(EditorsContract.KEY_EDIT_TYPE) as? EditType
        return editType is EditType.Fill || editAccess() == EditorsContract.INTERNAL_EDIT_ACCESS_FILLING_FORMS ||
            extension == "oform" || extension == "pdf"
    }

    private fun startsFilling(): Boolean {
        @Suppress("DEPRECATION")
        return intent.getSerializableExtra(EditorsContract.KEY_EDIT_TYPE) is EditType.StartFilling
    }

    // ---------------------------------------------------------------------------------
    // Editing: input goes to the engine in order, its state comes back to the view

    private val editListener = object : DocumentView.EditListener {
        override fun onTouch(action: TouchAction, page: Int, xMm: Double, yMm: Double, clickCount: Int, addToSelection: Boolean, extend: Boolean) {
            if (isPdfEditor && editing && pdfMarkupController.activeTool == PdfContinuousTool.STICKY_NOTE) {
                if (action == TouchAction.UP) {
                    val noteAction = pdfMarkupController.onPageTapped(page, xMm, yMm)
                    if (noteAction is PdfToolAction.PlaceNoteAt) {
                        PdfProDialogs.showStickyNote(this@BaseEditorActivity) { note ->
                            edit { addNoteAt(noteAction.page, noteAction.xMm, noteAction.yMm, note) }
                        }
                    }
                }
                return
            }
            edit(onDone = { state ->
                if (isPdfEditor && editing && action == TouchAction.UP) {
                    val auto = pdfMarkupController.onSelectionFinished(state?.pdf?.textSelected == true)
                    if (auto is PdfToolAction.ApplyMarkupNow) edit { markup(auto.kind, auto.color) }
                }
            }) { touch(action, page, xMm, yMm, clickCount, addToSelection, extend) }
        }

        override fun onKey(keyCode: Int, shift: Boolean, ctrl: Boolean, alt: Boolean) = edit { keyDown(keyCode, shift, ctrl, alt) }

        override fun onCommitText(text: String) = edit { commitText(text) }

        override fun onComposingText(text: String) = edit { setComposingText(text) }

        override fun onFinishComposingText() = edit { finishComposingText() }

        override fun onSelect(startPage: Int, startXMm: Double, startYMm: Double, endPage: Int, endXMm: Double, endYMm: Double) =
            edit(onDone = { state ->
                if (isPdfEditor && editing) {
                    val auto = pdfMarkupController.onSelectionFinished(state?.pdf?.textSelected == true)
                    if (auto is PdfToolAction.ApplyMarkupNow) edit { markup(auto.kind, auto.color) }
                }
            }) { select(startPage, startXMm, startYMm, endPage, endXMm, endYMm) }

        override fun onCut() = copy(cut = true)

        override fun onCopy() = copy(cut = false)

        override fun onPaste() = paste(textOnly = false)

        override fun onSelectAll() = edit { selectAll() }
    }

    // What is selected taken to another window, and what comes from there
    private val drag by lazy {
        DragUi(this, lifecycleScope, { document }, isPrivate, object : DragUi.Host {
            // Also one that is being read, if it has the button to edit it
            override val canEdit get() = editing || findViewById<View>(R.id.toolEdit).isVisible
            override fun startEditing() = enableEditing()
            override fun edit(command: EditorDocument.() -> EditorState) = this@BaseEditorActivity.edit(command = command)
            override fun paste(content: EditorClipboard.Content) = this@BaseEditorActivity.paste(content, textOnly = false)
        })
    }

    // textOnly: it takes the format of the text or cells it goes to
    private fun paste(textOnly: Boolean) {
        EditorClipboard.get(this)?.let { paste(it, textOnly) }
    }

    private fun paste(content: EditorClipboard.Content, textOnly: Boolean) {
        val copy = content.copy
        when {
            textOnly -> if (content.text.isNotEmpty()) edit { paste(content.text) }
            content.picture != null -> insertPicture(content.picture)
            copy == null -> edit { paste(content.text, html = if (coConnection != null) withoutPictures(content.html) else content.html) }
            coConnection != null && copy.pictures.isNotEmpty() -> pasteUploading(content.text, copy)
            else -> edit { paste(content.text, copy.internal, pictures = EditorClipboard.bringPictures(copy, this)) }
        }
    }

    // Co-editing: the pictures of another document go to the Document Server first (see insertPicture)
    private fun pasteUploading(text: String, copy: CopyStore.Copy) {
        val document = document ?: return
        val connection = coConnection ?: return
        lifecycleScope.launch {
            val (directory, names) = withContext(EditorEngine.dispatcher) {
                File(document.imagesDirectory()) to EditorClipboard.bringPictures(copy, document)
            }
            val uploaded = names.mapValues { (_, name) -> uploadPicture(connection, document, File(directory, name)) }
            if (uploaded.values.any { it == null }) toast(getString(Resources.string.editors_coediting_upload_failed))
            edit { paste(text, copy.internal, pictures = uploaded.mapValues { (name, onServer) -> onServer ?: name }) }
        }
    }

    private fun copy(cut: Boolean) = edit {
        val content = copy()
        if (content.text.isNotEmpty() || content.internal.isNotEmpty()) {
            val whole = EditorClipboard.put(this@BaseEditorActivity, this, content, isPrivate)
            if (!whole) runOnUiThread { toast(getString(Resources.string.editors_copy_too_long)) }
        }
        if (cut) cut() else state()
    }

    // The state applied last, for co-editing's timer (see isIdle)
    private var appliedState: EditorState? = null

    private fun edit(
        isLayoutSlice: Boolean = false,
        isSpellSlice: Boolean = false,
        isTick: Boolean = false,
        onDone: ((EditorState?) -> Unit)? = null,
        command: EditorDocument.() -> EditorState
    ) {
        val document = document ?: return
        lifecycleScope.launch {
            // Also when the activity ends meanwhile: it is closed after this, or goes to the next one
            val result = withContext(NonCancellable + EditorEngine.dispatcher) {
                // A failed command changes nothing; editing goes on
                // Errors are kept for crash reports (CrashLog)
                val state = runCatching { document.command() }.onFailure { CrashLog.note(it) }.getOrNull()
                    ?: return@withContext null
                state.error?.let { CrashLog.note("sdkjs: ${it.take(MAX_ERROR_CHARS)}") }
                // Page count or sizes may change while editing
                val pages = if (state.layoutChanged) (0 until document.pageCount).map { document.pageSize(it) } else null
                state to pages
            }
            if (isDestroyed) return@launch
            if (isLayoutSlice) layingOut = false
            if (isSpellSlice) spellChecking = false
            if (result == null) {
                onDone?.invoke(null)
                return@launch
            }
            // Co-editing's timer runs often; a state that changes nothing isn't applied (that redraws)
            if (isTick && isIdle(result.first, appliedState)) return@launch
            if (!isSpreadsheet) {
                result.second?.let {
                    pdfPages = it
                    documentView.updatePages(it)
                    thumbnails?.update(it)
                    pdfNavDrawer?.refreshIfOpen()
                }
                goToLeftPlace(isWhole = !result.first.layoutPending)
            }
            appliedState = result.first
            applyState(result.first)
            onDone?.invoke(result.first)
        }
    }

    private fun isIdle(state: EditorState, previous: EditorState?): Boolean {
        previous ?: return false
        if (state.dirtyPages.isNotEmpty() || state.layoutChanged || state.layoutPending || state.error != null || state.openUrl != null ||
            state.navigate != null || state.pdf != previous.pdf
        ) {
            return false
        }
        if (state.cursor != previous.cursor || state.coEditing != previous.coEditing || state.toolbar != previous.toolbar ||
            state.modified != previous.modified || state.spelling != previous.spelling || state.format != previous.format ||
            state.link != previous.link || state.search != previous.search || state.currentPage != previous.currentPage
        ) {
            return false
        }
        fun same(a: List<DoubleArray>, b: List<DoubleArray>) = a.size == b.size && a.zip(b).all { (x, y) -> x.contentEquals(y) }
        if (!same(state.selection.map { it.points }, previous.selection.map { it.points }) ||
            !same(state.drawings.map { it.points }, previous.drawings.map { it.points })
        ) {
            return false
        }
        val sheet = state.sheet ?: return true
        val old = previous.sheet ?: return false
        return sheet.geometry == null && sheet.text == old.text && sheet.name == old.name && sheet.active == old.active &&
            listOf(sheet.c1, sheet.r1, sheet.c2, sheet.r2) == listOf(old.c1, old.r1, old.c2, old.r2) &&
            sheet.sheets.map { it.name to it.hidden } == old.sheets.map { it.name to it.hidden } && sheet.filters == old.filters &&
            same(sheet.objects, old.objects) && sheet.cellFormat == old.cellFormat && sheet.warning == null
    }

    private fun applyState(state: EditorState) {
        val previousSheet = currentSheet
        currentSheet = state.sheet
        if (!isSpreadsheet) documentView.spellingActions = spellingActions(state.spelling?.word)
        coEditingUi?.update(state.coEditing)
        if (isSpreadsheet) spreadsheetUi?.setState(state) else documentView.setEditorState(state)
        // The pages after the first ones are laid out in slices; input in between runs first
        if (state.layoutPending && !layingOut) {
            layingOut = true
            edit(isLayoutSlice = true) { tick(LAYOUT_SLICE_MS) }
        }
        checkSpelling(state)
        modified = state.modified || recovered
        if (modified) showSaved(false)
        // A picture, shape or chart is selected (not text in it): text formatting goes to its
        // text, paragraph and cell settings don't apply
        val drawingSelected = state.drawings.any { !it.tracking }
        val toolbar = state.toolbar
        findViewById<View>(R.id.toolBold).isSelected = toolbar.bold
        findViewById<View>(R.id.toolItalic).isSelected = toolbar.italic
        findViewById<View>(R.id.toolUnderline).isSelected = toolbar.underline
        findViewById<View>(R.id.toolAlignLeft).isSelected = !drawingSelected && toolbar.alignment == Alignment.LEFT
        findViewById<View>(R.id.toolAlignCenter).isSelected = !drawingSelected && toolbar.alignment == Alignment.CENTER
        findViewById<View>(R.id.toolAlignRight).isSelected = !drawingSelected && toolbar.alignment == Alignment.RIGHT
        findViewById<View>(R.id.toolAlignJustify).isSelected = !drawingSelected && toolbar.alignment == Alignment.JUSTIFY
        listOf(R.id.toolAlignLeft, R.id.toolAlignCenter, R.id.toolAlignRight, R.id.toolAlignJustify).forEach { findViewById<View>(it).isEnabled = !drawingSelected }
        // Also before editing starts, right after opening: its button shows from the beginning
        if (isPdfEditor) {
            pdfPageEditable = state.pdf?.canEditPage == true
            pdfFormDesign = state.pdf?.formDesign == true
        }
        if (isPdfEditor && editing) {
            val textBox = state.pdf?.textBox == true
            if (textBox != pdfTextBox) documentView.selectionActions = pdfSelectionActions(textBox)
            pdfTextBox = textBox
            pdfDrawing = state.pdf?.drawing == true
            redactUi?.update(state.pdf?.redactions ?: 0)
            updatePdfTools()
            updateTextBoxes(state)
        }
        findViewById<View>(R.id.toolUndo).isEnabled = toolbar.canUndo
        findViewById<View>(R.id.toolRedo).isEnabled = toolbar.canRedo
        if (isPdfEditor && editing) showHistoryTools(toolbar.canUndo || toolbar.canRedo)
        // In a table (also one on a slide, which is a drawing): the table's and its text's settings
        val inTable = state.structure?.inTable == true
        formatsDrawings = if (isPdfEditor) state.pdf?.drawing == true else isEditable() && !fillsForms() && drawingSelected && !inTable
        adaptTools(state)
        // Pages laid out as the view shows them before going to a place
        updateMobileView(state)
        // A link or an entry of the contents was followed; the place kept in mobile view
        state.navigate?.let { documentView.goToPage(it.page, it.yMm.toFloat()) }
        // With what the toolbar shows too (bold, italic, underline, alignment)
        val textFormat = state.format.copy(bold = toolbar.bold, italic = toolbar.italic, underline = toolbar.underline, alignment = toolbar.alignment)
        formatPanel.update(textFormat, drawingSelected && !inTable, state.cursor != null || state.selection.isNotEmpty(), inTable)
        state.sheet?.let {
            cellFormatPanel.update(it.cellFormat.copy(bold = toolbar.bold, italic = toolbar.italic, underline = toolbar.underline, alignment = toolbar.alignment), drawingSelected)
        }
        ribbonFormat = state.sheet?.let { sheet ->
            RibbonFormat.of(
                sheet.cellFormat.copy(bold = toolbar.bold, italic = toolbar.italic, underline = toolbar.underline, alignment = toolbar.alignment),
                sheet.frozenCol, sheet.frozenRow
            )
        } ?: RibbonFormat.of(textFormat)
        ribbon?.update(ribbonFormat)
        quickTools?.update(ribbonFormat)
        navDrawer?.refresh()
        if (state.layoutChanged || state.dirtyPages.isNotEmpty()) slideNav?.redraw(if (state.layoutChanged) null else state.dirtyPages)
        searchBar?.update(state.search)
        slidesUi?.update(state)
        if (rulerCreated) rulerUi.update()
        drawingUi.chart = state.chart
        commentsUi?.onState()
        // Tapped commented text, a PDF annotation with a comment: the comment
        state.shownComments.firstOrNull()?.let { commentsUi?.showThread(it) }
        formsUi?.update(state)
        documentUi?.update(state)
        state.sheet?.let { dataUi.update(it) }
        sideTextFormat = textFormat
        sideState = state
        updateSideTools()
        followChanges(state, previousSheet)
        val link = state.link?.takeIf { state.selection.isEmpty() }
        val editsText = isEditable() && editing && !fillsForms()
        if (link == null && editsText && state.structure?.inEquation == true) {
            showLinkBar(getString(Resources.string.editors_equation), Resources.drawable.ic_editor_equation, onOpen = null, onEdit = { editingTools.showEquation() })
        } else if (editsText && state.structure?.inContents == true) {
            // Its entries lead to their headings; one touch brings it up to date
            showLinkBar(
                getString(Resources.string.editors_doc_toc), Resources.drawable.ic_editor_table_contents,
                onOpen = link?.let { { edit { followLink() } } }, onEdit = { edit { updateTableOfContents() } }, editLabel = Resources.string.editors_doc_toc_update
            )
        } else {
            // Places in the document (the contents' entries) aren't edited
            showLink(link?.let { it.url.ifEmpty { it.anchor } }, link?.let { { edit { followLink() } } },
                if (editsText && link?.url?.isNotEmpty() == true) ({ editingTools.showLink() }) else null)
        }
        state.openUrl?.let { openUrl(it) }
    }

    // ---------------------------------------------------------------------------------
    // Mobile view (documents): the text laid out for the screen, as chosen last; phones start
    // with it

    private val viewPreferences by lazy { getSharedPreferences(VIEW_PREFERENCES, MODE_PRIVATE) }
    private var mobileViewChosen: Boolean
        get() = viewPreferences.getBoolean(MOBILE_VIEW, !resources.getBoolean(R.bool.editor_side_panels))
        set(value) = viewPreferences.edit().putBoolean(MOBILE_VIEW, value).apply()
    // Strokes have their places on pages: while writing, and after it, the document shows them
    private var pagesForInk = false
    private val mobileViewWanted get() = mobileViewChosen && !pagesForInk
    // The text's size in mobile view (a pinch changes it)
    private var mobileViewTextScale: Double
        get() = viewPreferences.getFloat(TEXT_SCALE, 1f).toDouble()
        set(value) = viewPreferences.edit().putFloat(TEXT_SCALE, value.toFloat()).apply()
    // Switching (the engine lays the document out again), and the width laid out for
    private var mobileViewPending = false
    private var mobileViewWidth = 0
    // The document is shown: in the chosen view (not the document's pages first), or after a while
    private var mobileViewSettled = false

    private fun canUseMobileView() = editorsType == EditorsType.DOCS && !isPdfEditor && !fillsForms() && document != null

    private fun updateMobileView(state: EditorState) {
        if (!canUseMobileView()) return
        documentView.continuous = state.mobileView
        documentView.textScale = mobileViewTextScale
        documentView.onTextScale = { scale ->
            mobileViewTextScale = scale
            applyMobileView()
        }
        documentUi?.mobileView = state.mobileView
        adaptRuler()
        updateInk()
        if (state.mobileView == mobileViewWanted) {
            mobileViewPending = false
            showDocument()
            goToLeftPlace(isWhole = !state.layoutPending)
        } else if (!mobileViewPending) {
            // Also when co-editing opened the document again
            if (!mobileViewSettled) {
                documentView.isInvisible = true
                documentView.postDelayed(::showDocument, MOBILE_VIEW_SETTLE_MS)
            }
            applyMobileView()
        }
    }

    private fun showDocument() {
        mobileViewSettled = true
        documentView.isInvisible = false
    }

    // Pages of the view's width; their height the screen's, so that the keyboard doesn't change
    // them. The text at the top of the view stays there (the state's navigate).
    private fun applyMobileView() {
        val width = documentView.width
        if (width == 0) {
            documentView.post { applyMobileView() }
            return
        }
        mobileViewPending = true
        mobileViewWidth = width
        val on = mobileViewWanted
        val scale = mobileViewTextScale
        val mmPerPixel = 25.4 / resources.displayMetrics.densityDpi
        val widthMm = width * mmPerPixel
        val heightMm = maxOf(resources.displayMetrics.heightPixels, resources.displayMetrics.widthPixels) * mmPerPixel
        val place = documentView.topPlace().takeIf { mobileViewSettled }
        edit { setMobileView(on, widthMm, heightMm, scale, place?.first ?: -1, place?.second ?: 0.0, place?.third ?: 0.0) }
    }

    private fun toggleMobileView() {
        mobileViewChosen = !mobileViewWanted
        pagesForInk = false
        inkUi?.close()
        applyMobileView()
    }

    // A new width (turning the device, a window's size): laid out again for it
    private val mobileViewResize = View.OnLayoutChangeListener { view, left, _, right, _, _, _, _, _ ->
        if (canUseMobileView() && mobileViewWanted && !mobileViewPending && mobileViewWidth != 0 && right - left != mobileViewWidth) {
            view.post { applyMobileView() }
        }
    }

    // ---------------------------------------------------------------------------------
    // Pictures and shapes

    // Formatting and comments: bottom sheets on phones, beside the document on large screens
    private val panels by lazy {
        PanelHost(this, findViewById(R.id.editorSidePane), findViewById(R.id.editorPaneDivider)).apply { onSide = { sideTools?.close() } }
    }
    private val iconPicker by lazy { IconPicker(this, panels) }
    private val colorPicker by lazy { ColorPicker(this, panels) { onLoaded -> read({ themeColors() }) { colors -> colors?.let(onLoaded) } } }

    private val formatPanel by lazy {
        FormatPanel(
            this, { command -> edit(command = command) },
            loadFonts = { onLoaded ->
                val document = document ?: return@FormatPanel
                lifecycleScope.launch {
                    val lists = withContext(EditorEngine.dispatcher) { document.fonts() to document.documentFonts() }
                    onLoaded(lists.first, lists.second)
                }
            },
            withParagraphs = editorsType != EditorsType.CELLS,
            withHighlights = editorsType != EditorsType.PDF,
            panels = panels,
            colorPicker = colorPicker,
            shapes = shapePanel,
            chooseStyle = if (editorsType == EditorsType.DOCS) ::chooseParagraphStyle else null,
            slide = if (editorsType != EditorsType.PRESENTATION) null else FormatPanel.SlideSettings(
                loadBackground = { onLoaded -> read({ slideBackground() }, onLoaded) },
                chooseLayout = { back -> slidesUi?.chooseLayout(forNewSlide = false, onBack = back) },
                chooseDesign = ::chooseDesign,
                chooseTransition = { back -> slidesUi?.chooseTransition(back) },
                chooseAnimations = { back -> slidesUi?.chooseAnimations(back) }
            ),
            chooseTableStyle = if (isSpreadsheet || editorsType == EditorsType.PDF) null else {
                { back ->
                    previewPicker.show(getString(Resources.string.editors_table_style), "tableStyles", keepOpen = true, onBack = back) { style ->
                        edit { setTableStyle(style.id) }
                    }
                }
            },
            loadTable = { onLoaded -> read({ tableLayout() }) { layout -> layout?.let(onLoaded) } },
            chooseFill = if (editorsType == EditorsType.PDF) null else fillPanel::show,
            chooseList = if (editorsType == EditorsType.DOCS || editorsType == EditorsType.PRESENTATION) ::chooseListPreset else null,
            withNumberingRestart = editorsType == EditorsType.DOCS,
            withCaps = editorsType == EditorsType.DOCS || editorsType == EditorsType.PRESENTATION,
            withAdvanced = editorsType == EditorsType.DOCS,
            withShading = editorsType == EditorsType.DOCS,
            chooseLanguage = if (editorsType == EditorsType.DOCS || editorsType == EditorsType.PRESENTATION) ::chooseLanguage else null
        )
    }

    // Fills of shapes and slide backgrounds; a picture for one is picked as one to insert is
    private val fillPanel by lazy {
        FillPanel(this, lifecycleScope, { document }, { command -> edit(command = command) }, panels, colorPicker, ::pickPictureFile)
    }

    // A picture of the device, copied to the document's images directory
    private fun pickPictureFile(onPicked: (name: String, width: Int, height: Int) -> Unit) {
        pictureFill = onPicked
        pickPicture.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }

    private val cropPanel by lazy { CropPanel(this, lifecycleScope, { document }, panels) { command -> edit(command = command) } }

    // A list preset of the kind by its picture, the current one marked; "None" ends the list.
    // Documents' numbering has the multilevel lists below its own.
    private fun chooseListPreset(kind: ListKind, onBack: () -> Unit) = read({ listPresets() }) { presets ->
        val title = getString(when (kind) {
            ListKind.BULLETS -> Resources.string.editors_list_bullets
            ListKind.NUMBERS -> Resources.string.editors_list_numbering
            ListKind.MULTILEVEL -> Resources.string.editors_list_multilevel
        })
        val none = TextView(this).apply {
            setText(Resources.string.editors_list_none)
            textSize = 15f
            gravity = Gravity.CENTER_VERTICAL
            minHeight = (48 * resources.displayMetrics.density).toInt()
            setPaddingRelative((8 * resources.displayMetrics.density).toInt(), 0, 0, 0)
            setBackgroundResource(R.drawable.editor_tool_background)
            setOnClickListener {
                edit { setList(if (kind == ListKind.BULLETS) 0 else 1, -1) }
                onBack()
            }
        }
        if (kind == ListKind.NUMBERS && editorsType == EditorsType.DOCS) {
            // Ids "<kind>-<index>", the kind as name
            val multilevel = getString(Resources.string.editors_list_multilevel)
            val selected = presets?.get(ListKind.MULTILEVEL)?.takeIf { it >= 0 }?.let { "multilevel-$it" }
                ?: presets?.get(ListKind.NUMBERS)?.takeIf { it >= 0 }?.let { "numbers-$it" }
            fun kindOf(preview: Preview) = if (preview.name == ListKind.MULTILEVEL.value) ListKind.MULTILEVEL else ListKind.NUMBERS
            fun indexOf(preview: Preview) = preview.id.substringAfterLast('-').toInt()
            previewPicker.show(
                title, "list-numbering", selected = selected, columnWidthDp = 88, header = none, onBack = onBack,
                section = { if (kindOf(it) == ListKind.MULTILEVEL) multilevel else null },
                describe = { getString(Resources.string.editors_list_style, if (kindOf(it) == ListKind.MULTILEVEL) multilevel else title, indexOf(it) + 1) }
            ) { preview -> edit { setListPreset(kindOf(preview), indexOf(preview)) } }
            return@read
        }
        previewPicker.show(
            title, "list-${kind.value}", selected = presets?.get(kind)?.takeIf { it >= 0 }?.toString(), columnWidthDp = 88,
            header = none, onBack = onBack, describe = { getString(Resources.string.editors_list_style, title, it.id.toInt() + 1) }
        ) { preview -> edit { setListPreset(kind, preview.id.toInt()) } }
    }

    // Text documents: the paragraph style by pictures of the styles (their names in them, in the
    // app's language), the current one marked
    private fun chooseParagraphStyle(current: String, onBack: (() -> Unit)?) {
        val context = this
        read({ setStyleLabels(styles().associateWith { EditorTranslations.styleName(context, it) }) }) {
            previewPicker.show(
                getString(Resources.string.editors_format_style), "paragraphStyles", selected = current, columnWidthDp = 150,
                header = stylePanel.header(current) { chooseParagraphStyle(current, onBack) }, onBack = onBack, describe = { EditorTranslations.styleName(context, it.id) }
            ) { style -> edit { setStyle(style.id) } }
        }
    }

    private val stylePanel by lazy { StylePanel(this, lifecycleScope, { document }, panels, colorPicker) { command -> edit(command = command) } }

    private val languageChooser by lazy { LanguageChooser(this, panels) }

    // Documents and presentations: the text's language; its dictionary is downloaded right away
    // (again if that failed before)
    private fun chooseLanguage(current: Int, onBack: () -> Unit) {
        languageChooser.choose(EditorSpelling.dictionaries(this), current, onBack) { name, lcid ->
            edit { setTextLanguage(lcid) }
            if (spellCheckOn) downloadDictionary(name, announce = true, again = true)
        }
    }

    // Documents and presentations: the language of all the text and of new text; its dictionary
    // too, as for the text's language. Not while others edit parts of the document (co-editing).
    private fun chooseDocumentLanguage() {
        read({ documentLanguage() }) { current ->
            languageChooser.choose(EditorSpelling.dictionaries(this), current ?: 0, onBack = null, title = Resources.string.editors_document_language) { name, lcid ->
                edit {
                    val applied = setDocumentLanguage(lcid)
                    lifecycleScope.launch {
                        if (!applied) {
                            toast(getString(Resources.string.editors_document_language_locked), long = true)
                        } else if (spellCheckOn) {
                            downloadDictionary(name, announce = true, again = true)
                        }
                    }
                    state()
                }
            }
        }
    }

    // Spreadsheets: the cell styles by their pictures
    private fun chooseCellStyle(current: String, onBack: () -> Unit) {
        val context = this
        read({ setStyleLabels(cellStyles().associateWith { EditorTranslations.cellStyleName(context, it) }) }) {
            previewPicker.show(
                getString(Resources.string.editors_cells_cell_style), "cellStyles", selected = current, columnWidthDp = 112,
                onBack = onBack, describe = { EditorTranslations.cellStyleName(context, it.id) }
            ) { style -> edit { setCellStyle(style.id) } }
        }
    }

    private val cellFormatPanel by lazy {
        CellFormatPanel(this, { command -> edit(command = command) }, loadFonts = { onLoaded ->
            val document = document ?: return@CellFormatPanel
            lifecycleScope.launch {
                val lists = withContext(EditorEngine.dispatcher) { document.fonts() to document.documentFonts() }
                onLoaded(lists.first, lists.second)
            }
        }, panels = panels, colorPicker = colorPicker, shapes = shapePanel, chooseStyle = ::chooseCellStyle)
    }

    private val chartUi by lazy {
        ChartUi(this, lifecycleScope, { document }, iconPicker, panels, showBar = ::showChartBar) { command -> edit(command = command) }
    }

    private val pageSettingsUi by lazy { PageSettingsUi(this, lifecycleScope, { document }, panels) { command -> edit(command = command) } }

    private val previewPicker by lazy { PreviewPicker(this, lifecycleScope, { document }, panels) }

    // Presentations: the design of all slides, by pictures of them (converted the first time)
    private fun chooseDesign(onBack: (() -> Unit)?) = read({ prepareThemes() }) { count ->
        if ((count ?: 0) == 0) return@read
        previewPicker.show(getString(Resources.string.editors_slide_design), "themes", columnWidthDp = 136, withNames = true, onBack = onBack) { design ->
            design.id.toIntOrNull()?.let { edit { setTheme(it) } }
        }
    }

    // Reads from the document on the engine's thread, then hands the result (null if it failed) on
    private fun <T> read(query: EditorDocument.() -> T?, onResult: (T?) -> Unit) {
        val document = document ?: return
        lifecycleScope.launch {
            onResult(withContext(EditorEngine.dispatcher) { runCatching { document.query() }.getOrNull() })
        }
    }

    // A bar of the charts' (choosing a chart's cells) under the top bar
    private var chartBar: View? = null

    private fun showChartBar(bar: View?) {
        val root = findViewById<ViewGroup>(R.id.editorRoot)
        chartBar?.let { root.removeView(it) }
        chartBar = bar
        if (bar != null) root.addView(bar, root.indexOfChild(findViewById(R.id.editorTopBar)) + 1)
    }

    // The selected pictures, shapes and charts: the first section of the format panels
    private val shapePanel by lazy {
        ShapePanel(
            this, lifecycleScope, { document }, { command -> edit(command = command) }, chartUi,
            ChartSettingsPanel(this, { command -> edit(command = command) }, panels, previewPicker), colorPicker, panels,
            chart = { drawingUi.chart },
            withGroups = editorsType != EditorsType.PDF,
            withLayout = editorsType == EditorsType.DOCS || editorsType == EditorsType.PRESENTATION,
            chooseFill = if (editorsType == EditorsType.PDF) null else { back -> fillPanel.show(FillTarget.SHAPE, back) },
            crop = if (editorsType == EditorsType.PDF) null else { back -> cropPanel.show(back) }
        )
    }

    // Links, equations, symbols, formats and so on
    private val editingTools by lazy {
        EditingToolsUi(
            this, lifecycleScope, { document }, panels,
            when {
                isSpreadsheet -> EditingToolsUi.Kind.SPREADSHEET
                editorsType == EditorsType.PRESENTATION -> EditingToolsUi.Kind.PRESENTATION
                else -> EditingToolsUi.Kind.DOCUMENT
            },
            { command ->
                spreadsheetUi?.enterPending()
                edit(command = command)
            },
            type = ::typeText, brush = findViewById(R.id.toolPainter)
        )
    }

    // Text at the cursor; in spreadsheets into the active cell, or the text of a selected shape
    private fun typeText(text: String) {
        val inShape = appliedState?.cursor != null
        if (isSpreadsheet && !inShape) spreadsheetUi?.insertText(text) else edit { commitText(text) }
    }

    // Spreadsheets: sums, sorting and filters
    private val dataUi by lazy {
        DataUi(this, lifecycleScope, { document }, panels, showFunctions = { spreadsheetUi?.showFunctions() }) { command ->
            spreadsheetUi?.enterPending()
            edit(command = command)
        }
    }

    // Spreadsheets: the functions with what they take, and the panels around the sheet
    private val sheetData = object : SpreadsheetUi.Data {
        override fun loadFunctions(onLoaded: (FunctionCatalog, SheetRegion) -> Unit) {
            val document = document ?: return
            lifecycleScope.launch {
                val (catalog, region) = withContext(EditorEngine.dispatcher) {
                    val help = resources.getStringArray(Resources.array.editors_function_help).toList()
                    FunctionCatalog(document.functionGroups(), FunctionHelp.parse(help)) to document.region()
                }
                onLoaded(catalog, region)
            }
        }

        override fun showChoices() = dataUi.showChoices()

        override val englishFunctions: Boolean?
            get() = if (getString(Resources.string.editors_function_names).isEmpty()) null else viewPreferences.getBoolean(ENGLISH_FUNCTIONS, false)

        override fun setEnglishFunctions(english: Boolean) {
            viewPreferences.edit().putBoolean(ENGLISH_FUNCTIONS, english).apply()
            edit { setRegion() }
            spreadsheetUi?.loadFunctions()
        }

        override fun chooseTabColor(index: Int, current: String?) = colorPicker.load {
            colorPicker.choose(
                getString(Resources.string.editors_tab_color), colorPicker.colors.hexOf(current).orEmpty(), Resources.string.editors_color_none, panels::dismiss
            ) { color -> edit { setTabColor(index, colorPicker.colors.hexOf(color)) } }
        }
    }

    // What the engine writes itself in the user's language; spreadsheets also numbers, dates and functions
    private fun EditorDocument.setTexts() {
        setTranslations(EditorTranslations.sdkjs(this@BaseEditorActivity))
        // Without its state, which has the sheet's columns and rows only once
        if (isSpreadsheet) withRegion { tag, names, trueName, falseName -> beginRegion(tag, names, trueName, falseName) }
    }

    private fun EditorDocument.setRegion(): EditorState =
        withRegion { tag, names, trueName, falseName -> setRegion(tag, names, trueName, falseName) }

    private fun <T> withRegion(use: (tag: String, functionNames: Map<String, String>, trueName: String, falseName: String) -> T): T {
        val locale = resources.configuration.locales[0]
        val names = if (viewPreferences.getBoolean(ENGLISH_FUNCTIONS, false)) "" else getString(Resources.string.editors_function_names)
        return use(
            listOf(locale.language, locale.country).filter { it.isNotEmpty() }.joinToString("-"), functionNames(names),
            getString(Resources.string.editors_function_true), getString(Resources.string.editors_function_false)
        )
    }

    private val drawingUi by lazy {
        DrawingUi(
            this, { command -> edit(command = command) },
            { pickPicture.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, ::takePhoto,
            chartUi,
            iconPicker,
            // Tables with a style: documents and presentations (spreadsheets' tables are cells)
            tablePicker = previewPicker.takeUnless { isSpreadsheet },
            moreInsertItems = { menu ->
                editingTools.addInsertItems(menu)
                documentUi?.addInsertItems(menu)
            },
            // Text boxes take the typing at once (in spreadsheets at the active cell)
            insertTextBox = if (isSpreadsheet) {
                { edit { insertTextBox(0, 0.0, 0.0) } }
            } else {
                {
                    val (page, x, y) = documentView.visibleCenter() ?: Triple(0, 0.0, 0.0)
                    documentView.restartKeyboardInput()
                    edit { insertTextBox(page, x, y) }
                    documentView.showKeyboard()
                }
            }
        )
    }

    private val pickPicture = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            insertPicture(uri)
        } else {
            pictureField = null
            pictureFill = null
        }
    }

    private val photoFile by lazy { File(workDir, "editor-camera/photo.jpg") }

    private val photo = registerForActivityResult(ActivityResultContracts.TakePicture()) { taken ->
        if (taken) insertPicture(Uri.fromFile(photoFile))
    }

    // The app declares the camera permission: the camera app is only started for it once granted
    private val cameraPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) takePhoto() else toast(getString(Resources.string.editors_camera_denied))
    }

    private fun takePhoto() {
        val declared = runCatching {
            packageManager.getPackageInfo(packageName, PackageManager.GET_PERMISSIONS).requestedPermissions
        }.getOrNull()?.contains(Manifest.permission.CAMERA) == true
        if (declared && checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            cameraPermission.launch(Manifest.permission.CAMERA)
            return
        }
        photoFile.parentFile?.mkdirs()
        photoFile.delete()
        // The app's FileProvider (documents-app-android) shares the cache directory
        val uri = FileProvider.getUriForFile(this, "$packageName.asc.provider", photoFile)
        runCatching { photo.launch(uri) }.onFailure {
            Log.e(TAG, "no camera", it)
            toast(getString(Resources.string.editors_camera_failed))
        }
    }

    // Copies the picture into the document's images and inserts it at the cursor
    private fun insertPicture(uri: Uri) {
        Log.i(TAG, "inserting a picture")
        val document = document ?: return
        lifecycleScope.launch {
            val directory = withContext(EditorEngine.dispatcher) { document.imagesDirectory() }
            val picture = withContext(Dispatchers.IO) {
                runCatching { DrawingUi.importPicture(this@BaseEditorActivity, uri, File(directory)) }
                    .onFailure { Log.e(TAG, "can't import $uri", it) }.getOrNull()
            }
            if (picture == null) {
                toast(getString(Resources.string.editors_picture_failed))
                return@launch
            }
            val field = pictureField
            pictureField = null
            val fill = pictureFill
            pictureFill = null
            // Co-editing: the picture goes to the Document Server first, for the others and the saved document
            val name = coConnection?.let { connection ->
                uploadPicture(connection, document, File(directory, picture.first)) ?: run {
                    toast(getString(Resources.string.editors_coediting_upload_failed))
                    return@launch
                }
            } ?: picture.first
            if (fill != null) {
                fill(name, picture.second, picture.third)
            } else if (field != null) {
                edit { setFormPicture(field, name, picture.second, picture.third) }
            } else {
                edit { insertImage(name, picture.second, picture.third) }
            }
        }
    }

    // The server keeps the picture under a name of its own: the engine's copy takes that name
    private suspend fun uploadPicture(connection: CoEditingConnection, document: EditorDocument, file: File): String? {
        Log.i(TAG, "uploading the picture ${file.name} (${file.length()} bytes)")
        val (documentId, token) = withContext(EditorEngine.dispatcher) { document.coUploadInfo() }
        val type = android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(file.extension.lowercase()) ?: "application/octet-stream"
        val urls = withContext(Dispatchers.IO) { connection.upload(file, type, documentId, token) } ?: return null
        val key = urls.keys().asSequence().firstOrNull { it.startsWith(MEDIA_PREFIX) } ?: return null
        val name = key.removePrefix(MEDIA_PREFIX)
        if (name.contains('/') || name.contains("..")) return null
        val renamed = withContext(Dispatchers.IO) { name == file.name || file.renameTo(File(file.parentFile, name)) }
        if (!renamed) return null
        withContext(EditorEngine.dispatcher) { document.coAddUrls(urls.toString()) }
        Log.i(TAG, "uploaded the picture as $name")
        return name
    }

    // A toolbar button's command, given whether it is to be on (a switch's)
    private fun bindTool(id: Int, command: EditorDocument.(selected: Boolean) -> EditorState) {
        findViewById<View>(id).setOnClickListener { view -> edit { command(!view.isSelected) } }
    }

    private fun bindTextTools() {
        bindTool(R.id.toolBold) { setBold(it) }
        bindTool(R.id.toolItalic) { setItalic(it) }
        bindTool(R.id.toolUnderline) { setUnderline(it) }
        bindTool(R.id.toolAlignLeft) { setAlignment(Alignment.LEFT) }
        bindTool(R.id.toolAlignCenter) { setAlignment(Alignment.CENTER) }
        bindTool(R.id.toolAlignRight) { setAlignment(Alignment.RIGHT) }
        bindTool(R.id.toolAlignJustify) { setAlignment(Alignment.JUSTIFY) }
    }

    private fun bindToolbar() {
        bindTextTools()
        bindTool(R.id.toolUndo) { undo() }
        bindTool(R.id.toolRedo) { redo() }
        // Slides are added and deleted at the slides (the button at their end, a slide's menu)
        findViewById<View>(R.id.toolInsert).setOnClickListener { drawingUi.showInsertMenu(it) }
        if (!isPdfEditor && !fillsForms()) addQuickTools()
        // The table at the cursor: adding and deleting rows from the text's menu too
        if (!isSpreadsheet) documentView.tableActions = listOf(
            getString(Resources.string.editors_doc_row_below) to { edit { tableAction("rowBelow") } },
            getString(Resources.string.editors_doc_delete_row) to { edit { tableAction("deleteRow") } }
        )
        findViewById<View>(R.id.toolFormat).isVisible = true
        findViewById<View>(R.id.toolFormat).setOnClickListener { showFormat() }
        if (!fillsForms()) {
            findViewById<View>(R.id.toolPainter).isVisible = true
            findViewById<View>(R.id.toolAlignJustify).isVisible = !isSpreadsheet
            if (!isSpreadsheet) documentView.onMoveTableBorder = { isColumn, index, mm -> edit { moveTableBorder(isColumn, index, mm) } }
            if (isSpreadsheet) sheetView.onSelected = editingTools::onSelected else documentView.onSelected = editingTools::onSelected
            val pasteText = { paste(textOnly = true) }
            if (isSpreadsheet) sheetView.onPasteText = pasteText else documentView.onPasteText = pasteText
            val hasFormat = { contextMenu.pastesFormat }
            if (isSpreadsheet) sheetView.pastesFormat = hasFormat else documentView.pastesFormat = hasFormat
            val actions = listOfNotNull(commentAction()) + editingTools.selectionActions() + readAloudAction()
            if (isSpreadsheet) sheetView.cellActions = actions else documentView.selectionActions = actions
        }
        if (isSpreadsheet) {
            findViewById<View>(R.id.toolSum).isVisible = true
            findViewById<View>(R.id.toolSum).setOnClickListener { dataUi.showSumMenu(it) }
            findViewById<View>(R.id.toolData).isVisible = true
            findViewById<View>(R.id.toolData).setOnClickListener { dataUi.showDataMenu(it) }
        }
        // Selected pictures, shapes and charts: "Format" in their menu too
        val formatAction = listOf(getString(Resources.string.editors_format) to { showFormat() })
        if (isSpreadsheet) sheetView.drawingActions = formatAction else documentView.drawingActions = formatAction
    }

    // The text's or cells' formatting; for a shape's text, back to the shape's panel
    // The format panel: of the selected drawings, text or cells, which the document shows above it
    private fun showFormat() {
        if (isSpreadsheet) {
            sheetView.revealSelection()
            cellFormatPanel.show()
        } else {
            documentView.revealSelection()
            formatPanel.show()
        }
    }

    // ---------------------------------------------------------------------------------
    // The ribbon: the toolbar of wide windows, while editing

    private var ribbon: RibbonUi? = null

    private val rulerUi by lazy { RulerUi(this, documentView, { onLoaded -> read({ ruler() }, onLoaded) }) { command -> edit(command = command) } }

    // Shown on wide windows unless it was hidden; on others once it is chosen
    private var rulerChosen: Boolean
        get() = viewPreferences.getBoolean(RULER, Ribbon.fits(resources.configuration.screenWidthDp, resources.configuration.screenHeightDp))
        set(value) = viewPreferences.edit().putBoolean(RULER, value).apply()

    // It is for the pages: mobile view has none
    private val canUseRuler get() = documentUi != null && editing && !documentView.continuous

    private fun adaptRuler() {
        if (documentUi == null) return
        val configuration = resources.configuration
        val shown = canUseRuler && rulerChosen
        if (!shown && !rulerCreated) return
        rulerCreated = true
        rulerUi.show(shown, withVertical = Ribbon.fits(configuration.screenWidthDp, configuration.screenHeightDp) && configuration.screenHeightDp >= VERTICAL_RULER_DP)
    }

    private var rulerCreated = false

    private fun addRulerItem(menu: Menu) {
        if (!canUseRuler) return
        menu.item(getString(Resources.string.editors_ruler), Resources.drawable.ic_editor_ruler) {
            rulerChosen = !rulerChosen
            adaptRuler()
            ribbon?.refresh()
        }.checked(rulerChosen)
    }

    // The tools of what is selected, in the floating toolbar
    private val toolbarUi by lazy {
        val host = object : ToolbarUi.Host {
            override val find get() = if (searchBar == null) null else ({ showSearch(); Unit })
            override val readAloud get() = if (canReadAloud) ({ this@BaseEditorActivity.readAloud.start() }) else null
            override val pageColors get() = if (isSpreadsheet) null else ::choosePageColors
            override val assistant get() = if (assistantIntent == null) null else ({ showAssistant() })
        }
        ToolbarUi(this, host) { command -> edit(command = command) }
    }

    private fun adaptTools(state: EditorState?) {
        val context = toolContext(
            editing, isPdfEditor, drawing = state?.drawings?.any { !it.tracking } == true, inTable = state?.structure?.inTable == true,
            inText = state?.cursor != null
        )
        toolbarUi.show(context, isChart = state?.chart != null)
    }

    // Which of the two shows; again after another width, and when editing or the pens start or end
    private fun adaptToolbar() {
        val toolbar = findViewById<View?>(R.id.editorToolbar) ?: return
        val hasRibbon = editing && !isPdfEditor && !fillsForms() && document != null
        val isBusy = inkUi?.isShown == true || redactUi?.isShown == true
        val wanted = if (!hasRibbon) RibbonPlace.NONE
        else Ribbon.place(resources.configuration.screenWidthDp, resources.configuration.screenHeightDp, wanted = phoneRibbon)
        val isWide = wanted == RibbonPlace.TOP
        // The pens' bar takes the place at the bottom
        val place = if (isBusy && !isWide) RibbonPlace.NONE else wanted
        if (place != RibbonPlace.NONE && ribbon == null) ribbon = createRibbon()
        ribbon?.place = place
        findViewById<View>(R.id.toolRibbon).run {
            isVisible = hasRibbon && !isWide
            if (isVisible && !hasOnClickListeners()) setOnClickListener { phoneRibbon = true }
        }
        if (editing) toolbar.isVisible = place == RibbonPlace.NONE && !isBusy
        pdfActiveModeBar?.update(isPdfEditor && inkUi?.isShown != true && redactUi?.isShown != true, editing, pdfFormDesign)
        adaptRuler()
        updateSideTools()
    }

    // On phones: open in the place of the toolbar at the bottom, as it was left
    private var phoneRibbon: Boolean
        get() = viewPreferences.getBoolean(PHONE_RIBBON, false)
        set(value) {
            viewPreferences.edit().putBoolean(PHONE_RIBBON, value).apply()
            adaptToolbar()
        }

    // The tools of this kind of document in the toolbar at the bottom
    private var quickTools: QuickToolsUi? = null
    // What is on at the cursor, as both show it
    private var ribbonFormat = RibbonFormat()

    private fun addQuickTools() {
        if (quickTools != null) return
        val dictates = canDictate && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && Dictation.isAvailable(this)
        quickTools = QuickToolsUi(this, ribbonKind, colorPicker, ribbonHost, QuickTools.of(ribbonKind, dictates, assists = assistantIntent != null), toolHost::edit).also {
            toolbarUi.addText(it.views)
            it.update(ribbonFormat)
        }
    }

    private fun runQuickTool(tool: RibbonTool, anchor: View) {
        when (tool) {
            RibbonTool.DICTATE -> dictate()
            RibbonTool.ASSIST -> showAssistantMenu(anchor)
            RibbonTool.FUNCTIONS -> spreadsheetUi?.showFunctions()
            RibbonTool.NEW_SLIDE -> slidesUi?.chooseLayout(forNewSlide = true)
            RibbonTool.SLIDE_LAYOUT -> slidesUi?.chooseLayout(forNewSlide = false)
            RibbonTool.TEXT_BOX -> drawingUi.insertTextBox?.invoke()
            RibbonTool.SHAPE -> drawingUi.chooseShape { preset -> insertShape(preset) }
            RibbonTool.NOTES -> navDrawer?.open(SlideNavDrawerUi.NOTES)
            RibbonTool.TRANSITION -> slidesUi?.chooseTransition()
            RibbonTool.SHOW -> slidesUi?.startSlideshow()
            else -> Unit
        }
    }

    // What the AI does with this kind of document, one touch each
    private fun showAssistantMenu(anchor: View) {
        PopupMenu(this, anchor).apply {
            for (action in AssistantAction.of(ribbonKind, editing)) menu.item(getString(action.label), action.icon) {
                if (action == AssistantAction.NEW_SLIDES) navDrawer?.open(SlideNavDrawerUi.NEW) else showAssistant(action)
            }
            menu.item(getString(Resources.string.editors_assistant), Resources.drawable.ic_editor_assistant) { showAssistant() }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) setForceShowIcon(true)
        }.show()
    }

    // ---------------------------------------------------------------------------------
    // The drawer at the start side, by the kind of document (PDFs have their own, showPageTools)

    private val slideNav get() = navDrawer as? SlideNavDrawerUi

    private fun setUpNavigation() {
        if (isPdfEditor || extension == "pdf" || fillsForms() || navDrawer != null) return
        val drawer = when (ribbonKind) {
            RibbonKind.DOCUMENT -> DocNavDrawerUi(this, lifecycleScope, docNavHost)
            RibbonKind.SHEET -> SheetNavDrawerUi(this, lifecycleScope, sheetNavHost)
            RibbonKind.SLIDES -> SlideNavDrawerUi(this, lifecycleScope, slideNavHost)
        }
        navDrawer = drawer
        findViewById<View>(R.id.toolNavigation).run {
            isVisible = true
            setOnClickListener {
                sideTools?.back()
                panels.dismiss()
                drawer.toggle()
                reading?.update()
            }
        }
    }

    private suspend fun <T> ask(query: EditorDocument.() -> T): T? {
        val document = document ?: return null
        return withContext(EditorEngine.dispatcher) { runCatching { document.query() }.getOrNull() }
    }

    private val docNavHost = object : DocNavDrawerUi.Host {
        override suspend fun contents(): DocNavDrawerUi.Contents? {
            val page = documentView.visiblePage()
            val comments = documentComments
            val isEditing = editing
            return ask { DocNavDrawerUi.Contents(outline(), runCatching { statistics() }.getOrNull(), bookmarks(), comments, page, isEditing) }
        }
        override fun goTo(chapter: OutlineItem) {
            if (!editing && chapter.page >= 0) documentView.goToPage(chapter.page, chapter.yMm) else edit { gotoOutline(chapter.index) }
        }
        override fun askPage() = askPage(documentView.pageCount)
        override fun goToBookmark(name: String) = edit { gotoBookmark(name) }
        override fun deleteBookmark(name: String) = edit { removeBookmark(name) }
        override fun addBookmark() {
            documentUi?.showBookmarks()
        }
        override fun showComment(comment: Comment) {
            if (comment.page >= 0) documentView.reveal(comment.page, comment.y)
            commentsUi?.showThread(comment.id)
        }
    }

    private val sheetNavHost = object : SheetNavDrawerUi.Host {
        private val dialogs by lazy { ToolDialogs(this@BaseEditorActivity, toolHost) }

        override suspend fun contents(): SheetNavDrawerUi.Contents? {
            val sheet = currentSheet ?: return null
            val isEditing = editing
            val selected = if (sheet.isSingleCell) sheet.name else "${cellReference(sheet.c1, sheet.r1)}:${cellReference(sheet.c2, sheet.r2)}"
            return ask {
                SheetNavDrawerUi.Contents(
                    sheetRows(sheet.sheets, sheet.active), cellNames(), toolStates().isOn("showFormulas"), selected,
                    if (sheet.isSingleCell) null else selectionStats(), isEditing
                )
            }
        }
        override fun goToSheet(index: Int) {
            spreadsheetUi?.goToSheet(index)
        }
        override fun showSheet(index: Int) = toolHost.edit { showSheet(index) }
        override fun showSheetMenu(anchor: View, index: Int) {
            spreadsheetUi?.showSheetMenu(anchor, index)
        }
        override fun addSheet() {
            spreadsheetUi?.addSheet()
        }
        override fun goToName(name: String) = toolHost.edit { runTool("goTo", name) }
        override fun removeName(name: String) = toolHost.edit { runTool("removeName", name) }
        override fun nameCells() = dialogs.nameCells()
        override fun formatAsTable() = dialogs.formatAsTable()
        override fun setShowsFormulas(on: Boolean) = toolHost.edit { runTool("showFormulas", on) }
        override fun recalculate() = toolHost.edit { runTool("recalculate") }
        override fun seekGoal() = dialogs.seekGoal(currentSheet?.name.orEmpty())
        override fun showFunctions() {
            spreadsheetUi?.showFunctions()
        }
        override val createFormula: (() -> Unit)? get() = if (assistantIntent == null || !editing) null else ({ startFormula() })
        override val analyze get() = analyzing
    }

    private val slideNavHost = object : SlideNavDrawerUi.Host {
        override suspend fun contents(): SlideNavDrawerUi.Contents? {
            val current = slidesUi?.current ?: return null
            val isEditing = editing
            return ask { SlideNavDrawerUi.Contents(slides(), current, isEditing) }
        }
        override val slideAspect get() = slidesUi?.aspect ?: (16f / 9f)
        override suspend fun picture(slide: Int, width: Int, height: Int) = renderTile(slide, width, height, 0, 0, width, height)
        override fun goTo(slide: Int) = edit { gotoSlide(slide) }
        // The slide comes after the one shown
        override fun insertAfter(slide: Int) {
            if (slide >= 0) edit { gotoSlide(slide) }
            slidesUi?.chooseLayout(forNewSlide = true)
        }
        override fun duplicate(slide: Int) = edit {
            gotoSlide(slide)
            duplicateSlide()
        }
        override fun move(slide: Int, to: Int) = edit {
            gotoSlide(slide)
            moveSlide(to)
        }
        override fun hide(slide: Int, hide: Boolean) = edit {
            gotoSlide(slide)
            hideSlide(hide)
        }
        override fun delete(slide: Int) {
            EditorDialog(this@BaseEditorActivity)
                .setMessage(getString(Resources.string.editors_nav_slide_delete_ask, slide + 1))
                .setPositiveButton(Resources.string.editors_delete) { _, _ ->
                    edit {
                        gotoSlide(slide)
                        deleteSlide()
                    }
                }
                .setNegativeButton(android.R.string.cancel, null)
                .show()
        }
        override fun setNotes(slide: Int, notes: String) = edit {
            gotoSlide(slide)
            setNotes(notes)
        }
        override fun addOutline(json: String) = edit { addOutline(json) }
        override val createSlides get() = if (assistantIntent == null || !editing) null else { about: String -> showAssistant(AssistantAction.NEW_SLIDES, about) }
        override val askQuestions get() = if (assistantIntent == null) null else ({ showAssistant(AssistantAction.QUESTIONS) })
    }

    // The selected cells, by the AI on the device
    private val analyzing: (() -> Unit)? get() = if (assistantIntent == null) null else ({ showAssistant(AssistantAction.INSIGHTS) })

    // What is typed into the cell is entered first
    private fun startFormula() = withTypedText { showAssistant(AssistantAction.FORMULA) }

    private val ribbonKind get() = when {
        isSpreadsheet -> RibbonKind.SHEET
        editorsType == EditorsType.PRESENTATION -> RibbonKind.SLIDES
        else -> RibbonKind.DOCUMENT
    }

    private fun createRibbon() = RibbonUi(this, ribbonKind, colorPicker, ribbonHost, toolHost::edit, onFold = { phoneRibbon = false }).also { it.update(ribbonFormat) }

    private val ribbonHost = object : RibbonUi.Host {
        override fun paste(textOnly: Boolean) = this@BaseEditorActivity.paste(textOnly)
        override fun showFormat() = this@BaseEditorActivity.showFormat()
        override fun showSpacing() = formatPanel.showSpacing()
        override fun chooseStyle(current: String) = chooseParagraphStyle(current, null)
        override fun chooseFont(current: String) = read({ fonts() to documentFonts() }) { lists ->
            if (lists != null) fontChooser.choose(lists.first, lists.second, current, panels::dismiss) { name -> edit { setFontName(name) } }
        }
        override fun button(tool: RibbonTool): View? = when (tool) {
            RibbonTool.PAINTER -> findViewById(R.id.toolPainter)
            RibbonTool.PEN -> findViewById(R.id.toolPen)
            else -> null
        }
        override fun showSumMenu(anchor: View) = dataUi.showSumMenu(anchor)
        override fun showDataMenu(anchor: View) = dataUi.showDataMenu(anchor)
        override fun fillMenu(tab: RibbonTab, menu: Menu) = fillRibbon(tab, menu)
        override fun run(tool: RibbonTool, anchor: View) = runQuickTool(tool, anchor)
        override fun menuState(): Any = listOf(
            appliedState?.structure?.trackChanges, mobileViewWanted, canUseRuler, commentsUi?.canComment, spellCheckOn, dataUi.filters.copy(ranges = emptyList()), dataUi.inPivot
        )
    }

    private val fontChooser by lazy { FontChooser(this, panels) }

    private fun fillRibbon(tab: RibbonTab, menu: Menu) {
        fun item(label: Int, icon: Int, action: () -> Unit) = menu.item(getString(label), icon, action = action)
        when (tab) {
            RibbonTab.HOME -> Unit
            RibbonTab.INSERT -> drawingUi.fillInsertMenu(menu)
            RibbonTab.DATA -> {
                dataUi.fillSumMenu(menu.addSubMenu(Resources.string.editors_sum).setIcon(Resources.drawable.ic_editor_sum))
                dataUi.fillDataMenu(menu)
            }
            RibbonTab.LAYOUT -> {
                documentUi?.addPageSetup(menu)
                when (editorsType) {
                    EditorsType.PRESENTATION -> {
                        item(Resources.string.editors_slide_design, Resources.drawable.ic_editor_palette) { chooseDesign(null) }
                        item(Resources.string.editors_slides_layout, Resources.drawable.ic_editor_pages) { slidesUi?.chooseLayout(forNewSlide = false) }
                        item(Resources.string.editors_slides_transition, Resources.drawable.ic_editor_transition_fade) { slidesUi?.chooseTransition() }
                        item(Resources.string.editors_animations, Resources.drawable.ic_editor_animation) { slidesUi?.chooseAnimations() }
                        item(Resources.string.editors_doc_page_setup, Resources.drawable.ic_editor_page_setup) { pageSettingsUi.showSlides() }
                    }
                    EditorsType.CELLS -> item(Resources.string.editors_doc_page_setup, Resources.drawable.ic_editor_page_setup) { pageSettingsUi.showSheet() }
                    else -> item(Resources.string.editors_format_style, Resources.drawable.ic_editor_format_text) { chooseParagraphStyle(appliedState?.format?.style.orEmpty(), null) }
                }
                documentUi?.addContents(menu)
                if (besideIntent != null) item(Resources.string.editors_open_beside, Resources.drawable.ic_editor_beside) { openBeside() }
                if (canUseMobileView()) {
                    item(Resources.string.editors_doc_mobile_view, Resources.drawable.ic_editor_mobile_view) { toggleMobileView() }.checked(mobileViewWanted)
                }
                addRulerItem(menu)
                if (!isSpreadsheet) item(Resources.string.editors_page_colors, Resources.drawable.ic_editor_night) { choosePageColors() }
            }
            RibbonTab.REVIEW -> {
                commentAction()?.let { (_, add) -> item(Resources.string.editors_comment, Resources.drawable.ic_editor_comment) { add() } }
                commentsUi?.let { comments -> item(Resources.string.editors_comments_show, Resources.drawable.ic_editor_outline) { comments.show() } }
                documentUi?.addReviewing(menu)
                if (!isSpreadsheet) {
                    item(Resources.string.editors_spell_check, Resources.drawable.ic_editor_spellcheck) { setSpellCheck(!spellCheckOn) }.checked(spellCheckOn)
                    item(Resources.string.editors_document_language, Resources.drawable.ic_editor_language) { chooseDocumentLanguage() }
                }
                documentUi?.addStatistics(menu)
                if (searchBar != null) item(Resources.string.editors_search, Resources.drawable.ic_editor_search) { showSearch() }
                if (canReadAloud) item(Resources.string.editors_read_aloud, Resources.drawable.ic_editor_read_aloud) { readAloud.start() }
                if (canDictate) item(Resources.string.editors_dictate, Resources.drawable.ic_editor_mic) { dictate() }
                if (assistantIntent != null) item(Resources.string.editors_assistant, Resources.drawable.ic_editor_assistant) { showAssistant() }
            }
        }
    }

    // ---------------------------------------------------------------------------------
    // The tools at the side, all of them by their names (SideToolsUi, EditorTools)

    private var sideTools: SideToolsUi? = null
    private var sideState: EditorState? = null
    private var sideTextFormat = TextFormat()
    private var sideStates = ToolStates()
    private var sideReading: Job? = null

    // What the document can be asked for, whether it is being edited yet or not
    private val sideKind get() = when {
        document == null || !isEditable() || !isPdfEditor && fillsForms() -> SideKind.READER
        isPdfEditor -> SideKind.PDF
        isSpreadsheet -> SideKind.SHEET
        editorsType == EditorsType.PRESENTATION -> SideKind.SLIDES
        else -> SideKind.DOCUMENT
    }

    private fun setUpSideTools() {
        if (convertTo != null) return
        sideTools = SideToolsUi(this, object : SideToolsUi.Host {
            override fun tabs(): List<SideTab> {
                val state = sideState?.takeIf { editing }
                return sideTabs(sideKind, inTable = !isPdfEditor && state?.structure?.inTable == true, drawing = if (isPdfEditor) pdfDrawing else state?.drawings?.any { !it.tracking } == true)
            }

            override fun groups(tab: SideTab) = editorTools.groups(tab)

            override fun header(tab: SideTab) = editorTools.header(tab)

            // The pens and what is redacted have the screen for them alone
            override val isUsable get() = (document != null || drawingDocument != null) && inkUi?.isShown != true && redactUi?.isShown != true

            override val isEditing get() = editing && ribbon?.place != RibbonPlace.TOP

            override fun search() = showCommands()

            override fun onOpened(open: Boolean) {
                if (open) {
                    panels.dismiss()
                    updateSideTools()
                }
                reading?.update()
            }
        })
    }

    // Once the document is there: the first time with one of its kind they show by themselves
    private fun showSideTools() {
        val tools = sideTools ?: return
        tools.update()
        val kind = sideKind
        if (kind != SideKind.READER) findViewById<View>(R.id.editorContent).post { if (!isDestroyed) tools.showOnce(kind.name.lowercase()) }
    }

    // Now, and with what is on or off in the document once the engine told it
    private fun updateSideTools() {
        val tools = sideTools ?: return
        tools.update()
        if (!tools.isOpen) return
        editorTools.updateHeader()
        val asked = document?.takeIf { sideKind != SideKind.PDF && sideKind != SideKind.READER } ?: return
        sideReading?.cancel()
        sideReading = lifecycleScope.launch {
            delay(SIDE_TOOLS_MS)
            val states = withContext(EditorEngine.dispatcher) { runCatching { asked.toolStates() }.getOrNull() } ?: return@launch
            if (states == sideStates) return@launch
            sideStates = states
            tools.update()
        }
    }

    private val editorTools by lazy { EditorTools(this, toolHost) }

    private val toolHost = object : EditorTools.Host {
        override val kind get() = sideKind
        override val isEditing get() = editing
        override fun startEditing() = enableEditing()
        override val state get() = sideState
        override val textFormat get() = sideTextFormat
        override val cellFormat get() = sideState?.sheet?.cellFormat?.copy(
            bold = sideTextFormat.bold, italic = sideTextFormat.italic, underline = sideTextFormat.underline, alignment = sideTextFormat.alignment
        )
        override val states get() = sideStates

        override fun edit(command: EditorDocument.() -> EditorState) {
            spreadsheetUi?.enterPending()
            this@BaseEditorActivity.edit(command = command)
        }

        override fun <T> read(query: EditorDocument.() -> T?, onResult: (T?) -> Unit) = this@BaseEditorActivity.read(query, onResult)

        override val panels get() = this@BaseEditorActivity.panels
        override val colors get() = colorPicker
        override val previews get() = previewPicker
        override val document get() = documentUi
        override val letters get() = lettersUi.takeIf { documentUi != null }
        override val sources get() = sourcesUi.takeIf { documentUi != null }
        override val slides get() = slidesUi
        override val sheet get() = spreadsheetUi
        override val data get() = dataUi
        override val drawing get() = drawingUi
        override val inserting get() = editingTools
        override val charts get() = chartUi
        override val pages get() = pageSettingsUi
        override val comments get() = commentsUi
        override val file get() = fileUi
        override val pdf get() = pdfTools.takeIf { isPdfEditor }

        override fun paste(textOnly: Boolean) = this@BaseEditorActivity.paste(textOnly)
        override fun copy(cut: Boolean) = this@BaseEditorActivity.copy(cut)
        override fun showFormat() = this@BaseEditorActivity.showFormat()
        override fun showSpacing() = formatPanel.showSpacing()
        override fun chooseStyle(current: String) = chooseParagraphStyle(current, null)
        override fun chooseCellStyle(current: String) = this@BaseEditorActivity.chooseCellStyle(current, panels::dismiss)
        override fun chooseList(kind: ListKind) = chooseListPreset(kind, panels::dismiss)
        override fun chooseTableStyle() = previewPicker.show(getString(Resources.string.editors_table_style), "tableStyles", keepOpen = true) { style ->
            edit { setTableStyle(style.id) }
        }
        override fun chooseDesign() = chooseDesign(null)
        override fun chooseBackground() = fillPanel.show(FillTarget.SLIDE, panels::dismiss)
        override fun cropPicture() = cropPanel.show(null)
        override fun changesAreForced() = documentUi?.trackChangesForced == true

        override val isPainting get() = editing && !isPdfEditor && editingTools.isPainting
        override fun togglePainting() {
            findViewById<View>(R.id.toolPainter).performClick()
        }

        override val isPenOn get() = inkUi?.isShown == true
        override val pen get() = { inkUi?.toggle(); Unit }.takeIf { sideKind != SideKind.READER }
        override val search get() = { showSearch(); Unit }.takeIf { searchBar != null }
        override val commands = ::showCommands
        override val addComment get() = commentAction()?.second
        // The top bar's button does it, seen or not
        override val contents get() = findViewById<View>(R.id.toolNavigation).takeIf { it.hasOnClickListeners() }?.let { button -> { button.performClick(); Unit } }
        override val goToPage get() = { askPage(documentView.pageCount) }.takeIf { !isSpreadsheet && !documentView.continuous && documentView.pageCount > 1 }

        override val spellCheck get() = spellCheckOn.takeIf { !isSpreadsheet && !isPdfEditor }
        override fun setSpellCheck(on: Boolean) = this@BaseEditorActivity.setSpellCheck(on)
        override fun chooseDocumentLanguage() = this@BaseEditorActivity.chooseDocumentLanguage()

        override val mobileView get() = mobileViewWanted.takeIf { !isSpreadsheet && canUseMobileView() }
        override fun toggleMobileView() = this@BaseEditorActivity.toggleMobileView()
        override val ruler get() = rulerChosen.takeIf { !isSpreadsheet && canUseRuler }
        override fun toggleRuler() {
            rulerChosen = !rulerChosen
            adaptRuler()
            ribbon?.refresh()
            sideTools?.update()
        }
        override val pageColors get() = ::choosePageColors.takeIf { !isSpreadsheet }
        override var screenStaysOn
            get() = keepsScreenOn
            set(value) {
                keepsScreenOn = value
                sideTools?.update()
            }
        override val openBeside: (() -> Unit)? get() = { this@BaseEditorActivity.openBeside() }.takeIf { besideIntent != null }

        override val assistant get() = if (assistantIntent == null) null else ({ showAssistant() })
        override val ocr get() = when {
            ocrIntent == null -> null
            scannedPdf != null -> Resources.string.editors_ocr_pdf to ::showOcr
            canInsertOcr -> Resources.string.editors_ocr_photo to ::showOcr
            else -> null
        }
        override val dictate get() = {
            enableEditing()
            this@BaseEditorActivity.dictate()
        }.takeIf { sideKind != SideKind.READER && !isPdfEditor }
        override val readAloud get() = { this@BaseEditorActivity.readAloud.start(); Unit }.takeIf { canReadAloud }

        override val save get() = ::saveNow.takeIf { canSave() }
        override val isModified get() = modified
        // Documents of the vault leave none outside of it
        override val versions get() = { versionsUi.show(); Unit }.takeIf { canSave() && !isPrivate && extension in WRITABLE_FORMATS }
        private val canLock get() = canSave() && !isPdfEditor && extension in ENCRYPTABLE_FORMATS
        override val setPassword get() = ::askNewPassword.takeIf { canLock }
        override val removePassword get() = { changePassword("") }.takeIf { canLock && documentPassword.isNotEmpty() }
        override val encoding: Pair<Int, () -> Unit>?
            get() {
                val text = textOptions ?: return null
                val file = textFile?.takeIf { coConnection == null } ?: return null
                return (if (text.delimiter >= 0) Resources.string.editors_text_options_csv else Resources.string.editors_text_options) to {
                    TextOptionsDialog(this@BaseEditorActivity, file, text, discards = modified, onChosen = ::reopenWith).show()
                }
            }
        override val homeIcon get() = documentUri?.toString()?.takeIf { shortcuts.canPin(it) }?.let { address -> { putIcon(address) } }
        override val exports get() = slidesExport
    }

    // One letter for each person of a list
    private val listFile = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let { lettersUi.read(it) } }

    private val lettersUi: LettersUi by lazy {
        LettersUi(
            this, lifecycleScope, { document }, panels, { command -> edit(command = command) }, { listFile.launch(LettersUi.TYPES) }, ::withTypedText,
            { baseName }, ::deliverCopy, { file -> fileUi.hand(listOf(file)) }, workDir
        )
    }

    private val pdfTools = object : EditorTools.PdfHost {
        override val page get() = documentView.visiblePage()
        override val pageCount get() = documentView.pageCount
        override fun editText() = editPageText()
        override val canEditText get() = pdfPageEditable
        override fun addTextBox() = this@BaseEditorActivity.addTextBox()
        override fun addCallout() = this@BaseEditorActivity.addCallout()
        override fun drawSignature() = this@BaseEditorActivity.drawSignature()
        override fun place(picture: File, widthMm: Double) {
            placePicture(picture, widthMm)
            toast(getString(Resources.string.editors_tool_sign_ready))
        }

        override fun insertPicture(sizeMm: Double) = pickPictureFile { name, width, height ->
            read({ File(imagesDirectory(), name) }) { picture ->
                picture?.let { placePicture(it, if (width >= height) sizeMm else sizeMm * width / height) }
            }
        }

        override fun takePhoto() {
            pictureFill = { name, width, height ->
                read({ File(imagesDirectory(), name) }) { picture ->
                    picture?.let { placePicture(it, if (width >= height) 70.0 else 70.0 * width / height) }
                }
            }
            this@BaseEditorActivity.takePhoto()
        }

        override val pictures get() = File(workDir, "stamps")

        override fun changePages(command: EditorDocument.(page: Int) -> EditorState) {
            val page = documentView.visiblePage()
            this@BaseEditorActivity.edit { command(page) }
        }

        override val redact get() = { showRedacting() }.takeIf { canRedact }

        override fun open(tool: EditorTools.PdfTool): (() -> Unit)? {
            val screen = Intent().setClassName(
                packageName, when (tool) {
                    EditorTools.PdfTool.ORGANIZE -> EditorsContract.PDF_TOOLS_CLASSNAME
                    EditorTools.PdfTool.CERTIFICATE -> EditorsContract.SIGN_PDF_CLASSNAME
                    EditorTools.PdfTool.CONVERT -> EditorsContract.CONVERT_CLASSNAME
                }
            )
            if (screen.resolveActivity(packageManager) == null) return null
            return {
                fileUi.export("pdf") { file ->
                    val uri = FileProvider.getUriForFile(this@BaseEditorActivity, "$packageName.asc.provider", file)
                    if (tool == EditorTools.PdfTool.ORGANIZE) screen.putParcelableArrayListExtra(Intent.EXTRA_STREAM, arrayListOf(uri)) else screen.setData(uri)
                    startActivity(screen.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
                }
            }
        }

        override val activeContinuousTool get() = pdfMarkupController.activeTool
        override val activeMarkupColor get() = pdfMarkupController.activeColor

        override fun toggleContinuousTool(tool: PdfContinuousTool) {
            val hasSelection = appliedState?.pdf?.textSelected == true
            when (val action = pdfMarkupController.onToolTapped(tool, hasSelection)) {
                is PdfToolAction.ApplyMarkupNow -> edit { markup(action.kind, action.color) }
                is PdfToolAction.ModeChanged -> {
                    if (action.activeTool != null && inkUi?.isShown == true) inkUi?.close()
                }
                else -> Unit
            }
            updatePdfTools()
            updateSideTools()
        }

        override fun setMarkupColor(hex: String) {
            pdfMarkupController.setColor(hex)
            updatePdfTools()
            updateSideTools()
        }

        override fun clearPageInk() {
            val currentPage = documentView.visiblePage()
            this@BaseEditorActivity.edit { clearPageInk(currentPage) }
        }

        override fun addLink(target: String) {
            val (targetPage, x, y) = documentView.visibleCenter() ?: Triple(documentView.visiblePage(), 105.0, 148.0)
            val hadSelection = appliedState?.pdf?.let { it.textSelected || it.drawing || it.textBox } == true
            this@BaseEditorActivity.edit { addPdfLink(target, targetPage, x, y) }
            if (!hadSelection) toast(getString(Resources.string.editors_pdf_link_added))
        }

        override val isFormDesignMode get() = pdfFormDesign

        override fun setFormDesignMode(on: Boolean) {
            if (on) pdfMarkupController.clear()
            this@BaseEditorActivity.edit { setFormDesignMode(on) }
        }

        override fun addFormField(kind: String, options: List<String>) {
            val (targetPage, x, y) = documentView.visibleCenter() ?: Triple(documentView.visiblePage(), 105.0, 148.0)
            pdfMarkupController.clear()
            this@BaseEditorActivity.edit { addFormField(kind, targetPage, x, y, options) }
        }

        override fun applyWatermark(text: String, color: Int, diagonal: Boolean, allPages: Boolean) {
            val doc = document ?: return
            val currentPage = documentView.visiblePage()
            lifecycleScope.launch {
                val (file, aspect) = withContext(Dispatchers.IO) {
                    Stamps(this@BaseEditorActivity).watermark(text, color, diagonal, opacityPercent = 24, pictures)
                }
                val prepared = withContext(EditorEngine.dispatcher) {
                    val sizes = (0 until doc.pageCount).map { doc.pageSize(it) }
                    val name = "watermark-${System.nanoTime()}.png"
                    val copy = runCatching { file.copyTo(File(doc.imagesDirectory(), name)) }.getOrNull() ?: return@withContext null
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(copy.path, bounds)
                    Triple(copy, bounds, PdfStampPlanner.planWatermark(sizes, aspect, currentPage, allPages))
                } ?: return@launch
                val (copy, bounds, boxes) = prepared
                if (boxes.isEmpty()) return@launch
                val serverName = coConnection?.let { connection ->
                    uploadPicture(connection, doc, copy) ?: run {
                        toast(getString(Resources.string.editors_coediting_upload_failed))
                        return@launch
                    }
                } ?: copy.name
                val placements = boxes.map { box ->
                    PlacedPdfImage(serverName, bounds.outWidth, bounds.outHeight, box.page, box.xMm, box.yMm, box.widthMm, box.heightMm)
                }
                edit { placeImages(placements) }
            }
        }

        override fun applyPageNumbers(format: PageNumberFormat, position: StampPosition, prefix: String, startAt: Int) {
            val doc = document ?: return
            val isSpanish = resources.configuration.locales[0].language == "es"
            lifecycleScope.launch {
                val sizes = withContext(EditorEngine.dispatcher) { (0 until doc.pageCount).map { doc.pageSize(it) } }
                val plans = PdfStampPlanner.planPageNumbers(sizes, format, position, prefix, startAt, isSpanish)
                if (plans.isEmpty()) return@launch
                val stamps = Stamps(this@BaseEditorActivity)
                val rendered = withContext(Dispatchers.IO) {
                    plans.map { plan -> plan to stamps.pageNumber(plan.text, pictures).first }
                }
                val copied = withContext(EditorEngine.dispatcher) {
                    val imagesDir = File(doc.imagesDirectory())
                    rendered.mapNotNull { (plan, png) ->
                        val name = "pagenum-${plan.page}-${System.nanoTime()}.png"
                        val copy = runCatching { png.copyTo(File(imagesDir, name)) }.getOrNull() ?: return@mapNotNull null
                        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        BitmapFactory.decodeFile(copy.path, bounds)
                        Triple(plan, copy, bounds)
                    }
                }
                val placements = mutableListOf<PlacedPdfImage>()
                for ((plan, copy, bounds) in copied) {
                    val serverName = coConnection?.let { connection ->
                        uploadPicture(connection, doc, copy) ?: run {
                            toast(getString(Resources.string.editors_coediting_upload_failed))
                            return@launch
                        }
                    } ?: copy.name
                    placements += PlacedPdfImage(serverName, bounds.outWidth, bounds.outHeight, plan.page, plan.xMm, plan.yMm, plan.widthMm, plan.heightMm)
                }
                if (placements.isNotEmpty()) edit { placeImages(placements) }
            }
        }

        override fun openNavDrawer(tab: PdfNavDrawerUi.Tab) {
            sideTools?.back()
            pdfNavDrawer?.open(tab)
        }
    }

    // The format button formats what is selected: pictures, shapes and charts while some are,
    // otherwise text or cells. Its picture tells which, and it pulses when it changes to them.
    private var formatsDrawings = false
        set(value) {
            if (field == value) return
            field = value
            val button = findViewById<ImageButton>(R.id.toolFormat)
            button.setImageResource(if (value) Resources.drawable.ic_editor_shape else Resources.drawable.ic_editor_format)
            if (value && button.isShown) {
                button.animate().scaleX(FORMAT_PULSE).scaleY(FORMAT_PULSE).setDuration(FORMAT_PULSE_MS)
                    .withEndAction { button.animate().scaleX(1f).scaleY(1f).setDuration(FORMAT_PULSE_MS) }
            }
        }

    // "Comment" in the menu of selected text or cells
    // On a commented cell (one comment per cell) it shows that comment
    private fun commentAction(): Pair<String, () -> Unit>? {
        val comments = commentsUi?.takeIf { it.canComment } ?: return null
        return getString(Resources.string.editors_comment) to {
            val sheet = currentSheet
            val existing = if (sheet == null) null else documentComments.firstOrNull {
                it.sheet == sheet.active && it.col == sheet.col && it.row == sheet.row
            }
            if (existing != null) comments.showThread(existing.id) else comments.add()
        }
    }

    // Spreadsheets: the sheet and the active cell, after the last command
    private var currentSheet: SheetState? = null

    // The comments: how many are open on their button, their marks on slides and cells
    private var documentComments: List<Comment> = emptyList()

    private fun showComments(comments: List<Comment>) {
        documentComments = comments
        findViewById<BadgeButton>(R.id.toolComments).count = comments.count { !it.solved }
        if (editorsType == EditorsType.PRESENTATION) {
            documentView.commentMarkers = comments.filter { it.page >= 0 }.map { DocumentView.CommentMarker(it.id, it.page, it.x, it.y) }
        }
        if (isSpreadsheet) {
            sheetView.cellComments =
                comments.filter { it.sheet >= 0 }.map { SheetView.CellComment(it.id, it.sheet, it.col, it.row) }
        }
        pdfNavDrawer?.refreshIfOpen()
        navDrawer?.refresh()
    }

    // Saving from the file menu or with Ctrl+S; co-editing, the Document Server saves
    private fun canSave() = editing && coConnection == null

    private fun saveNow() = if (redactUi?.isShown == true) redactUi?.close(::saveNow) ?: Unit else withTypedText {
        save { error -> if (error == 0) toast(getString(Resources.string.editors_saved)) else toast(saveErrorMessage(error)) }
    }

    // What is being typed into a cell is the document's too: its cell has it before [action]. If
    // the cell refuses it (which it tells), nothing else is done
    private fun withTypedText(action: () -> Unit) {
        navDrawer?.keepTyped()
        val isEntering = spreadsheetUi?.enterPending { entered -> if (entered) action() }
        if (isEntering != true) action()
    }

    // ---------------------------------------------------------------------------------
    // PDFs in sdkjs' PDF editor: pages, contents and search; marking text up, drawing, notes
    // (comments), signatures and others' annotations, saved into the PDF

    // A text box or its text is selected (PdfState.textBox)
    private var pdfTextBox = false
    // The text of the page shown can be made editable (PdfState.canEditPage)
    private var pdfPageEditable = false
    // Pictures, shapes or text boxes are selected (PdfState.drawing)
    private var pdfDrawing = false

    private fun showPdfTools(document: EditorDocument, pages: List<PageSize>) {
        showPageTools(document, pages)
        // Searching starts on the page shown; its text can be made editable or not
        val onPage = documentView.onVisiblePageChanged
        documentView.onVisiblePageChanged = { page ->
            onPage?.invoke(page)
            lifecycleScope.launch {
                val editable = withContext(EditorEngine.dispatcher) {
                    val current = this@BaseEditorActivity.document ?: return@withContext false
                    current.setCurrentPage(page)
                    current.canEditPage(page)
                }
                pdfPageEditable = editable
                if (editing) updatePdfTools()
            }
        }
    }

    // While a text box is selected its text's tools take the place of the PDF's (marking up,
    // drawing, signing, text boxes), and formatting while a picture or shape is; "Edit text" for
    // pages whose text isn't editable yet, and as chosen on those where it is. It stays while a page
    // is prepared, which may leave it as it was: going and coming back it would tell nothing
    private fun updatePdfTools() {
        val selected = pdfTextBox || pdfDrawing
        TEXT_TOOLS.forEach { findViewById<View>(it).isVisible = pdfTextBox }
        findViewById<View>(R.id.toolFormat).isVisible = selected
        listOf(R.id.toolSign, R.id.toolPen, R.id.toolTextBox, R.id.toolHighlight, R.id.toolStickyNote).forEach {
            findViewById<View>(it).isVisible = !selected
        }
        findViewById<View>(R.id.toolHighlight).isSelected = pdfMarkupController.activeTool == PdfContinuousTool.HIGHLIGHT
        findViewById<View>(R.id.toolStickyNote).isSelected = pdfMarkupController.activeTool == PdfContinuousTool.STICKY_NOTE
        val page = documentView.visiblePage()
        val hasTextBoxes = documentView.textBoxes.any { it.page == page }
        findViewById<View>(R.id.toolEditText).run {
            isVisible = !selected && (pdfPageEditable || hasTextBoxes || preparingPage?.isActive == true)
            isSelected = hasTextBoxes
        }
        pdfActiveModeBar?.update(isPdfEditor && inkUi?.isShown != true && redactUi?.isShown != true, editing, pdfFormDesign)
    }

    // The text boxes of pages made editable are outlined, as they are once nothing is typed into one
    private var hasEditedPages = false
    private var textBoxesChanged = false

    private fun updateTextBoxes(state: EditorState) {
        if (state.dirtyPages.isNotEmpty() || state.layoutChanged) textBoxesChanged = true
        if (hasEditedPages && textBoxesChanged && state.textFrame == null) showTextBoxes()
    }

    private fun showTextBoxes() {
        val document = document ?: return
        textBoxesChanged = false
        lifecycleScope.launch {
            documentView.textBoxes = withContext(EditorEngine.dispatcher) { runCatching { document.textBoxFrames() }.getOrDefault(emptyList()) }
            updatePdfTools()
        }
    }

    // PDFs are mostly read: the room is for the name until something is changed
    private fun showHistoryTools(visible: Boolean) {
        findViewById<View>(R.id.toolUndo).isVisible = visible
        findViewById<View>(R.id.toolRedo).isVisible = visible
    }

    private fun enablePdfEditing() {
        editing = true
        reading?.update()
        findViewById<View>(R.id.toolEdit).isVisible = false
        showToolbar(editable = true)
        showHistoryTools(visible = false)
        // The document editor's tools don't apply
        listOf(
            R.id.toolBold, R.id.toolItalic, R.id.toolUnderline, R.id.toolAlignLeft, R.id.toolAlignCenter, R.id.toolAlignRight,
            R.id.toolAlignJustify, R.id.toolInsert, R.id.toolFormat, R.id.toolSlideshow
        ).forEach { findViewById<View>(it).isVisible = false }
        documentView.readOnly = false
        // Typing only goes into text boxes and form fields
        documentView.keyboardWithCursor = true
        documentView.selectionActions = pdfSelectionActions(textBox = false)
        setUpInk()
        findViewById<View>(R.id.toolHighlight).apply {
            isVisible = true
            setOnClickListener { pdfTools.toggleContinuousTool(PdfContinuousTool.HIGHLIGHT) }
        }
        findViewById<View>(R.id.toolStickyNote).apply {
            isVisible = true
            setOnClickListener { pdfTools.toggleContinuousTool(PdfContinuousTool.STICKY_NOTE) }
        }
        findViewById<View>(R.id.toolSign).isVisible = true
        findViewById<View>(R.id.toolSign).setOnClickListener { drawSignature() }
        findViewById<View>(R.id.toolTextBox).isVisible = true
        findViewById<View>(R.id.toolTextBox).setOnClickListener { addTextBox() }
        findViewById<View>(R.id.toolEditText).setOnClickListener { editPageText() }
        // The text of text boxes (of pages whose text was made editable): its tools show while
        // one is selected (applyState)
        bindTextTools()
        // Pictures and shapes: fill, outline and order (their menu too); text: its formatting
        findViewById<View>(R.id.toolFormat).setOnClickListener { showFormat() }
        documentView.drawingActions = listOf(getString(Resources.string.editors_format) to { showFormat() })
        findViewById<View>(R.id.toolUndo).setOnClickListener { edit { undo() } }
        findViewById<View>(R.id.toolRedo).setOnClickListener { edit { redo() } }
        updatePdfTools()
    }

    // ---------------------------------------------------------------------------------
    // Writing with a pen (or a finger), on any document that is edited

    private var inkUi: InkUi? = null
    private val ink get() = if (isSpreadsheet) sheetView.ink else documentView.ink
    // Something written isn't in the document yet, so [modified] doesn't tell of it
    private val isInkOnItsWay get() = inkUi != null && ink.isDelivering

    // What a hand touches while the pen writes doesn't reach the document or the tools
    private val penFilter by lazy {
        PenFilter(resources.displayMetrics, ::isOnDocument) { super.dispatchTouchEvent(it) }.apply {
            onPenSeen = {
                inkUi?.onPenSeen()
                hintPen()
            }
            onPenDown = { if (inkUi?.finishTap() == true) Log.i(TAG, "a tool was tapped just before the pen") }
        }
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean = penFilter.onTouch(event)

    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
        penFilter.onHover(event)
        return super.dispatchGenericMotionEvent(event)
    }

    private fun isOnDocument(x: Float, y: Float): Boolean {
        if (sideTools?.covers(x, y) == true || pdfNavDrawer?.covers(x, y) == true || navDrawer?.covers(x, y) == true) return false
        val view = findViewById<View>(if (isSpreadsheet) R.id.sheetView else R.id.documentView) ?: return false
        val place = IntArray(2)
        view.getLocationInWindow(place)
        return x >= place[0] && y >= place[1] && x < place[0] + view.width && y < place[1] + view.height
    }

    private fun setUpInk() {
        val ui = inkUi ?: InkUi(this, ink, colorPicker, { onDone, command -> edit(onDone = onDone, command = command) }, ::onInkShown).also {
            val root = findViewById<ViewGroup>(R.id.editorRoot)
            root.addView(it.bar, root.indexOfChild(findViewById(R.id.editorToolbar)))
            inkUi = it
        }
        findViewById<View>(R.id.toolPen).isVisible = true
        findViewById<View>(R.id.toolPen).setOnClickListener { ui.toggle() }
        updateInk()
    }

    // The pen writes on pages: in mobile view it scrolls, as a finger
    private fun updateInk() {
        val ui = inkUi ?: return
        val onPages = isSpreadsheet || !documentView.continuous
        ink.startsWithPen = editing && onPages
        ink.active = ui.isShown && onPages
        ink.excludeGestures()
    }

    // The pens take the toolbar's place
    private fun onInkShown(shown: Boolean) {
        if (shown && pdfMarkupController.clear()) updateSideTools()
        adaptToolbar()
        if (shown) {
            spreadsheetUi?.enterPending()
            currentFocus?.let { getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(it.windowToken, 0) }
        }
        if (canUseMobileView() && mobileViewChosen) {
            if (shown && !pagesForInk) {
                pagesForInk = true
                applyMobileView()
                toast(getString(Resources.string.editors_ink_page_view))
            } else if (!shown && pagesForInk && inkUi?.hasDrawn == false) {
                pagesForInk = false
                applyMobileView()
            }
        }
        updateInk()
    }

    // In mobile view a pen doesn't write by itself: once, how it does
    private fun hintPen() {
        if (isSpreadsheet || !editing || !documentView.continuous || viewPreferences.getBoolean(PEN_HINT, false)) return
        viewPreferences.edit().putBoolean(PEN_HINT, true).apply()
        toast(getString(Resources.string.editors_ink_hint), long = true)
    }

    // Selected text of the page is marked up; in text boxes it is formatted
    private fun pdfSelectionActions(textBox: Boolean): List<Pair<String, () -> Unit>> = if (textBox) listOf(
        getString(Resources.string.editors_pdf_underline) to { edit { setUnderline(true) } },
        getString(Resources.string.editors_pdf_strikeout) to { edit { setStrikeout(true) } }
    ) else listOfNotNull(
        getString(Resources.string.editors_pdf_highlight) to {
            edit { markup(PdfMarkupKind.HIGHLIGHT, pdfMarkupController.colorOf(PdfContinuousTool.HIGHLIGHT)) }
        },
        getString(Resources.string.editors_pdf_underline) to {
            edit { markup(PdfMarkupKind.UNDERLINE, pdfMarkupController.colorOf(PdfContinuousTool.UNDERLINE)) }
        },
        getString(Resources.string.editors_pdf_strikeout) to {
            edit { markup(PdfMarkupKind.STRIKEOUT, pdfMarkupController.colorOf(PdfContinuousTool.STRIKEOUT)) }
        },
        getString(Resources.string.editors_pdf_link) to {
            PdfProDialogs.showPdfLink(this, documentView.pageCount) { target -> pdfTools.addLink(target) }
        },
        (getString(Resources.string.editors_redact_short) to { showRedacting { edit { redactSelection() } } }).takeIf { canRedact },
        commentAction(),
        readAloudAction()
    )

    // Redacting: only where what is deleted can also be taken out of the file (the app does it)
    private var redactUi: RedactUi? = null
    private val canRedact get() = isPdfEditor && editing && forgetting() != null && coEditingUi == null

    private fun showRedacting(onShown: () -> Unit = {}) {
        val ui = redactUi ?: RedactUi(
            this, documentView, { onDone, command -> edit(onDone = { onDone() }, command = command) }, { toast(it, long = true) },
            onShown = { shown ->
                if (shown) inkUi?.takeIf { it.isShown }?.close()
                adaptToolbar()
            }
        ).also {
            val root = findViewById<ViewGroup>(R.id.editorRoot)
            root.addView(it.bar, root.indexOfChild(findViewById(R.id.editorToolbar)))
            redactUi = it
        }
        ui.show()
        onShown()
    }

    private fun forgetting(): ((String) -> Boolean)? {
        val app = applicationContext
        val address = Uri.parse("content://$packageName${EditorsContract.FORGET_AUTHORITY_SUFFIX}")
        if (app.packageManager.resolveContentProvider(address.authority.orEmpty(), 0) == null) return null
        return { path ->
            val password = Bundle().apply { putString(EditorsContract.KEY_UNLOCK_PASSWORD, documentPassword) }
            runCatching { app.contentResolver.call(address, EditorsContract.FORGET_METHOD, path, password)?.getBoolean(EditorsContract.FORGET_DONE) == true }
                .onFailure { Log.e(TAG, "what was redacted can't be taken out of the file", it) }.getOrDefault(false)
        }
    }

    // The text, shapes and pictures of the page shown become text boxes, shapes and pictures,
    // edited as on slides. A page that would look different stays as it is, unless [evenIfChanged].
    // What came of it is always told: the page looks as it did
    private fun editPageText(evenIfChanged: Boolean = false) {
        val document = document ?: return
        if (preparingPage?.isActive == true) {
            toast(getString(Resources.string.editors_pdf_edit_text_preparing))
            return
        }
        val page = documentView.visiblePage()
        // The changes so far are there again if this has to be ended
        if (modified || isInkOnItsWay) keepDraft()
        preparingPage = lifecycleScope.launch {
            val started = SystemClock.elapsedRealtime()
            var already = false
            val problem = waitForEngine(Resources.string.editors_pdf_edit_text_preparing) {
                already = !withContext(EditorEngine.dispatcher) { document.canEditPage(page) }
                if (already) return@waitForEngine null
                // Others have it as soon as it's made while co-editing
                val before = withContext(EditorEngine.dispatcher) {
                    runCatching { document.readPage(page) }.onFailure { CrashLog.note(it) }
                    if (coConnection == null && !evenIfChanged) lookOf(document, page) else null
                }
                // Looked at before it is shown: a page that is left as it was doesn't blink
                edit { if (before != null || evenIfChanged) editPageAsItLooks(this, page, before) else editPage(page) }
                val problem = withContext(EditorEngine.dispatcher) { document.editPageProblem() }
                // Until it is drawn again, too (asked for as the view draws)
                delay(DRAWING_ASKED_MS)
                withContext(EditorEngine.dispatcher) {}
                problem
            }
            if (already) {
                toast(getString(Resources.string.editors_pdf_edit_text_already), long = true)
                return@launch
            }
            // The page stays as it is
            if (problem != null) {
                Log.i(TAG, "page ${page + 1} stays as it was: $problem")
                val report = withContext(EditorEngine.dispatcher) {
                    val size = document.pageSize(page)
                    PageEditReport(problem, page, document.pageCount, size.widthMm, size.heightMm, SystemClock.elapsedRealtime() - started, document.editPageFacts())
                }
                pageTextUi.showProblem(problem, report)
                return@launch
            }
            // Co-editing: the others get the page's pictures from the Document Server
            coConnection?.let { connection -> uploadPagePictures(connection, document) }
            hasEditedPages = true
            showTextBoxes()
            val done = { toast(getString(Resources.string.editors_pdf_edit_text_done), long = true) }
            if (!toldSigned && withContext(EditorEngine.dispatcher) { document.isSigned() }) {
                toldSigned = true
                pageTextUi.showSigned(done)
            } else {
                done()
            }
        }
        preparingPage?.invokeOnCompletion { runOnUiThread { if (!isDestroyed) updatePdfTools() } }
    }

    // One that looks different as text boxes, shapes and pictures is tried with its text over a picture
    // of the rest; if that does too it goes back to how it was. Without the look before it stays
    // editable, whatever it looks like
    private fun editPageAsItLooks(document: EditorDocument, page: Int, before: PageLook?): EditorState {
        fun differs() = document.editPageProblem() == null && before != null && lookOf(document, page)?.differsFrom(before) == true
        if (before != null) {
            val edited = document.editPage(page)
            if (!differs()) return edited
            document.leavePage()
        }
        val overPicture = document.editPageOverPicture(page)
        return when {
            document.editPageProblem() == null && !differs() -> overPicture
            before == null -> document.editPage(page)
            else -> document.leavePage()
        }
    }

    private var toldSigned = false

    private val pageTextUi by lazy {
        PageTextUi(this, canRead = { scannedPdf != null && ocrIntent != null }) { step ->
            when (step) {
                PageEditStep.EDIT_ANYWAY -> editPageText(evenIfChanged = true)
                PageEditStep.READ_PICTURE -> showOcr()
                PageEditStep.WRITE_ON_TOP -> addTextBox()
                PageEditStep.SEND_REPORT -> {}
            }
        }
    }

    private var preparingPage: Job? = null

    // On the engine's thread; null if it can't be drawn now
    private fun lookOf(document: EditorDocument, page: Int): PageLook? = runCatching {
        val size = document.pageSize(page)
        val width = PageLook.WIDTH_PX
        val height = (width * size.heightMm / size.widthMm).toInt().coerceIn(1, MOST_LOOK_HEIGHT_PX)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        if (!document.renderTile(page, width, maxOf(height, (width * size.heightMm / size.widthMm).toInt()), 0, 0, bitmap)) return@runCatching null
        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
        PageLook.of(pixels, width, height)
    }.onFailure { CrashLog.note(it) }.getOrNull()

    // ---------------------------------------------------------------------------------
    // Something the engine takes long for, or doesn't end: its thread can't be stopped, and
    // everything waits for it, also other documents

    private suspend fun <T> waitForEngine(label: Int? = null, patienceMs: Long = EngineWait.PATIENCE_MS, work: suspend () -> T): T =
        EngineWait(
            show = { label?.let { downloadIndicator.start(ENGINE_WAIT, getString(it), getString(it)) } },
            hide = { if (label != null) downloadIndicator.end(ENGINE_WAIT) },
            ask = ::askToWait,
            reopen = ::reopenInNewProcess,
            patienceMs = patienceMs
        ).during(work)

    // Whatever it is at (also what was open before may still keep it), while the editor shows
    private fun watchEngine() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    delay(WATCH_EVERY_MS)
                    waitForEngine(patienceMs = WATCH_PATIENCE_MS) { withContext(EditorEngine.dispatcher) {} }
                }
            }
        }
    }

    private var asksToWait = false

    // True to go on waiting
    private suspend fun askToWait(): Boolean {
        if (asksToWait || endsProcess) return true
        asksToWait = true
        try {
            return suspendCancellableCoroutine { answer ->
                val dialog = AlertDialog.Builder(this)
                    .setTitle(Resources.string.editors_wait_title)
                    .setMessage(Resources.string.editors_wait_message)
                    .setPositiveButton(Resources.string.editors_wait_go_on) { _, _ -> answer.resume(true) }
                    .setNegativeButton(Resources.string.editors_wait_reopen) { _, _ -> answer.resume(false) }
                    .setOnCancelListener { answer.resume(true) }
                    .show()
                answer.invokeOnCancellation { runOnUiThread { dialog.dismiss() } }
            }
        } finally {
            asksToWait = false
        }
    }

    // This one's process ends once it is stopped (onStop): Android brings the editor back then.
    // What the engine was at can be sent with the app's other reports
    private fun reopenInNewProcess() {
        endsProcess = true
        CrashLog.report("The engine didn't end", EngineSteps.engine.describe())
        startActivity(ReopenActivity.intent(this))
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
    }

    private var endsProcess = false

    // The pictures a page made editable waits for (EditorDocument.imageUploads), uploaded; one
    // that can't be keeps its name (the others don't see it)
    private suspend fun uploadPagePictures(connection: CoEditingConnection, document: EditorDocument) {
        val names = withContext(EditorEngine.dispatcher) { document.imageUploads() }
        if (names.isEmpty()) return
        val directory = withContext(EditorEngine.dispatcher) { document.imagesDirectory() }
        var failed = false
        val uploaded = names.map { name ->
            uploadPicture(connection, document, File(directory, name)) ?: name.also { failed = true }
        }
        if (failed) toast(getString(Resources.string.editors_coediting_upload_failed))
        edit { finishImageUploads(uploaded) }
    }

    // A text box in the middle of the view (on its page), typed into at once
    private fun addTextBox() {
        val document = document ?: return
        val (page, x, y) = documentView.visibleCenter() ?: return
        pdfMarkupController.clear()
        documentView.restartKeyboardInput()
        lifecycleScope.launch {
            val size = withContext(EditorEngine.dispatcher) { document.pageSize(page) }
            // All of it on the page (sdkjs makes it 200 x 85 points)
            val halfWidth = minOf(TEXT_BOX_WIDTH_MM, size.widthMm) / 2
            val halfHeight = minOf(TEXT_BOX_HEIGHT_MM, size.heightMm) / 2
            edit { addFreeText(page, x.coerceIn(halfWidth, size.widthMm - halfWidth), y.coerceIn(halfHeight, size.heightMm - halfHeight)) }
            documentView.showKeyboard()
        }
    }

    // A callout box with arrow pointing to a detail on the visible page, typed into at once
    private fun addCallout() {
        val document = document ?: return
        val (page, x, y) = documentView.visibleCenter() ?: return
        pdfMarkupController.clear()
        documentView.restartKeyboardInput()
        lifecycleScope.launch {
            val size = withContext(EditorEngine.dispatcher) { document.pageSize(page) }
            val halfWidth = minOf(TEXT_BOX_WIDTH_MM, size.widthMm) / 2
            val halfHeight = minOf(TEXT_BOX_HEIGHT_MM, size.heightMm) / 2
            edit { addCallout(page, x.coerceIn(halfWidth, size.widthMm - halfWidth), y.coerceIn(halfHeight, size.heightMm - halfHeight)) }
            documentView.showKeyboard()
        }
    }

    // A drawn signature or another picture, so wide in the middle of the page shown, selected to be moved
    private fun placePicture(picture: File, widthMm: Double) {
        val document = document ?: return
        val page = documentView.visiblePage()
        lifecycleScope.launch {
            val placed = withContext(EditorEngine.dispatcher) {
                val name = "signature-${System.currentTimeMillis()}.png"
                val copy = runCatching { picture.copyTo(File(document.imagesDirectory(), name)) }.getOrNull() ?: return@withContext null
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(picture.path, bounds)
                Triple(copy, bounds, document.pageSize(page))
            } ?: return@launch
            val (copy, bounds, size) = placed
            // Co-editing: the others get it from the Document Server
            val name = coConnection?.let { connection ->
                uploadPicture(connection, document, copy) ?: run {
                    toast(getString(Resources.string.editors_coediting_upload_failed))
                    return@launch
                }
            } ?: copy.name
            val width = minOf(widthMm, size.widthMm * 0.8)
            val height = width * bounds.outHeight / bounds.outWidth.coerceAtLeast(1)
            edit { placeImage(name, bounds.outWidth, bounds.outHeight, page, (size.widthMm - width) / 2, (size.heightMm - height) / 2, width, height) }
        }
    }

    private fun drawSignature() = SignaturePad(this) { picture, _ -> placePicture(picture, SIGNATURE_MM) }.show()

    // PDF files: marking selected text up and signing, written into the file
    private fun enablePdfChanges(text: PdfText) {
        fun markup(type: Int, color: FloatArray) = lifecycleScope.launch {
            applyPdfChanges(text.takeSelectionMarkups(type, color), emptyList())
        }
        markUpPdf = { type, color -> markup(type, FloatArray(3) { color.substring(2 * it, 2 * it + 2).toInt(16) / 255f }) }
        documentView.selectionActions = listOf(
            getString(Resources.string.editors_pdf_highlight) to { markup(PDF_HIGHLIGHT, floatArrayOf(1f, 0.92f, 0.23f)) },
            getString(Resources.string.editors_pdf_underline) to { markup(9, floatArrayOf(0.2f, 0.4f, 0.85f)) },
            getString(Resources.string.editors_pdf_strikeout) to { markup(11, floatArrayOf(0.85f, 0.15f, 0.15f)) },
            readAloudAction()
        )
        findViewById<View>(R.id.toolSign).isVisible = true
        findViewById<View>(R.id.toolSign).setOnClickListener {
            SignaturePad(this) { picture, aspect ->
                toast(getString(Resources.string.editors_sign_tap))
                text.onPlace = { page, x, y ->
                    val width = 50f
                    val height = width / aspect
                    applyPdfChanges(emptyList(), listOf(PdfImage(page, picture.path, x - width / 2, y - height / 2, width, height)))
                }
            }.show()
        }
    }

    // Saves the PDF with the changes into a new copy and shows that one
    private fun applyPdfChanges(markups: List<PdfMarkup>, images: List<PdfImage>) {
        if (markups.isEmpty() && images.isEmpty()) return
        val document = drawingDocument ?: return
        val uri = documentUri ?: return
        val current = pdfFile ?: return
        val text = pdfText ?: return
        // Not drawn while it is saved and closed
        drawingDocument = null
        val page = documentView.visiblePage()
        lifecycleScope.launch {
            val target = File(workDir, "pdf-edit/edit-${System.currentTimeMillis()}.pdf").apply { parentFile?.mkdirs() }
            val author = getSharedPreferences("lib.editors.comments", MODE_PRIVATE).getString("user_name", null).orEmpty()
            val error = withContext(EditorEngine.dispatcher) { document.saveWithChanges(target.path, markups, images, author) }
            if (error != 0) toast(getString(Resources.string.editors_save_failed, error))
            val file = if (error == 0) target else current
            val reopened = withContext(EditorEngine.dispatcher) {
                (EditorEngine.openDrawingFile(this@BaseEditorActivity, file, pdfPassword) as? DrawingFileResult.Opened)?.document
            }
            if (reopened == null) {
                finish()
                return@launch
            }
            drawingDocument = reopened
            if (error == 0) {
                pdfFile = target
                pdfEdited = true
                updateResult(uri)
            }
            text.replaceDocument(reopened)
            documentView.reloadPages()
            documentView.goToPage(page)
        }
    }

    // Large screens: thumbnails of slides and pages beside them, instead of above the toolbar
    private val sideStrips get() = resources.getBoolean(R.bool.editor_side_panels)

    private fun addStrip(strip: View) {
        // Beside the pages it takes none of their room
        if (!sideStrips) pageStrip = strip
        hasStrip = true
        if (sideStrips) {
            findViewById<ViewGroup>(R.id.editorStartPane).apply {
                addView(strip, ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT))
                isVisible = true
            }
        } else {
            val root = findViewById<ViewGroup>(R.id.editorRoot)
            root.addView(strip, root.indexOfChild(findViewById(R.id.editorToolbar)))
        }
    }

    // PDF, XPS and DjVu: page thumbnails and the outline with going to a page
    private fun showPageTools(file: PagedDocument, pages: List<PageSize>) {
        pdfPages = pages
        val strip = PageStrip(this, lifecycleScope, pages,
            render = { page, width, height -> renderTile(page, width, height, 0, 0, width, height) },
            onPage = { documentView.goToPage(it) }, vertical = sideStrips)
        thumbnails = strip
        addStrip(strip.view)
        val useDrawer = isPdfEditor || extension == "pdf"
        if (useDrawer && pdfNavDrawer == null) {
            pdfNavDrawer = PdfNavDrawerUi(this, lifecycleScope, object : PdfNavDrawerUi.Host {
                override val isEditing get() = isPdfEditor && editing
                override fun currentPage() = documentView.visiblePage()
                override fun pages() = pdfPages
                override suspend fun outline() = withContext(EditorEngine.dispatcher) { file.fileOutline() }
                override fun comments() = documentComments
                override suspend fun renderThumbnail(page: Int, width: Int, height: Int) =
                    renderTile(page, width, height, 0, 0, width, height)
                override fun goToPage(page: Int, yMm: Float) = documentView.goToPage(page, yMm)
                override fun askGoToPage() = askPage(documentView.pageCount)
                override fun openComment(comment: Comment) {
                    if (comment.page >= 0) documentView.reveal(comment.page, comment.y)
                    commentsUi?.showThread(comment.id)
                }
                override fun insertBlankAfter(page: Int) {
                    if (isPdfEditor && editing) edit { insertPage(page + 1) }
                }
                override fun rotatePage(page: Int) {
                    if (isPdfEditor && editing) edit { rotatePage(page, 90) }
                }
                override fun deletePage(page: Int) {
                    if (!isPdfEditor || !editing) return
                    if (documentView.pageCount < 2) {
                        toast(getString(Resources.string.editors_tool_page_delete_last))
                        return
                    }
                    EditorDialog(this@BaseEditorActivity)
                        .setMessage(getString(Resources.string.editors_tool_page_delete_ask, page + 1))
                        .setPositiveButton(Resources.string.editors_delete) { _, _ -> edit { deletePage(page) } }
                        .setNegativeButton(android.R.string.cancel, null)
                        .show()
                }
            })
        }
        documentView.onVisiblePageChanged = {
            strip.setCurrent(it)
            pdfNavDrawer?.refreshIfOpen()
        }
        findViewById<View>(R.id.toolPages).isVisible = true
        findViewById<View>(R.id.toolPages).setOnClickListener {
            val drawer = pdfNavDrawer
            if (drawer != null && !sideStrips) {
                sideTools?.back()
                drawer.toggle(PdfNavDrawerUi.Tab.PAGES)
            } else {
                strip.toggle()
            }
        }
        // Contents and pages: the top bar's navigation, as in documents
        findViewById<View>(R.id.toolNavigation).isVisible = true
        findViewById<View>(R.id.toolNavigation).setOnClickListener {
            val drawer = pdfNavDrawer
            if (drawer != null) {
                sideTools?.back()
                drawer.toggle(PdfNavDrawerUi.Tab.OUTLINE)
                return@setOnClickListener
            }
            lifecycleScope.launch {
                val outline = withContext(EditorEngine.dispatcher) { file.fileOutline() }
                val labels = listOf(getString(Resources.string.editors_doc_go_to_page)) +
                    outline.map { "\u2003".repeat((it.level - 1).coerceAtLeast(0)) + it.title }
                EditorDialog(this@BaseEditorActivity)
                    .setTitle(Resources.string.editors_pages_contents)
                    .setItems(labels.toTypedArray()) { _, position ->
                        if (position == 0) askPage(documentView.pageCount) else outline[position - 1].let { documentView.goToPage(it.page, it.yMm) }
                    }
                    .show()
            }
        }
    }

    private fun askPage(pageCount: Int) {
        val input = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            setText((documentView.visiblePage() + 1).toString())
            selectAll()
        }
        val padding = (20 * resources.displayMetrics.density).toInt()
        EditorDialog(this)
            .setTitle(getString(Resources.string.editors_pages_go_to, pageCount))
            .setView(FrameLayout(this).apply {
                setPaddingRelative(padding, 0, padding, 0)
                addView(input)
            })
            .setPositiveButton(android.R.string.ok) { _, _ -> input.text.toString().toIntOrNull()?.let { documentView.goToPage(it - 1) } }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    // ---------------------------------------------------------------------------------
    // Find, links

    // The toolbar; viewing only, it has just the search
    private fun showToolbar(editable: Boolean) {
        findViewById<View>(R.id.editorTopBar).isVisible = true
        findViewById<View>(R.id.editorToolbar).isVisible = true
        toolbarUi.show(null)
        if (!editable) {
            // The editing buttons come back when editing starts
            for (buttons in listOf<ViewGroup>(findViewById(R.id.editorTopButtons), findViewById(R.id.editorToolButtons))) {
                for (i in 0 until buttons.childCount) {
                    val button = buttons.getChildAt(i)
                    if (button.isVisible && button.id !in VIEWING_TOOLS) {
                        hiddenTools += button
                        button.isVisible = false
                    }
                }
            }
        } else {
            hiddenTools.forEach { it.isVisible = true }
            hiddenTools.clear()
        }
        adaptTools(appliedState)
    }

    private fun addSearchBar(target: SearchBar.Target) {
        val bar = SearchBar(this, target)
        // Under the top bar
        val root = findViewById<ViewGroup>(R.id.editorRoot)
        root.addView(bar.view, root.indexOfChild(findViewById(R.id.editorTopBar)) + 1)
        searchBar = bar
    }

    private fun showSearch() = searchBar?.apply {
        show()
        reading?.update()
    }

    // ---------------------------------------------------------------------------------
    // Everything the editor does, found by its name

    private val commandPalette by lazy { CommandPalette(this, panels) }

    private fun showCommands() {
        val commands = mutableListOf<Command>()
        if (editing) {
            commands += CommandPalette.ofButtons(findViewById(R.id.editorToolButtons), getString(Resources.string.editors_command_tools))
            if (!isPdfEditor) for (tab in Ribbon.tabs(ribbonKind)) {
                if (tab != RibbonTab.HOME) commands += CommandPalette.ofMenu(this, findViewById(R.id.editorTopBar), getString(RibbonUi.name(tab))) { fillRibbon(tab, it) }
            }
        }
        val own = getString(Resources.string.editors_command)
        commands += CommandPalette.ofMenu(this, findViewById(R.id.editorTopBar), getString(Resources.string.editors_command_file), fileUi::fillMenu).filter { it.label != own }
        // Those at the side, by their themes: what is in no menu, too
        for (tab in sideTabs(sideKind)) {
            val theme = getString(SideToolsUi.name(tab))
            commands += editorTools.groups(tab).usable().filter { (name, _) -> name != own }.map { (name, tool) -> Command(name, theme, "", tool.run, tool.icon) }
        }
        val search = searchBar
        commandPalette.show(commands, if (search == null) null else { text ->
            search.find(text)
            reading?.update()
        })
    }

    private fun createLinkBar(): View = layoutInflater.inflate(R.layout.editor_link_bar, findViewById(R.id.editorRoot), false)

    /** Shows the link (its address or place) with a button that opens it, and one that edits it; hides it for null. */
    private fun showLink(text: String?, onOpen: (() -> Unit)?, onEdit: (() -> Unit)? = null) {
        if (text == null || onOpen == null) linkBar.isVisible = false
        else showLinkBar(text, Resources.drawable.ic_editor_link, onOpen, onEdit)
    }

    private fun showLinkBar(text: String, icon: Int, onOpen: (() -> Unit)?, onEdit: (() -> Unit)?, editLabel: Int = Resources.string.editors_link_edit) {
        linkBar.isVisible = true
        linkBar.findViewById<TextView>(R.id.linkEdit).setText(editLabel)
        linkBar.findViewById<TextView>(R.id.linkText).text = text
        linkBar.findViewById<ImageView>(R.id.linkIcon).setImageResource(icon)
        for ((id, action) in listOf(R.id.linkOpen to onOpen, R.id.linkEdit to onEdit)) {
            val button = linkBar.findViewById<View>(id)
            button.isVisible = action != null
            button.setOnClickListener { action?.invoke() }
        }
    }

    private fun openUrl(url: String) {
        val address = if (Regex("^[a-zA-Z][a-zA-Z0-9+.-]*:").containsMatchIn(url)) url else "https://$url"
        runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(address))) }
            .onFailure { toast(getString(Resources.string.editors_link_failed)) }
    }

    // ---------------------------------------------------------------------------------
    // Saving

    override fun onStop() {
        super.onStop()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) dictation?.stop()
        // The app may be closed in the background: keep the edits (co-editing: the server keeps
        // them, once they are sent)
        val noted = navDrawer?.keepTyped() == true
        val typed = !isChangingConfigurations && spreadsheetUi?.enterPendingText() == true || noted
        if ((modified || typed || isInkOnItsWay || pdfEdited) && !discarded && !isChangingConfigurations && coEditingUi == null) {
            // What replaces a PDF is asked first (leave): meanwhile its changes are kept beside it
            if (extension == "pdf") keepDraft() else if (!pdfEdited) save {}
        }
        if (coEditingUi != null) document?.let { lifecycleScope.launch(EditorEngine.dispatcher) { runCatching { it.coFlush() } } }
        if (!isChangingConfigurations) keepCover()
        // After the activity's state reached Android
        if (endsProcess && !isChangingConfigurations) documentView.postDelayed({ Process.killProcess(Process.myPid()) }, STATE_KEPT_MS)
    }

    // The PDF with its changes, to go on with if the app is ended before they are saved
    private fun keepDraft() {
        val key = draftKey ?: return
        // Taken now, as save does
        val document = document
        val copy = pdfFile.takeIf { pdfEdited }
        CoroutineScope(Dispatchers.Main).launch(start = CoroutineStart.UNDISPATCHED) {
            val kept = withContext(EditorEngine.dispatcher) {
                drafts.keep(key) { file ->
                    if (document != null) document.saveCopy(file.path, extension) == 0 else copy?.copyTo(file) != null
                }
            }
            if (!kept) Log.e(TAG, "the draft couldn't be kept")
        }
    }

    /**
     * Changes to this PDF that weren't saved when it was open last: asks whether to go on with them,
     * and puts them in [file], the copy to open. If Android ended the app they come back by themselves.
     */
    private suspend fun recoverDraft(file: File) {
        if (!file.extension.equals("pdf", ignoreCase = true)) return
        val key = withContext(Dispatchers.IO) { DraftStore.key(file) } ?: return
        draftKey = key
        if (convertTo != null) return
        val draft = drafts.find(key) ?: return
        if (!wasEnded && !askForDraft(key, draft)) return
        recovered = withContext(Dispatchers.IO) { runCatching { draft.file.copyTo(file, overwrite = true) }.isSuccess }
        if (recovered) toast(getString(Resources.string.editors_draft_recovered), long = true)
    }

    private suspend fun askForDraft(key: String, draft: DraftStore.Draft): Boolean = suspendCancellableCoroutine { answer ->
        val time = DateUtils.formatDateTime(
            this, draft.keptAt, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_ABBREV_ALL
        )
        val dialog = EditorDialog(this)
            .setTitle(Resources.string.editors_draft_title)
            .setMessage(getString(Resources.string.editors_draft_message, time))
            .setPositiveButton(Resources.string.editors_draft_recover) { _, _ -> answer.resume(true) }
            .setNegativeButton(Resources.string.editors_discard) { _, _ ->
                drafts.remove(key)
                answer.resume(false)
            }
            // Looking at the file as it is: they are asked for again the next time
            .setOnCancelListener { answer.resume(false) }
            .show()
        answer.invokeOnCancellation { dialog.dismiss() }
    }

    /** Leaves the editor, saving the edits first; asks what to do if that doesn't work. */
    private fun leave() {
        // Co-editing: the Document Server saves into the integration when everybody left; the
        // last changes go to it first (sdkjs sends them a second or two after the last one)
        if (coEditingUi != null) {
            if (leaving) return
            leaving = true
            lifecycleScope.launch {
                flushCoEditing()
                stopCoEditing()
                setResult(RESULT_OK, Intent().setData(documentUri).putExtra(EditorsContract.EXTRA_IS_MODIFIED, false))
                finish()
            }
            return
        }
        // What was just written: the document is modified once it has it
        if (isInkOnItsWay) {
            ink.whenDelivered(::leave)
            return
        }
        if (pdfEdited || modified) {
            EditorDialog(this)
                .setTitle(Resources.string.editors_save_changes_title)
                .setMessage(getString(Resources.string.editors_save_changes_message, findViewById<TextView>(R.id.editorTitle).text))
                .setPositiveButton(Resources.string.editors_save) { _, _ -> saveAndLeave() }
                .setNegativeButton(Resources.string.editors_discard) { _, _ ->
                    if (pdfEdited) {
                        pdfEdited = false
                        updateResult()
                    }
                    leaveWithout()
                }
                .setNeutralButton(Resources.string.editors_cancel, null)
                .show()
            return
        }
        finish()
    }

    // Without the changes: leaving the screen doesn't save them either (onStop)
    private fun leaveWithout() {
        discarded = true
        draftKey?.let(drafts::remove)
        finish()
    }

    // Leaving with the changes saved: if saving fails, leaving without them or staying
    private fun saveAndLeave() {
        // A changed PDF goes back into the file the app gave
        if (pdfEdited) {
            val file = pdfFile
            val uri = documentUri
            pdfEdited = false
            lifecycleScope.launch {
                val written = withContext(Dispatchers.IO) { uri != null && file != null && versionsUi.replace(uri, file, extension, keeps = !isPrivate) }
                if (written) {
                    draftKey?.let(drafts::remove)
                    finish()
                } else {
                    pdfEdited = true
                    if (!isFinishing) askToLeaveUnsaved(WRITE_ERROR)
                }
            }
            return
        }
        save { error ->
            if (error == 0) {
                finish()
            } else if (!isFinishing) {
                askToLeaveUnsaved(error)
            }
        }
    }

    private fun askToLeaveUnsaved(error: Int) {
        EditorDialog(this)
            .setTitle(Resources.string.editors_leave_unsaved_title)
            .setMessage(saveErrorMessage(error))
            .setPositiveButton(Resources.string.editors_leave) { _, _ -> leaveWithout() }
            .setNegativeButton(Resources.string.editors_stay, null)
            .show()
    }

    /**
     * Saves into the document the app passed. [onDone] gets 0, the converter's error code,
     * [UNSUPPORTED_FORMAT] or [WRITE_ERROR].
     */
    private fun save(onDone: (Int) -> Unit) {
        val uri = documentUri ?: return
        // Taken now: onDestroy forgets it, but closes it only after this save (same thread)
        val document = document ?: return
        if (saving) return
        saving = true
        // Not tied to the activity: saving finishes even if it is destroyed meanwhile. Started at
        // once, so it is on the engine's thread before onDestroy's close
        CoroutineScope(Dispatchers.Main).launch(start = CoroutineStart.UNDISPATCHED) {
            val (error, state) = withContext(EditorEngine.dispatcher) {
                saveInto(document, uri) to runCatching { document.state() }.getOrNull()
            }
            saving = false
            if (error == 0) {
                documentSaved = extension in WRITABLE_FORMATS
                recovered = false
                updateResult()
            } else {
                Log.e(TAG, "save failed: $error")
            }
            if (!isDestroyed && state != null) applyState(state)
            if (!isDestroyed && error == 0 && documentSaved && !modified) showSaved(true)
            onDone(error)
        }
    }

    // Runs on the engine's thread: x2t writes a file, which then replaces the document. Formats
    // the engine can't write (doc, xls, ppt, ...) are saved as a modern copy next to it instead.
    private fun saveInto(document: EditorDocument, uri: Uri): Int {
        if (extension !in WRITABLE_FORMATS) {
            val format = modernFormat()
            val dir = File(workDir, "editor-output").apply { mkdirs() }
            val file = File(dir, "$baseName.$format")
            file.delete()
            val error = document.saveClean(file.path, format)
            if (error != 0) return error
            val message = deliverCopy(file, "$baseName.$format")
            runOnUiThread { toast(message) }
            return 0
        }
        val start = SystemClock.elapsedRealtime()
        val dir = File(workDir, "editor-output").apply { mkdirs() }
        val file = File(dir, "document.$extension")
        file.delete()
        val error = document.saveClean(file.path, extension)
        if (error != 0) return error
        val written = versionsUi.replace(uri, file, extension, keeps = !isPrivate)
        if (written && draftKey != null) {
            // The file is another one now
            draftKey?.let(drafts::remove)
            draftKey = DraftStore.key(file)
        }
        file.delete()
        if (!written) {
            // sdkjs considers the document saved
            document.execute("Asc.editor.SetDocumentModified(true)")
            return WRITE_ERROR
        }
        Log.i(TAG, "saved: ${SystemClock.elapsedRealtime() - start} ms")
        return 0
    }

    private fun modernFormat() = when (editorsType) {
        EditorsType.CELLS -> "xlsx"
        EditorsType.PRESENTATION -> "pptx"
        else -> "docx"
    }

    // Formats for "save as": the document's own (if the engine writes it) and the common ones
    private fun copyFormats(): List<String> {
        // PDF, XPS and DjVu files aren't converted
        if (isPdfEditor || drawingDocument != null) return listOf(extension)
        val common = when (editorsType) {
            EditorsType.CELLS -> listOf("xlsx", "ods", "csv", "pdf")
            EditorsType.PRESENTATION -> listOf("pptx", "odp", "pdf")
            else -> listOf("docx", "odt", "rtf", "txt", "md", "pdf")
        }
        return (listOfNotNull(extension.takeIf { it in WRITABLE_FORMATS }) + common).distinct()
    }

    /**
     * Puts a copy of the document next to it: in the same folder for files on the device, or
     * for the app to upload into the document's folder when the editor is closed. Returns a
     * message for the user.
     */
    private fun deliverCopy(file: File, name: String): String {
        val uri = documentUri
        val path = uri?.takeIf { it.scheme == "file" }?.path
        if (path != null) {
            val folder = File(path).parentFile
            if (folder != null && folder.canWrite()) {
                val target = uniqueFile(folder, name)
                file.copyTo(target, overwrite = true)
                return getString(Resources.string.editors_file_saved_next_to, target.name)
            }
        }
        val dir = File(workDir, "editor-copies").apply { mkdirs() }
        val target = File(dir, name)
        file.copyTo(target, overwrite = true)
        // The app's FileProvider (documents-app-android) shares the cache directory
        val copy = FileProvider.getUriForFile(this, "$packageName.asc.provider", target)
        if (copy !in savedCopies) savedCopies += copy
        runOnUiThread { updateResult() }
        val isExternal = intent.getBooleanExtra(EditorsContract.KEY_EXTERNAL_FILE, false)
        return getString(if (isExternal) Resources.string.editors_file_saved_on_close_external else Resources.string.editors_file_saved_on_close, name)
    }

    private fun uniqueFile(folder: File, name: String): File {
        var file = File(folder, name)
        var number = 2
        while (file.exists()) {
            file = File(folder, "${name.substringBeforeLast('.')} ($number).${name.substringAfterLast('.')}")
            number++
        }
        return file
    }

    private fun updateResult(uri: Uri? = documentUri) {
        uri ?: return
        setResult(
            RESULT_OK,
            Intent().setData(uri)
                .putExtra(EditorsContract.EXTRA_IS_MODIFIED, documentSaved || pdfEdited)
                .putExtra(EditorsContract.EXTRA_RENAMED_FROM, renamedFrom)
                .putParcelableArrayListExtra(EditorsContract.EXTRA_SAVED_FILES, ArrayList(savedCopies))
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        )
    }

    // The file's menu, and a button to share PDFs right away
    private fun showFileTools() {
        findViewById<View>(R.id.toolFile).isVisible = true
        findViewById<View>(R.id.toolFile).setOnClickListener { fileUi.showMenu(it) }
        findViewById<View>(R.id.toolShare).isVisible = extension == "pdf"
        findViewById<View>(R.id.toolShare).setOnClickListener { fileUi.share() }
    }

    // The opened copy while it has all of the document: until something is changed
    private fun unchangedFile(): File? =
        if (drawingDocument != null) pdfFile
        else textFile?.takeIf { !modified && !documentSaved && coConnection == null }

    private var keepsScreenOn: Boolean
        get() = window.attributes.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON != 0
        set(value) {
            if (value) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            viewPreferences.edit().putBoolean(KEEP_SCREEN_ON, value).apply()
        }

    // The pages take each colour as it is touched, under the panel
    private fun choosePageColors() {
        val cards = PageColorCards(this, documentView.pageColors) { colors ->
            documentView.pageColors = colors
            viewPreferences.edit().putString(PAGE_COLORS, colors.name).apply()
        }
        panels.show(getString(Resources.string.editors_page_colors), cards, modal = false) {}
    }

    private val fileUi by lazy {
        FileUi(
            this, lifecycleScope, { document }, ::withTypedText, ::unchangedFile, copyFormats(), { baseName }, ::unlocking, ::deliverCopy,
            spellCheck = { spellCheckOn.takeIf { editing && editorsType != EditorsType.CELLS } },
            setSpellCheck = ::setSpellCheck,
            chooseDocumentLanguage = ::chooseDocumentLanguage,
            cleanPdf = cleaning(),
            cache = workDir,
            cover = ::cover,
            moreItems = { menu ->
                fun item(label: Int, icon: Int, action: () -> Unit) = menu.item(getString(label), icon, action = action)
                item(Resources.string.editors_command, Resources.drawable.ic_editor_bolt) { showCommands() }
                addFoldedButtons(menu)
                if (searchBar != null) item(Resources.string.editors_search, Resources.drawable.ic_editor_search) { showSearch() }
                if (canReadAloud) item(Resources.string.editors_read_aloud, Resources.drawable.ic_editor_read_aloud) { readAloud.start() }
                if (canDictate) item(Resources.string.editors_dictate, Resources.drawable.ic_editor_mic) { dictate() }
                if (canRedact) item(Resources.string.editors_redact, Resources.drawable.ic_editor_redact) { showRedacting() }
                if (assistantIntent != null) item(Resources.string.editors_assistant, Resources.drawable.ic_editor_assistant) { showAssistant() }
                if (ocrIntent != null) {
                    if (scannedPdf != null) item(Resources.string.editors_ocr_pdf, Resources.drawable.ic_editor_ocr) { showOcr() }
                    else if (canInsertOcr) item(Resources.string.editors_ocr_photo, Resources.drawable.ic_editor_ocr) { showOcr() }
                }
                if (besideIntent != null) item(Resources.string.editors_open_beside, Resources.drawable.ic_editor_beside) { openBeside() }
                if (canSave()) item(Resources.string.editors_save, Resources.drawable.ic_editor_save) { saveNow() }.isEnabled = modified
                // Documents of the vault leave none outside of it
                if (canSave() && !isPrivate && extension in WRITABLE_FORMATS) {
                    item(Resources.string.editors_versions, Resources.drawable.ic_editor_history) { versionsUi.show() }
                }
                if (canSave() && !isPdfEditor && extension in ENCRYPTABLE_FORMATS) {
                    val label = if (documentPassword.isEmpty()) Resources.string.editors_password_protect else Resources.string.editors_password_change
                    item(label, Resources.drawable.ic_editor_lock) { askNewPassword() }
                    if (documentPassword.isNotEmpty()) {
                        item(Resources.string.editors_password_remove, Resources.drawable.ic_editor_lock_open) { changePassword("") }
                    }
                }
                slidesExport?.let { slides ->
                    item(Resources.string.editors_slides_pictures, Resources.drawable.ic_editor_pictures) { slides.choosePictures() }
                    item(Resources.string.editors_slides_notes_pdf, Resources.drawable.ic_editor_export) { slides.notes() }
                }
                // Not in co-editing, where the Document Server reads the file
                val text = textOptions
                val file = textFile
                if (text != null && file != null && coConnection == null) {
                    val label = if (text.delimiter >= 0) Resources.string.editors_text_options_csv else Resources.string.editors_text_options
                    item(label, Resources.drawable.ic_editor_encoding) {
                        TextOptionsDialog(this@BaseEditorActivity, file, text, discards = modified, onChosen = ::reopenWith).show()
                    }
                }
                if (canUseMobileView()) {
                    item(Resources.string.editors_doc_mobile_view, Resources.drawable.ic_editor_mobile_view) { toggleMobileView() }.apply {
                        isCheckable = true
                        isChecked = mobileViewChosen
                    }
                }
                addRulerItem(menu)
                documentUi?.addDocumentItems(menu)
                if (!isSpreadsheet) item(Resources.string.editors_page_colors, Resources.drawable.ic_editor_night) { choosePageColors() }
                item(Resources.string.editors_keep_screen_on, Resources.drawable.ic_editor_screen_on) { keepsScreenOn = !keepsScreenOn }.apply {
                    isCheckable = true
                    isChecked = keepsScreenOn
                }
                documentUri?.toString()?.takeIf { shortcuts.canPin(it) }?.let { address ->
                    item(Resources.string.editors_file_icon, Resources.drawable.ic_editor_icon) { putIcon(address) }
                }
                // Presentations' and spreadsheets' page setup (documents': documentUi's)
                if (editing && !isPdfEditor) {
                    when (editorsType) {
                        EditorsType.PRESENTATION -> item(Resources.string.editors_doc_page_setup, Resources.drawable.ic_editor_page_setup) { pageSettingsUi.showSlides() }
                        EditorsType.CELLS -> item(Resources.string.editors_doc_page_setup, Resources.drawable.ic_editor_page_setup) { pageSettingsUi.showSheet() }
                        else -> Unit
                    }
                }
            }
        )
    }

    // The document on the phone's home screen, with its first page
    private val shortcuts by lazy { DocumentShortcuts(this) }

    private fun putIcon(address: String) {
        val cover = cover()
        val color = EditorAccent.of(editorsType, "document.$extension").color(this)
        lifecycleScope.launch {
            val picture = withContext(EditorEngine.dispatcher) { runCatching { cover?.invoke() }.getOrNull() }
            shortcuts.pin(address, findViewById<TextView>(R.id.editorTitle).text.toString(), picture, color)
        }
    }

    // The top bar's buttons that have no room on a narrow screen (sharing is in the menu anyway)
    private fun addFoldedButtons(menu: Menu) {
        for (button in findViewById<TopButtons>(R.id.editorTopButtons).folded) {
            if (button.id == R.id.toolShare) continue
            val count = (button as? BadgeButton)?.count ?: 0
            val label = button.contentDescription.toString() + if (count > 0) " ($count)" else ""
            menu.item(label) { button.performClick() }.setIcon((button as? ImageView)?.drawable?.constantState?.newDrawable(resources, theme))
                .isEnabled = button.isEnabled
        }
    }

    // ---------------------------------------------------------------------------------
    // The document's name in the top bar: whether it's saved, and another one with a tap

    private val renamer by lazy { DocumentRenamer(this) }
    private var renamedFrom: String? = null
    private var isSaved = false

    private fun offerRenaming() {
        val uri = documentUri ?: return
        if (coEditingUi != null || convertTo != null || intent.hasExtra(EditorsContract.KEY_DOC_SERVER)) return
        lifecycleScope.launch {
            if (!withContext(Dispatchers.IO) { renamer.canRename(uri) }) return@launch
            val title = findViewById<TextView>(R.id.editorTitle)
            title.setBackgroundResource(R.drawable.editor_tool_background)
            title.setOnClickListener { askName() }
            ViewCompat.replaceAccessibilityAction(title, AccessibilityActionCompat.ACTION_CLICK, getString(Resources.string.editors_rename), null)
        }
    }

    private fun askName() {
        val current = findViewById<TextView>(R.id.editorTitle).text.toString()
        val input = EditText(this).apply {
            setText(current)
            setSingleLine()
            imeOptions = EditorInfo.IME_ACTION_DONE
            setSelection(0, current.substringBeforeLast('.').length)
        }
        val padding = (24 * resources.displayMetrics.density).toInt()
        val dialog = EditorDialog(this)
            .setTitle(Resources.string.editors_rename)
            .setView(FrameLayout(this).apply {
                setPaddingRelative(padding, 0, padding, 0)
                addView(input)
            })
            .setPositiveButton(Resources.string.editors_rename) { _, _ -> renamed(current, input.text.toString())?.let(::rename) }
            .setNegativeButton(android.R.string.cancel, null)
            .create()
        dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE)
        input.setOnEditorActionListener { _, _, _ ->
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick()
            true
        }
        dialog.show()
        input.requestFocus()
    }

    private fun rename(name: String) {
        val uri = documentUri ?: return
        lifecycleScope.launch {
            // Not while it's being saved, which the engine's thread does
            when (val result = withContext(EditorEngine.dispatcher) { renamer.rename(uri, name) }) {
                is DocumentRenamer.Result.Renamed -> {
                    renamedFrom = renamedFrom ?: uri.toString()
                    documentUri = result.uri
                    baseName = name.substringBeforeLast('.')
                    findViewById<TextView>(R.id.editorTitle).text = name
                    EditorWindows.locks(this@BaseEditorActivity).hold(editorWindow, this@BaseEditorActivity, result.uri.toString())
                    withContext(Dispatchers.IO) { covers.forget(uri) }
                    updateResult()
                }
                DocumentRenamer.Result.NameTaken -> toast(getString(Resources.string.editors_rename_taken))
                DocumentRenamer.Result.Failed -> toast(getString(Resources.string.editors_rename_failed))
            }
        }
    }

    // A tick by the name once what was changed is in the file
    private fun showSaved(saved: Boolean) {
        if (isSaved == saved) return
        isSaved = saved
        val title = findViewById<TextView>(R.id.editorTitle)
        val icon = if (saved) ContextCompat.getDrawable(this, Resources.drawable.ic_editor_check)?.mutate() else null
        val size = (16 * resources.displayMetrics.density).toInt()
        icon?.setBounds(0, 0, size, size)
        icon?.setTint(ContextCompat.getColor(this, Resources.color.editors_accent))
        title.setCompoundDrawablesRelative(null, null, icon, null)
        title.compoundDrawablePadding = size / 2
        ViewCompat.setStateDescription(title, if (saved) getString(Resources.string.editors_saved) else null)
    }

    private fun saveErrorMessage(error: Int): String =
        if (error == UNSUPPORTED_FORMAT) getString(Resources.string.editors_save_unsupported, extension)
        else if (error == NOT_FORGOTTEN) getString(Resources.string.editors_redact_unsaved)
        else getString(Resources.string.editors_save_failed, error)

    private fun toast(text: String, long: Boolean = false) = Toast.makeText(this, text, if (long) Toast.LENGTH_LONG else Toast.LENGTH_SHORT).show()

    private suspend fun renderTile(page: Int, pageWidth: Int, pageHeight: Int, x: Int, y: Int, width: Int, height: Int): Bitmap? =
        withContext(EditorEngine.dispatcher) {
            val document = document ?: drawingDocument ?: return@withContext null
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val start = SystemClock.elapsedRealtime()
            val rendered = document.renderTile(page, pageWidth, pageHeight, x, y, bitmap)
            Log.i(TAG, "render page ${page + 1} ${width}x$height: ${SystemClock.elapsedRealtime() - start} ms")
            if (rendered) bitmap else null
        }

    // The AI on the device (the app's AssistantActivity), if the app has it
    private val assistantIntent by lazy {
        Intent().setClassName(packageName, EditorsContract.ASSISTANT_CLASSNAME).takeIf { it.resolveActivity(packageManager) != null }
    }

    private val assistantFile get() = File(workDir, "assistant.txt")

    private val assistant = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == RESULT_CANCELED) toast(getString(Resources.string.editors_assistant_failed), long = true)
        if (result.resultCode == EditorsContract.RESULT_ASSISTANT_PAGE) {
            result.data?.getIntExtra(EditorsContract.KEY_ASSISTANT_PAGE, 0)?.takeIf { it > 0 }?.let { documentView.goToPage(it - 1) }
        }
        val text = if (result.resultCode == RESULT_OK) runCatching { assistantFile.readText() }.getOrNull() else null
        assistantFile.delete()
        if (text.isNullOrEmpty()) return@registerForActivityResult
        when (result.data?.getStringExtra(EditorsContract.KEY_ASSISTANT_RESULT)) {
            "SLIDES" -> if (editing && editorsType == EditorsType.PRESENTATION) edit { addOutline(text) } else createPresentation(text)
            "FORMULA" -> if (editing) edit { setFormula(text) }
            "HTML" -> if (editing) edit { paste("", html = text) }
            else -> if (editing) edit { paste(AssistantText.inPlaceOf(assistantSelection, text)) }
        }
    }

    private var assistantSelection = ""

    // About the selection, or the whole document without one. A spreadsheet has no pages to read:
    // there it's about the selected cells, or a formula in the active one
    // [action]: what it does at once; [about]: what new slides are about, instead of the document
    private fun showAssistant(action: AssistantAction? = null, about: String? = null) {
        val intent = assistantIntent ?: return
        lifecycleScope.launch {
            val selection = if (action?.isOfWhole == true) "" else pdfText?.selectedText()
                ?: withContext(EditorEngine.dispatcher) { document?.let { runCatching { it.copy().text }.getOrNull() } }.orEmpty()
            assistantSelection = selection
            val topic = about?.takeIf(::isTopic)?.trim().orEmpty()
            val text = if (about != null) (if (topic.isEmpty()) about.trim() else "") else selection.ifBlank { documentText() }.trim()
            val cells = if (!isSpreadsheet) null else withContext(EditorEngine.dispatcher) {
                document?.let { runCatching { SheetContext.of(it.formulaContext()) }.getOrNull() }
            }
            if (text.isEmpty() && topic.isEmpty() && (cells == null || action == AssistantAction.INSIGHTS)) {
                // A scanned PDF: its text is read from its pages first, and the AI is asked from there
                if (scannedPdf != null && ocrIntent != null) {
                    EditorDialog(this@BaseEditorActivity)
                        .setTitle(Resources.string.editors_assistant_scanned_title)
                        .setMessage(Resources.string.editors_assistant_scanned)
                        .setPositiveButton(Resources.string.editors_ocr_start) { _, _ -> showOcr() }
                        .setNegativeButton(android.R.string.cancel, null)
                        .show()
                    return@launch
                }
                toast(getString(if (isSpreadsheet) Resources.string.editors_assistant_select_cells else Resources.string.editors_assistant_no_text), long = true)
                return@launch
            }
            withContext(Dispatchers.IO) { assistantFile.writeText(text) }
            val asked = Intent(intent)
                .putExtra(EditorsContract.KEY_ASSISTANT_FILE, assistantFile.path)
                .putExtra(EditorsContract.KEY_ASSISTANT_IS_SELECTION, selection.isNotBlank())
                .putExtra(EditorsContract.KEY_ASSISTANT_CAN_INSERT, editing && !isPdfEditor)
                .putExtra(EditorsContract.KEY_ASSISTANT_KIND, assistantKind())
            if (action != null) asked.putExtra(EditorsContract.KEY_ASSISTANT_TASK, action.task)
            if (topic.isNotEmpty()) asked.putExtra(EditorsContract.KEY_ASSISTANT_PROMPT, topic)
            if (cells != null) asked.putExtra(EditorsContract.KEY_ASSISTANT_CELL, cells.cell)
                .putExtra(EditorsContract.KEY_ASSISTANT_CELLS, cells.words)
                .putExtra(EditorsContract.KEY_ASSISTANT_HAS_FORMULA, cells.formula.isNotEmpty())
            assistant.launch(asked)
        }
    }

    // A presentation of what the AI wrote about this document, beside it. The presentations' editor
    // makes it in the other process, as this one has the document open
    private fun createPresentation(outline: String) {
        val folder = File(workDir, "new-presentation").apply {
            deleteRecursively()
            mkdirs()
        }
        lifecycleScope.launch {
            val template = File(folder, "new.pptx")
            val isReady = withContext(Dispatchers.IO) {
                runCatching {
                    val name = FileUtils.getTemplates(this@BaseEditorActivity, resources.configuration.locales[0].language, ".pptx")
                    assets.open("templates/$name").use { input -> template.outputStream().use { input.copyTo(it) } }
                }.isSuccess
            }
            if (!isReady) return@launch toast(getString(Resources.string.editors_presentation_failed), long = true)
            val made = File(folder, "made.pptx")
            val maker = Intent(Intent.ACTION_VIEW, Uri.fromFile(template)).setClassName(packageName, EditorsContract.EDITOR_SLIDES)
                .putExtra(EditorsContract.KEY_CONVERT_TO, "pptx")
                .putExtra(EditorsContract.KEY_CONVERT_RESULT_FILE, made.path)
                .putExtra(EditorsContract.KEY_OUTLINE, outline)
            if (EditorWindows.choose(this@BaseEditorActivity, maker) !is EditorWindowLocks.Choice.Free) {
                return@launch toast(getString(Resources.string.editors_presentation_other), long = true)
            }
            toast(getString(Resources.string.editors_presentation_making))
            presentationMade = made
            presentationMaker.launch(maker)
        }
    }

    private var presentationMade: File? = null

    private val presentationMaker = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val made = presentationMade?.takeIf { result.resultCode == RESULT_OK && it.exists() }
        presentationMade = null
        if (made == null) toast(getString(Resources.string.editors_presentation_failed), long = true)
        else toast(deliverCopy(made, getString(Resources.string.editors_presentation_name, baseName) + ".pptx"), long = true)
    }

    // Text from photos and scanned PDFs (the app's OcrActivity), if the app has it
    private val ocrIntent by lazy {
        Intent().setClassName(packageName, EditorsContract.OCR_CLASSNAME).takeIf { it.resolveActivity(packageManager) != null }
    }

    private val ocrFile get() = File(workDir, "ocr.txt")

    private val ocr = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val text = if (result.resultCode == RESULT_OK) runCatching { ocrFile.readText() }.getOrNull() else null
        ocrFile.delete()
        if (!text.isNullOrEmpty() && editing) edit { paste(text) }
    }

    // The PDF as it was opened or last saved: what is drawn on it and not saved yet isn't read
    private val scannedPdf get() = OcrSource.pdf(viewed = pdfFile, edited = textFile, isPdfEditor = isPdfEditor)

    private val canInsertOcr get() = editing && document != null && !isSpreadsheet && !isPdfEditor

    // A PDF's text, read from the pictures of its pages; or, while writing, the text of a photo to insert
    private fun showOcr() {
        val intent = Intent(ocrIntent ?: return)
        val pdf = scannedPdf
        if (pdf != null) {
            intent.putExtra(EditorsContract.KEY_OCR_FILE, pdf.path)
        } else {
            ocrFile.delete()
            intent.putExtra(EditorsContract.KEY_OCR_RESULT_FILE, ocrFile.path)
        }
        ocr.launch(intent)
    }

    // A PDF that was opened with a password: the app's tool makes a copy without it
    private fun unlocking(): ((File) -> Unit)? {
        val password = if (drawingDocument != null) pdfPassword else if (isPdfEditor) documentPassword else ""
        if (password.isEmpty()) return null
        val tool = Intent().setClassName(packageName, EditorsContract.UNLOCK_CLASSNAME).putExtra(EditorsContract.KEY_UNLOCK_PASSWORD, password)
        return { file: File -> startActivity(tool.setData(Uri.fromFile(file))) }.takeIf { tool.resolveActivity(packageManager) != null }
    }

    // The app's tool for a copy of a PDF without its author's data, if it has it
    private fun cleaning(): ((File, Boolean) -> Unit)? {
        val tool = Intent().setClassName(packageName, EditorsContract.CLEAN_CLASSNAME)
        return { file: File, comments: Boolean ->
            startActivity(tool.setData(Uri.fromFile(file)).putExtra(EditorsContract.KEY_CLEAN_COMMENTS, comments))
        }.takeIf { tool.resolveActivity(packageManager) != null }
    }

    private suspend fun openForItsText(): PagedDocument? = textFile?.let { file ->
        withContext(EditorEngine.dispatcher) {
            (EditorEngine.openDrawingFile(this@BaseEditorActivity, file, documentPassword) as? DrawingFileResult.Opened)?.document
        }
    }

    // Page by page, so that a long document doesn't hold up the engine
    private fun assistantKind() = when {
        isSpreadsheet -> "CELLS"
        editorsType == EditorsType.PRESENTATION -> "SLIDES"
        document == null || isPdfEditor -> "PDF"
        else -> "TEXT"
    }

    private suspend fun documentText(): String {
        if (isSpreadsheet) return ""
        // The PDF editor has no text of its pages: it's read from the file, as it was opened
        val pdf = if (isPdfEditor) openForItsText() else null
        try {
            val pages = withContext(EditorEngine.dispatcher) { (pdf ?: document ?: drawingDocument)?.pageCount } ?: 0
            return AssistantText.join((0 until pages).map { page ->
                val blocks = if (pdf == null) textBlocks(page) else withContext(EditorEngine.dispatcher) { pdf.textBlocks(page) }
                blocks.map { it.text }
            })
        } finally {
            withContext(NonCancellable + EditorEngine.dispatcher) { pdf?.close() }
        }
    }

    // Screen readers: the text of a page
    private suspend fun textBlocks(page: Int): List<TextBlock> = withContext(EditorEngine.dispatcher) {
        (document ?: drawingDocument)?.let { runCatching { it.textBlocks(page) }.getOrNull() }.orEmpty()
    }

    // Plain text read with other options: the editor starts again on the file with them, and
    // gives the app its result (FLAG_ACTIVITY_FORWARD_RESULT) with what was saved before
    private fun reopenWith(text: TextOptions?) {
        val opened = document ?: return
        document = null
        lifecycleScope.launch {
            withContext(EditorEngine.dispatcher) { opened.close() }
            val restart = Intent(intent)
                .putExtra(EXTRA_TEXT_ENCODING, text?.encoding ?: -1)
                .putExtra(EXTRA_TEXT_DELIMITER, text?.delimiter ?: -1)
                .putExtra(EXTRA_REOPEN_SAVED, documentSaved)
                .putParcelableArrayListExtra(EXTRA_REOPEN_COPIES, ArrayList(savedCopies))
                .putExtra(EXTRA_REOPEN_EDITING, editing)
            // How this one was started would hand it the intent instead (single-top: the app; a new
            // task: other apps and shortcuts), and then it closes: only what lets it read the file
            restart.flags = (intent.flags and (Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)) or
                Intent.FLAG_ACTIVITY_FORWARD_RESULT
            startActivity(restart)
            finish()
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }
    }

    private fun copyToCache(uri: Uri): File {
        val name = contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        } ?: uri.lastPathSegment.orEmpty()
        // Its own folder: another document can be open meanwhile (opened from another app)
        val dir = IncomingFile.newFolder(File(workDir, "editor-input"))
        inputFolder = dir
        // The name is the other app's: without folders, it can't lead elsewhere
        val file = File(dir, IncomingFile.safeName(name))
        contentResolver.openInputStream(uri)?.use { input -> file.outputStream().use { input.copyTo(it) } }
        return file
    }

    private fun showPlaceholder(uri: Uri?) {
        setContentView(R.layout.activity_editor_placeholder)
        findViewById<TextView>(R.id.editorTitle).setText(getTitleRes())
        findViewById<TextView>(R.id.editorFile).text =
            uri?.lastPathSegment ?: getString(Resources.string.editors_server_document)

        if (uri != null && DocumentConverter.isAvailable) {
            findViewById<Button>(R.id.editorConvert).apply {
                visibility = View.VISIBLE
                setOnClickListener { convert(uri) }
            }
        }
    }

    /** Developer check of the native core for editors that don't exist yet: converts the document with x2t. */
    private fun convert(uri: Uri) {
        val button = findViewById<Button>(R.id.editorConvert)
        val status = findViewById<TextView>(R.id.editorConvertStatus)
        button.isEnabled = false
        status.setText(Resources.string.editors_converting)

        lifecycleScope.launch {
            val (result, duration) = withContext(Dispatchers.IO) {
                val source = copyToCache(uri)
                val target = File(source.parentFile, "Editor.bin")
                val start = SystemClock.elapsedRealtime()
                DocumentConverter.convertToEditorBin(this@BaseEditorActivity, source, target) to
                    SystemClock.elapsedRealtime() - start
            }
            button.isEnabled = true
            val output = result.output
            status.text = if (output == null) {
                getString(Resources.string.editors_convert_failed, result.code)
            } else {
                getString(Resources.string.editors_convert_success, duration, output.length() / 1024)
            }
        }
    }

    private fun getTitleRes(): Int = when (editorsType) {
        EditorsType.DOCS -> Resources.string.editors_type_docs
        EditorsType.CELLS -> Resources.string.editors_type_cells
        EditorsType.PRESENTATION -> Resources.string.editors_type_slides
        EditorsType.PDF -> Resources.string.editors_type_pdf
    }

    private companion object {
        // The key of its indicator (waitForEngine)
        const val ENGINE_WAIT = "engine"
        const val WATCH_EVERY_MS = 5_000L
        const val WATCH_PATIENCE_MS = 60_000L
        const val DRAWING_ASKED_MS = 100L
        // A page as long as a receipt's is compared by its upper part
        const val MOST_LOOK_HEIGHT_PX = 4 * PageLook.WIDTH_PX
        const val STATE_KEPT_MS = 500L
        const val TAG = "EditorViewer"

        val DARK_COLORS = mapOf(
            Resources.color.editors_document_background to Role.BACKGROUND,
            Resources.color.editors_bar to Role.SURFACE,
            Resources.color.editors_sheet_header to Role.SHEET_HEADER
        )
        const val VIEW_PREFERENCES = "editors_view"
        const val MOBILE_VIEW = "mobileView"
        const val PAGE_COLORS = "pageColors"
        const val ENGLISH_FUNCTIONS = "englishFunctions"

        // PDF's number for highlights among its annotations (PdfMarkup)
        const val PDF_HIGHLIGHT = 8
        const val KEEP_SCREEN_ON = "keepScreenOn"
        const val TEXT_SCALE = "mobileViewTextScale"
        const val MOBILE_VIEW_SETTLE_MS = 3000L
        private const val TEXT_BOX_WIDTH_MM = 200 * 25.4 / 72
        private const val SIGNATURE_MM = 50.0
        private const val TEXT_BOX_HEIGHT_MM = 85 * 25.4 / 72

        val ENGINE_EDITORS = setOf(EditorsType.DOCS, EditorsType.PRESENTATION, EditorsType.CELLS)
        const val LAYOUT_SLICE_MS = 30
        /** Editors that co-edit through a Document Server. */
        val CO_EDITORS = setOf(EditorsType.DOCS, EditorsType.PRESENTATION, EditorsType.CELLS, EditorsType.PDF)
        const val CO_TICK_MS = 100L
        const val CO_FLUSH_MS = 5000L
        const val FORMAT_PULSE = 1.25f
        const val ZOOM_STEP = 1.25f
        const val FORMAT_PULSE_MS = 150L
        const val SIDE_TOOLS_MS = 150L
        const val MEDIA_PREFIX = "media/"
        const val CO_TICK_BUDGET_MS = 20
        /** Formats the engine saves encrypted with a password (Office's and ODF). */
        val ENCRYPTABLE_FORMATS = setOf(
            "docx", "docm", "dotx", "dotm", "xlsx", "xlsm", "xltx", "xltm", "pptx", "pptm", "ppsx", "ppsm", "potx", "potm",
            "odt", "ott", "ods", "ots", "odp", "otp"
        )
        const val MAX_ERROR_CHARS = 2000
        const val SPELL_SLICE_MS = 30
        const val MAX_SUGGESTIONS = 3
        const val SPELLING_PREFERENCES = "lib.editors.spelling"
        const val KEY_SPELL_CHECK = "spell_check"
        // Opening plain text again with other options (reopenWith)
        const val EXTRA_TEXT_ENCODING = "lib.editors.gbase.TEXT_ENCODING"
        const val EXTRA_TEXT_DELIMITER = "lib.editors.gbase.TEXT_DELIMITER"
        const val EXTRA_REOPEN_SAVED = "lib.editors.gbase.REOPEN_SAVED"
        const val EXTRA_REOPEN_COPIES = "lib.editors.gbase.REOPEN_COPIES"
        const val EXTRA_REOPEN_EDITING = "lib.editors.gbase.REOPEN_EDITING"
        private val TEXT_TOOLS = listOf(R.id.toolBold, R.id.toolItalic, R.id.toolUnderline, R.id.toolAlignLeft, R.id.toolAlignCenter, R.id.toolAlignRight)
        // Toolbar buttons also when viewing
        private val FILLING_HIDDEN_TOOLS = listOf(
            R.id.toolInsert, R.id.toolFormat, R.id.toolBold, R.id.toolItalic,
            R.id.toolUnderline, R.id.toolAlignLeft, R.id.toolAlignCenter, R.id.toolAlignRight, R.id.toolAlignJustify
        )
        private val VIEWING_TOOLS = setOf(
            R.id.toolFile, R.id.toolShare, R.id.toolComments, R.id.toolSlideshow, R.id.toolEdit, R.id.toolPages, R.id.toolNavigation,
            R.id.toolSign, R.id.toolCoEditors
        )
        private const val PEN_HINT = "pen_hint"
        private const val RULER = "ruler"
        private const val PHONE_RIBBON = "phone_ribbon"
        // With less height the page needs it
        private const val VERTICAL_RULER_DP = 600
        const val UNSUPPORTED_FORMAT = -1
        const val WRITE_ERROR = -2
    }
}
