package lib.home.vault

import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.security.GeneralSecurityException
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Data sealed with AES-256-GCM, in parts, so that a large document isn't in memory whole and none of
 * it is given before it's known to be right. Each file has a key of its own (from its salt), and
 * each part its number and whether it's the last one: parts can't be cut, moved or changed.
 */
internal object Sealed {

    private const val PART = 64 * 1024
    private const val SALT = 32
    private const val TAG = 16

    private val random = SecureRandom()

    fun seal(key: ByteArray, input: InputStream, output: OutputStream) {
        val salt = ByteArray(SALT).also(random::nextBytes)
        output.write(salt)
        val own = keyOf(key, salt)
        var part = input.readPart(PART)
        var number = 0
        while (true) {
            val next = if (part.size < PART) ByteArray(0) else input.readPart(PART)
            val isLast = next.isEmpty()
            output.write(cipher(Cipher.ENCRYPT_MODE, own, number, isLast).doFinal(part))
            if (isLast) return
            part = next
            number++
        }
    }

    /** Fails with an IOException if it isn't as it was sealed, or not with this [key]. */
    fun open(key: ByteArray, input: InputStream, output: OutputStream) {
        val salt = input.readPart(SALT)
        if (salt.size < SALT) throw IOException("nothing sealed")
        val own = keyOf(key, salt)
        var part = input.readPart(PART + TAG)
        var number = 0
        while (true) {
            val next = if (part.size < PART + TAG) ByteArray(0) else input.readPart(PART + TAG)
            val isLast = next.isEmpty()
            val opened = try {
                cipher(Cipher.DECRYPT_MODE, own, number, isLast).doFinal(part)
            } catch (e: GeneralSecurityException) {
                throw IOException("damaged, or of another key", e)
            }
            output.write(opened)
            if (isLast) return
            part = next
            number++
        }
    }

    /** How long what was sealed is, by the [size] of the file. */
    fun openedSize(size: Long): Long {
        val sealed = (size - SALT).coerceAtLeast(0)
        val parts = (sealed + PART + TAG - 1) / (PART + TAG)
        return (sealed - parts * TAG).coerceAtLeast(0)
    }

    private fun keyOf(key: ByteArray, salt: ByteArray) = SecretKeySpec(
        Mac.getInstance("HmacSHA256").run {
            init(SecretKeySpec(key, "HmacSHA256"))
            doFinal(salt)
        }, "AES"
    )

    private fun cipher(mode: Int, key: SecretKeySpec, number: Int, isLast: Boolean): Cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
        val nonce = ByteBuffer.allocate(12).putInt(number).put(if (isLast) 1 else 0).array()
        init(mode, key, GCMParameterSpec(TAG * 8, nonce))
    }

    private fun InputStream.readPart(most: Int): ByteArray {
        val part = ByteArray(most)
        var length = 0
        while (length < most) {
            val read = read(part, length, most - length)
            if (read < 0) break
            length += read
        }
        return part.copyOf(length)
    }
}
