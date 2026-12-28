package app.editors.manager.ui.adapters

import android.view.ViewGroup
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import androidx.recyclerview.widget.RecyclerView
import kotlinx.coroutines.flow.MutableStateFlow
import lib.compose.ui.theme.ManagerTheme
import lib.home.ui.HomeHeader
import lib.home.ui.HomeListener
import lib.home.ui.HomeState

/** The first screen's header, which scrolls with the list of recent documents below it. */
class HomeHeaderAdapter(private val listener: HomeListener) : RecyclerView.Adapter<HomeHeaderAdapter.Holder>() {

    class Holder(val view: ComposeView) : RecyclerView.ViewHolder(view)

    private val state = MutableStateFlow(HomeState())

    /** Searching, only what is found is listed. */
    var isShown = true
        set(value) {
            if (field == value) return
            field = value
            if (value) notifyItemInserted(0) else notifyItemRemoved(0)
        }

    fun show(state: HomeState) {
        this.state.value = state
    }

    override fun getItemCount() = if (isShown) 1 else 0

    override fun getItemViewType(position: Int) = VIEW_TYPE

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val view = ComposeView(parent.context)
        view.layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        view.setContent {
            val shown by state.collectAsState()
            ManagerTheme { HomeHeader(shown, listener) }
        }
        return Holder(view)
    }

    override fun onBindViewHolder(holder: Holder, position: Int) = Unit

    companion object {
        const val VIEW_TYPE = -7
    }
}
