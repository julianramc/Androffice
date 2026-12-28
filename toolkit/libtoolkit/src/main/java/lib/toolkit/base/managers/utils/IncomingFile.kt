package lib.toolkit.base.managers.utils

import lib.toolkit.base.managers.tools.FileExtensions
import java.io.File
import java.util.UUID
import java.util.zip.ZipFile

/**
 * What a file of another app ("Open with", "Share") is and where it's kept. Its name, type and
 * address come from that app: none of them is trusted.
 */
object IncomingFile {

    private const val DEFAULT_NAME = "document"
    // File systems allow 255 bytes
    private const val MAX_NAME_BYTES = 200
    private const val MAX_EXTENSION_CHARS = 10
    private const val HEADER_BYTES = 4096
    private const val KEEP_MS = 48 * 60 * 60 * 1000L

    // Types that don't tell which file it is
    private val VAGUE = setOf(FileExtensions.UNKNOWN, FileExtensions.ZIP)

    /** What the file is: from its name, else from its type, else from its [content]. */
    fun extension(name: String, mimeType: String?, content: File): FileExtensions {
        val byName = FileExtensions.fromExtension(name.substringAfterLast('.', ""))
        if (byName != FileExtensions.UNKNOWN) return byName
        val byType = FileExtensions.fromMime(mimeType.orEmpty())
        if (byType !in VAGUE) return byType
        return runCatching { byContent(content) }.getOrDefault(FileExtensions.UNKNOWN)
    }

    private fun byContent(file: File): FileExtensions {
        val header = file.inputStream().use { input ->
            val buffer = ByteArray(HEADER_BYTES)
            buffer.copyOf(input.read(buffer).coerceAtLeast(0))
        }
        val start = String(header, Charsets.ISO_8859_1)
        return when {
            header.isEmpty() -> FileExtensions.UNKNOWN
            // Readers accept a few bytes before the signature
            start.take(1024).contains("%PDF-") -> FileExtensions.PDF
            start.startsWith("{\\rtf") -> FileExtensions.RTF
            start.startsWith("PK") -> byArchive(file)
            header.none { it in 0..8 } -> FileExtensions.TXT
            else -> FileExtensions.UNKNOWN
        }
    }

    private fun byArchive(file: File): FileExtensions = ZipFile(file).use { zip ->
        val names = zip.entries().asSequence().map { it.name }.toList()
        val openDocument = zip.getEntry("mimetype")?.let { entry ->
            zip.getInputStream(entry).use { String(it.readBytes(), Charsets.US_ASCII).trim() }
        }
        when {
            openDocument != null -> FileExtensions.fromMime(openDocument)
            names.any { it.startsWith("word/") } -> FileExtensions.DOCX
            names.any { it.startsWith("xl/") } -> FileExtensions.XLSX
            names.any { it.startsWith("ppt/") } -> FileExtensions.PPTX
            else -> FileExtensions.UNKNOWN
        }
    }

    /** [name] without folders and characters file systems refuse. */
    fun safeName(name: String): String {
        val clean = name.substringAfterLast('/').substringAfterLast('\\')
            .map { if (it < ' ' || it in ":*?\"<>|") '_' else it }.joinToString("").trim()
        if (clean.all { it == '.' }) return DEFAULT_NAME
        if (clean.toByteArray().size <= MAX_NAME_BYTES) return clean
        val extension = clean.substringAfterLast('.', "").takeIf { it.length in 1..MAX_EXTENSION_CHARS }?.let { ".$it" }.orEmpty()
        var base = clean.removeSuffix(extension)
        while ((base + extension).toByteArray().size > MAX_NAME_BYTES) base = base.dropLast(1)
        return base + extension
    }

    /** A safe name that ends in [extension], which the editors read the format from. */
    fun fileName(name: String, extension: FileExtensions): String {
        val safe = safeName(name)
        if (safe.substringAfterLast('.', "").equals(extension.extension, ignoreCase = true)) return safe
        return safeName("${safe.trimEnd('.')}.${extension.extension}")
    }

    /** The file called [name] in [folder], or with a number if there is one already. */
    fun uniqueFile(folder: File, name: String): File {
        val file = File(folder, name)
        val extension = file.extension.let { if (it.isEmpty()) "" else ".$it" }
        return generateSequence(1) { it + 1 }
            .map { if (it == 1) file else File(folder, "${file.nameWithoutExtension} ($it)$extension") }
            .first { !it.exists() }
    }

    /** A new folder in [parent] for one file, so files of the same name don't meet. Deletes the ones of some days ago. */
    fun newFolder(parent: File): File {
        val limit = System.currentTimeMillis() - KEEP_MS
        parent.listFiles()?.filter { it.lastModified() < limit }?.forEach { it.deleteRecursively() }
        return File(parent, UUID.randomUUID().toString()).apply { mkdirs() }
    }

    /**
     * Whether another app must not have this app open the address: it reads with this app's rights, so
     * files in its own folders ([dataDirs], or its provider's except the cache, where documents
     * to share are, and the shared storage) would be handed out. Only file and content addresses are
     * opened at all.
     */
    fun isPrivate(scheme: String?, authority: String?, path: String?, dataDirs: List<File>, ownAuthority: String): Boolean =
        when (scheme) {
            "file" -> {
                val file = File(path.orEmpty()).canonicalFile
                dataDirs.any { file.startsWith(it.canonicalFile) }
            }
            // An address may name a user before the authority ("0@...")
            "content" -> authority.orEmpty().substringAfterLast('@') == ownAuthority && !path.orEmpty().startsWith("/cache/") && !isShared(path.orEmpty())
            else -> true
        }

    // In the provider's folder of the shared storage (provider_paths.xml), but not in an app's own one there
    private fun isShared(path: String): Boolean {
        val parts = path.trimStart('/').split('/')
        return parts.size > 1 && parts[0] == "external_files" && !parts[1].equals("Android", ignoreCase = true) && ".." !in parts && "." !in parts && "" !in parts
    }
}
