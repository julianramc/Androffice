package lib.pdftools.sign

import android.graphics.Bitmap
import com.tom_roush.pdfbox.cos.COSArray
import com.tom_roush.pdfbox.cos.COSDictionary
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.PDResources
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.common.PDStream
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.form.PDFormXObject
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAppearanceDictionary
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAppearanceStream
import com.tom_roush.pdfbox.pdmodel.interactive.digitalsignature.PDSignature
import com.tom_roush.pdfbox.pdmodel.interactive.digitalsignature.SignatureOptions
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDAcroForm
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDSignatureField
import com.tom_roush.pdfbox.util.Matrix
import org.bouncycastle.asn1.cms.AttributeTable
import org.bouncycastle.asn1.cms.CMSAttributes
import org.bouncycastle.asn1.ess.ESSCertIDv2
import org.bouncycastle.asn1.ess.SigningCertificateV2
import org.bouncycastle.asn1.pkcs.PKCSObjectIdentifiers
import org.bouncycastle.asn1.x509.GeneralName
import org.bouncycastle.asn1.x509.GeneralNames
import org.bouncycastle.asn1.x509.IssuerSerial
import org.bouncycastle.asn1.cms.Attribute
import org.bouncycastle.asn1.DERSet
import org.bouncycastle.cert.jcajce.JcaCertStore
import org.bouncycastle.cert.jcajce.JcaX509CertificateHolder
import org.bouncycastle.cms.CMSSignedDataGenerator
import org.bouncycastle.cms.CMSTypedData
import org.bouncycastle.cms.DefaultSignedAttributeTableGenerator
import org.bouncycastle.cms.jcajce.JcaSignerInfoGeneratorBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import org.bouncycastle.operator.jcajce.JcaDigestCalculatorProviderBuilder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.util.Calendar

/** The PDF's first signature doesn't let anything be added to it. */
class LockedBySignatureException : Exception()

/**
 * Signs a PDF with a certificate: other programs tell whose signature it is, and whether the file
 * was changed after it (PAdES, basic level: without a time stamp, which would need the Internet).
 * The file goes on as it was with the signature after it, so earlier signatures stay valid.
 */
internal object CertificateSigner {

    /** What is seen of the signature: the user's own [drawn] one, if any, and the [lines] beside it, in [box] of [page]. */
    class Look(val page: Int, val box: SignatureBox, val drawn: Bitmap?, val lines: List<String>)

    fun sign(document: PDDocument, target: File, certificate: SigningCertificate, look: Look?, reason: String?, date: Calendar) {
        if (isLocked(document)) throw LockedBySignatureException()
        val signature = PDSignature().apply {
            setFilter(PDSignature.FILTER_ADOBE_PPKLITE)
            setSubFilter(CADES)
            name = certificate.name
            if (!reason.isNullOrBlank()) this.reason = reason
            signDate = date
        }
        SignatureOptions().use { options ->
            options.preferredSignatureSize = SIZE + certificate.chain.sumOf { it.encoded.size }
            if (look != null) {
                options.page = look.page
                options.setVisualSignature(ByteArrayInputStream(seen(document.getPage(look.page), look)))
            }
            document.addSignature(signature, { content -> cms(content, certificate) }, options)
            target.outputStream().use { document.saveIncremental(it) }
        }
    }

    // A detached signature of the content, with the certificate it was made with told in what is signed
    internal fun cms(content: InputStream, certificate: SigningCertificate): ByteArray {
        val own = certificate.chain.first()
        val holder = JcaX509CertificateHolder(own)
        val told = SigningCertificateV2(
            ESSCertIDv2(
                MessageDigest.getInstance("SHA-256").digest(own.encoded),
                IssuerSerial(GeneralNames(GeneralName(holder.issuer)), own.serialNumber)
            )
        )
        val attributes = object : DefaultSignedAttributeTableGenerator(
            AttributeTable(Attribute(PKCSObjectIdentifiers.id_aa_signingCertificateV2, DERSet(told)))
        ) {
            // The time is the PDF's own (PAdES)
            override fun getAttributes(parameters: MutableMap<Any?, Any?>?): AttributeTable = super.getAttributes(parameters).remove(CMSAttributes.signingTime)
        }
        val algorithm = if (certificate.key.algorithm.startsWith("EC")) "SHA256withECDSA" else "SHA256withRSA"
        val generator = CMSSignedDataGenerator().apply {
            addSignerInfoGenerator(
                JcaSignerInfoGeneratorBuilder(JcaDigestCalculatorProviderBuilder().build())
                    .setSignedAttributeGenerator(attributes)
                    .build(JcaContentSignerBuilder(algorithm).build(certificate.key), own)
            )
            addCertificates(JcaCertStore(certificate.chain))
        }
        return generator.generate(Streamed(content), false).encoded
    }

    // Read while it's signed: a large PDF isn't in the memory twice
    private class Streamed(private val content: InputStream) : CMSTypedData {
        override fun getContentType() = PKCSObjectIdentifiers.data
        override fun getContent(): Any = content
        override fun write(output: OutputStream) {
            content.copyTo(output)
        }
    }

    /** Whether the first signature was made to let nothing change after it. */
    fun isLocked(document: PDDocument): Boolean {
        val permissions = document.documentCatalog.cosObject.getDictionaryObject(COSName.getPDFName("Perms")) as? COSDictionary
        val certified = permissions?.getDictionaryObject(COSName.getPDFName("DocMDP")) as? COSDictionary ?: return false
        val references = certified.getDictionaryObject(COSName.getPDFName("Reference")) as? COSArray ?: return false
        return (0 until references.size()).any { index ->
            val reference = references.getObject(index) as? COSDictionary
            val parameters = reference?.getDictionaryObject(COSName.getPDFName("TransformParams")) as? COSDictionary
            parameters?.getInt(COSName.P, CHANGES_IN_FORMS) == NO_CHANGES
        }
    }

    // A PDF with only the signature's field and how it looks, which the signing takes over
    private fun seen(page: PDPage, look: Look): ByteArray = PDDocument().use { template ->
        val crop = page.cropBox
        val place = look.box.placement(PageFrame(crop.lowerLeftX, crop.lowerLeftY, crop.width, crop.height, page.rotation))
        val xs = listOf(place.e, place.e + place.a, place.e + place.c, place.e + place.a + place.c)
        val ys = listOf(place.f, place.f + place.b, place.f + place.d, place.f + place.b + place.d)
        val area = PDRectangle(xs.min(), ys.min(), xs.max() - xs.min(), ys.max() - ys.min())
        // As the page is shown, whichever way it's turned
        val width = kotlin.math.hypot(place.a, place.b)
        val height = kotlin.math.hypot(place.c, place.d)
        template.addPage(PDPage(page.mediaBox))
        val form = PDAcroForm(template).apply {
            isSignaturesExist = true
            isAppendOnly = true
            cosObject.isDirect = true
        }
        template.documentCatalog.acroForm = form
        val field = PDSignatureField(form)
        form.fields.add(field)
        val picture = PDFormXObject(PDStream(template)).apply {
            resources = PDResources()
            formType = 1
            bBox = PDRectangle(area.width, area.height)
        }
        val seen = PDAppearanceStream(picture.cosObject)
        field.widgets.first().apply {
            rectangle = area
            appearance = PDAppearanceDictionary().apply {
                cosObject.isDirect = true
                setNormalAppearance(seen)
            }
        }
        PDPageContentStream(template, seen).use { draw ->
            draw.transform(Matrix(place.a / width, place.b / width, place.c / height, place.d / height, place.e - area.lowerLeftX, place.f - area.lowerLeftY))
            val parts = SignatureLayout.of(width, height, look.drawn?.let { it.width.toFloat() / it.height }, look.lines.map(::plain)) { text, size ->
                FONT.getStringWidth(text) / 1000 * size
            }
            if (look.drawn != null && parts.picture != null) {
                val (x, y, w, h) = parts.picture
                draw.drawImage(LosslessFactory.createFromImage(template, look.drawn), x, y, w, h)
            }
            parts.lines.forEach { line ->
                draw.beginText()
                draw.setFont(FONT, parts.size)
                draw.newLineAtOffset(line.x, line.y)
                draw.showText(line.text)
                draw.endText()
            }
        }
        ByteArrayOutputStream().also(template::save).toByteArray()
    }

    // The letters that every PDF reader has; others would need a font in the file
    private fun plain(text: String) = text.map { letter ->
        if (runCatching { FONT.encode(letter.toString()) }.isSuccess) letter else java.text.Normalizer.normalize(letter.toString(), java.text.Normalizer.Form.NFD).first()
            .takeIf { runCatching { FONT.encode(it.toString()) }.isSuccess } ?: '?'
    }.joinToString("")

    private val FONT get() = PDType1Font.HELVETICA
    private val CADES = COSName.getPDFName("ETSI.CAdES.detached")
    // Room for the signature itself, besides the certificates
    private const val SIZE = 8192
    private const val NO_CHANGES = 1
    private const val CHANGES_IN_FORMS = 2
}
