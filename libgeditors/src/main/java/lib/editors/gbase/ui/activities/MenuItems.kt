package lib.editors.gbase.ui.activities

import android.view.Menu
import android.view.MenuItem
import android.view.View

/** An item that does its [action] itself, whichever menu it is in; with an id, so that the ribbon can do it too. */
internal fun Menu.item(label: CharSequence, icon: Int? = null, order: Int = Menu.NONE, action: () -> Unit): MenuItem =
    add(Menu.NONE, View.generateViewId(), order, label).setOnMenuItemClickListener {
        action()
        true
    }.also { item -> icon?.let { item.setIcon(it) } }

/** An item with a mark while it is [on]. */
internal fun MenuItem.checked(on: Boolean): MenuItem = setCheckable(true).setChecked(on)
