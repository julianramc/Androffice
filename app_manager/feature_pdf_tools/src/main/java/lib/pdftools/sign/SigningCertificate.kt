package lib.pdftools.sign

import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.asn1.x500.style.BCStyle
import org.bouncycastle.asn1.x500.style.IETFUtils
import java.io.InputStream
import java.security.KeyStore
import java.security.PrivateKey
import java.security.cert.X509Certificate
import java.util.Date

class WrongPasswordException : Exception()

/** The file has no certificate to sign with (only others' certificates, or it's another kind of file). */
class NoCertificateException : Exception()

/** A certificate to sign with and its private key, of a .p12 or .pfx file. Neither it nor its password is kept. */
class SigningCertificate internal constructor(internal val key: PrivateKey, internal val chain: List<X509Certificate>) {

    private val own = chain.first()

    /** Whom it's for. */
    val name: String = nameOf(own.subjectX500Principal.name) ?: own.subjectX500Principal.name

    /** Who gave it. */
    val issuer: String = nameOf(own.issuerX500Principal.name) ?: own.issuerX500Principal.name
    val validUntil: Date get() = own.notAfter

    /** Made by its owner: nobody else says who that is. */
    val isSelfSigned = own.subjectX500Principal == own.issuerX500Principal

    fun isValidOn(date: Date) = !date.before(own.notBefore) && !date.after(own.notAfter)

    companion object {

        fun open(file: InputStream, password: CharArray): SigningCertificate {
            val store = KeyStore.getInstance("PKCS12")
            try {
                store.load(file, password)
            } catch (e: Exception) {
                // Files with another content fail in other ways than a password that isn't the one
                throw if (isAboutPassword(e)) WrongPasswordException() else NoCertificateException()
            }
            val entries = store.aliases().toList().filter(store::isKeyEntry).mapNotNull { alias ->
                val key = store.getKey(alias, password) as? PrivateKey
                val chain = store.getCertificateChain(alias)?.filterIsInstance<X509Certificate>().orEmpty()
                if (key == null || chain.isEmpty()) null else SigningCertificate(key, chain)
            }
            // Some files also have one to encrypt with
            return entries.firstOrNull { it.own.keyUsage?.let { use -> use[DIGITAL_SIGNATURE] || use[NON_REPUDIATION] } ?: true }
                ?: entries.firstOrNull() ?: throw NoCertificateException()
        }

        private fun isAboutPassword(e: Throwable): Boolean = generateSequence(e) { it.cause }.any {
            it is java.security.UnrecoverableKeyException || it is javax.crypto.BadPaddingException ||
                it.message.orEmpty().contains("password", ignoreCase = true) || it.message.orEmpty().contains("mac", ignoreCase = true)
        }

        /** The name a person or company goes by in "CN=…, O=…". */
        internal fun nameOf(distinguished: String): String? = runCatching {
            val names = X500Name(distinguished)
            listOf(BCStyle.CN, BCStyle.O).firstNotNullOfOrNull { kind -> names.getRDNs(kind).firstOrNull()?.first?.value }
                ?.let(IETFUtils::valueToString)
        }.getOrNull()?.takeIf { it.isNotBlank() }

        private const val DIGITAL_SIGNATURE = 0
        private const val NON_REPUDIATION = 1
    }
}
