package lib.editors.gbase.ui.activities

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import java.io.File
import kotlin.math.ceil

/** Pictures to put on PDFs: stamps with a frame, marks for forms and short texts, with nothing behind them. */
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
    }
}
