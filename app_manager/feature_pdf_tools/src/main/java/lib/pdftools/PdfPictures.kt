package lib.pdftools

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.ExifInterface
import com.tom_roush.pdfbox.cos.COSDictionary
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDResources
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDColorSpace
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDDeviceGray
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDDeviceRGB
import com.tom_roush.pdfbox.pdmodel.graphics.form.PDFormXObject
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.util.Collections
import java.util.IdentityHashMap
import kotlin.math.roundToInt

/** The pictures in a PDF, with as many pixels as a [Quality] asks for. */
internal object PdfPictures {

    // The longest side of the paper a picture gets, and the most pixels to have in memory at once
    private const val PAPER = 842f
    private const val MAX_PIXELS = 40_000_000L
    private const val MAX_LOSSLESS_PIXELS = 12_000_000L
    // Kept as they are: black and white scans, and those of other kinds than Android reads
    private val NOT_SAMPLES = setOf(COSName.DCT_DECODE, COSName.JPX_DECODE, COSName.CCITTFAX_DECODE, COSName.JBIG2_DECODE)
    private val PLAIN_COLORS = setOf("DeviceGray", "DeviceRGB", "CalGray", "CalRGB", "ICCBased")

    /** The picture in the [file], for the [document]. */
    fun of(document: PDDocument, file: File, quality: Quality): PDImageXObject {
        if (quality == Quality.ORIGINAL) {
            val jpeg = JpegFile.of(file.readBytes())
            if (jpeg != null && jpeg.components != 4) return PDImageXObject(
                document, ByteArrayInputStream(jpeg.clean), COSName.DCT_DECODE, jpeg.width, jpeg.height, 8,
                if (jpeg.components == 1) PDDeviceGray.INSTANCE else PDDeviceRGB.INSTANCE
            )
        }
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, options)
        val longest = maxOf(options.outWidth, options.outHeight)
        if (longest <= 0) throw IOException("Not a picture")
        val size = options.outWidth.toLong() * options.outHeight
        val isLossless = quality == Quality.ORIGINAL && options.outMimeType == "image/png" && size <= MAX_LOSSLESS_PIXELS
        options.inJustDecodeBounds = false
        options.inSampleSize = Quality.sample(longest, quality.maxPixels(PAPER))
        while (size / options.inSampleSize / options.inSampleSize > MAX_PIXELS) options.inSampleSize *= 2
        val bitmap = fit(BitmapFactory.decodeFile(file.path, options) ?: throw IOException("Not a picture"), quality.maxPixels(PAPER))
        try {
            return if (isLossless) LosslessFactory.createFromImage(document, bitmap) else JPEGFactory.createFromImage(document, bitmap, quality.jpeg)
        } finally {
            bitmap.recycle()
        }
    }

    /** How much the picture has to be turned to the right to stand as it was taken: cameras only note it. */
    fun degrees(file: File): Int = runCatching {
        when (ExifInterface(file.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, 0)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90
            ExifInterface.ORIENTATION_ROTATE_180 -> 180
            ExifInterface.ORIENTATION_ROTATE_270 -> 270
            else -> 0
        }
    }.getOrDefault(0)

    /** Makes the pictures of the [document] smaller where that is worth it. */
    fun shrink(document: PDDocument, quality: Quality) {
        if (quality == Quality.ORIGINAL) return
        // One picture can be on many pages
        val seen = Collections.newSetFromMap(IdentityHashMap<COSDictionary, Boolean>())
        for (page in document.pages) {
            val paper = page.cropBox.let { maxOf(it.width, it.height) }
            page.resources?.let { shrink(it, paper, quality, seen) }
        }
    }

    private fun shrink(resources: PDResources, paper: Float, quality: Quality, seen: MutableSet<COSDictionary>) {
        for (name in resources.xObjectNames) {
            // What can't be read stays as it is
            val found = runCatching { resources.getXObject(name) }.getOrNull() ?: continue
            if (!seen.add(found.cosObject)) continue
            when (found) {
                is PDImageXObject -> runCatching { shrink(found, paper, quality) }
                is PDFormXObject -> found.resources?.let { shrink(it, paper, quality, seen) }
            }
        }
    }

    private fun shrink(image: PDImageXObject, paper: Float, quality: Quality) {
        val stream = image.cosObject
        val before = stream.length
        if (image.isStencil || image.bitsPerComponent != 8 || image.colorKeyMask != null || image.decode != null) return
        // A mask of the same size, which it would no longer fit
        if (image.softMask?.cosObject?.containsKey(COSName.MATTE) == true) return
        if (!quality.isTooMuch(image.width, image.height, before, paper)) return
        val colors = image.colorSpace
        if (colors.name !in PLAIN_COLORS || colors.numberOfComponents !in setOf(1, 3)) return
        val max = quality.maxPixels(paper)
        val bitmap = fit(read(image, colors, Quality.sample(maxOf(image.width, image.height), max)) ?: return, max)
        val jpeg = ByteArrayOutputStream()
        val width = bitmap.width
        val height = bitmap.height
        bitmap.compress(Bitmap.CompressFormat.JPEG, (quality.jpeg * 100).roundToInt(), jpeg)
        bitmap.recycle()
        if (!Quality.isWorthIt(before, jpeg.size().toLong())) return
        stream.createRawOutputStream().use(jpeg::writeTo)
        stream.setItem(COSName.FILTER, COSName.DCT_DECODE)
        stream.removeItem(COSName.DECODE_PARMS)
        stream.setInt(COSName.WIDTH, width)
        stream.setInt(COSName.HEIGHT, height)
        // Android writes grays as colors too
        if (colors.numberOfComponents == 1) stream.setItem(COSName.COLORSPACE, COSName.DEVICERGB)
    }

    private fun read(image: PDImageXObject, colors: PDColorSpace, sample: Int): Bitmap? {
        val filters = image.stream.filters.orEmpty()
        if (filters == listOf(COSName.DCT_DECODE)) {
            val bytes = image.cosObject.createRawInputStream().use { it.readBytes() }
            if (JpegFile.of(bytes)?.components != colors.numberOfComponents) return null
            return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
        }
        if (filters.any { it in NOT_SAMPLES }) return null
        val pixels = image.createInputStream().use { Pixels.read(it.buffered(), image.width, image.height, colors.numberOfComponents, sample) }
        return Bitmap.createBitmap(pixels.colors, pixels.width, pixels.height, Bitmap.Config.ARGB_8888)
    }

    private fun fit(bitmap: Bitmap, max: Int): Bitmap {
        val longest = maxOf(bitmap.width, bitmap.height)
        if (longest <= max) return bitmap
        val scale = max.toFloat() / longest
        val width = (bitmap.width * scale).roundToInt().coerceAtLeast(1)
        val height = (bitmap.height * scale).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, width, height, true).also { if (it !== bitmap) bitmap.recycle() }
    }
}
