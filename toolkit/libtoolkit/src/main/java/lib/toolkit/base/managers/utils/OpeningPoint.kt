package lib.toolkit.base.managers.utils

import android.view.MotionEvent
import android.view.View
import androidx.core.app.ActivityOptionsCompat

/** Where the screen was touched last: what a touch opens grows from there. */
class OpeningPoint {

    private var x = 0
    private var y = 0

    /** For the activity's dispatchTouchEvent. */
    fun onTouch(event: MotionEvent) {
        if (event.actionMasked != MotionEvent.ACTION_DOWN) return
        x = event.x.toInt()
        y = event.y.toInt()
    }

    /** For an activity opened over the one that has [window] as the view of all of it. */
    fun options(window: View): ActivityOptionsCompat = ActivityOptionsCompat.makeClipRevealAnimation(window, x, y, 0, 0)
}
