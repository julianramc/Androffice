package lib.editors.gbase.ui.activities

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import java.io.File
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/** Pictures to put on PDFs: stamps with a frame, dynamic official stamps, watermarks, Bates/page numbers and marks. */
internal class Stamps(context: Context) {

    enum class Sign { CHECK, CROSS, DOT }

    private val preferences = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)

    /** What was written last as a name, to offer it again. */
    var lastName: String
        get() = preferences.getString(NAME, "").orEmpty()
        set(value) = preferences.edit().putString(NAME, value).apply()

    fun stamp(text: String, color: Int, folder: File): File {
        val paint = letters(color, LETTERS).apply {
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            letterSpacing = 0.06f
        }
        val words = text.uppercase()
        val width = ceil(paint.measureText(words)).toInt() + 2 * SIDE
        val height = (LETTERS * 1.75f).toInt()
        return draw(width, height, folder) { canvas ->
            val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = LINE
                this.color = color
            }
            val half = LINE / 2
            canvas.drawRoundRect(half, half, width - half, height - half, CORNER, CORNER, line)
            canvas.drawText(words, SIDE.toFloat(), baseline(paint, height), paint)
        }
    }

    /** Official two-line Adobe-style stamp with bold title and author/date subtitle. */
    fun dynamicStamp(title: String, subtitle: String, color: Int, folder: File): File {
        if (subtitle.isBlank()) return stamp(title, color, folder)
        val headPaint = letters(color, LETTERS * 0.86f).apply {
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            letterSpacing = 0.05f
        }
        val subPaint = letters(color, LETTERS * 0.42f).apply {
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val head = title.uppercase()
        val contentWidth = max(ceil(headPaint.measureText(head)).toInt(), ceil(subPaint.measureText(subtitle)).toInt())
        val width = contentWidth + 2 * SIDE
        val height = (LETTERS * 2.25f).toInt()
        return draw(width, height, folder) { canvas ->
            val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                this.color = (color and 0x00FFFFFF) or 0x14000000
            }
            val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = LINE
                this.color = color
            }
            val half = LINE / 2
            canvas.drawRoundRect(half, half, width - half, height - half, CORNER, CORNER, fill)
            canvas.drawRoundRect(half, half, width - half, height - half, CORNER, CORNER, line)
            val dividerY = height * 0.60f
            val thin = Paint(line).apply { strokeWidth = LINE * 0.4f; alpha = 150 }
            canvas.drawLine(SIDE * 0.6f, dividerY, width - SIDE * 0.6f, dividerY, thin)
            val headX = (width - headPaint.measureText(head)) / 2f
            val subX = (width - subPaint.measureText(subtitle)) / 2f
            canvas.drawText(head, headX, dividerY * 0.54f - (headPaint.ascent() + headPaint.descent()) / 2f, headPaint)
            canvas.drawText(subtitle, subX, dividerY + (height - dividerY) * 0.5f - (subPaint.ascent() + subPaint.descent()) / 2f, subPaint)
        }
    }

    /** High-resolution translucent watermark PNG (diagonal or horizontal) and its width/height aspect ratio. */
    fun watermark(text: String, color: Int, diagonal: Boolean, opacityPercent: Int, folder: File): Pair<File, Double> {
        val alpha = ((opacityPercent.coerceIn(8, 70) / 100f) * 255).toInt()
        val paint = letters((color and 0x00FFFFFF) or (alpha shl 24), LETTERS * 1.45f).apply {
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            letterSpacing = 0.08f
        }
        val clean = text.trim().uppercase().ifEmpty { "CONFIDENTIAL" }
        val textW = ceil(paint.measureText(clean)).toInt().coerceAtLeast(40) + 48
        val textH = (LETTERS * 2.1f).toInt()
        if (!diagonal) {
            val file = draw(textW, textH, folder) { canvas ->
                canvas.drawText(clean, (textW - paint.measureText(clean)) / 2f, baseline(paint, textH), paint)
            }
            return file to textW.toDouble() / textH
        }
        val radians = Math.toRadians(32.0)
        val rotW = ceil(textW * abs(cos(radians)) + textH * abs(sin(radians))).toInt().coerceAtLeast(64)
        val rotH = ceil(textW * abs(sin(radians)) + textH * abs(cos(radians))).toInt().coerceAtLeast(64)
        val file = draw(rotW, rotH, folder) { canvas ->
            canvas.save()
            canvas.translate(rotW / 2f, rotH / 2f)
            canvas.rotate(-32f)
            canvas.drawText(clean, -paint.measureText(clean) / 2f, -(paint.ascent() + paint.descent()) / 2f, paint)
            canvas.restore()
        }
        return file to rotW.toDouble() / rotH
    }

    /** Crisp Bates or page number stamp and its width/height aspect ratio. */
    fun pageNumber(text: String, folder: File): Pair<File, Double> {
        val paint = letters(PAGE_NUMBER_COLOR, LETTERS * 0.68f).apply {
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }
        val width = (ceil(paint.measureText(text)).toInt() + 24).coerceAtLeast(24)
        val height = (LETTERS * 0.95f).toInt()
        val file = draw(width, height, folder) { canvas ->
            canvas.drawText(text, 12f, baseline(paint, height), paint)
        }
        return file to width.toDouble() / height
    }

    fun sign(sign: Sign, folder: File): File = draw(SIGN, SIGN, folder) { canvas ->
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = INK
            strokeWidth = SIGN * 0.13f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        fun at(part: Float) = SIGN * part
        when (sign) {
            Sign.CHECK -> canvas.drawLines(floatArrayOf(at(0.14f), at(0.55f), at(0.4f), at(0.82f), at(0.4f), at(0.82f), at(0.88f), at(0.18f)), paint)
            Sign.CROSS -> canvas.drawLines(floatArrayOf(at(0.17f), at(0.17f), at(0.83f), at(0.83f), at(0.83f), at(0.17f), at(0.17f), at(0.83f)), paint)
            Sign.DOT -> canvas.drawCircle(at(0.5f), at(0.5f), at(0.3f), paint)
        }
    }

    /** The picture and how many times as wide as high it is. */
    fun text(text: String, folder: File): Pair<File, Double> {
        val paint = letters(INK, LETTERS)
        val width = ceil(paint.measureText(text)).toInt().coerceAtLeast(1)
        val height = (LETTERS * 1.3f).toInt()
        return draw(width, height, folder) { it.drawText(text, 0f, baseline(paint, height), paint) } to width.toDouble() / height
    }

    private fun letters(color: Int, size: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        textSize = size
    }

    private fun baseline(paint: Paint, height: Int) = height / 2f - (paint.ascent() + paint.descent()) / 2

    private fun draw(width: Int, height: Int, folder: File, onCanvas: (Canvas) -> Unit): File {
        val picture = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        picture.eraseColor(Color.TRANSPARENT)
        onCanvas(Canvas(picture))
        folder.mkdirs()
        return File(folder, "stamp-${System.nanoTime()}.png").also { file -> file.outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) } }
    }

    private companion object {
        const val PREFERENCES = "lib.editors.stamps"
        const val NAME = "name"
        const val LETTERS = 96f
        const val SIDE = 56
        const val LINE = 10f
        const val CORNER = 22f
        const val SIGN = 160
        val INK = 0xFF1A237E.toInt()
        val PAGE_NUMBER_COLOR = 0xFF263238.toInt()
    }
}
