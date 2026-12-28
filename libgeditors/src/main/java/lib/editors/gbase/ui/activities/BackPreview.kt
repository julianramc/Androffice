package lib.editors.gbase.ui.activities

import android.app.Activity
import android.graphics.Outline
import android.os.Build
import android.view.View
import android.view.ViewOutlineProvider
import android.window.BackEvent
import android.window.OnBackAnimationCallback
import android.window.OnBackInvokedDispatcher
import androidx.annotation.RequiresApi
import lib.editors.gbase.window.BackShape

/**
 * The gesture back, seen while the finger still moves (Android 14 and later): the document gets
 * smaller when it would close, and is whole again if the finger goes back.
 */
@RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
internal class BackPreview private constructor(
    private val content: View, private val closes: () -> Boolean, private val onBack: () -> Unit
) : OnBackAnimationCallback {

    private val density = content.resources.displayMetrics.density
    private var shape = BackShape.at(0f, fromLeft = true)
    private var isShown = false

    override fun onBackStarted(event: BackEvent) {
        isShown = closes()
    }

    override fun onBackProgressed(event: BackEvent) {
        if (isShown) show(BackShape.at(event.progress, event.swipeEdge == BackEvent.EDGE_LEFT))
    }

    override fun onBackCancelled() {
        if (!isShown) return
        content.animate().scaleX(1f).scaleY(1f).translationX(0f).setDuration(SETTLE_MS).withEndAction { show(BackShape.at(0f, fromLeft = true)) }
    }

    override fun onBackInvoked() {
        onBack()
        // It may stay: asking whether to save, for example
        content.animate().scaleX(1f).scaleY(1f).translationX(0f).setDuration(SETTLE_MS).withEndAction { show(BackShape.at(0f, fromLeft = true)) }
    }

    private fun show(new: BackShape) {
        shape = new
        content.scaleX = new.scale
        content.scaleY = new.scale
        content.translationX = new.shiftDp * density
        content.clipToOutline = new.cornerDp > 0
        content.invalidateOutline()
    }

    companion object {
        private const val SETTLE_MS = 160L

        /** [closes]: whether going back would leave the document now; [onBack] goes back. */
        fun install(activity: Activity, closes: () -> Boolean, onBack: () -> Unit) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return
            val content = activity.findViewById<View>(android.R.id.content)
            val preview = BackPreview(content, closes, onBack)
            content.outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) =
                    outline.setRoundRect(0, 0, view.width, view.height, preview.shape.cornerDp * preview.density)
            }
            activity.onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, preview)
        }
    }
}
