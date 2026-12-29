package lib.editors.gbase.sidebar

/** The tools at the side as they are opened and closed: the bar of their themes and the drawer with one's tools. */
class SideDrawer {

    /** The theme whose tools show; null while the drawer is closed. */
    var open: SideTab? = null
        private set

    var tabs: List<SideTab> = emptyList()
        private set

    /** Beside the document, where the tools cover nothing. */
    var docked = false

    /** Out of the way: only a mark at the edge that opens it. */
    var isHidden = false
        set(value) {
            field = value
            if (value) open = null
        }

    /** The bar of themes: hidden ones have it while their tools show. */
    val showsRail get() = !isHidden || open != null

    // The one to go back to, not one that leaves with what is selected
    private var last: SideTab? = null

    fun setTabs(tabs: List<SideTab>) {
        this.tabs = tabs
        if (open != null && open !in tabs) open = last?.takeIf { it in tabs } ?: tabs.firstOrNull()
    }

    fun tap(tab: SideTab) {
        if (open == tab) return close()
        open = tab
        if (!tab.isOfSelection) last = tab
    }

    /** Opens at what is selected, or where it was. */
    fun show() {
        if (open != null) return
        val tab = tabs.firstOrNull { it.isOfSelection } ?: last?.takeIf { it in tabs } ?: tabs.firstOrNull() ?: return
        tap(tab)
    }

    fun close() {
        open = null
    }

    /** A tool was used; it [stays] when one goes on choosing. */
    fun used(stays: Boolean) {
        if (!stays && !docked) close()
    }

    /** Whether there was something to close. */
    fun back(): Boolean = (open != null).also { close() }

    private val SideTab.isOfSelection get() = this == SideTab.TABLE || this == SideTab.DRAWING
}
