package lib.pdftools.unlock

import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import java.io.File
import java.security.SecureRandom

/** The outcome of removing a PDF's password. */
enum class UnlockResult { NOT_PROTECTED, UNLOCKED, UNLOCKED_KEEPING_RESTRICTIONS, NEEDS_PASSWORD, WRONG_PASSWORD, NEEDS_OWNER_PASSWORD }

/**
 * Saves a copy of a PDF without the password the user knows. It never guesses passwords nor
 * removes the author's limits without the author's password (see [UnlockPlan]).
 */
internal object PdfUnlocker {

    fun unlock(source: File, password: String, target: File, temporary: File): UnlockResult {
        val needsPasswordToOpen = !opensWithoutPassword(source, temporary)
        if (needsPasswordToOpen && password.isEmpty()) return UnlockResult.NEEDS_PASSWORD
        val document = try {
            PDDocument.load(source, password, memory(temporary))
        } catch (_: InvalidPasswordException) {
            return UnlockResult.WRONG_PASSWORD
        }
        return document.use {
            val plan = UnlockPlan.of(it.isEncrypted, it.currentAccessPermission.isOwnerPermission, needsPasswordToOpen)
            when (plan) {
                UnlockPlan.NOT_PROTECTED -> UnlockResult.NOT_PROTECTED
                UnlockPlan.NEEDS_OWNER_PASSWORD -> UnlockResult.NEEDS_OWNER_PASSWORD
                UnlockPlan.REMOVE_ALL -> {
                    it.isAllSecurityToBeRemoved = true
                    it.save(target)
                    UnlockResult.UNLOCKED
                }
                UnlockPlan.KEEP_RESTRICTIONS -> {
                    // The same limits, with an author's password nobody knows, and none to open it
                    val limits = AccessPermission(it.currentAccessPermission.permissionBytes)
                    val policy = StandardProtectionPolicy(randomPassword(), "", limits).apply { encryptionKeyLength = KEY_LENGTH }
                    it.protect(policy)
                    it.save(target)
                    UnlockResult.UNLOCKED_KEEPING_RESTRICTIONS
                }
            }
        }
    }

    private fun opensWithoutPassword(source: File, temporary: File): Boolean = try {
        PDDocument.load(source, "", memory(temporary)).close()
        true
    } catch (_: InvalidPasswordException) {
        false
    }

    private fun memory(temporary: File) = MemoryUsageSetting.setupTempFileOnly().setTempDir(temporary)

    private fun randomPassword(): String {
        val bytes = ByteArray(24).also { SecureRandom().nextBytes(it) }
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private const val KEY_LENGTH = 128
}
