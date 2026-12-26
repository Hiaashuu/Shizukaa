package af.shizuku.manager.receiver

import af.shizuku.manager.worker.AdbStartWorker
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import timber.log.Timber

class NotifCancelReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {

        val pending = goAsync()
        try {
            AdbStartWorker.cancel(context) { pending.finish() }
        } catch (e: Throwable) {

            Timber.tag("NotifCancelReceiver").w("cancel not scheduled: ${e.message}")
            pending.finish()
        }
    }
}
