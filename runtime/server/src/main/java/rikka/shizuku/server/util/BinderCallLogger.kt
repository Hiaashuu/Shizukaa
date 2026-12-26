package rikka.shizuku.server.util

import android.util.Log

object BinderCallLogger {

    private const val TAG = "BinderCall"

    private val cache = java.util.concurrent.ConcurrentHashMap<Class<*>, Map<Int, String>>()

    private fun methodNameFor(stubClass: Class<*>, code: Int): String {
        val map = cache.getOrPut(stubClass) {
            stubClass.fields
                .filter { it.name.startsWith("TRANSACTION_") }
                .associate { field ->
                    runCatching { (field.get(null) as? Int) ?: -1 }.getOrDefault(-1) to
                        field.name.removePrefix("TRANSACTION_")
                }
                .filterKeys { it >= 0 }
        }
        return map[code] ?: "unknown($code)"
    }

    @JvmStatic
    fun log(enabled: Boolean, stubClass: Class<*>, code: Int, callingUid: Int) {
        if (!enabled) return
        val method = methodNameFor(stubClass, code)
        val iface = stubClass.declaringClass?.simpleName ?: stubClass.simpleName
            .removeSuffix("\$Stub").removeSuffix("Stub")
        Log.i(TAG, "uid=$callingUid → $iface.$method (code=$code)")
    }

    @JvmStatic
    fun log(enabled: Boolean, descriptor: String, code: Int, callingUid: Int) {
        if (!enabled) return
        val iface = descriptor.substringAfterLast(".").removeSuffix("\$Stub")
        Log.i(TAG, "uid=$callingUid → $iface (code=$code)")
    }
}
