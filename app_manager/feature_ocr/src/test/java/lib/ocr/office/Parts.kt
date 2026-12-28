package lib.ocr.office

import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

internal fun parts(bytes: ByteArray): Map<String, String> = ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
    generateSequence { zip.nextEntry }.associate { it.name to zip.readBytes().decodeToString() }
}

/** Fails if [text] isn't XML. */
internal fun xml(text: String) {
    DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(ByteArrayInputStream(text.toByteArray()))
}
