package lib.home

import java.io.File
import java.util.zip.ZipFile

// Of Office's and OpenDocument's packages. Windows' own formats (.wmf, .emf) can't be drawn here
private val PLACES = listOf("docProps/thumbnail.jpeg", "docProps/thumbnail.jpg", "docProps/thumbnail.png", "Thumbnails/thumbnail.png")

private const val MOST_BYTES = 8_000_000

/** The picture of its first page that another app saved in a document, if there is one. */
fun embeddedPicture(file: File): ByteArray? = runCatching {
    ZipFile(file).use { zip ->
        val entry = PLACES.firstNotNullOfOrNull { zip.getEntry(it) }?.takeIf { it.size in 1..MOST_BYTES }
        entry?.let { zip.getInputStream(it).use { input -> input.readBytes() } }
    }
}.getOrNull()
