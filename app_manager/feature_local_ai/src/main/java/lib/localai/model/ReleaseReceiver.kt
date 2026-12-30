package lib.localai.model

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Another AI app is going to load its model, and asks for the memory of this one ([SharedModels.releaseOthers]).
 * In the process with the models. It's loaded again when the assistant needs it.
 */
class ReleaseReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != SharedModels.RELEASE || !isOrderedBroadcast) return
        val answer = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            answer.resultCode = maxOf(answer.resultCode, ModelService.release())
            answer.finish()
        }
    }
}
