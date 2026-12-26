package af.shizuku.manager.shell

import af.shizuku.manager.ShizukuSettings
import af.shizuku.manager.utils.Logger.LOGGER
import android.content.Context
import android.content.Intent
import android.os.IBinder
import android.os.Parcel
import rikka.shizuku.Shizuku

object ShellBinderRequestHandler {

    fun handleRequest(
        context: Context,
        intent: Intent,
        requireAuth: Boolean = false,
    ): Boolean {
        if (intent.action != "rikka.shizuku.intent.action.REQUEST_BINDER" &&
            intent.action != "${context.packageName}.intent.action.REQUEST_BINDER"
        ) {
            return false
        }

        if (requireAuth) {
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
                    af.shizuku.manager.utils.IntentCrypto
                        .decrypt(tokenCandidate)
                } else {
                    null
                }

            val isValid =
                when {
                    tokenCandidate.isNullOrEmpty() -> false
                    decryptedToken != null && java.security.MessageDigest.isEqual(decryptedToken.toByteArray(), expectedToken.toByteArray()) -> true
                    java.security.MessageDigest.isEqual(tokenCandidate.toByteArray(), expectedToken.toByteArray()) -> true
                    else -> false
                }

            if (!isValid) {
                return false
            }
        }

        val callbackBinder = intent.getBundleExtra("data")?.getBinder("binder") ?: return false
        return deliverBinder(context, callbackBinder)
    }

    fun deliverBinder(
        context: Context,
        callbackBinder: IBinder,
    ): Boolean {
        val shizukuBinder =
            try {
                Shizuku.getBinder()
            } catch (e: Exception) {
                LOGGER.w(e, "getBinder failed")
                return false
            }
        if (shizukuBinder == null) {
            LOGGER.w("shizuku binder is null")
            return false
        }

        val retryDelaysMs = longArrayOf(0L, 200L, 600L, 1500L)
        var lastException: Exception? = null

        val data = Parcel.obtain()
        try {
            for (delayMs in retryDelaysMs) {
                if (delayMs > 0) Thread.sleep(delayMs)

                try {
                    data.setDataPosition(0)
                    data.setDataSize(0)
                    data.writeStrongBinder(shizukuBinder)
                    data.writeString(context.applicationInfo.sourceDir)
                    callbackBinder.transact(IBinder.FIRST_CALL_TRANSACTION, data, null, IBinder.FLAG_ONEWAY)
                    return true
                } catch (e: Exception) {
                    LOGGER.w(e, "transact attempt failed (delay was ${delayMs}ms)")
                    lastException = e
                }
            }
        } finally {
            data.recycle()
        }
        LOGGER.w(lastException, "transact: all attempts failed")
        return false
    }
}
