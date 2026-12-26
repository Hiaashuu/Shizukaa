package af.shizuku.manager.receiver

import af.shizuku.manager.ShizukuSettings
import af.shizuku.manager.service.LegacyRishKeepAliveService
import af.shizuku.manager.shell.ShellBinderRequestHandler
import af.shizuku.manager.utils.IntentCrypto
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.security.MessageDigest

class BinderRequestReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        if (intent.action != "rikka.shizuku.intent.action.REQUEST_BINDER" &&
            intent.action != "${context.packageName}.intent.action.REQUEST_BINDER"
        ) {
            return
        }

        LegacyRishKeepAliveService.sync(context)

        val rawToken =
            intent.getStringExtra("auth")
                ?: intent.getStringExtra("token")
                ?: intent.getStringExtra("auth_token")

        val tokenCandidate =
            rawToken?.trim()?.removeSurrounding("\"")?.let {
                if (it.startsWith("auth:")) it.substring(5).trim() else it
            }

        val expectedToken = ShizukuSettings.getAuthToken()
        val decryptedToken =
            if (!tokenCandidate.isNullOrEmpty()) {
                IntentCrypto.decrypt(tokenCandidate)
            } else {
                null
            }

        val authValid =
            when {
                tokenCandidate.isNullOrEmpty() -> false
                decryptedToken != null && MessageDigest.isEqual(decryptedToken.toByteArray(), expectedToken.toByteArray()) -> true
                MessageDigest.isEqual(tokenCandidate.toByteArray(), expectedToken.toByteArray()) -> true
                else -> false
            }

        if (authValid) {

            val pending = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    ShellBinderRequestHandler.handleRequest(context, intent, requireAuth = true)
                } catch (t: Throwable) {

                    Log.w("BinderRequestReceiver", "Authenticated binder request failed", t)
                } finally {
                    pending.finish()
                }
            }
            return
        }

        val callbackBinder = intent.getBundleExtra("data")?.getBinder("binder")
        if (callbackBinder != null) {
            val pending = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    ShellBinderRequestHandler.deliverBinder(context, callbackBinder)
                } catch (t: Throwable) {
                    timber.log.Timber.w(t, "rish binder delivery failed")
                } finally {
                    pending.finish()
                }
            }
        }
    }
}
