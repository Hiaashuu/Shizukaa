package af.shizuku.manager.receiver

import af.shizuku.manager.BuildConfig
import android.content.Context
import android.content.Intent

class ManualStartReceiver : AuthenticatedReceiver() {
    override fun onAuthenticated(
        context: Context,
        intent: Intent,
    ) {

        val action = intent.action
        if (action != "${BuildConfig.APPLICATION_ID}.START" && action != "moe.shizuku.privileged.api.START") return

        af.shizuku.manager.adb.AdbAuthWait
            .clearUnanswered()
        ShizukuReceiverStarter.start(context)
    }
}
