package af.shizuku.manager.receiver

import af.shizuku.manager.BuildConfig
import android.content.Context
import android.content.Intent

class ManualStopReceiver : AuthenticatedReceiver() {
    override fun onAuthenticated(
        context: Context,
        intent: Intent,
    ) {

        val action = intent.action
        if (action != "${BuildConfig.APPLICATION_ID}.STOP" && action != "moe.shizuku.privileged.api.STOP") return

        ShizukuReceiverStarter.stop()
    }
}
