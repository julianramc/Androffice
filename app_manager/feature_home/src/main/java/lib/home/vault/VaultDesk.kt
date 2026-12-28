package lib.home.vault

import java.io.File
import java.security.MessageDigest

/**
 * The [folder] where a document of the vault is while it's open: as a file that the editor reads and
 * writes. When it's closed it goes back sealed, if it changed, and nothing stays there; also what was
 * left if the app ended with it open.
 */
internal class VaultDesk(private val vault: Vault, private val folder: File) {

    /** The document [entry] as a file under its name. */
    fun take(key: Vault.Key, entry: Vault.Entry): File {
        val place = File(folder, OPEN + entry.id).apply {
            deleteRecursively()
            mkdirs()
        }
        return File(place, entry.name).also { file -> file.outputStream().use { vault.read(key, entry.id, it) } }
    }

    /** Whether a document changed while it was out. */
    fun giveBack(key: Vault.Key): Boolean {
        val ids = vault.list(key).map { it.id }.toSet()
        var isChanged = false
        for (place in folder.listFiles().orEmpty().filter { it.name.startsWith(OPEN) }) {
            val id = place.name.removePrefix(OPEN)
            val file = place.listFiles()?.singleOrNull()?.takeIf { it.isFile && it.length() > 0 }
            if (file != null && id in ids && !isSame(key, id, file)) {
                vault.replace(key, id, file)
                isChanged = true
            }
        }
        clear()
        return isChanged
    }

    /** Files given to another app stay a while, so that it can read them. */
    fun share(key: Vault.Key, entry: Vault.Entry): File {
        val place = File(folder, SHARED).apply { mkdirs() }
        place.setLastModified(System.currentTimeMillis())
        return File(place, entry.name).also { file -> file.outputStream().use { vault.read(key, entry.id, it) } }
    }

    /** Deletes everything out of the vault; what was shared stays a while ([clearShared]). */
    private fun clear() {
        folder.listFiles().orEmpty().filter { it.name != SHARED }.forEach { it.deleteRecursively() }
        clearShared()
    }

    /** Deletes what was shared, unless it was a moment ago. */
    fun clearShared() {
        val place = File(folder, SHARED)
        if (place.lastModified() < System.currentTimeMillis() - SHARED_MS) place.deleteRecursively()
    }

    private fun isSame(key: Vault.Key, id: String, file: File): Boolean {
        val sealed = MessageDigest.getInstance("SHA-256")
        val open = MessageDigest.getInstance("SHA-256")
        vault.read(key, id, object : java.io.OutputStream() {
            override fun write(b: Int) = sealed.update(b.toByte())
            override fun write(b: ByteArray, off: Int, len: Int) = sealed.update(b, off, len)
        })
        file.inputStream().use { input ->
            val part = ByteArray(64 * 1024)
            while (true) {
                val length = input.read(part)
                if (length < 0) break
                open.update(part, 0, length)
            }
        }
        return sealed.digest().contentEquals(open.digest())
    }

    private companion object {
        const val OPEN = "open-"
        const val SHARED = "shared"
        const val SHARED_MS = 10 * 60 * 1000L
    }
}
