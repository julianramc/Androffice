package app.editors.manager

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.io.File

/** The application ID of gradle.properties is repeated in resources that can't read it. */
class BrandingTest {

    private fun values(path: String, regex: String): List<String> =
        Regex(regex).findAll(File(path).readText()).map { it.groupValues[1] }.toList()

    @Test
    fun `installs next to ONLYOFFICE and Euro-Office`() {
        assertFalse(BuildConfig.APPLICATION_ID in listOf("com.onlyoffice.documents", "eu.eurooffice.documents"))
        assertFalse(BuildConfig.PUSH_SCHEME == "oodocuments")
    }

    @Test
    fun `launcher shortcuts open this app`() {
        val packages = values("src/main/res/xml/shortcut.xml", "targetPackage=\"([^\"]+)\"")
        assertEquals(List(3) { BuildConfig.APPLICATION_ID }, packages)
    }

    @Test
    fun `the account type is this app's`() {
        val types = values(
            "../../toolkit/libtoolkit/src/authDefaults/res/values/auth_strings.xml",
            "name=\"account_(?:auth_)?type\"[^>]*>([^<]+)<"
        )
        assertEquals(listOf("account", "token").map { "${BuildConfig.APPLICATION_ID}.$it" }, types)
    }
}
