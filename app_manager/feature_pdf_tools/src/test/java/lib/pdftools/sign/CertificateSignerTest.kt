package lib.pdftools.sign

import com.tom_roush.pdfbox.cos.COSArray
import com.tom_roush.pdfbox.cos.COSDictionary
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.util.Calendar
import java.util.Date

class CertificateSignerTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val now = Calendar.getInstance()
    private val day = 24 * 60 * 60 * 1000L

    private fun p12(name: String, algorithm: String = "RSA", password: String = "secreta"): ByteArray {
        val keys = KeyPairGenerator.getInstance(algorithm).apply { initialize(if (algorithm == "RSA") 2048 else 256) }.generateKeyPair()
        val whom = X500Name(name)
        val signer = JcaContentSignerBuilder(if (algorithm == "RSA") "SHA256withRSA" else "SHA256withECDSA").build(keys.private)
        val certificate = JcaX509CertificateConverter().getCertificate(
            JcaX509v3CertificateBuilder(whom, BigInteger.valueOf(7), Date(now.timeInMillis - day), Date(now.timeInMillis + day), whom, keys.public).build(signer)
        )
        val store = KeyStore.getInstance("PKCS12").apply {
            load(null, null)
            setKeyEntry("own", keys.private, password.toCharArray(), arrayOf(certificate))
        }
        return ByteArrayOutputStream().also { store.store(it, password.toCharArray()) }.toByteArray()
    }

    private fun certificate(name: String = "CN=Ana Gómez, O=Taller", algorithm: String = "RSA") =
        SigningCertificate.open(ByteArrayInputStream(p12(name, algorithm)), "secreta".toCharArray())

    private fun pdf(rotation: Int = 0): File = folder.newFile().also { file ->
        PDDocument().use { document ->
            document.addPage(PDPage(PDRectangle.A4))
            document.addPage(PDPage(PDRectangle.A4).apply { this.rotation = rotation })
            document.save(file)
        }
    }

    private fun signed(source: File, certificate: SigningCertificate, look: CertificateSigner.Look? = null): File = folder.newFile().also { target ->
        PDDocument.load(source).use { CertificateSigner.sign(it, target, certificate, look, "Aprobado", now) }
    }

    private fun check(file: File) = PDDocument.load(file).use { SignatureCheck.of(it, file) }

    @Test
    fun `the certificate of a file, with its password`() {
        val certificate = certificate()
        assertEquals("Ana Gómez", certificate.name)
        assertTrue(certificate.isSelfSigned && certificate.isValidOn(Date()))
        assertFalse(certificate.isValidOn(Date(now.timeInMillis + 2 * day)))
        assertThrows(WrongPasswordException::class.java) { SigningCertificate.open(ByteArrayInputStream(p12("CN=Ana")), "otra".toCharArray()) }
        assertThrows(NoCertificateException::class.java) { SigningCertificate.open(ByteArrayInputStream(ByteArray(200)), "otra".toCharArray()) }
        assertEquals("Taller", SigningCertificate.nameOf("O=Taller, C=CO"))
    }

    @Test
    fun `a signed PDF is told apart from a changed one`() {
        val file = signed(pdf(), certificate())
        val found = check(file).single()
        assertEquals("Ana Gómez", found.name)
        assertEquals(FoundSignature.State.UNCHANGED, found.state)
        assertEquals(now.timeInMillis / 1000, found.date!!.time / 1000)
        val bytes = file.readBytes()
        // The header's version, in what is signed
        bytes[7] = if (bytes[7] == '4'.code.toByte()) '5'.code.toByte() else '4'.code.toByte()
        file.writeBytes(bytes)
        assertEquals(FoundSignature.State.BROKEN, check(file).single().state)
    }

    @Test
    fun `another signature leaves the first one valid`() {
        val first = signed(pdf(), certificate())
        val second = signed(first, certificate("CN=Luis Pérez", "EC"))
        assertTrue(second.readBytes().copyOf(first.length().toInt()).contentEquals(first.readBytes()))
        assertEquals(listOf("Ana Gómez" to FoundSignature.State.ADDED_TO, "Luis Pérez" to FoundSignature.State.UNCHANGED), check(second).map { it.name to it.state })
    }

    @Test
    fun `seen in its box, also on a turned page`() {
        for (rotation in listOf(0, 90, 180, 270)) {
            // Without its text: PDFBox's own fonts are in the app's assets, which aren't here (pdf-certificate.sh sees it)
            val look = CertificateSigner.Look(1, SignatureBox(0.5f, 0.8f, 0.4f, 0.1f), null, emptyList())
            val file = signed(pdf(rotation), certificate(), look)
            PDDocument.load(file).use { document ->
                assertTrue(document.getPage(0).annotations.isEmpty())
                val area = document.getPage(1).annotations.single().rectangle
                val lies = rotation % 180 != 0
                val (across, down) = if (lies) area.height / PDRectangle.A4.height to area.width / PDRectangle.A4.width
                else area.width / PDRectangle.A4.width to area.height / PDRectangle.A4.height
                assertEquals("$rotation", 0.4f, across, 0.01f)
                assertEquals("$rotation", 0.1f, down, 0.01f)
            }
            assertEquals(FoundSignature.State.UNCHANGED, check(file).single().state)
        }
    }

    @Test
    fun `a PDF whose signature lets nothing change`() {
        val file = folder.newFile()
        PDDocument().use { document ->
            document.addPage(PDPage())
            fun dictionary(vararg entries: Pair<String, com.tom_roush.pdfbox.cos.COSBase>) =
                COSDictionary().apply { entries.forEach { (key, value) -> setItem(COSName.getPDFName(key), value) } }
            val limits = dictionary("P" to com.tom_roush.pdfbox.cos.COSInteger.ONE)
            val reference = COSArray().apply { add(dictionary("TransformParams" to limits)) }
            document.documentCatalog.cosObject.setItem(COSName.getPDFName("Perms"), dictionary("DocMDP" to dictionary("Reference" to reference)))
            document.save(file)
        }
        assertThrows(LockedBySignatureException::class.java) { signed(file, certificate()) }
        PDDocument.load(pdf()).use { assertFalse(CertificateSigner.isLocked(it)) }
    }
}
