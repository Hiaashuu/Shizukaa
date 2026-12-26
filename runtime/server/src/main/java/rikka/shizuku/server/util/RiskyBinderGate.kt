package rikka.shizuku.server.util

import android.os.IBinder
import java.util.function.BooleanSupplier

object RiskyBinderGate {
    fun enforce(code: Int, allowed: BooleanSupplier, name: String) {
        if (code in IBinder.FIRST_CALL_TRANSACTION..IBinder.LAST_CALL_TRANSACTION && !allowed.asBoolean) {
            throw SecurityException("$name is turned off in Shizuku+, or this app's access to it was removed")
        }
    }
}
