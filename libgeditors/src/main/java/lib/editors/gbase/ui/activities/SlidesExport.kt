package lib.editors.gbase.ui.activities

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.Log
import android.view.View
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.Toast
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import lib.editors.base.engine.EditorDocument
import lib.editors.base.engine.EditorEngine
import lib.editors.base.engine.SlideInfo
import lib.editors.gbase.show.NotesPages
import lib.editors.resources.R as Resources

/**
 * The slides of a presentation in other files: as pictures (the one shown, or all), and as a PDF
 * with each slide's notes below it. Saved next to the presentation or shared.
 */
internal class SlidesExport(
    private val activity: Activity,
    private val scope: CoroutineScope,
    private val document: () -> EditorDocument?,
    /** The slide at the given size in pixels. */
    private val render: suspend (slide: Int, width: Int, height: Int) -> Bitmap?,
    private val slideAspect: () -> Float,
    private val currentSlide: () -> Int,
    private val baseName: () -> String,
    /** Runs what follows once what is being typed is in the document. */
    private val whenComplete: (() -> Unit) -> Unit,
    /** Puts a copy next to the document; returns a message for the user. */
    private val deliver: (file: File, name: String) -> String,
    private val share: (files: List<File>, type: String) -> Unit,
    private val cache: File
) {

    fun choosePictures() {
        val one = RadioButton(activity).apply {
            id = View.generateViewId()
            text = activity.getString(Resources.string.editors_slides_slide, currentSlide() + 1)
        }
        val all = RadioButton(activity).apply {
            id = View.generateViewId()
            setText(Resources.string.editors_slides_all)
        }
        val padding = (20 * activity.resources.displayMetrics.density).toInt()
        val group = RadioGroup(activity).apply {
            setPaddingRelative(padding, 0, padding, 0)
            addView(one)
            addView(all)
            check(one.id)
        }
        EditorDialog(activity)
            .setTitle(Resources.string.editors_slides_pictures)
            .setView(group)
            .setPositiveButton(Resources.string.editors_file_share) { _, _ -> pictures(all.isChecked, isShared = true) }
            .setNeutralButton(Resources.string.editors_save) { _, _ -> pictures(all.isChecked, isShared = false) }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun pictures(all: Boolean, isShared: Boolean) = export { slides, folder ->
        val chosen = if (all) slides.indices.toList() else listOf(currentSlide())
        val files = chosen.map { slide ->
            val picture = render(slide, PICTURE_WIDTH, (PICTURE_WIDTH / slideAspect()).toInt()) ?: error("slide $slide")
            withContext(Dispatchers.IO) {
                File(folder, "${baseName()} %02d.png".format(slide + 1)).also { file -> file.outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) } }
            }
        }
        when {
            isShared -> share(files, "image/png")
            files.size == 1 -> toast(deliver(files[0], files[0].name))
            // Together next to the document, as many would hide it
            else -> toast(deliver(withContext(Dispatchers.IO) { zip(files, File(folder, "slides.zip")) }, "${baseName()}.zip"))
        }
    }

    /** A PDF of the slides with their notes, next to the presentation. */
    fun notes() = export { slides, folder ->
        val pages = NotesPages(slideAspect().toDouble())
        val pdf = PdfDocument()
        try {
            slides.forEachIndexed { index, slide ->
                if (slide.hidden) return@forEachIndexed
                val picture = render(index, NOTES_WIDTH, (NOTES_WIDTH / slideAspect()).toInt()) ?: error("slide $index")
                withContext(Dispatchers.Default) { addPages(pdf, pages, picture, slide.notes, index + 1) }
            }
            val file = File(folder, "notes.pdf")
            withContext(Dispatchers.IO) { file.outputStream().use { pdf.writeTo(it) } }
            val name = activity.getString(Resources.string.editors_slides_notes_name, baseName())
            toast(deliver(file, "$name.pdf"))
        } finally {
            pdf.close()
        }
    }

    private fun addPages(pdf: PdfDocument, pages: NotesPages, picture: Bitmap, notes: String, number: Int) {
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 12f
        }
        val text = StaticLayout.Builder.obtain(notes, 0, notes.length, paint, pages.textWidth).setAlignment(Layout.Alignment.ALIGN_NORMAL).setLineSpacing(2f, 1f).build()
        val lines = pages.split(if (notes.isBlank()) emptyList() else List(text.lineCount) { text.getLineBottom(it) })
        lines.forEachIndexed { part, range ->
            val page = pdf.startPage(PdfDocument.PageInfo.Builder(pages.width, pages.height, pdf.pages.size + 1).create())
            val canvas = page.canvas
            if (part == 0) {
                val frame = ((pages.width - pages.slideWidth) / 2f).let { left -> RectF(left, pages.margin.toFloat(), left + pages.slideWidth, (pages.margin + pages.slideHeight).toFloat()) }
                canvas.drawBitmap(picture, null, frame, Paint(Paint.FILTER_BITMAP_FLAG))
                canvas.drawRect(frame, Paint().apply { style = Paint.Style.STROKE; color = Color.GRAY; strokeWidth = 0.5f })
            }
            canvas.drawText("%d".format(number), (pages.width - pages.margin).toFloat(), (pages.height - pages.margin / 2).toFloat(), TextPaint(paint).apply { textAlign = Paint.Align.RIGHT; textSize = 10f })
            if (!range.isEmpty()) {
                val top = text.getLineTop(range.first)
                canvas.translate(pages.margin.toFloat(), (if (part == 0) pages.notesTop else pages.margin).toFloat())
                canvas.clipRect(0, 0, pages.textWidth, text.getLineBottom(range.last) - top)
                canvas.translate(0f, -top.toFloat())
                text.draw(canvas)
            }
            pdf.finishPage(page)
        }
    }

    private fun zip(files: List<File>, target: File) = target.also {
        ZipOutputStream(it.outputStream().buffered()).use { zip ->
            // Pictures don't get smaller
            zip.setLevel(0)
            for (file in files) {
                zip.putNextEntry(ZipEntry(file.name))
                file.inputStream().use { input -> input.copyTo(zip) }
                zip.closeEntry()
            }
        }
    }

    // The slides as they are now, and a new folder for what is made of them
    private fun export(make: suspend (slides: List<SlideInfo>, folder: File) -> Unit) = whenComplete {
        val document = document() ?: return@whenComplete
        toast(activity.getString(Resources.string.editors_file_exporting))
        scope.launch {
            runCatching {
                val slides = withContext(EditorEngine.dispatcher) { document.slides() }
                val folder = File(cache, "editor-slides")
                withContext(Dispatchers.IO) {
                    folder.deleteRecursively()
                    folder.mkdirs()
                }
                make(slides, folder)
            }.onFailure {
                Log.w("EditorViewer", "can't export the slides", it)
                toast(activity.getString(Resources.string.editors_slides_export_failed))
            }
        }
    }

    private fun toast(text: String) = Toast.makeText(activity, text, Toast.LENGTH_LONG).show()

    private companion object {
        const val PICTURE_WIDTH = 1920
        const val NOTES_WIDTH = 1400
    }
}
