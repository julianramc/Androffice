package app.editors.manager.managers.utils

import android.content.Context
import app.documents.core.network.common.models.Storage
import app.editors.manager.R
import lib.toolkit.base.managers.utils.FileUtils

/**
 * Settings that came from Firebase Remote Config. The app uses no Firebase, so they have the
 * values that were its defaults.
 */
object AppConfig {

    /**
     * Nextcloud is the only cloud the app offers. The other clouds (portals, ownCloud, kDrive,
     * OneDrive, Dropbox, Google Drive, WebDAV) stay in the code but are not shown.
     */
    const val isNextcloudOnly = false

    /** The DocSpace portals, with their registration, are offered as a cloud. */
    const val isPortalEnabled = false

    /** The app starts with the files on the device, even with a cloud account. */
    const val isLocalFirstDefault = true

    /**
     * Whether the app starts with the cloud's files: only with an account, not for a launcher
     * shortcut (it creates a local file) and, when local files go first, only right after signing in.
     */
    fun isCloudStart(hasAccount: Boolean, isShortcut: Boolean, isAfterLogin: Boolean): Boolean =
        hasAccount && !isShortcut && (isAfterLogin || !isLocalFirstDefault)

    /**
     * Whether the build has the OAuth client of [storage]. Without eurooffice-keystore.properties
     * Gradle writes the missing keys as "null".
     */
    fun isStorageConfigured(storage: Storage): Boolean =
        listOf(storage.clientId, storage.redirectUrl).none { key ->
            key.isNullOrBlank() || key == "null" || key.startsWith("<")
        }

    /** The terms of service and the privacy policy. */
    fun servicesUrls(context: Context): Array<String> =
        arrayOf(context.getString(R.string.app_url_terms), context.getString(R.string.app_url_policy))

    /**
     * Whether files of a portal are co-edited with its editors, version [webSdk]: when their major
     * and minor version are the app's editors' ones.
     */
    fun isCoauthoring(context: Context, webSdk: String): Boolean {
        val portal = webSdk.replace(".", "")
        val local = FileUtils.readSdkVersion(context).replace(".", "")
        if (portal.length < 2 || local.length < 2) return false
        return portal[0] == local[0] && portal[1] == local[1]
    }
}
