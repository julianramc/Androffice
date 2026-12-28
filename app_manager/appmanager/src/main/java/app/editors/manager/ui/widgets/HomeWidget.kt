package app.editors.manager.ui.widgets

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.view.View
import android.widget.RemoteViews
import app.editors.manager.R
import app.editors.manager.app.appComponent
import app.editors.manager.managers.tools.HomeDocuments
import app.editors.manager.ui.activities.main.MainActivity
import app.editors.manager.ui.fragments.main.DocsOnDeviceFragment
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import lib.home.DocumentKind
import lib.home.engine.CoverPictures
import lib.home.ui.TemplatesActivity
import lib.home.ui.WorkItem
import lib.ocr.scan.ui.ScanActivity
import lib.toolkit.base.managers.tools.LocalContentTools
import lib.toolkit.base.managers.utils.ContentResolverUtils
import lib.toolkit.base.managers.utils.EditorsContract
import java.io.File

/**
 * On the phone's home screen: scanning, a new document or spreadsheet, the templates, and the
 * documents to go on with. With a passcode in the app it doesn't show any document.
 */
class HomeWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = show(context, ids, goAsync())

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) =
        show(context, intArrayOf(id), goAsync())

    companion object {
        private const val TAG = "HomeWidget"
        // A broadcast has to end in ten seconds
        private const val LONGEST_MS = 8_000L
        private const val COVER_WIDTH = 180
        private const val DOCUMENTS_FROM_DP = 120

        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

        private class Place(val item: Int, val picture: Int, val name: Int)

        private val PLACES = listOf(
            Place(R.id.widget_document_1, R.id.widget_picture_1, R.id.widget_name_1),
            Place(R.id.widget_document_2, R.id.widget_picture_2, R.id.widget_name_2),
            Place(R.id.widget_document_3, R.id.widget_picture_3, R.id.widget_name_3),
            Place(R.id.widget_document_4, R.id.widget_picture_4, R.id.widget_name_4)
        )

        /** Shows the documents as they are now, where the widget is. */
        fun update(context: Context) {
            val app = context.applicationContext
            val ids = AppWidgetManager.getInstance(app)?.getAppWidgetIds(ComponentName(app, HomeWidget::class.java)) ?: return
            if (ids.isNotEmpty()) show(app, ids, null)
        }

        private fun show(context: Context, ids: IntArray, pending: PendingResult?) {
            val app = context.applicationContext
            scope.launch {
                try {
                    withTimeoutOrNull(LONGEST_MS) {
                        val manager = AppWidgetManager.getInstance(app)
                        val documents = if (app.appComponent.preference.passcodeLock.enabled) emptyList()
                        else HomeDocuments(app, app.appComponent.recentDataSource).read().documents.take(PLACES.size)
                        val covers = documents.map { it to CoverPictures.get(app).of(it.address, it.name)?.let(::small) }
                        for (id in ids) {
                            val height = manager.getAppWidgetOptions(id).getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, DOCUMENTS_FROM_DP)
                            manager.updateAppWidget(id, views(app, covers.takeIf { height >= DOCUMENTS_FROM_DP }.orEmpty()))
                        }
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "can't show the widget", e)
                } finally {
                    pending?.finish()
                }
            }
        }

        private fun views(context: Context, documents: List<Pair<WorkItem, Bitmap?>>) = RemoteViews(context.packageName, R.layout.widget_home).apply {
            setOnClickPendingIntent(R.id.widget_scan, start(context, 1, Intent(context, ScanActivity::class.java).putExtra(ScanActivity.EXTRA_CAMERA, true)))
            setOnClickPendingIntent(R.id.widget_document, start(context, 2, new(context, LocalContentTools.DOCX_EXTENSION)))
            setOnClickPendingIntent(R.id.widget_sheet, start(context, 3, new(context, LocalContentTools.XLSX_EXTENSION)))
            setOnClickPendingIntent(R.id.widget_templates, start(context, 4, Intent(context, TemplatesActivity::class.java)))
            setViewVisibility(R.id.widget_documents, if (documents.isEmpty()) View.GONE else View.VISIBLE)
            PLACES.forEachIndexed { i, place ->
                val (document, cover) = documents.getOrNull(i) ?: return@forEachIndexed setViewVisibility(place.item, View.INVISIBLE)
                setViewVisibility(place.item, View.VISIBLE)
                if (cover != null) setImageViewBitmap(place.picture, cover) else setImageViewResource(place.picture, picture(document.name))
                setTextViewText(place.name, document.name.substringBeforeLast('.').ifEmpty { document.name })
                setContentDescription(place.item, document.name)
                setOnClickPendingIntent(place.item, start(context, 10 + i, open(context, document)))
            }
        }

        private fun new(context: Context, extension: String) = Intent(context, MainActivity::class.java)
            .setAction(Intent.ACTION_VIEW).putExtra(DocsOnDeviceFragment.KEY_SHORTCUT, extension)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK)

        private fun open(context: Context, document: WorkItem): Intent {
            val uri = if (document.address.startsWith("/")) ContentResolverUtils.getFileUri(context, File(document.address)) else Uri.parse(document.address)
            return Intent(Intent.ACTION_VIEW).setData(uri).setClassName(context.packageName, EditorsContract.INCOMING_CLASSNAME)
        }

        private fun start(context: Context, code: Int, intent: Intent) = PendingIntent.getActivity(
            context, code, intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        private fun picture(name: String) = when (DocumentKind.of(name)) {
            DocumentKind.CELLS -> R.drawable.ic_type_spreadsheet_row
            DocumentKind.SLIDES -> R.drawable.ic_type_presentation_row
            DocumentKind.PDF -> R.drawable.ic_type_pdf_row
            else -> R.drawable.ic_type_document_row
        }

        // The system takes little for each widget
        private fun small(cover: Bitmap): Bitmap {
            val height = minOf(cover.height * COVER_WIDTH / cover.width, COVER_WIDTH * 5 / 4)
            val used = minOf(cover.height, cover.width * height / COVER_WIDTH).coerceAtLeast(1)
            return Bitmap.createScaledBitmap(Bitmap.createBitmap(cover, 0, 0, cover.width, used), COVER_WIDTH, height.coerceAtLeast(1), true)
        }
    }
}
