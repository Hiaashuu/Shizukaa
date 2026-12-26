package af.shizuku.manager.utils

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager

object NetworkStateHelper {

    @JvmStatic
    fun isWifiConnected(context: Context): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return false
        val activeNetwork = cm.activeNetwork ?: return false
        val capabilities = cm.getNetworkCapabilities(activeNetwork) ?: return false
        return capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }

    @JvmStatic
    fun isHotspotEnabled(context: Context): Boolean =
        try {
            val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            val method = wm?.javaClass?.getDeclaredMethod("isWifiApEnabled")
            method?.isAccessible = true
            (method?.invoke(wm) as? Boolean) == true
        } catch (_: Exception) {
            false
        }

    @JvmStatic
    fun isWirelessAdbSupportedNetwork(context: Context): Boolean {

        if (EnvironmentUtils.isSamsung()) {
            return isWifiConnected(context)
        }
        return isWifiConnected(context) || isHotspotEnabled(context)
    }
}
