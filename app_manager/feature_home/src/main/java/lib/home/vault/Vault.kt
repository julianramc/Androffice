package lib.home.vault

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.SecureRandom
import java.util.UUID
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Documents that only open with the vault's password, in a [directory] of the app's own. They are
 * sealed with a random key, which is kept sealed with the password: the password can change without
 * writing the documents again, and without it nobody can open them. Not even their names are told.
 */
internal class Vault(private val directory: File, private val rounds: Int = ROUNDS) {

    /** What opens the documents, while the vault is open. */
    class Key(val bytes: ByteArray)

    class Entry(val id: String, val name: String, val size: Long, val date: Long)

    private val keyFile = File(directory, "key")

    val exists: Boolean get() = keyFile.isFile

    fun create(password: CharArray): Key {
        check(!exists) { "there is a vault" }
        directory.mkdirs()
        return Key(ByteArray(KEY_BYTES).also(SecureRandom()::nextBytes)).also { changePassword(it, password) }
    }

    /** Null if that isn't the password. */
    fun open(password: CharArray): Key? {
        val file = keyFile.readBytes().inputStream()
        val rounds = file.readNumber()
        val salt = ByteArray(SALT_BYTES).also { file.read(it) }
        val key = ByteArrayOutputStream()
        return try {
            Sealed.open(ofPassword(password, salt, rounds), file, key)
            Key(key.toByteArray())
        } catch (_: IOException) {
            null
        }
    }

    fun changePassword(key: Key, password: CharArray) {
        val salt = ByteArray(SALT_BYTES).also(SecureRandom()::nextBytes)
        replacing(keyFile) { output ->
            for (shift in listOf(24, 16, 8, 0)) output.write(rounds ushr shift)
            output.write(salt)
            Sealed.seal(ofPassword(password, salt, rounds), ByteArrayInputStream(key.bytes), output)
        }
    }

    /** The documents, those changed last first; without any that this [key] doesn't open. */
    fun list(key: Key): List<Entry> = directory.listFiles().orEmpty().filter { it.name.endsWith(NAME) }.mapNotNull { file ->
        val id = file.name.removeSuffix(NAME)
        val data = data(id)
        val name = ByteArrayOutputStream()
        try {
            file.inputStream().use { Sealed.open(key.bytes, it, name) }
            Entry(id, name.toString("UTF-8"), Sealed.openedSize(data.length()), data.lastModified()).takeIf { data.isFile }
        } catch (_: IOException) {
            null
        }
    }.sortedByDescending { it.date }

    fun add(key: Key, source: File, name: String): Entry {
        val id = UUID.randomUUID().toString()
        // The name goes last: without it the document isn't listed
        replace(key, id, source)
        rename(key, id, name)
        return Entry(id, name, source.length(), data(id).lastModified())
    }

    fun replace(key: Key, id: String, source: File) = source.inputStream().use { input -> replacing(data(id)) { Sealed.seal(key.bytes, input, it) } }

    fun rename(key: Key, id: String, name: String) = replacing(File(directory, id + NAME)) { Sealed.seal(key.bytes, name.toByteArray().inputStream(), it) }

    fun read(key: Key, id: String, target: OutputStream) = data(id).inputStream().buffered().use { Sealed.open(key.bytes, it, target) }

    fun remove(id: String) {
        File(directory, id + NAME).delete()
        data(id).delete()
    }

    private fun data(id: String) = File(directory, "$id.data")

    // What was there stays until the new one is whole
    private fun replacing(file: File, write: (OutputStream) -> Unit) {
        val next = File(directory, file.name + ".next")
        try {
            next.outputStream().use { stream ->
                stream.buffered().also(write).flush()
                stream.fd.sync()
            }
            if (!next.renameTo(file)) throw IOException("not written")
        } finally {
            next.delete()
        }
    }

    private fun InputStream.readNumber() = (0 until 4).fold(0) { number, _ -> (number shl 8) or read() }

    private fun ofPassword(password: CharArray, salt: ByteArray, rounds: Int): ByteArray {
        // PBEKeySpec takes no empty password
        val spec = PBEKeySpec(if (password.isEmpty()) CharArray(1) else password, salt, rounds.coerceAtLeast(1), KEY_BYTES * 8)
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
    }

    private companion object {
        const val NAME = ".name"
        const val KEY_BYTES = 32
        const val SALT_BYTES = 32
        // OWASP's number for this function
        const val ROUNDS = 600_000
    }
}
