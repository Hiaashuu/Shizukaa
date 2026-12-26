package af.shizuku.manager.utils

import android.content.Context
import android.os.Looper
import android.provider.Settings

object SamsungAutoBlocker {
    enum class State { ON, OFF, UNKNOWN }

    private val MAIN_KEYS = listOf("rampart_main_switch_enabled", "rampart_enabled")
    private val STRICT_KEYS = listOf("rampart_strict_protection_switch_enabled", "rampart_max_restrictions_enabled")

    fun state(context: Context): State = read(context, MAIN_KEYS)

    fun maxRestrictionsState(context: Context): State =
        when (state(context)) {
            State.OFF -> State.OFF
            State.UNKNOWN -> State.UNKNOWN
            State.ON -> read(context, STRICT_KEYS)
        }

    private fun read(
        context: Context,
        keys: List<String>,
    ): State {
        for (key in keys) {
            val value = value(context, key) ?: continue
            return if (value == "0") State.OFF else State.ON
        }
        return State.UNKNOWN
    }

    private fun value(
        context: Context,
        key: String,
    ): String? {

        runCatching { Settings.Secure.getString(context.contentResolver, key) }
            .getOrNull()
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?.let { return it }
        if (Looper.myLooper() == Looper.getMainLooper()) return null

        return DeviceOptimizer
            .runCommandOutput("settings get secure $key")
            ?.trim()
            ?.takeIf { it.isNotEmpty() && it != "null" }
    }
}
