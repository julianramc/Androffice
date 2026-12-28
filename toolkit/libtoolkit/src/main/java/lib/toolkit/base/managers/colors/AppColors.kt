package lib.toolkit.base.managers.colors

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.res.loader.ResourcesLoader
import android.content.res.loader.ResourcesProvider
import android.os.Build
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.system.Os
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.appcompat.app.AppCompatDelegate
import lib.toolkit.base.R
import java.io.File
import java.io.FileOutputStream
import java.util.WeakHashMap

/** Where what was chosen is kept: a file, as each window of an editor is a process of its own. */
class AppearanceStore(context: Context) {

    private val file = File(context.applicationContext.filesDir, "appearance")
    private val before = context.applicationContext.getSharedPreferences("ThemePreferencesTools", Context.MODE_PRIVATE)

    fun read(): Appearance = runCatching { Appearance.decode(file.readText()) }.getOrElse {
        // As versions before kept it
        Appearance(modeOf(before.getInt("mode", AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)))
    }

    fun write(appearance: Appearance) {
        val next = File(file.path + ".next")
        next.writeText(appearance.encode())
        next.renameTo(file)
    }

    companion object {
        fun nightMode(mode: Appearance.Mode) = when (mode) {
            Appearance.Mode.SYSTEM -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
            Appearance.Mode.LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
            Appearance.Mode.DARK -> AppCompatDelegate.MODE_NIGHT_YES
        }

        fun modeOf(nightMode: Int) = Appearance.Mode.entries.firstOrNull { nightMode(it) == nightMode } ?: Appearance.Mode.SYSTEM
    }
}

/**
 * Gives the app's screens the colours that were chosen: Android reads them from a table of the app's
 * own (ColorTable) in place of the ones in the app's resources. From Android 11 on; before, the app
 * has its own colours.
 */
object AppColors : Application.ActivityLifecycleCallbacks {

    val areSupported: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R

    // The colours of the app that each role changes
    private val OWN = mapOf(
        R.color.colorPrimary to Role.PRIMARY,
        R.color.colorOnPrimary to Role.ON_PRIMARY,
        R.color.colorBackground to Role.BACKGROUND,
        R.color.colorSurface to Role.SURFACE,
        R.color.colorBackdrop to Role.BACKDROP,
        R.color.colorBottomBar to Role.BOTTOM_BAR,
        R.color.colorCloudItem to Role.TINT
    )

    private val shown = WeakHashMap<Activity, Appearance>()
    private val loaders = mutableMapOf<Map<Int, Tone>, Any>()

    fun install(application: Application) {
        AppCompatDelegate.setDefaultNightMode(AppearanceStore.nightMode(AppearanceStore(application).read().mode))
        application.registerActivityLifecycleCallbacks(this)
    }

    /** The phone's own colours; null before Android 12. */
    fun ofPhone(context: Context): SystemColors? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
        fun color(id: Int) = context.getColor(id)
        return SystemColors(
            primaryLight = color(android.R.color.system_accent1_600),
            primaryDark = color(android.R.color.system_accent1_200),
            onPrimaryDark = color(android.R.color.system_accent1_800),
            barLight = color(android.R.color.system_accent1_700),
            tintLight = color(android.R.color.system_accent1_50),
            lightBackground = color(android.R.color.system_neutral1_10),
            backdropLight = color(android.R.color.system_neutral1_50),
            darkBackground = color(android.R.color.system_neutral1_900),
            darkSurface = color(android.R.color.system_neutral1_800)
        )
    }

    /** Before an activity makes its views: the colours in [roles], by their ids, are the chosen ones, or [onlyDark] those for a dark screen. */
    fun apply(context: Context, roles: Map<Int, Role>, appearance: Appearance = AppearanceStore(context).read(), onlyDark: Boolean = false) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        val palette = AppPalette.of(appearance, ofPhone(context))
        val colors = roles.mapNotNull { (id, role) -> palette[role]?.let { id to if (onlyDark) it.copy(light = null) else it } }.toMap()
        if (colors.isEmpty()) return
        runCatching { context.resources.addLoaders(loader(context, colors)) }.onFailure { Log.w("AppColors", "the colours stay as they are", it) }
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun loader(context: Context, colors: Map<Int, Tone>): ResourcesLoader = loaders.getOrPut(colors) {
        val memory = Os.memfd_create("colors.arsc", 0)
        try {
            FileOutputStream(memory).write(ColorTable.write(context.packageName, colors))
            ParcelFileDescriptor.dup(memory).use { file -> ResourcesLoader().apply { addProvider(ResourcesProvider.loadFromTable(file, null)) } }
        } finally {
            Os.close(memory)
        }
    } as ResourcesLoader

    override fun onActivityPreCreated(activity: Activity, savedInstanceState: Bundle?) {
        val appearance = AppearanceStore(activity).read()
        shown[activity] = appearance
        // Another process may have changed it
        AppCompatDelegate.setDefaultNightMode(AppearanceStore.nightMode(appearance.mode))
        apply(activity, OWN, appearance)
    }

    override fun onActivityResumed(activity: Activity) {
        val before = shown[activity] ?: return
        // It was behind while the colours were chosen
        if (areSupported && AppearanceStore(activity).read().copy(mode = before.mode) != before) activity.recreate()
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
    override fun onActivityStarted(activity: Activity) = Unit
    override fun onActivityPaused(activity: Activity) = Unit
    override fun onActivityStopped(activity: Activity) = Unit
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
    override fun onActivityDestroyed(activity: Activity) = Unit
}
