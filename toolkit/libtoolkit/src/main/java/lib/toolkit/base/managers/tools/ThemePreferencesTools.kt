package lib.toolkit.base.managers.tools

import android.content.Context
import lib.toolkit.base.managers.colors.AppearanceStore
import javax.inject.Inject

class ThemePreferencesTools @Inject constructor(val context: Context) {

    private val store = AppearanceStore(context)

    /** Of AppCompatDelegate, MODE_NIGHT_... */
    var mode: Int
        get() = AppearanceStore.nightMode(store.read().mode)
        set(value) = store.write(store.read().copy(mode = AppearanceStore.modeOf(value)))
}
