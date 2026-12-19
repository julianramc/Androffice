package lib.search.engine

import android.content.Context
import android.os.Build
import android.os.Environment
import lib.ocr.OfflineText
import lib.search.FileOnDevice
import lib.search.IndexPlan
import lib.search.Kind
import lib.search.OfficeText
import lib.search.Stamp
import lib.toolkit.base.managers.tools.LocalContentTools
import java.io.File
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

/** The documents on the device that can be searched, and their text. */
internal class DocumentFiles(private val context: Context) {

    /** The app's folder; all the shared storage if the app may use it. */
    fun roots(): List<File> {
        val app = File(LocalContentTools.getDir(context))
        val shared = Environment.getExternalStorageDirectory()
        val mayReadAll = Build.VERSION.SDK_INT < Build.VERSION_CODES.R || Environment.isExternalStorageManager()
        return if (mayReadAll && shared.canRead()) listOf(shared, app).distinctBy { it.canonicalPath }.filterNot { root ->
            // The app's folder is inside the shared storage
            root != shared && root.canonicalPath.startsWith(shared.canonicalPath + File.separator)
        } else listOf(app)
    }

    // Photos are only read from documents' folders: not the camera's thousands
    private val pictureFolders by lazy {
        listOfNotNull(
            File(LocalContentTools.getDir(context)),
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS),
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        ).map { it.canonicalPath + File.separator }
    }

    /** The files that can be searched under [roots]; photos too with [readScans]. */
    fun list(roots: List<File>, readScans: Boolean): List<FileOnDevice> {
        val result = mutableListOf<FileOnDevice>()
        fun walk(folder: File, depth: Int) {
            if (depth > MAX_DEPTH) return
            val children = folder.listFiles() ?: return
            for (child in children) {
                if (child.isDirectory) {
                    if (IndexPlan.entersFolder(child.name)) walk(child, depth + 1)
                    continue
                }
                val kind = Kind.of(child.name) ?: continue
                if (child.length() > MAX_FILE) continue
                if (kind == Kind.PICTURE && !(readScans && isInPictureFolder(child))) continue
                result += FileOnDevice(child.path, Stamp(child.lastModified(), child.length()))
            }
        }
        roots.forEach { walk(it, 0) }
        return result
    }

    private fun isInPictureFolder(file: File): Boolean {
        val path = runCatching { file.canonicalPath }.getOrDefault(file.path)
        return pictureFolders.any { path.startsWith(it) }
    }

    /** The text of [file]; empty if it has none or it can't be read. */
    suspend fun text(file: File, readScans: Boolean, reader: OfflineText, temporary: File): String {
        val kind = Kind.of(file.name) ?: return ""
        return runCatching {
            when (kind) {
                Kind.DOCX, Kind.XLSX, Kind.PPTX, Kind.ODF -> file.inputStream().use { OfficeText.read(kind, it) }
                Kind.TEXT -> plainText(file)
                Kind.PDF -> reader.ofPdf(file, temporary, readScans).joinToString("\n").take(OfficeText.LIMIT)
                Kind.PICTURE -> if (readScans) reader.ofPicture(file) else ""
            }
        }.getOrDefault("")
    }

    // UTF-8, or Windows' Latin letters if it isn't
    private fun plainText(file: File): String {
        val bytes = file.inputStream().use { input ->
            val buffer = ByteArray(minOf(file.length(), MAX_TEXT_BYTES).toInt())
            var read = 0
            while (read < buffer.size) {
                val count = input.read(buffer, read, buffer.size - read)
                if (count < 0) break
                read += count
            }
            // A letter of several bytes cut at the end isn't kept
            var end = read
            if (read == buffer.size) {
                while (end > 0 && buffer[end - 1].toInt() and 0xC0 == 0x80) end--
                if (end > 0 && buffer[end - 1].toInt() and 0x80 != 0) end--
            }
            buffer.copyOf(end)
        }
        val text = try {
            Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes)).toString()
        } catch (_: CharacterCodingException) {
            String(bytes, Charset.forName("windows-1252"))
        }
        return text.take(OfficeText.LIMIT)
    }

    private companion object {
        const val MAX_DEPTH = 12
        const val MAX_FILE = 100L * 1024 * 1024
        const val MAX_TEXT_BYTES = 1024L * 1024
    }
}
