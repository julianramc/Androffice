package lib.pdftools.sign

import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.interactive.digitalsignature.PDSignature
import org.bouncycastle.cert.X509CertificateHolder
import org.bouncycastle.cms.CMSProcessableByteArray
import org.bouncycastle.cms.CMSSignedData
import org.bouncycastle.cms.SignerInformation
import org.bouncycastle.cms.jcajce.JcaSimpleSignerInfoVerifierBuilder
import org.bouncycastle.util.Selector
import java.io.File
import java.util.Date

/**
 * A signature that a PDF has. Whose certificate it is comes from the certificate itself: who gave it
 * would have to be asked on the Internet, so it isn't said that the person was checked.
 */
data class FoundSignature(val name: String, val issuer: String?, val date: Date?, val state: State) {

    enum class State {
        /** What was signed is as it was, and nothing was added since. */
        UNCHANGED,

        /** What was signed is as it was, and something was added after it (another signature, for example). */
        ADDED_TO,

        /** What was signed was changed, or the signature isn't its certificate's. */
        BROKEN,

        /** Of a kind that isn't read here. */
        UNKNOWN
    }
}

internal object SignatureCheck {

    /** Those of [document], the PDF of [file], from the first to the last. */
    fun of(document: PDDocument, file: File): List<FoundSignature> = document.signatureDictionaries
        .filter { it.byteRange?.size == 4 }
        .sortedBy { it.byteRange[2] + it.byteRange[3] }
        .map { signature -> check(signature, file) }

    private fun check(signature: PDSignature, file: File): FoundSignature {
        val date = runCatching { signature.signDate?.time }.getOrNull()
        val named = signature.name?.takeIf { it.isNotBlank() }
        return try {
            val content = file.inputStream().use(signature::getSignedContent)
            val signed = CMSSignedData(CMSProcessableByteArray(content), file.inputStream().use(signature::getContents))
            val signer = signed.signerInfos.signers.first()
            @Suppress("UNCHECKED_CAST")
            val certificate = signed.certificates.getMatches(signer.sid as Selector<X509CertificateHolder>).first()
            val isWhole = signer.verify(JcaSimpleSignerInfoVerifierBuilder().build(certificate))
            FoundSignature(
                SigningCertificate.nameOf(certificate.subject.toString()) ?: named.orEmpty(),
                SigningCertificate.nameOf(certificate.issuer.toString()), date ?: signer.time(),
                when {
                    !isWhole -> FoundSignature.State.BROKEN
                    signature.byteRange[2] + signature.byteRange[3] < file.length() -> FoundSignature.State.ADDED_TO
                    else -> FoundSignature.State.UNCHANGED
                }
            )
        } catch (e: org.bouncycastle.cms.CMSSignerDigestMismatchException) {
            FoundSignature(named.orEmpty(), null, date, FoundSignature.State.BROKEN)
        } catch (_: Exception) {
            FoundSignature(named.orEmpty(), null, date, FoundSignature.State.UNKNOWN)
        }
    }

    private fun SignerInformation.time(): Date? = runCatching {
        org.bouncycastle.asn1.cms.Time.getInstance(signedAttributes[org.bouncycastle.asn1.cms.CMSAttributes.signingTime].attrValues.getObjectAt(0)).date
    }.getOrNull()
}
