package af.shizuku.manager.receiver

import af.shizuku.manager.R
import af.shizuku.manager.adb.AdbAuthWait
import af.shizuku.manager.worker.AdbStartWorker
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.widget.Toast

class NotifAttemptReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        attempt(context)
    }

    companion object {
        fun attempt(context: Context) {

            if (AdbAuthWait.isWaiting()) {
                if (!AdbAuthWait.reoffer()) {
                    Toast.makeText(context.applicationContext, R.string.wadb_notification_awaiting_auth, Toast.LENGTH_SHORT).show()
                    ShizukuReceiverStarter.refreshNotification(context, force = true)
                }
                return
            }

            AdbAuthWait.clearUnanswered()
            AdbStartWorker.enqueue(context, explicit = true)
        }
    }
}
