package lib.pdftools.unlock

import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class PdfUnlockerTest {

    @get:Rule
    val folder = TemporaryFolder()

    private fun pdf(user: String? = null, owner: String = "author"): File = folder.newFile().also { file ->
        PDDocument().use { document ->
            document.addPage(PDPage())
            if (user != null) {
                val limits = AccessPermission().apply { setCanPrint(false); setCanExtractContent(false) }
                document.protect(StandardProtectionPolicy(owner, user, limits).apply { encryptionKeyLength = 128 })
            }
            document.save(file)
        }
    }

    private val target get() = File(folder.root, "out.pdf")

    @Test
    fun `a PDF without a password is left as it is`() =
        assertEquals(UnlockResult.NOT_PROTECTED, PdfUnlocker.unlock(pdf(), "", target, folder.root))

    @Test
    fun `the password to open it is asked for and checked`() {
        val source = pdf(user = "abc")
        assertEquals(UnlockResult.NEEDS_PASSWORD, PdfUnlocker.unlock(source, "", target, folder.root))
        assertEquals(UnlockResult.WRONG_PASSWORD, PdfUnlocker.unlock(source, "zzz", target, folder.root))
        assertFalse(target.exists())
    }

    @Test
    fun `with the password to open it, it opens without one and keeps the author's limits`() {
        assertEquals(UnlockResult.UNLOCKED_KEEPING_RESTRICTIONS, PdfUnlocker.unlock(pdf(user = "abc"), "abc", target, folder.root))
        PDDocument.load(target).use {
            assertTrue(it.isEncrypted)
            assertFalse(it.currentAccessPermission.canPrint())
            assertFalse(it.currentAccessPermission.canExtractContent())
        }
    }

    @Test
    fun `with the author's password all the protection goes`() {
        assertEquals(UnlockResult.UNLOCKED, PdfUnlocker.unlock(pdf(user = "abc"), "author", target, folder.root))
        PDDocument.load(target).use { assertFalse(it.isEncrypted) }
    }

    @Test
    fun `the author's limits are not removed without their password`() {
        val source = pdf(user = "")
        assertEquals(UnlockResult.NEEDS_OWNER_PASSWORD, PdfUnlocker.unlock(source, "", target, folder.root))
        assertEquals(UnlockResult.WRONG_PASSWORD, PdfUnlocker.unlock(source, "zzz", target, folder.root))
        assertFalse(target.exists())
        assertEquals(UnlockResult.UNLOCKED, PdfUnlocker.unlock(source, "author", target, folder.root))
    }
}
