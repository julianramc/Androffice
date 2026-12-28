package lib.editors.gbase.ui.activities

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import lib.editors.base.engine.EditorDocument
import lib.editors.base.engine.EditorEngine
import lib.editors.base.engine.EditorState
import lib.editors.base.engine.PictureCrop
import lib.editors.gbase.tools.CropBox
import lib.editors.gbase.ui.views.CropView
import lib.editors.resources.R as Resources

/** The part of the selected picture that shows, chosen on the whole one. What doesn't show stays in the file. */
internal class CropPanel(
    context: Context,
    private val scope: CoroutineScope,
    private val document: () -> EditorDocument?,
    private val panels: PanelHost,
    private val edit: (EditorDocument.() -> EditorState) -> Unit
) : PanelBuilder<Double?>(context) {

    fun show(onBack: (() -> Unit)? = null) {
        val document = document() ?: return
        scope.launch {
            val found = withContext(EditorEngine.dispatcher) {
                runCatching { document.crop()?.let { it to File(document.imagesDirectory(), it.image) } }.getOrNull()
            }
            val picture = found?.let { (_, file) -> withContext(Dispatchers.IO) { read(file) } }
            if (found == null || picture == null) Toast.makeText(context, Resources.string.editors_crop_failed, Toast.LENGTH_SHORT).show()
            else show(found.first, picture, onBack)
        }
    }

    // As large as the panel needs it
    private fun read(file: File): Bitmap? {
        val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, size)
        if (size.outWidth <= 0 || size.outHeight <= 0) return null
        var sample = 1
        while (size.outWidth / (sample * 2) >= MAX_PIXELS || size.outHeight / (sample * 2) >= MAX_PIXELS) sample *= 2
        return BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })
    }

    private fun show(crop: PictureCrop, picture: Bitmap, onBack: (() -> Unit)?) {
        updaters.clear()
        lateinit var panel: PanelHost.Panel
        // A picture can be stretched: the shapes are for how it is seen
        val ratio = crop.widthMm / (crop.right - crop.left) / (crop.heightMm / (crop.bottom - crop.top))
        val now = CropBox(crop.left, crop.top, crop.right, crop.bottom, ratio)
        val view = CropView(context, picture, now).apply { contentDescription = context.getString(Resources.string.editors_crop_area) }
        val content = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPaddingRelative(dp(16), 0, dp(16), dp(24))
            addView(TextView(context).apply { setText(Resources.string.editors_crop_help) })
            addView(view, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            scrollRow {
                fun shape(name: String, value: Double?) = choice(name, { it == value }) {
                    view.ratio = value
                    updaters.forEach { it(value) }
                }
                shape(context.getString(Resources.string.editors_crop_free), null)
                shape(context.getString(Resources.string.editors_crop_original), now.ratio)
                shape(context.getString(Resources.string.editors_crop_square), 1.0)
                for ((name, value) in SHAPES) shape(name, value)
            }
            mainButton(Resources.string.editors_apply) {
                val box = view.box
                panel.dismiss()
                edit { setCrop(box.left, box.top, box.right, box.bottom) }
            }
            if (!now.isWhole) button(context.getString(Resources.string.editors_crop_whole)) {
                panel.dismiss()
                edit { setCrop(0.0, 0.0, 1.0, 1.0) }
            }
        }
        panel = panels.show(context.getString(Resources.string.editors_crop), content, onBack) {}
        updaters.forEach { it(null) }
    }

    private companion object {
        const val MAX_PIXELS = 1600
        val SHAPES = listOf("4:3" to 4.0 / 3, "3:4" to 3.0 / 4, "16:9" to 16.0 / 9, "9:16" to 9.0 / 16)
    }
}
