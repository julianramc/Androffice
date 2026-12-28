package lib.home.ui

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.widget.ImageView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import lib.home.R
import lib.home.engine.CoverPictures

/** Documents' covers in the lists that aren't Compose's, whose views are used again and again. */
object CoverViews {

    private class Shown(val address: String, val loading: Job)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    /** The first page of the document at the [address], or the [icon] until it's there or if there is none. */
    fun show(view: ImageView, address: String, name: String, icon: Int) {
        val before = view.getTag(R.id.home_cover) as? Shown
        // The same document again: its picture stays until a newer one is there
        if (before?.address != address) clear(view, icon)
        before?.loading?.cancel()
        view.setTag(R.id.home_cover, Shown(address, scope.launch {
            CoverPictures.get(view.context).of(address, name)?.let { view.setImageDrawable(CoverDrawable(it, view.resources.displayMetrics.density)) }
        }))
    }

    /** The view is for something else now. */
    fun clear(view: ImageView, icon: Int? = null) {
        (view.getTag(R.id.home_cover) as? Shown)?.loading?.cancel()
        view.setTag(R.id.home_cover, null)
        icon?.let(view::setImageResource)
    }
}

/** A page with a thin edge, so that it's seen on any background, as large as fits in its middle. */
private class CoverDrawable(private val page: Bitmap, density: Float) : Drawable() {

    private val radius = 4 * density
    private val area = RectF()
    private val paper = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = density
        color = 0x33808080
    }

    override fun onBoundsChange(bounds: android.graphics.Rect) {
        val room = edge.strokeWidth / 2
        val scale = minOf((bounds.width() - 2 * room) / page.width, (bounds.height() - 2 * room) / page.height)
        val width = page.width * scale
        val height = page.height * scale
        area.set(bounds.exactCenterX() - width / 2, bounds.exactCenterY() - height / 2, bounds.exactCenterX() + width / 2, bounds.exactCenterY() + height / 2)
        paper.shader = BitmapShader(page, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
            setLocalMatrix(Matrix().apply {
                setScale(scale, scale)
                postTranslate(area.left, area.top)
            })
        }
    }

    override fun draw(canvas: Canvas) {
        canvas.drawRoundRect(area, radius, radius, paper)
        canvas.drawRoundRect(area, radius, radius, edge)
    }

    // The view gives the size
    override fun getIntrinsicWidth() = -1
    override fun getIntrinsicHeight() = -1

    override fun setAlpha(alpha: Int) {
        paper.alpha = alpha
    }

    override fun setColorFilter(filter: ColorFilter?) {
        paper.colorFilter = filter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}
