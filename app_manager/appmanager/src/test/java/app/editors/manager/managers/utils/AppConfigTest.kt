package app.editors.manager.managers.utils

import android.content.Context
import android.content.res.AssetManager
import app.documents.core.network.common.models.Storage
import app.editors.manager.R
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.FileNotFoundException

class AppConfigTest {

    // A context whose assets have sdk.version with [version], or none when it is null
    private fun context(version: String?): Context {
        val assets = mockk<AssetManager>()
        if (version == null) {
            every { assets.open("sdk.version") } throws FileNotFoundException()
        } else {
            every { assets.open("sdk.version") } answers { version.byteInputStream() }
        }
        return mockk { every { this@mockk.assets } returns assets }
    }

    @Test
    fun `co-edits with a portal of the same major and minor version`() {
        assertTrue(AppConfig.isCoauthoring(context("9.3.7"), "9.3.1"))
    }

    @Test
    fun `does not co-edit with another minor or major version`() {
        assertFalse(AppConfig.isCoauthoring(context("9.3.7"), "9.2.7"))
        assertFalse(AppConfig.isCoauthoring(context("9.3.7"), "8.3.7"))
    }

    @Test
    fun `does not co-edit without both versions`() {
        assertFalse(AppConfig.isCoauthoring(context(null), "9.3.1"))
        assertFalse(AppConfig.isCoauthoring(context("9.3.7"), "9"))
        assertFalse(AppConfig.isCoauthoring(context("9.3.7"), ""))
    }

    @Test
    fun `services are the terms and the privacy policy`() {
        val context = mockk<Context> {
            every { getString(R.string.app_url_terms) } returns "terms"
            every { getString(R.string.app_url_policy) } returns "policy"
        }
        assertArrayEquals(arrayOf("terms", "policy"), AppConfig.servicesUrls(context))
    }

    @Test
    fun `offers the optional clouds without the portals`() {
        assertFalse(AppConfig.isNextcloudOnly)
        assertFalse(AppConfig.isPortalEnabled)
    }

    @Test
    fun `starts with the files on the device even with an account`() {
        assertFalse(AppConfig.isCloudStart(hasAccount = true, isShortcut = false, isAfterLogin = false))
        assertFalse(AppConfig.isCloudStart(hasAccount = false, isShortcut = false, isAfterLogin = false))
    }

    @Test
    fun `shows the cloud right after signing in`() {
        assertTrue(AppConfig.isCloudStart(hasAccount = true, isShortcut = false, isAfterLogin = true))
        assertFalse(AppConfig.isCloudStart(hasAccount = false, isShortcut = false, isAfterLogin = true))
        assertFalse(AppConfig.isCloudStart(hasAccount = true, isShortcut = true, isAfterLogin = true))
    }

    @Test
    fun `a storage needs its OAuth client`() {
        assertTrue(AppConfig.isStorageConfigured(Storage("Dropbox", "id", "https://localhost")))
        listOf(null, "", "null", "<YOUR_ID>").forEach { key ->
            assertFalse(AppConfig.isStorageConfigured(Storage("Dropbox", key, "https://localhost")))
            assertFalse(AppConfig.isStorageConfigured(Storage("Dropbox", "id", key)))
        }
    }
}
